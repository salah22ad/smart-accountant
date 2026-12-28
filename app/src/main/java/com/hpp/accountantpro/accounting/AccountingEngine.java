package com.hpp.accountantpro.accounting;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.*;
import com.hpp.accountantpro.data.entities.*;
import com.hpp.accountantpro.data.enums.AccountNature;
import com.hpp.accountantpro.data.enums.InvoiceStatus;
import com.hpp.accountantpro.data.enums.InvoiceType;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;
import com.hpp.accountantpro.utils.AccountConstants;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.EmployeeCodeHelper;
import com.hpp.accountantpro.utils.UnitConversionHelper;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

import com.hpp.accountantpro.ui.sales.PaymentLeg;
import com.hpp.accountantpro.data.entities.Box;
import com.hpp.accountantpro.utils.UsageLimitGuard;

/**
 * المحرك المحاسبي الموحد (Double-Entry Accounting Engine).
 * يتولى الترقيم التسلسلي، توازن القيود، تحديث أرصدة الحسابات هرمياً،
 * إدارة كارت الصنف ومتوسط التكلفة المرجح (WAC)، والقيد العكسي وسجل التدقيق.
 * ملاحظة: جميع دوال *Sync مخصصة للتشغيل داخل db.runInTransaction() على خيط خلفي.
 */
public class AccountingEngine {
    private static final ThreadLocal<Boolean> INTERNAL_VOUCHER = ThreadLocal.withInitial(() -> false);


    private static final double BALANCE_TOLERANCE = 0.005;

    private final Context appContext;
    private final AppDatabase db;
    private final AccountDao accountDao;
    private final JournalDao journalDao;
    private final InvoiceDao invoiceDao;
    private final VoucherDao voucherDao;
    private final BoxDao boxDao;
    private final PartnerDao partnerDao;
    private final ProductDao productDao;
    private final ProductUnitDao productUnitDao;
    private final StockDao stockDao;
    private final StoreDao storeDao;
    private final StockMovementDao stockMovementDao;
    private final SequenceDao sequenceDao;
    private final AuditLogDao auditLogDao;
    private final UserDao userDao;

    public AccountingEngine(@NonNull Context context, @NonNull AppDatabase db) {
        this.appContext = context.getApplicationContext();
        this.db = db;
        this.accountDao = db.accountDao();
        this.journalDao = db.journalDao();
        this.invoiceDao = db.invoiceDao();
        this.voucherDao = db.voucherDao();
        this.boxDao = db.boxDao();
        this.partnerDao = db.partnerDao();
        this.productDao = db.productDao();
        this.productUnitDao = db.productUnitDao();
        this.stockDao = db.stockDao();
        this.storeDao = db.storeDao();
        this.stockMovementDao = db.stockMovementDao();
        this.sequenceDao = db.sequenceDao();
        this.auditLogDao = db.auditLogDao();
        this.userDao = db.userDao();
    }

    // =========================================================================
    // 1. الترقيم التسلسلي المضمون حسب السنة المالية ونوع المستند
    // =========================================================================

    public String nextDocumentNumberSync(@NonNull String docType, long timestamp) {
        return nextDocumentNumberSync(docType, timestamp, null);
    }

    public String nextDocumentNumberSync(@NonNull String docType, long timestamp, @Nullable String userId) {
        if (!db.inTransaction())
            return db.runInTransaction(() -> nextDocumentNumberSync(docType,timestamp,userId));
        int fiscalYear = extractFiscalYear(timestamp);
        int shortYear = Math.abs(fiscalYear % 100);
        String prefix = resolvePrefix(docType);
        String empCode = resolveActorEmployeeCodeSync(userId);
        DocumentSequence seq = sequenceDao.getSequenceSync(docType, empCode, fiscalYear);
        String stem = String.format(Locale.US,"%s-%02d-%s-",prefix,shortYear,empCode);
        long floor = sequenceDao.officialFloor(stem);
        long nextNum = Math.addExact(Math.max(floor,seq == null ? 0L : seq.lastNumber),1L);
        if (seq == null) {
            seq = new DocumentSequence(docType, fiscalYear, prefix, nextNum);
            seq.employeeCode = empCode;
            sequenceDao.insert(seq);
        } else {
            seq.lastNumber = nextNum;
            seq.updatedAt = System.currentTimeMillis();
            sequenceDao.update(seq);
        }
        return String.format(Locale.US, "%s-%02d-%s-%04d", prefix, shortYear, empCode, nextNum);
    }

    @NonNull
    private String resolveActorEmployeeCodeSync(@Nullable String userId) {
        User u = null;
        if (userId != null && !userId.trim().isEmpty()) {
            u = userDao.getUserByIdSync(userId.trim());
        }
        if (u == null) {
            u = SessionManager.getInstance(appContext).getCurrentUser();
        }
        if (u != null && EmployeeCodeHelper.isValid(u.employeeCode)) {
            return EmployeeCodeHelper.normalize(u.employeeCode);
        }
        String authType = PrefsManager.getInstance(appContext).getString(PrefsManager.KEY_AUTH_TYPE, "GUEST");
        if ("GUEST".equalsIgnoreCase(authType)) {
            return EmployeeCodeHelper.DEFAULT_GUEST_CODE;
        }
        if (u != null && u.isSuperAdmin) {
            return EmployeeCodeHelper.DEFAULT_OWNER_CODE;
        }
        if (u != null && !u.isSuperAdmin) {
            return EmployeeCodeHelper.DEFAULT_EMPLOYEE_CODE;
        }
        return EmployeeCodeHelper.DEFAULT_OWNER_CODE;
    }

    private String resolvePrefix(String docType) {
        if (docType == null) return "DOC";
        switch (docType) {
            case "SALES":
                return "SAL";
            case "PURCHASE":
                return "PUR";
            case "SALES_RETURN":
                return "SR";
            case "PURCHASE_RETURN":
                return "PR";
            case "QUOTATION":
                return "QT";
            case "RECEIPT":
                return "RV";
            case "PAYMENT":
                return "PV";
            case "TRANSFER":
                return "TRF";
            case "SHIFT_CLOSE":
                return "SHF";
            case "STOCK_AUDIT":
                return "ADJ";
            case "JOURNAL":
                return "JE";
            default:
                return "DOC";
        }
    }

    private int extractFiscalYear(long timestamp) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(timestamp > 0 ? timestamp : System.currentTimeMillis());
        return cal.get(Calendar.YEAR);
    }

    private boolean needsOfficialNumber(@Nullable String currentNumber, @NonNull String docType) {
        return !EmployeeCodeHelper.matchesOfficialDocumentNumber(currentNumber, resolvePrefix(docType));
    }

    // =========================================================================
    // 2. محرك القيد المزدوج (التحقق من التوازن + الحفظ + التصعيد الهرمي للأرصدة)
    // =========================================================================

    public JournalEntry postJournalEntrySync(@NonNull JournalEntry entry,
                                             @NonNull List<JournalEntryLine> lines) {
        if (!db.inTransaction()) return db.runInTransaction(() -> postJournalEntrySync(entry, lines));
        if (journalDao.getEntryByIdSync(entry.id) != null)
            throw new IllegalStateException("القيد مرحّل بالفعل");
        if (entry.referenceType == null || entry.referenceType.trim().isEmpty()) entry.referenceType = "MANUAL";
        if ("MANUAL".equals(entry.referenceType) || "TRANSFER".equals(entry.referenceType)
                || "STOCK_AUDIT".equals(entry.referenceType) || "SHIFT_CLOSE".equals(entry.referenceType))
            UsageLimitGuard.checkOperationLimit(appContext);
        if (lines.size() < 2) {
            throw new IllegalStateException(appContext.getString(R.string.err_empty_journal_lines));
        }

        double sumDebit = 0.0;
        double sumCredit = 0.0;
        List<JournalEntryLine> validLines = new ArrayList<>();

        for (JournalEntryLine line : lines) {
            if (line == null) continue;
            if (!Double.isFinite(line.debit) || !Double.isFinite(line.credit) || line.debit < 0 || line.credit < 0
                    || (line.debit > 0 && line.credit > 0)) throw new IllegalStateException(appContext.getString(R.string.err_unbalanced_journal));
            double d = round2(line.debit);
            double c = round2(Math.max(0.0, line.credit));
            if (d <= 0.0 && c <= 0.0) continue;
            line.debit = d;
            line.credit = c;
            sumDebit += d;
            sumCredit += c;
            validLines.add(line);
        }

        if (validLines.size() < 2) {
            throw new IllegalStateException(appContext.getString(R.string.err_empty_journal_lines));
        }
        if (Math.abs(sumDebit - sumCredit) > BALANCE_TOLERANCE) {
            throw new IllegalStateException(appContext.getString(R.string.err_unbalanced_journal));
        }
        // B4: منع الترحيل على حساب تجميعي/معطّل/محذوف (يحفظ صحة ميزان المراجعة)
        for (JournalEntryLine line : validLines) {
            Account acc = accountDao.getAccountByIdSync(line.accountId);
            if (acc == null || acc.isDeleted || !acc.isActive || !acc.isLeaf) {
                throw new IllegalStateException("Cannot post journal line to invalid account: "
                        + (acc != null && acc.code != null ? acc.code : String.valueOf(line.accountId)));
            }
        }

        long now = System.currentTimeMillis();
        if (entry.entryDate <= 0) entry.entryDate = now;
        entry.fiscalYear = extractFiscalYear(entry.entryDate);
        if (entry.entryNumber == null || entry.entryNumber.trim().isEmpty()) {
            entry.entryNumber = nextDocumentNumberSync("JOURNAL", entry.entryDate, entry.userId);
        }
        entry.totalDebit = round2(sumDebit);
        entry.totalCredit = round2(sumCredit);
        entry.status = "POSTED";
        entry.updatedAt = now;

        journalDao.insertEntry(entry);

        int order = 1;
        for (JournalEntryLine line : validLines) {
            line.journalEntryId = entry.id;
            line.lineOrder = order++;
            line.updatedAt = now;
        }
        journalDao.insertLines(validLines);

        // تحديث رصيد كل حساب وتصعيد الأثر هرمياً حتى الجذر
        for (JournalEntryLine line : validLines) {
            applyBalanceHierarchySync(line.accountId, line.debit, line.credit);
            accountDao.syncLinkedBalances(line.accountId);
        }

        return entry;
    }

    private String activeShift(String userId) {
        if (userId == null) return null;
        var shift = db.shiftDao().getOpenShiftForUserSync(userId);
        return shift == null ? null : shift.id;
    }

    private void applyBalanceHierarchySync(String accountId, double debit, double credit) {
        String currentId = accountId;
        int guard = 0;
        while (currentId != null && !currentId.isEmpty() && guard < 12) {
            Account acc = accountDao.getAccountByIdSync(currentId);
            if (acc == null) break;
            double delta = AccountNature.CREDIT.name().equals(acc.nature)
                    ? (credit - debit)
                    : (debit - credit);
            if (Math.abs(delta) > 0.0001) {
                accountDao.updateAccountBalance(acc.id, round2(delta));
            }
            currentId = acc.parentId;
            guard++;
        }
    }

    // =========================================================================
    // 3. القيد العكسي (بديل الحذف الفيزيائي لضمان النزاهة المحاسبية)
    // =========================================================================

    public JournalEntry reverseJournalEntrySync(@NonNull String entryId,
                                                @Nullable String userId,
                                                @Nullable String userName,
                                                @Nullable String reason) {
        if (!db.inTransaction()) return db.runInTransaction(() ->
                reverseJournalEntrySync(entryId,userId,userName,reason));
        JournalEntry original = journalDao.getEntryByIdSync(entryId);
        if (original == null) {
            throw new IllegalStateException(appContext.getString(R.string.err_entry_not_found));
        }
        if ("REVERSED".equals(original.status)) {
            throw new IllegalStateException(appContext.getString(R.string.err_already_reversed));
        }

        // G1-07 (معيار SAP): الفواتير وقيود المخزون والقيود العكسية تُصحَّح عبر مرتجع/تسوية وليس بالعكس المباشر
        String refType = original.referenceType != null
                ? original.referenceType.trim().toUpperCase(java.util.Locale.US)
                : "";
        if ("SALES".equals(refType) || "PURCHASE".equals(refType)
                || "SALES_RETURN".equals(refType) || "PURCHASE_RETURN".equals(refType)
                || "COGS".equals(refType) || "COGS_RETURN".equals(refType)
                || "STOCK_AUDIT".equals(refType) || "OPENING_STOCK".equals(refType)
                || "REVERSAL".equals(refType) || "YEAR_CLOSING".equals(refType)) {
            throw new IllegalStateException(appContext.getString(R.string.err_reverse_use_return));
        }

        List<JournalEntryLine> origLines = journalDao.getLinesByEntryIdSync(entryId);
        List<JournalEntryLine> revLines = new ArrayList<>();
        for (JournalEntryLine ol : origLines) {
            JournalEntryLine rl = new JournalEntryLine(
                    ol.accountId,
                    ol.partnerId,
                    ol.description,
                    ol.credit, // عكس المدين والدائن
                    ol.debit
            );
            rl.currencyId = ol.currencyId;
            rl.exchangeRate = ol.exchangeRate;
            rl.foreignAmount = ol.foreignAmount;
            revLines.add(rl);
        }

        JournalEntry reversal = new JournalEntry();
        reversal.entryDate = System.currentTimeMillis();
        reversal.referenceType = "REVERSAL";
        reversal.referenceId = original.id;
        String baseDesc = appContext.getString(R.string.journal_desc_reversal, original.entryNumber);
        reversal.description = (reason != null && !reason.trim().isEmpty())
                ? (baseDesc + " - " + reason.trim())
                : baseDesc;
        reversal.userId = userId;

        postJournalEntrySync(reversal, revLines);

        original.status = "REVERSED";
        original.reversedByEntryId = reversal.id;
        original.updatedAt = System.currentTimeMillis();
        // The immutable original remains synced. The new reversal carries its id.
        journalDao.updateEntry(original);

        // P1-2: عكس سند قبض/صرف مرتبط بفاتورة يحدّث سداد الفاتورة داخل نفس المعاملة (ذرّياً)
        if ("RECEIPT".equals(refType) || "PAYMENT".equals(refType)) {
            Voucher linkedVoucher = (original.referenceId != null && !original.referenceId.trim().isEmpty())
                    ? voucherDao.getVoucherByIdSync(original.referenceId.trim()) : null;
            if (linkedVoucher != null && linkedVoucher.invoiceId != null && !linkedVoucher.invoiceId.trim().isEmpty()) {
                InvoiceHeader linkedInvoice = invoiceDao.getInvoiceHeaderByIdSync(linkedVoucher.invoiceId.trim());
                if (linkedInvoice != null) {
                    double refunded = Math.max(0.0, linkedVoucher.amount);
                    linkedInvoice.paidAmount = Math.max(0.0, linkedInvoice.paidAmount - refunded);
                    linkedInvoice.remainingAmount = Math.max(0.0, linkedInvoice.remainingAmount + refunded);
                    linkedInvoice.paymentType = linkedInvoice.remainingAmount > 0.005 ? "CREDIT" : "CASH";
                    linkedInvoice.updatedAt = System.currentTimeMillis();
                    linkedInvoice.isSynced = false;
                    invoiceDao.updateHeader(linkedInvoice);
                }
            }
        }

        // G1-07: إعادة مطابقة أرصدة الحسابات والشركاء والموظفين والصناديق ذرّياً
        // (الاستدعاء يتم داخل db.runInTransaction() الخارجي فتبقى العملية كلها ذرّية)
        recalculateDerivedBalancesSync();

        logAuditSync(userId, userName, "REVERSAL", reversal.entryNumber + " <- " + original.entryNumber);
        return reversal;
    }

    // =========================================================================
    // 4. ترحيل فاتورة المبيعات (إيراد + ضريبة + خصم + COGS + مخزون + قبض)
    // =========================================================================

    public InvoiceHeader postSalesInvoiceSync(@NonNull InvoiceHeader header,
                                              @Nullable List<InvoiceDetailItem> items,
                                              double paidAmountLocal,
                                              @Nullable String boxId,
                                              double foreignAmount,
                                              double exchangeRate,
                                              @Nullable String currencySymbol,
                                              @Nullable String note,
                                              @Nullable String userName) {
        UsageLimitGuard.checkOperationLimit(appContext);
        if (InvoiceStatus.POSTED.name().equals(header.status)) {
            throw new IllegalStateException(appContext.getString(R.string.err_invoice_already_posted));
        }

        List<InvoiceDetailItem> effectiveItems = (items != null && !items.isEmpty())
                ? items
                : invoiceDao.getInvoiceDetailsSync(header.id);

        if (effectiveItems == null || effectiveItems.isEmpty()) {
            throw new IllegalStateException(appContext.getString(R.string.err_empty_invoice_items));
        }

        long now = System.currentTimeMillis();
        long invDate = (header.date != null && header.date > 0L) ? header.date : now; // G1-06: الحفاظ على تاريخ الفاتورة المختار
        if (needsOfficialNumber(header.invoiceNumber, InvoiceType.SALES.name())) {
            header.invoiceNumber = nextDocumentNumberSync(InvoiceType.SALES.name(), invDate, header.userId);
        }

        double subTotal = 0.0;
        for (InvoiceDetailItem it : effectiveItems) {
            subTotal += it.total;
        }
        subTotal = round2(subTotal);
        double discount = round2(Math.min(subTotal, Math.max(0.0, header.discountAmount)));
        double tax = round2(Math.max(0.0, header.taxAmount));
        double netAmount = round2(subTotal - discount + tax);
        header.discountAmount = discount;
        header.taxAmount = tax;

        // للعميل النقدي بدون شريك مسجل، يُعتبر السداد مساوياً لصافي الفاتورة دائماً للحفاظ على التوازن
        boolean hasPartner = header.partnerId != null && !header.partnerId.trim().isEmpty();
        double effectivePaidLocal = round2(Math.max(0.0, paidAmountLocal));
        if (!hasPartner) {
            effectivePaidLocal = netAmount;
        }
        // P1-3: منع تجاوز السداد لصافي الفاتورة (الفائض يُعالج عبر مسار الفكة MultiSync)
        if (hasPartner && effectivePaidLocal > netAmount) {
            effectivePaidLocal = netAmount;
        }

        String resolvedBoxId = resolveBoxIdSync(boxId != null ? boxId : header.boxId);
        // G1-09 أ: التحويل دائماً بسعر عملة الصندوق الفعلي، ولا يُعتمد foreignAmount إلا إن طابق سعره سعر الصندوق
        Currency boxCurrency = resolveBoxCurrencySync(resolvedBoxId);
        double boxRate = (boxCurrency != null && boxCurrency.exchangeRate > 0.0) ? boxCurrency.exchangeRate : 1.0;
        boolean rateMatchesBox = exchangeRate > 0.0 && Math.abs(exchangeRate - boxRate) < 0.0001;
        double effectiveRate = boxRate;
        double effectiveForeign = (!hasPartner)
                ? round2(effectivePaidLocal / boxRate)
                : ((foreignAmount > 0.0 && rateMatchesBox) ? round2(foreignAmount) : round2(effectivePaidLocal / boxRate));
        if (header.currencyId == null || header.currencyId.trim().isEmpty()) {
            Currency baseCurrency = db.currencyDao().getBaseCurrencySync();
            header.currencyId = baseCurrency != null ? baseCurrency.id : null;
        }

        header.type = InvoiceType.SALES.name();
        header.status = InvoiceStatus.POSTED.name();
        header.date = invDate;
        header.boxId = resolvedBoxId;
        header.exchangeRate = effectiveRate;
        header.totalAmount = subTotal;
        header.netAmount = netAmount;
        header.paidAmount = effectivePaidLocal;
        header.remainingAmount = round2(netAmount - effectivePaidLocal);
        // P1-3: توحيد نوع الدفع مع الرصيد المتبقي
        header.paymentType = (hasPartner && effectivePaidLocal < netAmount - 0.005) ? "CREDIT" : "CASH";
        header.receivedAmount = effectiveForeign;
        header.localEquivalent = effectivePaidLocal;
        header.userId = resolveValidUserIdSync(header.userId);
        header.updatedAt = now;
        header.isSynced = false;
        header.shiftId = activeShift(header.userId);
        invoiceDao.updateHeader(header);

        // 1. خصم المخزون + تسجيل كارت الصنف + احتساب تكلفة البضاعة المباعة (COGS)
        String defaultStoreId = resolveDefaultStoreIdSync();
        double totalCogs = 0.0;
        String stockNote = appContext.getString(R.string.stock_move_sale, header.invoiceNumber);

        for (InvoiceDetailItem item : effectiveItems) {
            Product product = productDao.getProductByIdSync(item.productId);
            if (product != null && "SERVICE".equals(product.type)) {
                continue;
            }
            String storeId = resolveItemStoreId(item.storeId, product != null ? product.defaultStoreId : null, defaultStoreId);
            double factor = resolveFactorSync(item);
            double baseQty = UnitConversionHelper.toBaseQuantity(item.quantity, factor);
            double baseUnitCost = product != null ? product.costPrice : 0.0;
            double newBalance = adjustStockBalanceSync(item.productId, storeId, -baseQty, now);
            recordStockMovementSync(item.productId, storeId, "SALE", 0.0, baseQty, baseUnitCost,
                    newBalance, InvoiceType.SALES.name(), header.id,
                    buildStockUnitNote(stockNote, item, factor), header.userId, invDate);
            totalCogs += baseQty * baseUnitCost;
        }
        totalCogs = round2(totalCogs);

        // 2. القيد المزدوج للفاتورة
        String salesRevAccId = requireSystemAccountId(AccountConstants.CODE_SALES_REVENUE);
        String discountAccId = getOptionalAccountId(AccountConstants.CODE_SALES_DISCOUNT, salesRevAccId);
        String vatAccId = getOptionalAccountId(AccountConstants.CODE_VAT_OUTPUT, salesRevAccId);
        String cashAccId = resolveBoxAccountIdSync(resolvedBoxId);
        String invDesc = appContext.getString(R.string.journal_desc_sales_invoice, header.invoiceNumber);

        List<JournalEntryLine> invoiceLines = new ArrayList<>();
        String partnerAccountId = null;

        if (hasPartner) {
            partnerAccountId = resolvePartnerAccountIdSync(header.partnerId, AccountConstants.CODE_CUSTOMERS);
            invoiceLines.add(new JournalEntryLine(partnerAccountId, header.partnerId, invDesc, netAmount, 0.0));
        } else {
            JournalEntryLine cashLine = new JournalEntryLine(cashAccId, null, invDesc, netAmount, 0.0);
            tagBoxLine(cashLine, boxCurrency, boxRate, round2(netAmount / boxRate));
            invoiceLines.add(cashLine);
        }

        if (discount > 0.0) {
            invoiceLines.add(new JournalEntryLine(discountAccId, header.partnerId, invDesc, discount, 0.0));
        }
        invoiceLines.add(new JournalEntryLine(salesRevAccId, header.partnerId, invDesc, 0.0, subTotal));
        if (tax > 0.0) {
            invoiceLines.add(new JournalEntryLine(vatAccId, header.partnerId, invDesc, 0.0, tax));
        }

        JournalEntry salesEntry = new JournalEntry();
        salesEntry.entryDate = invDate;
        salesEntry.referenceType = InvoiceType.SALES.name();
        salesEntry.referenceId = header.id;
        salesEntry.description = invDesc;
        salesEntry.userId = header.userId;
        postJournalEntrySync(salesEntry, invoiceLines);

        // 3. قيد تكلفة البضاعة المباعة (COGS / Inventory)
        if (totalCogs > 0.0) {
            String cogsAccId = requireSystemAccountId(AccountConstants.CODE_COGS);
            String invAccId = requireSystemAccountId(AccountConstants.CODE_INVENTORY);
            String cogsDesc = appContext.getString(R.string.journal_desc_cogs_invoice, header.invoiceNumber);

            List<JournalEntryLine> cogsLines = new ArrayList<>();
            cogsLines.add(new JournalEntryLine(cogsAccId, null, cogsDesc, totalCogs, 0.0));
            cogsLines.add(new JournalEntryLine(invAccId, null, cogsDesc, 0.0, totalCogs));

            JournalEntry cogsEntry = new JournalEntry();
            cogsEntry.entryDate = invDate;
            cogsEntry.referenceType = "COGS";
            cogsEntry.referenceId = header.id;
            cogsEntry.description = cogsDesc;
            cogsEntry.userId = header.userId;
            postJournalEntrySync(cogsEntry, cogsLines);
        }

        try { // INTERNAL_VOUCHER_GUARD
            INTERNAL_VOUCHER.set(true);
            // 4. تحديث رصيد العميل وسند القبض والصندوق
            if (hasPartner) {
                if (effectivePaidLocal > 0.0) {
                    Voucher v = buildInvoiceVoucher("RECEIPT", header, resolvedBoxId, effectivePaidLocal,
                            effectiveForeign, effectiveRate, resolveCurrencySymbol(boxCurrency, null),
                            appContext.getString(R.string.voucher_desc_sales_payment, header.invoiceNumber)
                                    + (note != null && !note.trim().isEmpty() ? " - " + note.trim() : ""),
                            invDate);
                    // يولّد القيد المزدوج للسداد (Dr Cash / Cr Customer) ويحدّث الصندوق والعميل
                    postVoucherSync(v, userName);
                }
            } else if (effectivePaidLocal > 0.0) {
                // للعميل النقدي: القيد المحاسبي سُجّل أعلاه ضمن قيد الفاتورة؛ نحدّث رصيد الصندوق ونوثّق السند
                if (resolvedBoxId != null) {
                    boxDao.updateBoxBalance(resolvedBoxId, effectiveForeign);
                }
                Voucher v = buildInvoiceVoucher("RECEIPT", header, resolvedBoxId, effectivePaidLocal,
                        effectiveForeign, effectiveRate, resolveCurrencySymbol(boxCurrency, null),
                        appContext.getString(R.string.voucher_desc_sales_payment, header.invoiceNumber)
                                + (note != null && !note.trim().isEmpty() ? " - " + note.trim() : ""),
                        invDate);
                v.voucherNumber = nextDocumentNumberSync("RECEIPT", invDate, v.userId);
                v.shiftId = activeShift(v.userId);
                voucherDao.insert(v);
            }

        } finally { INTERNAL_VOUCHER.set(false); } // INTERNAL_VOUCHER_GUARD_END

        UsageLimitGuard.recordOperationSuccess(appContext);
        logAuditSync(header.userId, userName, "POST_SALES", header.invoiceNumber + " (" + netAmount + ")");
        return header;
    }

    // =========================================================================
    // 5. ترحيل فاتورة المشتريات (المخزون + متوسط التكلفة المرجح WAC + القيد المزدوج)
    // =========================================================================

    public InvoiceHeader postPurchaseInvoiceSync(@NonNull InvoiceHeader header,
                                                 @Nullable List<InvoiceDetailItem> items,
                                                 double paidAmountLocal,
                                                 @Nullable String boxId,
                                                 double foreignAmount,
                                                 double exchangeRate,
                                                 @Nullable String currencySymbol,
                                                 @Nullable String note,
                                                 @Nullable String userName) {
        UsageLimitGuard.checkOperationLimit(appContext);
        if (InvoiceStatus.POSTED.name().equals(header.status)) {
            throw new IllegalStateException(appContext.getString(R.string.err_invoice_already_posted));
        }

        List<InvoiceDetailItem> effectiveItems = (items != null && !items.isEmpty())
                ? items
                : invoiceDao.getInvoiceDetailsSync(header.id);

        if (effectiveItems == null || effectiveItems.isEmpty()) {
            throw new IllegalStateException(appContext.getString(R.string.err_empty_invoice_items));
        }

        long now = System.currentTimeMillis();
        long invDate = (header.date != null && header.date > 0L) ? header.date : now; // G1-06: الحفاظ على تاريخ الفاتورة المختار
        if (needsOfficialNumber(header.invoiceNumber, InvoiceType.PURCHASE.name())) {
            header.invoiceNumber = nextDocumentNumberSync(InvoiceType.PURCHASE.name(), invDate, header.userId);
        }

        double subTotal = 0.0;
        for (InvoiceDetailItem it : effectiveItems) {
            subTotal += it.total;
        }
        subTotal = round2(subTotal);
        double discount = round2(Math.min(subTotal, Math.max(0.0, header.discountAmount)));
        double tax = round2(Math.max(0.0, header.taxAmount));
        double inventoryCostNet = round2(Math.max(0.0, subTotal - discount));
        header.discountAmount = discount;
        header.taxAmount = tax;
        double netAmount = round2(inventoryCostNet + tax);

        boolean hasSupplier = header.partnerId != null && !header.partnerId.trim().isEmpty();
        double effectivePaidLocal = round2(Math.max(0.0, paidAmountLocal));
        if (!hasSupplier) {
            effectivePaidLocal = netAmount;
        }
        // P1-3: منع تجاوز السداد لصافي الفاتورة (الفائض يُعالج عبر مسار الفكة MultiSync)
        if (hasSupplier && effectivePaidLocal > netAmount) {
            effectivePaidLocal = netAmount;
        }

        String resolvedBoxId = resolveBoxIdSync(boxId != null ? boxId : header.boxId);
        // G1-09 أ: التحويل دائماً بسعر عملة الصندوق الفعلي
        Currency boxCurrency = resolveBoxCurrencySync(resolvedBoxId);
        double boxRate = (boxCurrency != null && boxCurrency.exchangeRate > 0.0) ? boxCurrency.exchangeRate : 1.0;
        boolean rateMatchesBox = exchangeRate > 0.0 && Math.abs(exchangeRate - boxRate) < 0.0001;
        double effectiveRate = boxRate;
        double effectiveForeign = (!hasSupplier)
                ? round2(effectivePaidLocal / boxRate)
                : ((foreignAmount > 0.0 && rateMatchesBox) ? round2(foreignAmount) : round2(effectivePaidLocal / boxRate));
        if (header.currencyId == null || header.currencyId.trim().isEmpty()) {
            Currency baseCurrency = db.currencyDao().getBaseCurrencySync();
            header.currencyId = baseCurrency != null ? baseCurrency.id : null;
        }

        header.type = InvoiceType.PURCHASE.name();
        header.status = InvoiceStatus.POSTED.name();
        header.date = invDate;
        header.boxId = resolvedBoxId;
        header.exchangeRate = effectiveRate;
        header.totalAmount = subTotal;
        header.netAmount = netAmount;
        header.paidAmount = effectivePaidLocal;
        header.remainingAmount = round2(netAmount - effectivePaidLocal);
        // P1-3: توحيد نوع الدفع مع الرصيد المتبقي
        header.paymentType = (hasSupplier && effectivePaidLocal < netAmount - 0.005) ? "CREDIT" : "CASH";
        header.receivedAmount = effectiveForeign;
        header.localEquivalent = effectivePaidLocal;
        header.userId = resolveValidUserIdSync(header.userId);
        header.updatedAt = now;
        header.isSynced = false;
        header.shiftId = activeShift(header.userId);
        invoiceDao.updateHeader(header);

        // 1. زيادة المخزون + تحديث متوسط التكلفة المرجح (WAC) + تسجيل كارت الصنف
        String defaultStoreId = resolveDefaultStoreIdSync();
        String stockNote = appContext.getString(R.string.stock_move_purchase, header.invoiceNumber);

        // G1-05: توزيع خصم الفاتورة الكلي نسبياً على البنود المادية المسعَّرة فقط (حماية البنود المجانية)
        double allocatableSubTotal = 0.0;
        int lastGoodsIndex = -1;
        for (int i = 0; i < effectiveItems.size(); i++) {
            InvoiceDetailItem it = effectiveItems.get(i);
            Product prod = productDao.getProductByIdSync(it.productId);
            if (prod != null && "SERVICE".equals(prod.type)) continue;
            if (it.total <= 0.0) continue;
            allocatableSubTotal += it.total;
            lastGoodsIndex = i;
        }
        allocatableSubTotal = round2(allocatableSubTotal);
        double discountToAllocate = Math.min(discount, allocatableSubTotal);
        double allocatedDiscountSoFar = 0.0;

        for (int i = 0; i < effectiveItems.size(); i++) {
            InvoiceDetailItem item = effectiveItems.get(i);
            Product product = productDao.getProductByIdSync(item.productId);
            if (product != null && "SERVICE".equals(product.type)) {
                continue;
            }
            String storeId = resolveItemStoreId(item.storeId, product != null ? product.defaultStoreId : null, defaultStoreId);
            double factor = resolveFactorSync(item);
            double baseQty = UnitConversionHelper.toBaseQuantity(item.quantity, factor);
            double itemDiscount = 0.0;
            if (discountToAllocate > 0.0 && allocatableSubTotal > 0.0 && item.total > 0.0) {
                if (i == lastGoodsIndex) {
                    itemDiscount = round2(discountToAllocate - allocatedDiscountSoFar);
                } else {
                    itemDiscount = round2(discountToAllocate * (item.total / allocatableSubTotal));
                    allocatedDiscountSoFar += itemDiscount;
                }
                itemDiscount = Math.max(0.0, Math.min(itemDiscount, item.total));
            }
            double netItemTotal = Math.max(0.0, item.total - itemDiscount);
            double baseUnitPurchaseCost = baseQty > 0.0
                    ? round4(netItemTotal / baseQty)
                    : UnitConversionHelper.calculateBaseUnitCost(item.price, factor);

            if (product != null) {
                double oldTotalQty = Math.max(0.0, stockDao.getQuantity(product.id));
                double denom = oldTotalQty + baseQty;
                double newAvgCost = denom > 0.0
                        ? round4(((oldTotalQty * product.costPrice) + (baseQty * baseUnitPurchaseCost)) / denom)
                        : baseUnitPurchaseCost;
                productDao.updateCostPrice(product.id, newAvgCost, now);
                productUnitDao.updateUnitCostsFromBaseSync(product.id, newAvgCost, now);
            }

            double newBalance = adjustStockBalanceSync(item.productId, storeId, baseQty, now);
            recordStockMovementSync(item.productId, storeId, "PURCHASE", baseQty, 0.0, baseUnitPurchaseCost,
                    newBalance, InvoiceType.PURCHASE.name(), header.id,
                    buildStockUnitNote(stockNote, item, factor), header.userId, invDate);
        }

        // 2. القيد المزدوج لفاتورة المشتريات
        String invAccId = requireSystemAccountId(AccountConstants.CODE_INVENTORY);
        String vatAccId = getOptionalAccountId(AccountConstants.CODE_VAT_OUTPUT, invAccId);
        String cashAccId = resolveBoxAccountIdSync(resolvedBoxId);
        String purDesc = appContext.getString(R.string.journal_desc_purchase_invoice, header.invoiceNumber);

        if (netAmount > 0.0) {
            if (netAmount > 0.0) {
        List<JournalEntryLine> purLines = new ArrayList<>();
            if (inventoryCostNet > 0.0) {
                purLines.add(new JournalEntryLine(invAccId, header.partnerId, purDesc, inventoryCostNet, 0.0));
            }
            if (tax > 0.0) {
                purLines.add(new JournalEntryLine(vatAccId, header.partnerId, purDesc, tax, 0.0));
            }

            if (hasSupplier) {
                String supplierAccId = resolvePartnerAccountIdSync(header.partnerId, AccountConstants.CODE_SUPPLIERS);
                purLines.add(new JournalEntryLine(supplierAccId, header.partnerId, purDesc, 0.0, netAmount));
            } else {
                JournalEntryLine cashLine = new JournalEntryLine(cashAccId, null, purDesc, 0.0, netAmount);
                tagBoxLine(cashLine, boxCurrency, boxRate, round2(netAmount / boxRate));
                purLines.add(cashLine);
            }

            JournalEntry purEntry = new JournalEntry();
            purEntry.entryDate = invDate;
            purEntry.referenceType = InvoiceType.PURCHASE.name();
            purEntry.referenceId = header.id;
            purEntry.description = purDesc;
            purEntry.userId = header.userId;
            postJournalEntrySync(purEntry, purLines);
        }
        }

        try { // INTERNAL_VOUCHER_GUARD
            INTERNAL_VOUCHER.set(true);
            // 3. تحديث رصيد المورد وسند الصرف والصندوق
            if (hasSupplier) {
                if (effectivePaidLocal > 0.0) {
                    Voucher v = buildInvoiceVoucher("PAYMENT", header, resolvedBoxId, effectivePaidLocal,
                            effectiveForeign, effectiveRate, resolveCurrencySymbol(boxCurrency, null),
                            appContext.getString(R.string.voucher_desc_purchase_payment, header.invoiceNumber)
                                    + (note != null && !note.trim().isEmpty() ? " - " + note.trim() : ""),
                            invDate);
                    postVoucherSync(v, userName);
                }
            } else if (effectivePaidLocal > 0.0) {
                if (resolvedBoxId != null) {
                    boxDao.updateBoxBalance(resolvedBoxId, -effectiveForeign);
                }
                Voucher v = buildInvoiceVoucher("PAYMENT", header, resolvedBoxId, effectivePaidLocal,
                        effectiveForeign, effectiveRate, resolveCurrencySymbol(boxCurrency, null),
                        appContext.getString(R.string.voucher_desc_purchase_payment, header.invoiceNumber)
                                + (note != null && !note.trim().isEmpty() ? " - " + note.trim() : ""),
                        invDate);
                v.voucherNumber = nextDocumentNumberSync("PAYMENT", invDate, v.userId);
                v.shiftId = activeShift(v.userId);
                voucherDao.insert(v);
            }

        } finally { INTERNAL_VOUCHER.set(false); } // INTERNAL_VOUCHER_GUARD_END

        UsageLimitGuard.recordOperationSuccess(appContext);
        logAuditSync(header.userId, userName, "POST_PURCHASE", header.invoiceNumber + " (" + netAmount + ")");
        return header;
    }

    // =========================================================================
    // 6. مرتجع المبيعات ومرتجع المشتريات
    // =========================================================================

    public InvoiceHeader postSalesReturnSync_old(@NonNull InvoiceHeader header,
                                             @Nullable List<InvoiceDetailItem> items,
                                             boolean isCashRefund,
                                             @Nullable String boxId,
                                             @Nullable String userName) {
        double grandNet = 0.0;
        try { // INTERNAL_VOUCHER_GUARD
            INTERNAL_VOUCHER.set(true);
            if (InvoiceStatus.POSTED.name().equals(header.status)) {
                throw new IllegalStateException(appContext.getString(R.string.err_invoice_already_posted));
            }
            List<InvoiceDetailItem> effectiveItems = (items != null && !items.isEmpty())
                    ? items : invoiceDao.getInvoiceDetailsSync(header.id);
            if (effectiveItems == null || effectiveItems.isEmpty()) {
                throw new IllegalStateException(appContext.getString(R.string.err_empty_invoice_items));
            }

            long now = System.currentTimeMillis();
            long invDate = (header.date != null && header.date > 0L) ? header.date : now; // G1-06: الحفاظ على تاريخ المرتجع المختار
            if (needsOfficialNumber(header.invoiceNumber, InvoiceType.SALES_RETURN.name())) {
                header.invoiceNumber = nextDocumentNumberSync(InvoiceType.SALES_RETURN.name(), invDate, header.userId);
            }

            double subTotal = 0.0;
            for (InvoiceDetailItem it : effectiveItems) subTotal += it.total;
            subTotal = round2(subTotal);
            double discount = round2(Math.min(subTotal, Math.max(0.0, header.discountAmount)));
            double tax = round2(Math.max(0.0, header.taxAmount));
            double returnNet = round2(Math.max(0.0, subTotal - discount));
            grandNet = round2(returnNet + tax);

            // G1-02: حفظ boxId وسعر الصرف التاريخي والمبلغ المحوّل ونوع الدفع قبل تحديث الرأس
            boolean hasPartner = header.partnerId != null && !header.partnerId.trim().isEmpty();
            boolean effectiveCashRefund = isCashRefund || !hasPartner;
            String resolvedBoxId = resolveBoxIdSync(boxId != null ? boxId : header.boxId);
            Currency boxCurrency = effectiveCashRefund ? resolveBoxCurrencySync(resolvedBoxId) : null;
            double boxRate = (boxCurrency != null && boxCurrency.exchangeRate > 0.0) ? boxCurrency.exchangeRate : 1.0;
            double foreignRefund = effectiveCashRefund ? round2(grandNet / boxRate) : 0.0;
            Currency baseCurrency = db.currencyDao().getBaseCurrencySync();

            header.type = InvoiceType.SALES_RETURN.name();
            header.status = InvoiceStatus.POSTED.name();
            header.paymentType = effectiveCashRefund ? "CASH" : "CREDIT";
            header.date = invDate;
            header.discountAmount = discount;
            header.taxAmount = tax;
            header.boxId = effectiveCashRefund ? resolvedBoxId : null;
            header.currencyId = baseCurrency != null ? baseCurrency.id : header.currencyId;
            header.exchangeRate = effectiveCashRefund ? boxRate : 1.0;
            header.totalAmount = subTotal;
            header.netAmount = grandNet;
            header.paidAmount = effectiveCashRefund ? grandNet : 0.0;
            header.remainingAmount = effectiveCashRefund ? 0.0 : grandNet;
            header.receivedAmount = foreignRefund;
            header.localEquivalent = effectiveCashRefund ? grandNet : 0.0;
            header.userId = resolveValidUserIdSync(header.userId);
            header.updatedAt = now;
            header.isSynced = false;
            header.shiftId = activeShift(header.userId);
            invoiceDao.updateHeader(header);

            String defaultStoreId = resolveDefaultStoreIdSync();
            double totalCogs = 0.0;
            String stockNote = appContext.getString(R.string.stock_move_sales_return, header.invoiceNumber);

            for (InvoiceDetailItem item : effectiveItems) {
                Product product = productDao.getProductByIdSync(item.productId);
                if (product != null && "SERVICE".equals(product.type)) continue;
                String storeId = resolveItemStoreId(item.storeId, product != null ? product.defaultStoreId : null, defaultStoreId);
                double factor = resolveFactorSync(item);
                double baseQty = UnitConversionHelper.toBaseQuantity(item.quantity, factor);
                double baseUnitCost = resolveHistoricalCostSync(header, item, product);
                double newBal = adjustStockBalanceSync(item.productId, storeId, baseQty, now);
                recordStockMovementSync(item.productId, storeId, "SALES_RETURN", baseQty, 0.0, baseUnitCost,
                        newBal, InvoiceType.SALES_RETURN.name(), header.id,
                        buildStockUnitNote(stockNote, item, factor), header.userId, invDate);
                totalCogs += baseQty * baseUnitCost;
            }
            totalCogs = round2(totalCogs);

            String returnsAccId = getOptionalAccountId(AccountConstants.CODE_SALES_RETURNS,
                    requireSystemAccountId(AccountConstants.CODE_SALES_REVENUE));
            String vatAccId = getOptionalAccountId(AccountConstants.CODE_VAT_OUTPUT, returnsAccId);
            String desc = appContext.getString(R.string.journal_desc_sales_return, header.invoiceNumber);

            List<JournalEntryLine> lines = new ArrayList<>();
            lines.add(new JournalEntryLine(returnsAccId, header.partnerId, desc, returnNet, 0.0));
            if (tax > 0.0) {
                lines.add(new JournalEntryLine(vatAccId, header.partnerId, desc, tax, 0.0));
            }

            if (effectiveCashRefund) {
                String cashAccId = resolveBoxAccountIdSync(resolvedBoxId);
                JournalEntryLine cashLine = new JournalEntryLine(cashAccId, header.partnerId, desc, 0.0, grandNet);
                tagBoxLine(cashLine, boxCurrency, boxRate, foreignRefund);
                lines.add(cashLine);
                if (resolvedBoxId != null) boxDao.updateBoxBalance(resolvedBoxId, -foreignRefund);
            } else {
                String custAccId = resolvePartnerAccountIdSync(header.partnerId, AccountConstants.CODE_CUSTOMERS);
                lines.add(new JournalEntryLine(custAccId, header.partnerId, desc, 0.0, grandNet));
            }

            JournalEntry retEntry = new JournalEntry();
            retEntry.entryDate = invDate;
            retEntry.referenceType = InvoiceType.SALES_RETURN.name();
            retEntry.referenceId = header.id;
            retEntry.description = desc;
            retEntry.userId = header.userId;
            postJournalEntrySync(retEntry, lines);

            if (totalCogs > 0.0) {
                String invAccId = requireSystemAccountId(AccountConstants.CODE_INVENTORY);
                String cogsAccId = requireSystemAccountId(AccountConstants.CODE_COGS);
                List<JournalEntryLine> cogsRev = new ArrayList<>();
                cogsRev.add(new JournalEntryLine(invAccId, null, desc, totalCogs, 0.0));
                cogsRev.add(new JournalEntryLine(cogsAccId, null, desc, 0.0, totalCogs));

                JournalEntry cogsEntry = new JournalEntry();
                cogsEntry.entryDate = invDate;
                cogsEntry.referenceType = "COGS_RETURN";
                cogsEntry.referenceId = header.id;
                cogsEntry.description = desc;
                cogsEntry.userId = header.userId;
                postJournalEntrySync(cogsEntry, cogsRev);
            }

        } finally { INTERNAL_VOUCHER.set(false); } // INTERNAL_VOUCHER_GUARD_END

        UsageLimitGuard.recordOperationSuccess(appContext);
                logAuditSync(header.userId, userName, "POST_SALES_RETURN", header.invoiceNumber + " (" + grandNet + ")");
        return header;
    }

// =========================================================================
// 6. مرتجع المبيعات ومرتجع المشتريات (المرتبط بفاتورة + الإرجاع الحر)
// =========================================================================

public InvoiceHeader postSalesReturnSync(@NonNull InvoiceHeader header,
                                         @Nullable List<InvoiceDetailItem> items,
                                         boolean isCashRefund,
                                         @Nullable String boxId,
                                         @Nullable String userName) {
    if (!db.inTransaction()) {
        return db.runInTransaction(() -> postSalesReturnSync(header, items, isCashRefund, boxId, userName));
    }
    UsageLimitGuard.checkOperationLimit(appContext);

    double grandNet = 0.0;
    try { // INTERNAL_VOUCHER_GUARD
        INTERNAL_VOUCHER.set(true);
        if (InvoiceStatus.POSTED.name().equals(header.status)) {
            throw new IllegalStateException(appContext.getString(R.string.err_invoice_already_posted));
        }

        boolean isFreeReturn = (header.referenceInvoiceId == null || header.referenceInvoiceId.trim().isEmpty());
        if (isFreeReturn && !PrefsManager.getInstance(appContext)
                .getBoolean(PrefsManager.KEY_ALLOW_RETURN_NO_INVOICE, false)) {
            throw new IllegalStateException(appContext.getString(R.string.err_free_return_disabled));
        }

        List<InvoiceDetailItem> effectiveItems = (items != null && !items.isEmpty())
                ? items : invoiceDao.getInvoiceDetailsSync(header.id);
        if (effectiveItems == null || effectiveItems.isEmpty()) {
            throw new IllegalStateException(appContext.getString(R.string.err_empty_invoice_items));
        }

        long now = System.currentTimeMillis();
        long invDate = (header.date != null && header.date > 0L) ? header.date : now;
        if (needsOfficialNumber(header.invoiceNumber, InvoiceType.SALES_RETURN.name())) {
            header.invoiceNumber = nextDocumentNumberSync(InvoiceType.SALES_RETURN.name(), invDate, header.userId);
        }

        double subTotal = 0.0;
        for (InvoiceDetailItem it : effectiveItems) {
            if (it == null || !Double.isFinite(it.quantity) || it.quantity <= 0.0) continue;
            subTotal += it.total;
        }
        subTotal = round2(subTotal);
        double discount = round2(Math.min(subTotal, Math.max(0.0, header.discountAmount)));
        double tax = round2(Math.max(0.0, header.taxAmount));
        double returnNet = round2(Math.max(0.0, subTotal - discount));
        grandNet = round2(returnNet + tax);
        if (grandNet < 0.01) {
            throw new IllegalStateException(appContext.getString(R.string.err_invalid_amount));
        }

        boolean hasPartner = header.partnerId != null && !header.partnerId.trim().isEmpty();
        boolean effectiveCashRefund = isCashRefund || !hasPartner;
        // لا نطلب صندوقاً أو وردية صندوق في المرتجع الآجل (خصم من حساب الشريك)
        String resolvedBoxId = effectiveCashRefund
                ? resolveBoxIdSync(boxId != null ? boxId : header.boxId)
                : null;
        if (effectiveCashRefund && resolvedBoxId == null) {
            throw new IllegalStateException(appContext.getString(R.string.err_select_box));
        }

        Currency boxCurrency = effectiveCashRefund ? resolveBoxCurrencySync(resolvedBoxId) : null;
        double boxRate = (boxCurrency != null && boxCurrency.exchangeRate > 0.0) ? boxCurrency.exchangeRate : 1.0;
        double foreignRefund = effectiveCashRefund ? round2(grandNet / boxRate) : 0.0;
        Currency baseCurrency = db.currencyDao().getBaseCurrencySync();

        header.type = InvoiceType.SALES_RETURN.name();
        header.status = InvoiceStatus.POSTED.name();
        header.paymentType = effectiveCashRefund ? "CASH" : "CREDIT";
        header.referenceInvoiceId = isFreeReturn ? null : header.referenceInvoiceId.trim();
        header.date = invDate;
        header.discountAmount = discount;
        header.taxAmount = tax;
        header.boxId = effectiveCashRefund ? resolvedBoxId : null;
        header.currencyId = baseCurrency != null ? baseCurrency.id : header.currencyId;
        header.exchangeRate = effectiveCashRefund ? boxRate : 1.0;
        header.totalAmount = subTotal;
        header.netAmount = grandNet;
        header.paidAmount = effectiveCashRefund ? grandNet : 0.0;
        header.remainingAmount = effectiveCashRefund ? 0.0 : grandNet;
        header.receivedAmount = foreignRefund;
        header.localEquivalent = effectiveCashRefund ? grandNet : 0.0;
        header.userId = resolveValidUserIdSync(header.userId);
        header.updatedAt = now;
        header.isSynced = false;
        header.shiftId = activeShift(header.userId);
        invoiceDao.updateHeader(header);

        String defaultStoreId = resolveDefaultStoreIdSync();
        double totalCogs = 0.0;
        String baseNote = appContext.getString(R.string.stock_move_sales_return, header.invoiceNumber);
        if (isFreeReturn) {
            baseNote = baseNote + " [" + appContext.getString(R.string.free_return_note_tag) + "]";
        }

        for (InvoiceDetailItem item : effectiveItems) {
            if (item == null || item.quantity <= 0.0) continue;
            Product product = productDao.getProductByIdSync(item.productId);
            if (product != null && "SERVICE".equals(product.type)) continue;

            String storeId = resolveItemStoreId(item.storeId, product != null ? product.defaultStoreId : null, defaultStoreId);
            double factor = resolveFactorSync(item);
            double baseQty = UnitConversionHelper.toBaseQuantity(item.quantity, factor);
            // المرتبط: التكلفة التاريخية للفاتورة الأصلية | الحر: متوسط التكلفة المرجّح الحالي (WAC)
            double baseUnitCost = Math.max(0.0, resolveHistoricalCostSync(header, item, product));

            // حفظ تكلفة السطر وقت الإرجاع لضمان دقة تقارير الربحية لاحقاً
            if (item.id != null) {
                InvoiceDetail persisted = invoiceDao.getDetailByIdSync(item.id);
                if (persisted != null) {
                    persisted.costPrice = round4(baseUnitCost * factor);
                    persisted.updatedAt = now;
                    persisted.isSynced = false;
                    invoiceDao.updateDetail(persisted);
                }
            }

            double newBal = adjustStockBalanceSync(item.productId, storeId, baseQty, now);
            recordStockMovementSync(item.productId, storeId, "SALES_RETURN", baseQty, 0.0, baseUnitCost,
                    newBal, InvoiceType.SALES_RETURN.name(), header.id,
                    buildStockUnitNote(baseNote, item, factor), header.userId, invDate);
            totalCogs += baseQty * baseUnitCost;
        }
        totalCogs = round2(totalCogs);

        String returnsAccId = getOptionalAccountId(AccountConstants.CODE_SALES_RETURNS,
                requireSystemAccountId(AccountConstants.CODE_SALES_REVENUE));
        String vatAccId = getOptionalAccountId(AccountConstants.CODE_VAT_OUTPUT, returnsAccId);
        String desc = appContext.getString(R.string.journal_desc_sales_return, header.invoiceNumber);
        if (isFreeReturn) {
            desc = desc + " (" + appContext.getString(R.string.free_return_note_tag) + ")";
        }

        List<JournalEntryLine> lines = new ArrayList<>();
        if (returnNet > 0.0) {
            lines.add(new JournalEntryLine(returnsAccId, header.partnerId, desc, returnNet, 0.0));
        }
        if (tax > 0.0) {
            lines.add(new JournalEntryLine(vatAccId, header.partnerId, desc, tax, 0.0));
        }

        if (effectiveCashRefund) {
            String cashAccId = resolveBoxAccountIdSync(resolvedBoxId);
            JournalEntryLine cashLine = new JournalEntryLine(cashAccId, header.partnerId, desc, 0.0, grandNet);
            tagBoxLine(cashLine, boxCurrency, boxRate, foreignRefund);
            lines.add(cashLine);
            boxDao.updateBoxBalance(resolvedBoxId, -foreignRefund);
        } else {
            String custAccId = resolvePartnerAccountIdSync(header.partnerId, AccountConstants.CODE_CUSTOMERS);
            lines.add(new JournalEntryLine(custAccId, header.partnerId, desc, 0.0, grandNet));
        }

        JournalEntry retEntry = new JournalEntry();
        retEntry.entryDate = invDate;
        retEntry.referenceType = InvoiceType.SALES_RETURN.name();
        retEntry.referenceId = header.id;
        retEntry.description = desc;
        retEntry.userId = header.userId;
        postJournalEntrySync(retEntry, lines);

        if (totalCogs > 0.0) {
            String invAccId = requireSystemAccountId(AccountConstants.CODE_INVENTORY);
            String cogsAccId = requireSystemAccountId(AccountConstants.CODE_COGS);
            List<JournalEntryLine> cogsRev = new ArrayList<>();
            cogsRev.add(new JournalEntryLine(invAccId, null, desc, totalCogs, 0.0));
            cogsRev.add(new JournalEntryLine(cogsAccId, null, desc, 0.0, totalCogs));

            JournalEntry cogsEntry = new JournalEntry();
            cogsEntry.entryDate = invDate;
            cogsEntry.referenceType = "COGS_RETURN";
            cogsEntry.referenceId = header.id;
            cogsEntry.description = desc;
            cogsEntry.userId = header.userId;
            postJournalEntrySync(cogsEntry, cogsRev);
        }
    } finally { // INTERNAL_VOUCHER_GUARD_END
        INTERNAL_VOUCHER.set(false);
    }

    UsageLimitGuard.recordOperationSuccess(appContext);
    logAuditSync(header.userId, userName,
            header.referenceInvoiceId == null ? "POST_FREE_SALES_RETURN" : "POST_SALES_RETURN",
            header.invoiceNumber + " (" + grandNet + ")");
    return header;
}

private double resolveHistoricalCostSync(@NonNull InvoiceHeader returnHeader,
                                         @NonNull InvoiceDetailItem item,
                                         @Nullable Product product) {
    try {
        String refId = returnHeader.referenceInvoiceId;
        if (refId != null && !refId.trim().isEmpty()) {
            double cost = 0.0, sold = 0.0;
            for (StockMovement movement : stockMovementDao.getMovementsByReferenceSync(refId.trim())) {
                if (item.productId.equals(movement.productId)
                        && movement.quantityOut > 0.0
                        && "SALE".equals(movement.movementType)) {
                    cost += movement.quantityOut * movement.unitCost;
                    sold += movement.quantityOut;
                }
            }
            if (sold > 0.0) return round4(cost / sold);
            InvoiceDetail orig = invoiceDao.getDetailByProductSync(refId.trim(), item.productId);
            if (orig != null && orig.quantity > 0.0 && orig.costPrice > 0.0) {
                double f = orig.conversionFactor > 0.0 ? orig.conversionFactor : 1.0;
                return round4(orig.costPrice / f);
            }
        }
    } catch (Exception ignored) {
    }
    return product != null ? Math.max(0.0, product.costPrice) : 0.0;
}

public InvoiceHeader postPurchaseReturnSync(@NonNull InvoiceHeader header,
                                            @Nullable List<InvoiceDetailItem> items,
                                            boolean isCashRefund,
                                            @Nullable String boxId,
                                            @Nullable String userName) {
    if (!db.inTransaction()) {
        return db.runInTransaction(() -> postPurchaseReturnSync(header, items, isCashRefund, boxId, userName));
    }
    UsageLimitGuard.checkOperationLimit(appContext);

    double grandNet = 0.0;
    try { // INTERNAL_VOUCHER_GUARD
        INTERNAL_VOUCHER.set(true);
        if (InvoiceStatus.POSTED.name().equals(header.status)) {
            throw new IllegalStateException(appContext.getString(R.string.err_invoice_already_posted));
        }

        boolean isFreeReturn = (header.referenceInvoiceId == null || header.referenceInvoiceId.trim().isEmpty());
        if (isFreeReturn && !PrefsManager.getInstance(appContext)
                .getBoolean(PrefsManager.KEY_ALLOW_RETURN_NO_INVOICE, false)) {
            throw new IllegalStateException(appContext.getString(R.string.err_free_return_disabled));
        }

        List<InvoiceDetailItem> effectiveItems = (items != null && !items.isEmpty())
                ? items : invoiceDao.getInvoiceDetailsSync(header.id);
        if (effectiveItems == null || effectiveItems.isEmpty()) {
            throw new IllegalStateException(appContext.getString(R.string.err_empty_invoice_items));
        }

        long now = System.currentTimeMillis();
        long invDate = (header.date != null && header.date > 0L) ? header.date : now;
        if (needsOfficialNumber(header.invoiceNumber, InvoiceType.PURCHASE_RETURN.name())) {
            header.invoiceNumber = nextDocumentNumberSync(InvoiceType.PURCHASE_RETURN.name(), invDate, header.userId);
        }

        double subTotal = 0.0;
        int lastAllocIdx = -1;
        for (int i = 0; i < effectiveItems.size(); i++) {
            InvoiceDetailItem it = effectiveItems.get(i);
            if (it == null || !Double.isFinite(it.quantity) || it.quantity <= 0.0) continue;
            subTotal += it.total;
            if (it.total > 0.0) lastAllocIdx = i;
        }
        subTotal = round2(subTotal);
        double discount = round2(Math.min(subTotal, Math.max(0.0, header.discountAmount)));
        double tax = round2(Math.max(0.0, header.taxAmount));
        double returnNet = round2(Math.max(0.0, subTotal - discount));
        grandNet = round2(returnNet + tax);
        if (grandNet < 0.01) {
            throw new IllegalStateException(appContext.getString(R.string.err_invalid_amount));
        }

        boolean hasSupplier = header.partnerId != null && !header.partnerId.trim().isEmpty();
        boolean effectiveCashRefund = isCashRefund || !hasSupplier;
        String resolvedBoxId = effectiveCashRefund
                ? resolveBoxIdSync(boxId != null ? boxId : header.boxId)
                : null;
        if (effectiveCashRefund && resolvedBoxId == null) {
            throw new IllegalStateException(appContext.getString(R.string.err_select_box));
        }

        Currency boxCurrency = effectiveCashRefund ? resolveBoxCurrencySync(resolvedBoxId) : null;
        double boxRate = (boxCurrency != null && boxCurrency.exchangeRate > 0.0) ? boxCurrency.exchangeRate : 1.0;
        double foreignRefund = effectiveCashRefund ? round2(grandNet / boxRate) : 0.0;
        Currency baseCurrency = db.currencyDao().getBaseCurrencySync();

        header.type = InvoiceType.PURCHASE_RETURN.name();
        header.status = InvoiceStatus.POSTED.name();
        header.paymentType = effectiveCashRefund ? "CASH" : "CREDIT";
        header.referenceInvoiceId = isFreeReturn ? null : header.referenceInvoiceId.trim();
        header.date = invDate;
        header.discountAmount = discount;
        header.taxAmount = tax;
        header.boxId = effectiveCashRefund ? resolvedBoxId : null;
        header.currencyId = baseCurrency != null ? baseCurrency.id : header.currencyId;
        header.exchangeRate = effectiveCashRefund ? boxRate : 1.0;
        header.totalAmount = subTotal;
        header.netAmount = grandNet;
        header.paidAmount = effectiveCashRefund ? grandNet : 0.0;
        header.remainingAmount = effectiveCashRefund ? 0.0 : grandNet;
        header.receivedAmount = foreignRefund;
        header.localEquivalent = effectiveCashRefund ? grandNet : 0.0;
        header.userId = resolveValidUserIdSync(header.userId);
        header.updatedAt = now;
        header.isSynced = false;
        header.shiftId = activeShift(header.userId);
        invoiceDao.updateHeader(header);

        String defaultStoreId = resolveDefaultStoreIdSync();
        String baseNote = appContext.getString(R.string.stock_move_purchase_return, header.invoiceNumber);
        if (isFreeReturn) {
            baseNote = baseNote + " [" + appContext.getString(R.string.free_return_note_tag) + "]";
        }

        double allocatedDiscountSoFar = 0.0;
        double totalInventoryCredit = 0.0;
        double totalPriceVariance = 0.0; // موجب = استرداد أعلى من الدفتري (دائن 5102)، سالب = أقل (مدين 5102)

        for (int i = 0; i < effectiveItems.size(); i++) {
            InvoiceDetailItem item = effectiveItems.get(i);
            if (item == null || item.quantity <= 0.0) continue;

            double itemDiscount = 0.0;
            if (discount > 0.0 && subTotal > 0.0 && item.total > 0.0) {
                if (i == lastAllocIdx) {
                    itemDiscount = round2(discount - allocatedDiscountSoFar);
                } else {
                    itemDiscount = round2(discount * (item.total / subTotal));
                    allocatedDiscountSoFar += itemDiscount;
                }
                itemDiscount = Math.max(0.0, Math.min(itemDiscount, item.total));
            }
            double netItemTotal = round2(Math.max(0.0, item.total - itemDiscount));

            Product product = productDao.getProductByIdSync(item.productId);
            if (product != null && "SERVICE".equals(product.type)) {
                totalInventoryCredit = round2(totalInventoryCredit + netItemTotal);
                continue;
            }

            String storeId = resolveItemStoreId(item.storeId, product != null ? product.defaultStoreId : null, defaultStoreId);
            double factor = resolveFactorSync(item);
            double baseQty = UnitConversionHelper.toBaseQuantity(item.quantity, factor);
            double returnBaseUnitPrice = baseQty > 0.0
                    ? round4(netItemTotal / baseQty)
                    : UnitConversionHelper.calculateBaseUnitCost(item.price, factor);

            double oldTotal = stockDao.getQuantity(item.productId);
            double oldWac = (product != null && product.costPrice > 0.0) ? product.costPrice : returnBaseUnitPrice;
            double oldBookValue = round2(Math.max(0.0, oldTotal) * oldWac);
            double newTotal = round4(oldTotal - baseQty);

            double newBal = adjustStockBalanceSync(item.productId, storeId, -baseQty, now);

            double invCreditLine;
            double varianceLine = 0.0;
            double movementUnitCost;

            if (product == null || oldTotal <= 0.0001) {
                invCreditLine = netItemTotal;
                movementUnitCost = returnBaseUnitPrice;
            } else if (newTotal > 0.0001 && (oldBookValue - netItemTotal) >= -0.005) {
                // الحالة القياسية: تبقّى مخزون موجب وقيمته الدفترية تغطي الإرجاع -> إعادة حساب WAC بدقة
                double remainingVal = Math.max(0.0, oldBookValue - netItemTotal);
                double newWac = round4(remainingVal / newTotal);
                if (Math.abs(newWac - product.costPrice) > 0.0001) {
                    productDao.updateCostPrice(item.productId, newWac, now);
                    productUnitDao.updateUnitCostsFromBaseSync(item.productId, newWac, now);
                }
                invCreditLine = netItemTotal;
                movementUnitCost = returnBaseUnitPrice;
            } else {
                // إرجاع كامل الرصيد أو سعر الاسترداد يتجاوز القيمة الدفترية المتبقية:
                // نستبعد التكلفة الدفترية من المخزون 1104 ونرحّل فرق السعر لحساب 5102 لمنع رصيد سالب
                double removedBookVal = (newTotal <= 0.0001)
                        ? oldBookValue
                        : round2(Math.min(oldBookValue, baseQty * oldWac));
                invCreditLine = round2(Math.max(0.0, removedBookVal));
                varianceLine = round2(netItemTotal - invCreditLine);
                movementUnitCost = baseQty > 0.0 ? round4(invCreditLine / baseQty) : oldWac;
            }

            if (item.id != null) {
                InvoiceDetail persisted = invoiceDao.getDetailByIdSync(item.id);
                if (persisted != null) {
                    persisted.costPrice = round4(movementUnitCost * factor);
                    persisted.updatedAt = now;
                    persisted.isSynced = false;
                    invoiceDao.updateDetail(persisted);
                }
            }

            totalInventoryCredit = round2(totalInventoryCredit + invCreditLine);
            totalPriceVariance = round2(totalPriceVariance + varianceLine);

            recordStockMovementSync(item.productId, storeId, "PURCHASE_RETURN", 0.0, baseQty, movementUnitCost,
                    newBal, InvoiceType.PURCHASE_RETURN.name(), header.id,
                    buildStockUnitNote(baseNote, item, factor), header.userId, invDate);
        }

        // تسوية فرق تقريب الهللة إن وُجد
        double roundingDrift = round2(returnNet - (totalInventoryCredit + totalPriceVariance));
        if (Math.abs(roundingDrift) >= 0.01 && Math.abs(roundingDrift) <= 0.05) {
            totalInventoryCredit = round2(Math.max(0.0, totalInventoryCredit + roundingDrift));
        }

        String invAccId = requireSystemAccountId(AccountConstants.CODE_INVENTORY);
        String vatAccId = getOptionalAccountId(AccountConstants.CODE_VAT_OUTPUT, invAccId);
        String desc = appContext.getString(R.string.journal_desc_purchase_return, header.invoiceNumber);
        if (isFreeReturn) {
            desc = desc + " (" + appContext.getString(R.string.free_return_note_tag) + ")";
        }

        List<JournalEntryLine> lines = new ArrayList<>();
        if (effectiveCashRefund) {
            String cashAccId = resolveBoxAccountIdSync(resolvedBoxId);
            JournalEntryLine cashLine = new JournalEntryLine(cashAccId, header.partnerId, desc, grandNet, 0.0);
            tagBoxLine(cashLine, boxCurrency, boxRate, foreignRefund);
            lines.add(cashLine);
            boxDao.updateBoxBalance(resolvedBoxId, foreignRefund);
        } else {
            String supAccId = resolvePartnerAccountIdSync(header.partnerId, AccountConstants.CODE_SUPPLIERS);
            lines.add(new JournalEntryLine(supAccId, header.partnerId, desc, grandNet, 0.0));
        }

        if (totalInventoryCredit > 0.0) {
            lines.add(new JournalEntryLine(invAccId, header.partnerId, desc, 0.0, totalInventoryCredit));
        }
        if (Math.abs(totalPriceVariance) >= 0.01) {
            String adjAccId = ensureSystemLeafAccountSync(
                    AccountConstants.CODE_INVENTORY_ADJUSTMENTS,
                    appContext.getString(R.string.acc_inventory_adjustments),
                    "51", AccountConstants.CODE_EXPENSES,
                    com.hpp.accountantpro.data.enums.AccountType.EXPENSE.name(),
                    AccountNature.DEBIT.name());
            if (totalPriceVariance > 0.0) {
                lines.add(new JournalEntryLine(adjAccId, header.partnerId, desc, 0.0, totalPriceVariance));
            } else {
                lines.add(new JournalEntryLine(adjAccId, header.partnerId, desc, Math.abs(totalPriceVariance), 0.0));
            }
        }
        if (tax > 0.0) {
            lines.add(new JournalEntryLine(vatAccId, header.partnerId, desc, 0.0, tax));
        }

        JournalEntry retEntry = new JournalEntry();
        retEntry.entryDate = invDate;
        retEntry.referenceType = InvoiceType.PURCHASE_RETURN.name();
        retEntry.referenceId = header.id;
        retEntry.description = desc;
        retEntry.userId = header.userId;
        postJournalEntrySync(retEntry, lines);
    } finally { // INTERNAL_VOUCHER_GUARD_END
        INTERNAL_VOUCHER.set(false);
    }

    UsageLimitGuard.recordOperationSuccess(appContext);
    logAuditSync(header.userId, userName,
            header.referenceInvoiceId == null ? "POST_FREE_PURCHASE_RETURN" : "POST_PURCHASE_RETURN",
            header.invoiceNumber + " (" + grandNet + ")");
    return header;
}


    // P1-4: التكلفة التاريخية من تفاصيل الفاتورة الأصلية بدل التكلفة الحالية للمنتج
    private double resolveHistoricalCostSync_old(@NonNull InvoiceHeader returnHeader,
                                             @NonNull InvoiceDetailItem item,
                                             @Nullable Product product) {
        try {
            String refId = returnHeader.referenceInvoiceId;
            if (refId != null && !refId.trim().isEmpty()) {
                // Return the actual cost of the original sale, not its selling price.
                double cost = 0, sold = 0;
                for (StockMovement movement : stockMovementDao.getMovementsByReferenceSync(refId.trim())) {
                    if (item.productId.equals(movement.productId) && movement.quantityOut > 0) {
                        cost += movement.quantityOut * movement.unitCost;
                        sold += movement.quantityOut;
                    }
                }
                if (sold > 0) return round4(cost/sold);
                com.hpp.accountantpro.data.entities.InvoiceDetail orig =
                        invoiceDao.getDetailByProductSync(refId.trim(), item.productId);
                if (orig != null && orig.quantity > 0.0) {
                    double f = orig.conversionFactor > 0.0 ? orig.conversionFactor : 1.0;
                    double baseQtyOrig = orig.quantity * f;
                    if (baseQtyOrig > 0.0 && orig.costPrice > 0) return round4(orig.costPrice / f);
                }
            }
        } catch (Exception ignored) {
        }
        return product != null ? product.costPrice : 0.0;
    }

    public InvoiceHeader postPurchaseReturnSync_old(@NonNull InvoiceHeader header,
                                                @Nullable List<InvoiceDetailItem> items,
                                                boolean isCashRefund,
                                                @Nullable String boxId,
                                                @Nullable String userName) {
        double grandNet = 0.0;
        try { // INTERNAL_VOUCHER_GUARD
            INTERNAL_VOUCHER.set(true);
            if (InvoiceStatus.POSTED.name().equals(header.status)) {
                throw new IllegalStateException(appContext.getString(R.string.err_invoice_already_posted));
            }
            List<InvoiceDetailItem> effectiveItems = (items != null && !items.isEmpty())
                    ? items : invoiceDao.getInvoiceDetailsSync(header.id);
            if (effectiveItems == null || effectiveItems.isEmpty()) {
                throw new IllegalStateException(appContext.getString(R.string.err_empty_invoice_items));
            }

            long now = System.currentTimeMillis();
            long invDate = (header.date != null && header.date > 0L) ? header.date : now; // G1-06: الحفاظ على تاريخ المرتجع المختار
            if (needsOfficialNumber(header.invoiceNumber, InvoiceType.PURCHASE_RETURN.name())) {
                header.invoiceNumber = nextDocumentNumberSync(InvoiceType.PURCHASE_RETURN.name(), invDate, header.userId);
            }

            double subTotal = 0.0;
            for (InvoiceDetailItem it : effectiveItems) subTotal += it.total;
            subTotal = round2(subTotal);
            double discount = round2(Math.min(subTotal, Math.max(0.0, header.discountAmount)));
            double tax = round2(Math.max(0.0, header.taxAmount));
            double returnNet = round2(Math.max(0.0, subTotal - discount));
            grandNet = round2(returnNet + tax);

            // G1-02: حفظ boxId وسعر الصرف التاريخي والمبلغ المحوّل ونوع الدفع قبل تحديث الرأس
            boolean hasSupplier = header.partnerId != null && !header.partnerId.trim().isEmpty();
            boolean effectiveCashRefund = isCashRefund || !hasSupplier;
            String resolvedBoxId = resolveBoxIdSync(boxId != null ? boxId : header.boxId);
            Currency boxCurrency = effectiveCashRefund ? resolveBoxCurrencySync(resolvedBoxId) : null;
            double boxRate = (boxCurrency != null && boxCurrency.exchangeRate > 0.0) ? boxCurrency.exchangeRate : 1.0;
            double foreignRefund = effectiveCashRefund ? round2(grandNet / boxRate) : 0.0;
            Currency baseCurrency = db.currencyDao().getBaseCurrencySync();

            header.type = InvoiceType.PURCHASE_RETURN.name();
            header.status = InvoiceStatus.POSTED.name();
            header.paymentType = effectiveCashRefund ? "CASH" : "CREDIT";
            header.date = invDate;
            header.discountAmount = discount;
            header.taxAmount = tax;
            header.boxId = effectiveCashRefund ? resolvedBoxId : null;
            header.currencyId = baseCurrency != null ? baseCurrency.id : header.currencyId;
            header.exchangeRate = effectiveCashRefund ? boxRate : 1.0;
            header.totalAmount = subTotal;
            header.netAmount = grandNet;
            header.paidAmount = effectiveCashRefund ? grandNet : 0.0;
            header.remainingAmount = effectiveCashRefund ? 0.0 : grandNet;
            header.receivedAmount = foreignRefund;
            header.localEquivalent = effectiveCashRefund ? grandNet : 0.0;
            header.userId = resolveValidUserIdSync(header.userId);
            header.updatedAt = now;
            header.isSynced = false;
            header.shiftId = activeShift(header.userId);
            invoiceDao.updateHeader(header);

            String defaultStoreId = resolveDefaultStoreIdSync();
            String stockNote = appContext.getString(R.string.stock_move_purchase_return, header.invoiceNumber);

            for (InvoiceDetailItem item : effectiveItems) {
                Product product = productDao.getProductByIdSync(item.productId);
                if (product != null && "SERVICE".equals(product.type)) continue;
                String storeId = resolveItemStoreId(item.storeId, product != null ? product.defaultStoreId : null, defaultStoreId);
                double factor = resolveFactorSync(item);
                double baseQty = UnitConversionHelper.toBaseQuantity(item.quantity, factor);
                double baseUnitCost = product != null
                        ? product.costPrice
                        : UnitConversionHelper.calculateBaseUnitCost(item.price, factor);
                double oldTotal = stockDao.getQuantity(item.productId);
                double newBal = adjustStockBalanceSync(item.productId, storeId, -baseQty, now);
                // P1-4: إعادة حساب متوسط التكلفة المرجّح WAC عند إرجاع مشتريات بسعر يخالف التكلفة الحالية
                if (product != null && oldTotal - baseQty > 0.000001) {
                    double returnUnitCost = UnitConversionHelper.calculateBaseUnitCost(item.price, factor);
                    if (Math.abs(returnUnitCost - product.costPrice) > 0.0001) {
                        baseUnitCost = Math.max(0,round4((oldTotal * product.costPrice - baseQty * returnUnitCost)
                                / (oldTotal - baseQty)));
                        productDao.updateCostPrice(item.productId, baseUnitCost, now);
                        productUnitDao.updateUnitCostsFromBaseSync(item.productId,baseUnitCost,now);
                    }
                }
                recordStockMovementSync(item.productId, storeId, "PURCHASE_RETURN", 0.0, baseQty, baseUnitCost,
                        newBal, InvoiceType.PURCHASE_RETURN.name(), header.id,
                        buildStockUnitNote(stockNote, item, factor), header.userId, invDate);
            }

            String invAccId = requireSystemAccountId(AccountConstants.CODE_INVENTORY);
            String vatAccId = getOptionalAccountId(AccountConstants.CODE_VAT_OUTPUT, invAccId);
            String desc = appContext.getString(R.string.journal_desc_purchase_return, header.invoiceNumber);

            List<JournalEntryLine> lines = new ArrayList<>();
            if (effectiveCashRefund) {
                String cashAccId = resolveBoxAccountIdSync(resolvedBoxId);
                JournalEntryLine cashLine = new JournalEntryLine(cashAccId, header.partnerId, desc, grandNet, 0.0);
                tagBoxLine(cashLine, boxCurrency, boxRate, foreignRefund);
                lines.add(cashLine);
                if (resolvedBoxId != null) boxDao.updateBoxBalance(resolvedBoxId, foreignRefund);
            } else {
                String supAccId = resolvePartnerAccountIdSync(header.partnerId, AccountConstants.CODE_SUPPLIERS);
                lines.add(new JournalEntryLine(supAccId, header.partnerId, desc, grandNet, 0.0));
            }

            lines.add(new JournalEntryLine(invAccId, header.partnerId, desc, 0.0, returnNet));
            if (tax > 0.0) {
                lines.add(new JournalEntryLine(vatAccId, header.partnerId, desc, 0.0, tax));
            }

            JournalEntry retEntry = new JournalEntry();
            retEntry.entryDate = invDate;
            retEntry.referenceType = InvoiceType.PURCHASE_RETURN.name();
            retEntry.referenceId = header.id;
            retEntry.description = desc;
            retEntry.userId = header.userId;
            postJournalEntrySync(retEntry, lines);

        } finally { INTERNAL_VOUCHER.set(false); } // INTERNAL_VOUCHER_GUARD_END

        UsageLimitGuard.recordOperationSuccess(appContext);
                logAuditSync(header.userId, userName, "POST_PURCHASE_RETURN", header.invoiceNumber + " (" + grandNet + ")");
        return header;
    }

    // =========================================================================
    // 7. ترحيل سند القبض / سند الصرف (تحديث الصندوق + الشريك + القيد المزدوج)
    // =========================================================================

    public Voucher postVoucherSync(@NonNull Voucher voucher, @Nullable String userName) {
        if (!db.inTransaction()) return db.runInTransaction(() -> postVoucherSync(voucher,userName));
        if ((voucher.partnerId == null || voucher.partnerId.trim().isEmpty())
                && (voucher.accountId == null || voucher.accountId.trim().isEmpty()))
            throw new IllegalArgumentException("اختر طرفاً أو حساباً مقابلاً للسند");
        if (!Double.isFinite(voucher.amount) || round2(voucher.amount) <= 0)
            throw new IllegalArgumentException("أدخل مبلغاً موجباً للسند");
        if (voucherDao.getVoucherByIdSync(voucher.id) != null)
            throw new IllegalStateException("السند مرحّل بالفعل");
        if (!Boolean.TRUE.equals(INTERNAL_VOUCHER.get())) UsageLimitGuard.checkOperationLimit(appContext);
        long now = System.currentTimeMillis();
        long vDate = voucher.date != null ? voucher.date : now;
        String type = "PAYMENT".equals(voucher.type) ? "PAYMENT" : "RECEIPT";
        voucher.type = type;
        voucher.date = vDate;
        voucher.amount = round2(voucher.amount);
        if (voucher.exchangeRate <= 0) voucher.exchangeRate = 1.0;

        if (needsOfficialNumber(voucher.voucherNumber, type)) {
            voucher.voucherNumber = nextDocumentNumberSync(type, vDate, voucher.userId);
        }

        String resolvedBoxId = resolveBoxIdSync(voucher.boxId);
        if (resolvedBoxId == null) throw new IllegalStateException("اختر صندوق السند");
        voucher.boxId = resolvedBoxId;
        voucher.userId = resolveValidUserIdSync(voucher.userId);
        voucher.updatedAt = now;
        voucher.shiftId = activeShift(voucher.userId);
        voucherDao.insert(voucher);

        // G1-08: الأثر على الصندوق يُحوَّل دائماً إلى عملة الصندوق (لا يُضاف المبلغ المحلي خاماً)
        Currency boxCurrency = resolveBoxCurrencySync(resolvedBoxId);
        double boxRate = (boxCurrency != null && boxCurrency.exchangeRate > 0.0) ? boxCurrency.exchangeRate : 1.0;
        boolean sameCurrencyAsBox = isSameCurrencyAsBox(voucher.currencySymbol, voucher.exchangeRate, boxCurrency, boxRate);
        double boxAmount = (sameCurrencyAsBox && voucher.currencyAmount > 0.0)
                ? round2(voucher.currencyAmount)
                : round2(voucher.amount / boxRate);
        // حفظ سعر الصرف الفعلي للسند عند تطابق عملته مع الصندوق (بدلاً من فرض السعر الحي عند اختلافه)
        double boxLineRate = (sameCurrencyAsBox && voucher.currencyAmount > 0.0 && voucher.exchangeRate > 0.0)
                ? voucher.exchangeRate
                : boxRate;
        boolean isReceipt = "RECEIPT".equals(type);

        // 1. تحديث رصيد الصندوق
        if (resolvedBoxId != null) {
            boxDao.updateBoxBalance(resolvedBoxId, isReceipt ? boxAmount : -boxAmount);
        }

        // 2. تحديث رصيد الشريك وتحديد الحساب المقابل
        String counterpartAccountId = null;
        if (voucher.partnerId != null && !voucher.partnerId.trim().isEmpty()) {
            Partner partner = partnerDao.getPartnerByIdSync(voucher.partnerId);
            boolean isSupplier = partner != null && "SUPPLIER".equals(partner.type);
            // G1-03: توحيد إشارة رصيد الشريك مع طبيعة حسابه في الأستاذ العام (يشمل BOTH تحت 1103)
            counterpartAccountId = resolvePartnerAccountIdSync(voucher.partnerId,
                    isSupplier ? AccountConstants.CODE_SUPPLIERS : AccountConstants.CODE_CUSTOMERS);
        } else if (voucher.accountId != null && !voucher.accountId.trim().isEmpty()) {
            counterpartAccountId = voucher.accountId;
        }

        // 3. توليد القيد المزدوج للسند
        if (counterpartAccountId == null) throw new IllegalStateException("الحساب المقابل غير مرتبط");
        {
            String boxAccountId = resolveBoxAccountIdSync(resolvedBoxId);
            if (counterpartAccountId.equals(boxAccountId)) throw new IllegalArgumentException("لا يمكن الترحيل إلى الحساب نفسه");
            String desc = (voucher.description != null && !voucher.description.trim().isEmpty())
                    ? voucher.description.trim()
                    : appContext.getString(isReceipt ? R.string.journal_desc_receipt_voucher : R.string.journal_desc_payment_voucher, voucher.voucherNumber);

            List<JournalEntryLine> lines = new ArrayList<>();
            if (isReceipt) {
                JournalEntryLine boxLine = new JournalEntryLine(boxAccountId, voucher.partnerId, desc, voucher.amount, 0.0);
                tagBoxLine(boxLine, boxCurrency, boxLineRate, boxAmount);
                lines.add(boxLine);
                lines.add(new JournalEntryLine(counterpartAccountId, voucher.partnerId, desc, 0.0, voucher.amount));
            } else {
                lines.add(new JournalEntryLine(counterpartAccountId, voucher.partnerId, desc, voucher.amount, 0.0));
                JournalEntryLine boxLine = new JournalEntryLine(boxAccountId, voucher.partnerId, desc, 0.0, voucher.amount);
                tagBoxLine(boxLine, boxCurrency, boxLineRate, boxAmount);
                lines.add(boxLine);
            }

            JournalEntry entry = new JournalEntry();
            entry.entryDate = vDate;
            entry.referenceType = type;
            entry.referenceId = voucher.id;
            entry.description = desc;
            entry.userId = voucher.userId;
            postJournalEntrySync(entry, lines);
        }

        logAuditSync(voucher.userId, userName, "POST_" + type, voucher.voucherNumber + " (" + voucher.amount + ")");
        return voucher;
    }

    // =========================================================================
    // 7.ب التحويل بين الصناديق والبنوك (تحديث الصندوقين + قيد مزدوج متوازن)
    // =========================================================================

    public JournalEntry postBoxTransferSync(@NonNull String fromBoxId,
                                            @NonNull String toBoxId,
                                            double amount,
                                            @Nullable String note,
                                            @Nullable String userId,
                                            @Nullable String userName) {
        if (fromBoxId.equals(toBoxId)) {
            throw new IllegalStateException(appContext.getString(R.string.err_same_box_transfer));
        }
        double cleanAmount = round2(amount);
        if (cleanAmount <= 0.0) {
            throw new IllegalStateException(appContext.getString(R.string.err_invalid_amount));
        }

        Box fromBox = boxDao.getBoxByIdSync(fromBoxId);
        Box toBox = boxDao.getBoxByIdSync(toBoxId);
        if (fromBox == null || toBox == null) {
            throw new IllegalStateException(appContext.getString(R.string.err_select_box));
        }

        Currency fromCurrency = resolveBoxCurrencySync(fromBoxId);
        Currency toCurrency = resolveBoxCurrencySync(toBoxId);
        double fromRate = (fromCurrency != null && fromCurrency.exchangeRate > 0.0) ? fromCurrency.exchangeRate : 1.0;
        double toRate = (toCurrency != null && toCurrency.exchangeRate > 0.0) ? toCurrency.exchangeRate : 1.0;

        double localEquivalent = round2(cleanAmount * fromRate);
        double toBoxAmount = (Math.abs(fromRate - toRate) < 0.0001)
                ? cleanAmount
                : round2(localEquivalent / toRate);

        long now = System.currentTimeMillis();
        String transferNumber = nextDocumentNumberSync("TRANSFER", now, userId);
        String validUserId = resolveValidUserIdSync(userId);

        // 1. تحديث أرصدة الصندوقين
        boxDao.updateBoxBalance(fromBoxId, -cleanAmount);
        boxDao.updateBoxBalance(toBoxId, toBoxAmount);

        // 2. قيد مزدوج متوازن: مدين الصندوق المستلم / دائن الصندوق المحوِّل
        String fromAccId = resolveBoxAccountIdSync(fromBoxId);
        String toAccId = resolveBoxAccountIdSync(toBoxId);
        String baseDesc = appContext.getString(R.string.journal_desc_box_transfer,
                transferNumber, fromBox.name, toBox.name);
        String fullDesc = (note != null && !note.trim().isEmpty())
                ? (baseDesc + " - " + note.trim())
                : baseDesc;

        List<JournalEntryLine> lines = new ArrayList<>();
        JournalEntryLine toLine = new JournalEntryLine(toAccId, null, fullDesc, localEquivalent, 0.0);
        tagBoxLine(toLine, toCurrency, toRate, toBoxAmount);
        lines.add(toLine);
        JournalEntryLine fromLine = new JournalEntryLine(fromAccId, null, fullDesc, 0.0, localEquivalent);
        tagBoxLine(fromLine, fromCurrency, fromRate, cleanAmount);
        lines.add(fromLine);

        JournalEntry entry = new JournalEntry();
        entry.entryNumber = transferNumber;
        entry.entryDate = now;
        entry.referenceType = "TRANSFER";
        entry.referenceId = fromBoxId + "->" + toBoxId;
        entry.description = fullDesc;
        entry.userId = validUserId;
        postJournalEntrySync(entry, lines);

        logAuditSync(validUserId, userName, "BOX_TRANSFER",
                transferNumber + " (" + fromBox.name + " -> " + toBox.name + ": " + localEquivalent + ")");
        return entry;
    }

    // =========================================================================
    // 8. تسجيل حركة الرصيد الافتتاحي في كارت الصنف
    // =========================================================================

    public void recordOpeningStockSync(@NonNull String productId,
                                       @NonNull String storeId,
                                       double quantity,
                                       double unitCost,
                                       @Nullable String userId) {
        if (quantity <= 0.0) return;
        long now = System.currentTimeMillis();
        recordStockMovementSync(productId, storeId, "OPENING", quantity, 0.0, unitCost,
                quantity, "OPENING", productId, appContext.getString(R.string.stock_move_opening), userId, now);

        // قيد افتتاحي متوازن للمخزون (مدين المخزون 1104 / دائن رأس المال 3101) لمنع رصيد مخزون سالب في دفتر الأستاذ
        double totalVal = round2(quantity * Math.max(0.0, unitCost));
        if (totalVal >= 0.01) {
            Account invAcc = accountDao.getAccountByCodeSync(AccountConstants.CODE_INVENTORY);
            Account capAcc = accountDao.getAccountByCodeSync(AccountConstants.CODE_CAPITAL);
            if (invAcc != null && capAcc != null) {
                invAcc = resolvePostingAccountSync(invAcc);
                capAcc = resolvePostingAccountSync(capAcc);
                Product p = productDao.getProductByIdSync(productId);
                String pName = (p != null && p.name != null) ? p.name : productId;
                String desc = appContext.getString(R.string.stock_move_opening) + " - " + pName;
                List<JournalEntryLine> lines = new ArrayList<>();
                lines.add(new JournalEntryLine(invAcc.id, null, desc, totalVal, 0.0));
                lines.add(new JournalEntryLine(capAcc.id, null, desc, 0.0, totalVal));
                JournalEntry entry = new JournalEntry();
                entry.entryDate = now;
                entry.referenceType = "OPENING_STOCK";
                entry.referenceId = productId;
                entry.description = desc;
                entry.userId = resolveValidUserIdSync(userId);
                postJournalEntrySync(entry, lines);
            }
        }
    }

    public void postBoxOpeningSync(String boxId,double amount,String userId) {
        db.runInTransaction(() -> {
            if (!boxDao.canOpen(boxId)) throw new IllegalStateException(appContext.getString(R.string.box_opening_locked));
            Box box=boxDao.getBoxByIdSync(boxId);
            Account target=accountDao.getAccountByIdSync(box.accountId);
            Currency cur=box.currencyId==null?null:db.currencyDao().getCurrencyByIdSync(box.currencyId);
            double rate=cur==null?0:cur.isBaseCurrency?1:cur.exchangeRate;
            double local=amount*rate;
            if (!Double.isFinite(local) || amount<0.01 || rate<=0 || local<0.005 || local>=Long.MAX_VALUE/100.0)
                throw new IllegalArgumentException(appContext.getString(R.string.err_invalid_amount));
            postAccountOpeningBalanceSync(target,round2(local),userId);
        });
    }

    public void postAccountOpeningBalanceSync(@NonNull Account account,
                                              double openingAmount,
                                              @Nullable String userId) {
        double absVal = round2(Math.abs(openingAmount));
        if (absVal < 0.01) return;
        Account targetAcc = resolvePostingAccountSync(account);
        if (!targetAcc.isLeaf) {
            throw new IllegalStateException("Cannot post opening balance to group account: " + targetAcc.code);
        }
        Account capAcc = accountDao.getAccountByCodeSync(AccountConstants.CODE_CAPITAL);
        if (capAcc != null) capAcc = resolvePostingAccountSync(capAcc);
        boolean isCreditNature = AccountNature.CREDIT.name().equals(targetAcc.nature);
        boolean creditTarget = (isCreditNature && openingAmount > 0.0) || (!isCreditNature && openingAmount < 0.0);

        // G1-04: قيد افتتاحي متوازن دائماً (حتى لرأس المال 3101 عبر حساب التسوية 3102)
        // حتى لا يُصفَّر الرصيد عند تشغيل recalculateDerivedBalancesSync()
        Account contraAcc = (capAcc != null && !capAcc.id.equals(targetAcc.id))
                ? capAcc
                : accountDao.getAccountByIdSync(ensureSystemLeafAccountSync(
                AccountConstants.CODE_OPENING_OFFSET,
                appContext.getString(R.string.acc_opening_balance_offset),
                AccountConstants.CODE_EQUITY,
                AccountConstants.CODE_EQUITY,
                com.hpp.accountantpro.data.enums.AccountType.EQUITY.name(),
                AccountNature.CREDIT.name()));
        if (contraAcc != null) {
            contraAcc = resolvePostingAccountSync(contraAcc);
        }
        if (contraAcc == null || contraAcc.id.equals(targetAcc.id)) {
            throw new IllegalStateException("تعذر تحديد حساب مقابل للرصيد الافتتاحي");
        }

        String desc = appContext.getString(R.string.opening_balance_row) + " - " + targetAcc.name;
        JournalEntryLine targetLine;
        JournalEntryLine contraLine;
        if (creditTarget) {
            contraLine = new JournalEntryLine(contraAcc.id, null, desc, absVal, 0.0);
            targetLine = new JournalEntryLine(targetAcc.id, null, desc, 0.0, absVal);
        } else {
            targetLine = new JournalEntryLine(targetAcc.id, null, desc, absVal, 0.0);
            contraLine = new JournalEntryLine(contraAcc.id, null, desc, 0.0, absVal);
        }

        // تحديث الصندوق فقط إذا كان الحساب مملوكاً لصندوق نشط واحد حصراً (تطابقاً مع uniqueAccountIdToBoxId)
        List<Box> activeBoxes = boxDao.getAllActiveBoxesSync();
        Box linkedBox = null;
        int matchedBoxCount = 0;
        if (activeBoxes != null) {
            for (Box b : activeBoxes) {
                String bAccId = resolveBoxAccountIdSync(b.id);
                if (targetAcc.id.equals(bAccId)) {
                    linkedBox = b;
                    matchedBoxCount++;
                }
            }
        }
        if (matchedBoxCount == 1 && linkedBox != null) {
            Currency boxCurrency = resolveBoxCurrencySync(linkedBox.id);
            double boxRate = (boxCurrency != null && boxCurrency.exchangeRate > 0.0) ? boxCurrency.exchangeRate : 1.0;
            double foreignOpening = round2(absVal / boxRate);
            tagBoxLine(targetLine, boxCurrency, boxRate, foreignOpening);
            boxDao.updateBoxBalance(linkedBox.id, creditTarget ? -foreignOpening : foreignOpening);
        }

        List<JournalEntryLine> lines = new ArrayList<>();
        lines.add(contraLine);
        lines.add(targetLine);
        JournalEntry entry = new JournalEntry();
        entry.entryDate = System.currentTimeMillis();
        entry.referenceType = "OPENING";
        entry.referenceId = targetAcc.id;
        entry.description = desc;
        entry.userId = resolveValidUserIdSync(userId);
        postJournalEntrySync(entry, lines);
    }

    // =========================================================================
    // 9. إغلاق الوردية ومطابقة الصندوق (Z-Report + تسوية العجز/الزيادة)
    // =========================================================================

    public static class ShiftCloseResult {
        public String closingNumber;
        public double expectedBalance;
        public double actualCounted;
        public double variance;
        public boolean adjustmentPosted;
    }

    public ShiftCloseResult postShiftClosingSync(@NonNull String boxId,
                                                 double expectedBalance,
                                                 double actualCounted,
                                                 boolean postAdjustmentEntry,
                                                 @Nullable String notes,
                                                 @Nullable String userId,
                                                 @Nullable String userName) {
        Box box = boxDao.getBoxByIdSync(boxId);
        if (box == null) {
            throw new IllegalStateException(appContext.getString(R.string.err_select_box));
        }

        long now = System.currentTimeMillis();
        String closingNumber = nextDocumentNumberSync("SHIFT_CLOSE", now, userId);
        String validUserId = resolveValidUserIdSync(userId);
        double cleanExpected = round2(expectedBalance);
        double cleanActual = round2(actualCounted);
        double variance = round2(cleanActual - cleanExpected);

        Currency boxCurrency = resolveBoxCurrencySync(boxId);
        double boxRate = (boxCurrency != null && boxCurrency.exchangeRate > 0.0) ? boxCurrency.exchangeRate : 1.0;
        double localVarianceAbs = round2(Math.abs(variance) * boxRate);
        boolean adjustmentPosted = false;

        if (postAdjustmentEntry && Math.abs(variance) >= 0.01 && localVarianceAbs >= 0.01) {
            boxDao.updateBoxBalance(boxId, variance);
            String boxAccId = resolveBoxAccountIdSync(boxId);
            String desc = appContext.getString(
                    variance < 0 ? R.string.journal_desc_shift_shortage : R.string.journal_desc_shift_surplus,
                    closingNumber, box.name);
            if (notes != null && !notes.trim().isEmpty()) {
                desc = desc + " - " + notes.trim();
            }

            List<JournalEntryLine> lines = new ArrayList<>();
            if (variance < 0) {
                String shortageAccId = ensureSystemLeafAccountSync(
                        AccountConstants.CODE_CASH_SHORTAGE,
                        appContext.getString(R.string.acc_cash_shortage),
                        "52", AccountConstants.CODE_EXPENSES,
                        com.hpp.accountantpro.data.enums.AccountType.EXPENSE.name(),
                        AccountNature.DEBIT.name());
                lines.add(new JournalEntryLine(shortageAccId, null, desc, localVarianceAbs, 0.0));
                JournalEntryLine boxLine = new JournalEntryLine(boxAccId, null, desc, 0.0, localVarianceAbs);
                tagBoxLine(boxLine, boxCurrency, boxRate, Math.abs(variance));
                lines.add(boxLine);
            } else {
                String surplusAccId = ensureSystemLeafAccountSync(
                        AccountConstants.CODE_CASH_SURPLUS,
                        appContext.getString(R.string.acc_cash_surplus),
                        "42", AccountConstants.CODE_REVENUE,
                        com.hpp.accountantpro.data.enums.AccountType.REVENUE.name(),
                        AccountNature.CREDIT.name());
                JournalEntryLine boxLine = new JournalEntryLine(boxAccId, null, desc, localVarianceAbs, 0.0);
                tagBoxLine(boxLine, boxCurrency, boxRate, Math.abs(variance));
                lines.add(boxLine);
                lines.add(new JournalEntryLine(surplusAccId, null, desc, 0.0, localVarianceAbs));
            }

            JournalEntry entry = new JournalEntry();
            entry.entryNumber = closingNumber;
            entry.entryDate = now;
            entry.referenceType = "SHIFT_CLOSE";
            entry.referenceId = boxId;
            entry.description = desc;
            entry.userId = validUserId;
            postJournalEntrySync(entry, lines);
            adjustmentPosted = true;
        }

        String auditSummary = closingNumber + " | " + box.name
                + " | Exp=" + cleanExpected + " | Act=" + cleanActual
                + " | Var=" + variance + (adjustmentPosted ? " [ADJ]" : "");
        if (notes != null && !notes.trim().isEmpty()) {
            auditSummary += " | " + notes.trim();
        }
        logAuditSync(validUserId, userName, "SHIFT_CLOSE", auditSummary);

        ShiftCloseResult res = new ShiftCloseResult();
        res.closingNumber = closingNumber;
        res.expectedBalance = cleanExpected;
        res.actualCounted = cleanActual;
        res.variance = variance;
        res.adjustmentPosted = adjustmentPosted;
        return res;
    }

    // =========================================================================
    // 10. جرد وتسوية المخزون (حركات تسوية StockMovement + قيد 1104 ↔ 5102)
    // =========================================================================

    public static class StockAuditLine {
        public String productId;
        public String storeId;
        public double bookQty;
        public double actualQty;
        public double unitCost;
    }

    public static class StockAuditResult {
        public String auditNumber;
        public int adjustedItemsCount;
        public double netVarianceValue;
    }

    public StockAuditResult postStockAuditSync(@NonNull List<StockAuditLine> auditLines,
                                               @Nullable String notes,
                                               @Nullable String userId,
                                               @Nullable String userName) {
        if (auditLines.isEmpty()) {
            throw new IllegalStateException(appContext.getString(R.string.err_no_stock_changes));
        }

        long now = System.currentTimeMillis();
        String auditNumber = nextDocumentNumberSync("STOCK_AUDIT", now, userId);
        String validUserId = resolveValidUserIdSync(userId);
        String defaultStoreId = resolveDefaultStoreIdSync();

        int adjustedCount = 0;
        double netValue = 0.0;
        String baseNote = appContext.getString(R.string.stock_move_audit, auditNumber);
        if (notes != null && !notes.trim().isEmpty()) {
            baseNote = baseNote + " - " + notes.trim();
        }

        for (StockAuditLine line : auditLines) {
            if (line == null || line.productId == null) continue;
            double delta = round2(line.actualQty - line.bookQty);
            if (Math.abs(delta) < 0.005) continue;

            Product product = productDao.getProductByIdSync(line.productId);
            if (product != null && "SERVICE".equals(product.type)) continue;

            String storeId = resolveItemStoreId(line.storeId,
                    product != null ? product.defaultStoreId : null, defaultStoreId);
            double cost = line.unitCost > 0.0 ? line.unitCost
                    : (product != null ? Math.max(0.0, product.costPrice) : 0.0);

            double newBal = adjustStockBalanceSync(line.productId, storeId, delta, now);
            String moveType = delta > 0 ? "ADJUSTMENT_IN" : "ADJUSTMENT_OUT";
            recordStockMovementSync(
                    line.productId, storeId, moveType,
                    delta > 0 ? delta : 0.0,
                    delta < 0 ? Math.abs(delta) : 0.0,
                    cost, newBal, "STOCK_AUDIT", auditNumber, baseNote, validUserId, now);

            netValue += delta * cost;
            adjustedCount++;
        }

        if (adjustedCount == 0) {
            throw new IllegalStateException(appContext.getString(R.string.err_no_stock_changes));
        }

        netValue = round2(netValue);
        if (Math.abs(netValue) >= 0.01) {
            String invAccId = requireSystemAccountId(AccountConstants.CODE_INVENTORY);
            String adjAccId = ensureSystemLeafAccountSync(
                    AccountConstants.CODE_INVENTORY_ADJUSTMENTS,
                    appContext.getString(R.string.acc_inventory_adjustments),
                    "51", AccountConstants.CODE_EXPENSES,
                    com.hpp.accountantpro.data.enums.AccountType.EXPENSE.name(),
                    AccountNature.DEBIT.name());

            double absVal = round2(Math.abs(netValue));
            String desc = appContext.getString(R.string.journal_desc_stock_audit, auditNumber, adjustedCount);
            if (notes != null && !notes.trim().isEmpty()) {
                desc = desc + " - " + notes.trim();
            }

            List<JournalEntryLine> jeLines = new ArrayList<>();
            if (netValue < 0) {
                // عجز مخزني: مدين فروق الجرد 5102 / دائن المخزون 1104
                jeLines.add(new JournalEntryLine(adjAccId, null, desc, absVal, 0.0));
                jeLines.add(new JournalEntryLine(invAccId, null, desc, 0.0, absVal));
            } else {
                // زيادة مخزنية: مدين المخزون 1104 / دائن فروق الجرد 5102
                jeLines.add(new JournalEntryLine(invAccId, null, desc, absVal, 0.0));
                jeLines.add(new JournalEntryLine(adjAccId, null, desc, 0.0, absVal));
            }

            JournalEntry je = new JournalEntry();
            je.entryNumber = auditNumber;
            je.entryDate = now;
            je.referenceType = "STOCK_AUDIT";
            je.referenceId = auditNumber;
            je.description = desc;
            je.userId = validUserId;
            postJournalEntrySync(je, jeLines);
        }

        logAuditSync(validUserId, userName, "STOCK_AUDIT",
                auditNumber + " | items=" + adjustedCount + " | netVal=" + netValue);

        StockAuditResult res = new StockAuditResult();
        res.auditNumber = auditNumber;
        res.adjustedItemsCount = adjustedCount;
        res.netVarianceValue = netValue;
        return res;
    }

    protected String ensureSystemLeafAccountSync(@NonNull String code,
                                                 @NonNull String name,
                                                 @Nullable String preferredParentCode,
                                                 @NonNull String fallbackRootCode,
                                                 @NonNull String accountType,
                                                 @NonNull String accountNature) {
        Account existing = accountDao.getAccountByCodeSync(code);
        if (existing != null && existing.isLeaf && existing.level == 4 && !existing.isDeleted)
            return existing.id;
        String leafCode = code;
        Account parent;
        if (existing != null) {
            Account child = accountDao.getAccountByCodeSync(code + "01");
            if (child != null && child.isLeaf && child.level == 4 && !child.isDeleted)
                return child.id;
            if (existing.isLeaf) {
                if (accountDao.countJournalLinesForAccountSync(existing.id) > 0) {
                    throw new IllegalStateException("Account " + code + " has ledger history; rank-four conversion requires a clean development database.");
                }
                existing.isLeaf = false;
                existing.updatedAt = System.currentTimeMillis();
                existing.isSynced = false;
                accountDao.update(existing);
            }
            parent = existing;
            leafCode = code + "01";
        } else {
            parent = preferredParentCode != null ? accountDao.getAccountByCodeSync(preferredParentCode) : null;
            if (parent == null) parent = accountDao.getAccountByCodeSync(fallbackRootCode);
            if (parent == null)
                throw new IllegalStateException("Missing parent for system account " + code);
            if (parent.level < 3) {
                String groupCode = code.length() > 4 ? code.substring(0, 4) : code;
                Account group = accountDao.getAccountByCodeSync(groupCode);
                if (group == null) {
                    group = new Account(name + " - Group", groupCode, accountType, accountNature, 3, false, parent.id);
                    accountDao.insert(group);
                } else if (group.isLeaf) {
                    if (accountDao.countJournalLinesForAccountSync(group.id) > 0) {
                        throw new IllegalStateException("Account " + groupCode + " has ledger history; rank-four conversion requires a clean development database.");
                    }
                    group.isLeaf = false;
                    group.updatedAt = System.currentTimeMillis();
                    group.isSynced = false;
                    accountDao.update(group);
                }
                parent = group;
                if (code.length() <= 4) leafCode = code + "01";
            }
        }
        Account leaf = accountDao.getAccountByCodeSync(leafCode);
        if (leaf != null) {
            if (leaf.isLeaf && leaf.level == 4 && !leaf.isDeleted) return leaf.id;
            throw new IllegalStateException("System posting code is not a rank-four leaf: " + leafCode);
        }
        Account created = new Account(name, leafCode, accountType, accountNature, 4, true, parent.id);
        accountDao.insert(created);
        return created.id;
    }

    // =========================================================================
    // أدوات داخلية مساعدة
    // =========================================================================

    private double adjustStockBalanceSync(String productId, String storeId, double deltaQty, long timestamp) {
        StockBalance sb = stockDao.getStockBalanceSync(productId, storeId);
        if (deltaQty < 0 && !com.hpp.accountantpro.utils.PosGuardHelper.isStockSufficient(
                PrefsManager.getInstance(appContext).getBoolean(PrefsManager.KEY_ALLOW_NEGATIVE_STOCK,false),
                null,-deltaQty,sb == null ? 0 : sb.quantity))
            throw new IllegalStateException("الكمية المتاحة في المخزن لا تكفي لهذه العملية");
        if (sb == null) {
            sb = new StockBalance(productId, storeId, deltaQty);
            sb.lastUpdated = timestamp;
            stockDao.insert(sb);
            return deltaQty;
        } else {
            double newQty = sb.quantity + deltaQty;
            sb.quantity = newQty;
            sb.lastUpdated = timestamp;
            stockDao.insert(sb);
            return newQty;
        }
    }

    private void recordStockMovementSync(String productId, String storeId, String type,
                                         double qtyIn, double qtyOut, double unitCost,
                                         double balanceAfter, String refType, String refId,
                                         String notes, String userId, long date) {
        StockMovement m = new StockMovement();
        m.movementDate = date;
        m.productId = productId;
        m.storeId = storeId;
        m.movementType = type;
        m.quantityIn = qtyIn;
        m.quantityOut = qtyOut;
        m.unitCost = unitCost;
        m.balanceAfter = balanceAfter;
        m.referenceType = refType;
        m.referenceId = refId;
        m.notes = notes;
        m.userId = userId;
        m.shiftId = activeShift(m.userId);
        stockMovementDao.insert(m);
    }

    private Voucher buildInvoiceVoucher(String type, InvoiceHeader header, String boxId,
                                        double localAmount, double foreignAmount, double rate,
                                        String symbol, String desc, long date) {
        Voucher v = new Voucher();
        v.type = type;
        v.date = date;
        v.amount = localAmount;
        v.currencyAmount = foreignAmount;
        v.currencySymbol = symbol;
        v.exchangeRate = rate;
        v.boxId = boxId;
        v.partnerId = header.partnerId;
        v.invoiceId = header.id;
        v.userId = resolveValidUserIdSync(header.userId);
        v.description = desc;
        return v;
    }

    private String resolveDefaultStoreIdSync() {
        Store defaultStore = storeDao.getDefaultStoreSync();
        if (defaultStore != null) {
            return defaultStore.id;
        }
        throw new IllegalStateException(appContext.getString(R.string.store_sync_required));
    }

    private String resolveItemStoreId(@Nullable String itemStoreId, @Nullable String prodDefaultStoreId, @NonNull String fallbackStoreId) {
        if (isValidUuidLike(itemStoreId)) return itemStoreId;
        if (isValidUuidLike(prodDefaultStoreId)) return prodDefaultStoreId;
        return fallbackStoreId;
    }

    private boolean isValidUuidLike(@Nullable String id) {
        return id != null && !id.trim().isEmpty()
                && !"DEFAULT".equals(id)
                && !"DEFAULT_STORE_ID".equals(id)
                && !"MAIN_STORE_UUID".equals(id);
    }

    @Nullable
    private String resolveBoxIdSync(@Nullable String boxId) {
        User operator = SessionManager.getInstance(appContext).getCurrentUser();
        if (com.hpp.accountantpro.utils.DrawerPolicy.dedicated(operator)) {
            String assigned = com.hpp.accountantpro.utils.DrawerPolicy.id(operator);
            Box own = boxDao.getBoxByIdSync(assigned);
            if (own == null || own.isDeleted || !assigned.equals(operator.defaultBoxId)
                    || (boxId != null && !boxId.isEmpty() && !assigned.equals(boxId)))
                throw new IllegalStateException("يجب ربط صندوق الكاشير ومزامنته قبل الترحيل");
            var open = db.shiftDao().getOpenShiftForUserSync(operator.id);
            if (operator.requireShiftOpening && (open == null || !assigned.equals(open.boxId)))
                throw new IllegalStateException("افتح وردية الصندوق أولاً");
            return assigned;
        }
        if (boxId != null && !boxId.trim().isEmpty() && boxDao.getBoxByIdSync(boxId) != null) {
            return boxId;
        }
        List<Box> boxes = boxDao.getAllActiveBoxesSync();
        if (boxes != null && !boxes.isEmpty()) {
            return boxes.get(0).id;
        }
        return null;
    }

    private String resolveBoxAccountIdSync(@Nullable String boxId) {
        if (boxId != null) {
            String accId = boxDao.getAccountIdByBoxId(boxId);
            if (accId != null && !accId.trim().isEmpty()) {
                return accId;
            }
        }
        return requireSystemAccountId(AccountConstants.CODE_CASH_BOXES);
    }

    private String resolvePartnerAccountIdSync(@NonNull String partnerId, @NonNull String fallbackParentCode) {
        String accId = partnerDao.getAccountId(partnerId);
        if (accId != null && !accId.trim().isEmpty()) {
            return accId;
        }
        throw new IllegalStateException("لا يوجد حساب فرعي مرتبط بالطرف. تحقق من المزامنة قبل الترحيل");
    }

    private Account resolvePostingAccountSync(@NonNull Account acc) {
        // B2: قبول الأوراق الصالحة للترحيل في المستوى 3 أو 4 (يشمل الحسابات اليدوية تحت مستوى ثانٍ)
        if (acc.isLeaf && !acc.isDeleted && acc.isActive && (acc.level == 3 || acc.level == 4)) return acc;
        if (acc.code != null && !acc.code.trim().isEmpty()) {
            Account child = accountDao.getAccountByCodeSync(acc.code.trim() + "01");
            if (child != null && !child.isDeleted && child.isActive && child.isLeaf && (child.level == 3 || child.level == 4))
                return child;
        }
        throw new IllegalStateException("No rank-3/4 posting leaf exists for account " + acc.code);
    }

    private String requireSystemAccountId(@NonNull String code) {
        Account acc = accountDao.getAccountByCodeSync(code);
        if (acc == null) {
            throw new IllegalStateException(appContext.getString(R.string.err_missing_system_account, code));
        }
        return resolvePostingAccountSync(acc).id;
    }

    private String getOptionalAccountId(@NonNull String code, @NonNull String fallbackAccountId) {
        Account acc = accountDao.getAccountByCodeSync(code);
        return acc != null ? resolvePostingAccountSync(acc).id : fallbackAccountId;
    }

    private void logAuditSync(@Nullable String userId, @Nullable String userName, @NonNull String action, @NonNull String details) {
        AuditLog log = new AuditLog(
                userId != null ? userId : "SYSTEM",
                userName != null ? userName : "System",
                action,
                details
        );
        auditLogDao.insert(log);
        com.hpp.accountantpro.sync.SyncManager.triggerSync(appContext);
    }

    /**
     * إعادة احتساب ومطابقة جميع الأرصدة المشتقة من الدفاتر غير القابلة للتعديل (Append-Only Ledger Reconciliation).
     * يُستدعى بعد السحب السحابي لضمان تطابق 100% بين الأجهزة في:
     * 1) أرصدة المخزون (stock_balances) من stock_movements
     * 2) أرصدة شجرة الحسابات هرمياً (accounts) من journal_entry_lines
     * 3) أرصدة العملاء والموردين (partners) من حساباتهم الفرعية
     * 4) أرصدة الصناديق (boxes) من السندات والمرتجعات النقدية والتحويلات وتسويات الوردية
     */
    public void recalculateDerivedBalancesSync() {
        recalculateDerivedBalancesForScopeSync(true, true);
    }

    public void recalculateDerivedBalancesForScopeSync(boolean includeFullStock, boolean includeFullAccounting) {
        if (!includeFullStock && !includeFullAccounting) return;
        db.runInTransaction(() -> {
            if (includeFullStock) {
                // 1. إعادة بناء أرصدة المخزون من كارت الصنف (stock_movements) مع الحفاظ على أي رصيد احتياطي للأصناف بدون حركات
                if (stockMovementDao.countActiveMovementsSync() > 0) {
                    List<StockMovementDao.StockAggregateRow> stockRows = stockMovementDao.getStockAggregatesSync();
                    if (stockRows != null) {
                        for (StockMovementDao.StockAggregateRow row : stockRows) {
                            if (row.productId == null || row.storeId == null) continue;
                            StockBalance sb = new StockBalance(row.productId, row.storeId, round4(row.netQty));
                            sb.lastUpdated = row.lastDate > 0L ? row.lastDate : System.currentTimeMillis();
                            stockDao.insert(sb);
                        }
                    }
                }

            }
            if (!includeFullAccounting) return;
            if (journalDao.countActiveEntriesSync() > 0) {
                List<Account> allAccounts = accountDao.getAllAccountsFullSync();
                java.util.Map<String, Account> accMap = new java.util.HashMap<>();
                java.util.Map<String, Double> computedBal = new java.util.HashMap<>();
                if (allAccounts != null) {
                    for (Account a : allAccounts) {
                        accMap.put(a.id, a);
                        computedBal.put(a.id, 0.0);
                    }
                }

                List<JournalDao.AccountTotalRow> totals = journalDao.getAccountTotalsSync();
                if (totals != null) {
                    for (JournalDao.AccountTotalRow row : totals) {
                        String curId = row.accountId;
                        int guard = 0;
                        while (curId != null && !curId.isEmpty() && guard < 12) {
                            Account acc = accMap.get(curId);
                            if (acc == null) break;
                            double delta = AccountNature.CREDIT.name().equals(acc.nature)
                                    ? (row.sumCredit - row.sumDebit)
                                    : (row.sumDebit - row.sumCredit);
                            Double prev = computedBal.get(acc.id);
                            computedBal.put(acc.id, (prev != null ? prev : 0.0) + delta);
                            curId = acc.parentId;
                            guard++;
                        }
                    }
                }

                accountDao.resetAllBalancesSync();
                for (java.util.Map.Entry<String, Double> e : computedBal.entrySet()) {
                    accountDao.setAccountBalanceSync(e.getKey(), round2(e.getValue()));
                }

                // 3. مطابقة أرصدة الشركاء (العملاء والموردين) والموظفين من حساباتهم الفرعية
                List<Partner> allPartners = partnerDao.getAllPartnersSync();
                if (allPartners != null) {
                    for (Partner p : allPartners) {
                        if (p.accountId != null && computedBal.containsKey(p.accountId)) {
                            partnerDao.setPartnerBalanceSync(p.id, round2(computedBal.get(p.accountId)));
                        }
                    }
                }
                List<Employee> allEmployees = db.employeeDao().getAllEmployeesSync();
                if (allEmployees != null) {
                    for (Employee emp : allEmployees) {
                        if (emp.accountId != null && computedBal.containsKey(emp.accountId)) {
                            db.employeeDao().setEmployeeBalanceSync(emp.id, round2(computedBal.get(emp.accountId)));
                        }
                    }
                }
            }

            // 4. إعادة احتساب أرصدة الصناديق (السندات + المرتجعات النقدية + التحويلات + تسويات الوردية + القيود الافتتاحية)
            List<Box> allBoxes = boxDao.getAllActiveBoxesSync();
            if (allBoxes != null && !allBoxes.isEmpty()) {
                java.util.Map<String, Double> boxBalances = new java.util.HashMap<>();
                java.util.Map<String, Double> boxRates = new java.util.HashMap<>();
                java.util.Map<String, String> boxAccountIds = new java.util.HashMap<>();
                java.util.Map<String, Currency> boxCurrencies = new java.util.HashMap<>();
                java.util.Map<String, Integer> accountBoxCount = new java.util.HashMap<>();

                for (Box b : allBoxes) {
                    boxBalances.put(b.id, 0.0);
                    boxRates.put(b.id, resolveBoxRateSync(b.id));
                    String accId = resolveBoxAccountIdSync(b.id);
                    boxAccountIds.put(b.id, accId);
                    boxCurrencies.put(b.id, resolveBoxCurrencySync(b.id));
                    Integer cnt = accountBoxCount.get(accId);
                    accountBoxCount.put(accId, (cnt != null ? cnt : 0) + 1);
                }
                // حسابات الصناديق الفريدة فقط (لمنع مضاعفة الأثر لو اشترك صندوقان قديمان في 1101)
                java.util.Map<String, String> uniqueAccountIdToBoxId = new java.util.HashMap<>();
                for (Box b : allBoxes) {
                    String accId = boxAccountIds.get(b.id);
                    Integer cnt = accountBoxCount.get(accId);
                    if (cnt != null && cnt == 1) uniqueAccountIdToBoxId.put(accId, b.id);
                }

                boolean hasBoxActivity = false;
                java.util.Map<String,List<JournalEntryLine>> byEntry = new java.util.HashMap<>();
                for (JournalEntryLine line : journalDao.cashReplayLines())
                    byEntry.computeIfAbsent(line.journalEntryId,k -> new ArrayList<>()).add(line);
                java.util.Map<String,List<JournalEntry>> byReference = new java.util.HashMap<>();
                for (JournalEntry entry : journalDao.cashReferences())
                    byReference.computeIfAbsent(entry.referenceId,k -> new ArrayList<>()).add(entry);


                // السندات: تجاهل المعكوسة (REVERSED) واعتماد السعر التاريخي المحفوظ على سطر الصندوق
                java.util.Set<String> reversedVoucherIds = new java.util.HashSet<>();
                List<String> reversedIds = journalDao.getReversedVoucherIdsSync();
                if (reversedIds != null) reversedVoucherIds.addAll(reversedIds);

                List<Voucher> vouchers = voucherDao.getAllActiveVouchersSync();
                if (vouchers != null && !vouchers.isEmpty()) {
                    hasBoxActivity = true;
                    for (Voucher v : vouchers) {
                        if (v.boxId == null || !boxBalances.containsKey(v.boxId)) continue;
                        if (reversedVoucherIds.contains(v.id)) continue;
                        double liveRate = boxRates.get(v.boxId) != null ? boxRates.get(v.boxId) : 1.0;
                        double amt = -1.0;
                        String bAccId = boxAccountIds.get(v.boxId);
                        List<JournalEntry> vEntries = byReference.get(v.id);
                        if (vEntries != null && bAccId != null) {
                            for (JournalEntry ve : vEntries) {
                                if ("REVERSED".equals(ve.status)) continue;
                                List<JournalEntryLine> vLines = byEntry.get(ve.id);
                                if (vLines == null) continue;
                                for (JournalEntryLine vl : vLines) {
                                    if (bAccId.equals(vl.accountId) && vl.foreignAmount > 0.0) {
                                        amt = round2(vl.foreignAmount);
                                        break;
                                    }
                                }
                                if (amt > 0.0) break;
                            }
                        }
                        if (amt <= 0.0) {
                            // fallback للسندات القديمة: نفس عملة الصندوق → currencyAmount، وإلا تحويل بالسعر الحي
                            boolean sameCur = isSameCurrencyAsBox(v.currencySymbol, v.exchangeRate, boxCurrencies.get(v.boxId), liveRate);
                            amt = (sameCur && v.currencyAmount > 0.0) ? round2(v.currencyAmount) : round2(v.amount / liveRate);
                        }
                        double signed = "PAYMENT".equals(v.type) ? -amt : amt;
                        boxBalances.put(v.boxId, boxBalances.get(v.boxId) + signed);
                    }
                }

                List<InvoiceHeader> cashReturns = invoiceDao.getPostedCashReturnsSync();
                if (cashReturns != null && !cashReturns.isEmpty()) {
                    hasBoxActivity = true;
                    for (InvoiceHeader h : cashReturns) {
                        if (h.boxId == null || !boxBalances.containsKey(h.boxId)) continue;
                        double liveRate = boxRates.get(h.boxId) != null ? boxRates.get(h.boxId) : 1.0;
                        double foreignVal = -1.0;
                        if (h.receivedAmount > 0.0) {
                            foreignVal = round2(h.receivedAmount);
                        } else {
                            String bAccId = boxAccountIds.get(h.boxId);
                            List<JournalEntry> rEntries = byReference.get(h.id);
                            if (rEntries != null && bAccId != null) {
                                for (JournalEntry re : rEntries) {
                                    if ("REVERSED".equals(re.status)) continue;
                                    List<JournalEntryLine> rLines = byEntry.get(re.id);
                                    if (rLines == null) continue;
                                    for (JournalEntryLine rl : rLines) {
                                        if (bAccId.equals(rl.accountId) && rl.foreignAmount > 0.0) {
                                            foreignVal = round2(rl.foreignAmount);
                                            break;
                                        }
                                    }
                                    if (foreignVal > 0.0) break;
                                }
                            }
                            if (foreignVal <= 0.0) {
                                // تفادي تضخيم المرتجعات القديمة التي احتفظت بقيمة افتراضية exchangeRate = 1.0 على صندوق أجنبي
                                boolean useHeaderRate = h.exchangeRate > 0.0
                                        && (Math.abs(h.exchangeRate - 1.0) > 0.0001 || Math.abs(liveRate - 1.0) < 0.0001);
                                double rate = useHeaderRate ? h.exchangeRate : liveRate;
                                foreignVal = round2(h.paidAmount / rate);
                            }
                        }
                        double signed = InvoiceType.SALES_RETURN.name().equals(h.type) ? -foreignVal : foreignVal;
                        boxBalances.put(h.boxId, boxBalances.get(h.boxId) + signed);
                    }
                }

                List<JournalEntry> transfers = journalDao.getEntriesByReferenceTypeSync("TRANSFER");
                if (transfers != null && !transfers.isEmpty()) {
                    hasBoxActivity = true;
                    for (JournalEntry tr : transfers) {
                        if ("REVERSED".equals(tr.status)) continue;
                        if (tr.referenceId == null || !tr.referenceId.contains("->")) continue;
                        String[] parts = tr.referenceId.split("->");
                        if (parts.length != 2) continue;
                        String fromId = parts[0].trim();
                        String toId = parts[1].trim();
                        double localVal = round2(tr.totalDebit);
                        String fromAcc = boxAccountIds.get(fromId);
                        String toAcc = boxAccountIds.get(toId);
                        double fromForeign = -1.0;
                        double toForeign = -1.0;
                        List<JournalEntryLine> trLines = byEntry.get(tr.id);
                        if (trLines != null) {
                            for (JournalEntryLine tl : trLines) {
                                if (toAcc != null && toAcc.equals(tl.accountId) && tl.debit > 0.0 && tl.foreignAmount > 0.0) {
                                    toForeign = round2(tl.foreignAmount);
                                }
                                if (fromAcc != null && fromAcc.equals(tl.accountId) && tl.credit > 0.0 && tl.foreignAmount > 0.0) {
                                    fromForeign = round2(tl.foreignAmount);
                                }
                            }
                        }
                        if (boxBalances.containsKey(fromId)) {
                            double rFrom = boxRates.get(fromId) != null ? boxRates.get(fromId) : 1.0;
                            double val = fromForeign > 0.0 ? fromForeign : round2(localVal / rFrom);
                            boxBalances.put(fromId, boxBalances.get(fromId) - val);
                        }
                        if (boxBalances.containsKey(toId)) {
                            double rTo = boxRates.get(toId) != null ? boxRates.get(toId) : 1.0;
                            double val = toForeign > 0.0 ? toForeign : round2(localVal / rTo);
                            boxBalances.put(toId, boxBalances.get(toId) + val);
                        }
                    }
                }

                List<JournalEntry> shiftCloses = journalDao.getEntriesByReferenceTypeSync("SHIFT_CLOSE");
                if (shiftCloses != null && !shiftCloses.isEmpty()) {
                    hasBoxActivity = true;
                    for (JournalEntry sc : shiftCloses) {
                        if ("REVERSED".equals(sc.status)) continue;
                        if (sc.referenceId == null || !boxBalances.containsKey(sc.referenceId))
                            continue;
                        String bId = sc.referenceId;
                        String bAccId = boxAccountIds.get(bId);
                        double rate = boxRates.get(bId) != null ? boxRates.get(bId) : 1.0;
                        List<JournalEntryLine> lines = byEntry.get(sc.id);
                        if (lines != null) {
                            for (JournalEntryLine l : lines) {
                                if (bAccId != null && bAccId.equals(l.accountId)) {
                                    double foreignDelta = l.foreignAmount > 0.0
                                            ? round2(l.foreignAmount)
                                            : round2(Math.abs(l.debit - l.credit) / rate);
                                    double sign = l.debit >= l.credit ? 1.0 : -1.0;
                                    boxBalances.put(bId, boxBalances.get(bId) + sign * foreignDelta);
                                }
                            }
                        }
                    }
                }

                // القيود الافتتاحية للصناديق (OPENING) — G1-04 ب
                List<JournalEntry> openings = new java.util.ArrayList<>();
                // Replaying the ledger must not resurrect cash handed over at closing.
                for (String type : new String[]{"OPENING", "SHIFT_FLOAT", "SHIFT_SHORTAGE", "SHIFT_SURPLUS",
                        "SHIFT_TRANSIT", "SHIFT_HANDOVER", "SHIFT_APPROVAL",
                        "SHIFT_HANDOVER_SHORTAGE", "SHIFT_HANDOVER_SURPLUS"}) {
                    var matching = journalDao.getEntriesByReferenceTypeSync(type);
                    if (matching != null) openings.addAll(matching);
                }
                if (openings != null && !openings.isEmpty()) {
                    for (JournalEntry op : openings) {
                        if ("REVERSED".equals(op.status)) continue;
                        List<JournalEntryLine> opLines = byEntry.get(op.id);
                        if (opLines == null) continue;
                        for (JournalEntryLine ol : opLines) {
                            String bId = uniqueAccountIdToBoxId.get(ol.accountId);
                            if (bId == null || !boxBalances.containsKey(bId)) continue;
                            hasBoxActivity = true;
                            double rate = boxRates.get(bId) != null ? boxRates.get(bId) : 1.0;
                            double foreignDelta = ol.foreignAmount > 0.0
                                    ? round2(ol.foreignAmount)
                                    : round2(Math.abs(ol.debit - ol.credit) / rate);
                            double sign = ol.debit >= ol.credit ? 1.0 : -1.0;
                            boxBalances.put(bId, boxBalances.get(bId) + sign * foreignDelta);
                        }
                    }
                }

                if (hasBoxActivity) {
                    for (java.util.Map.Entry<String, Double> e : boxBalances.entrySet()) {
                        boxDao.setBoxBalanceSync(e.getKey(), round2(e.getValue()));
                    }
                }
            }
        });
    }

    /**
     * إرجاع كائن عملة الصندوق أو null إذا كان الصندوق/العملة غير محددة
     */
    @Nullable
    private Currency resolveBoxCurrencySync(@Nullable String boxId) {
        if (boxId == null || boxId.trim().isEmpty()) return null;
        Box box = boxDao.getBoxByIdSync(boxId);
        if (box == null || box.currencyId == null || box.currencyId.trim().isEmpty()) return null;
        return db.currencyDao().getCurrencyByIdSync(box.currencyId);
    }

    /**
     * حفظ بيانات العملة التاريخية على سطر الصندوق حتى لا تتغير الأرصدة عند إعادة المطابقة — G1-08
     */
    private JournalEntryLine tagBoxLine(@NonNull JournalEntryLine line,
                                        @Nullable Currency boxCurrency,
                                        double boxRate,
                                        double boxForeignAmount) {
        if (boxCurrency != null) {
            line.currencyId = boxCurrency.id;
        }
        line.exchangeRate = boxRate > 0.0 ? boxRate : 1.0;
        line.foreignAmount = round2(Math.abs(boxForeignAmount));
        return line;
    }

    /**
     * هل عملة السند/الدفعة هي نفس عملة الصندوق؟ (رمز مطابق، أو سعر مطابق عند غياب الرمز)
     */
    private boolean isSameCurrencyAsBox(@Nullable String currencySymbol, double rate,
                                        @Nullable Currency boxCurrency, double boxRate) {
        if (boxCurrency == null) return true;
        if (currencySymbol != null && !currencySymbol.trim().isEmpty()) {
            String sym = currencySymbol.trim();
            return sym.equalsIgnoreCase(boxCurrency.symbol)
                    || sym.equalsIgnoreCase(boxCurrency.code);
        }
        return rate > 0.0 && Math.abs(rate - boxRate) < 0.0001;
    }

    private String resolveValidUserIdSync(@Nullable String candidateUserId) {
        if (candidateUserId == null || candidateUserId.trim().isEmpty()) return null;
        User u = userDao.getUserByIdSync(candidateUserId);
        return u != null ? u.id : null;
    }

    private double resolveBoxRateSync(@Nullable String boxId) {
        if (boxId == null || boxId.trim().isEmpty()) return 1.0;
        Box box = boxDao.getBoxByIdSync(boxId);
        if (box != null && box.currencyId != null) {
            Currency c = db.currencyDao().getCurrencyByIdSync(box.currencyId);
            if (c != null && c.exchangeRate > 0.0) return c.exchangeRate;
        }
        return 1.0;
    }

    private double resolveFactorSync(@Nullable InvoiceDetailItem item) {
        if (item == null) return 1.0;
        if (item.conversionFactor > 1.0001) {
            return item.conversionFactor;
        }
        if (item.unitId != null && !item.unitId.trim().isEmpty()) {
            ProductUnit pu = productUnitDao.getUnitByIdSync(item.unitId);
            if (pu != null && pu.conversionFactor > 0.0) {
                return pu.conversionFactor;
            }
        }
        return item.conversionFactor > 0.0 ? item.conversionFactor : 1.0;
    }

    private String buildStockUnitNote(String baseNote, InvoiceDetailItem item, double factor) {
        if (factor > 1.0001 && item != null && item.unitName != null && !item.unitName.trim().isEmpty()) {
            return baseNote + " (" + UnitConversionHelper.formatQty(item.quantity) + " " + item.unitName.trim() + ")";
        }
        return baseNote;
    }

    private double round4(double val) {
        return Math.round(val * 10000.0) / 10000.0;
    }

    private double round2(double val) {
        return Math.round(val * 100.0) / 100.0;
    }

    // =========================================================================
    // 5.ب الدفع المتعدد (توزيع الفاتورة على عدة صناديق وعملات)
    // =========================================================================

    private static final class NormalizedLeg {
        String boxId;
        String boxAccountId;
        Currency boxCurrency;
        Currency paymentCurrency;
        double boxRate = 1.0;
        boolean sameCurrencyAsBox = true;
        double boxAmount;
        double boxLineRate = 1.0;
        String currencySymbol;
        double exchangeRate;
        double foreignAmount;
        double localEquivalent;
    }

    private List<NormalizedLeg> normalizePaymentLegsSync(@Nullable List<PaymentLeg> rawLegs,
                                                         double netAmount,
                                                         boolean hasPartner,
                                                         @Nullable String fallbackBoxId) {
        List<NormalizedLeg> result = new ArrayList<>();
        double totalLocal = 0.0;

        if (rawLegs != null) {
            for (PaymentLeg raw : rawLegs) {
                if (raw == null || !Double.isFinite(raw.foreignAmount) || raw.foreignAmount <= 0.0)
                    continue;
                String bId = resolveBoxIdSync(raw.boxId);
                if (bId == null) {
                    throw new IllegalStateException(appContext.getString(R.string.err_select_box));
                }
                Currency boxCur = resolveBoxCurrencySync(bId);
                double boxRate = (boxCur != null && boxCur.exchangeRate > 0.0) ? boxCur.exchangeRate : 1.0;
                Currency payCur = resolvePaymentCurrencySync(raw, boxCur);

                boolean payIsBase = (payCur != null)
                        ? payCur.isBaseCurrency
                        : (boxCur == null || boxCur.isBaseCurrency);

                double effectiveRate;
                if (payIsBase) {
                    effectiveRate = 1.0;
                } else if (Double.isFinite(raw.exchangeRate) && raw.exchangeRate > 0.0) {
                    effectiveRate = raw.exchangeRate;
                } else if (payCur != null && payCur.exchangeRate > 0.0) {
                    effectiveRate = payCur.exchangeRate;
                } else {
                    effectiveRate = 1.0;
                }

                double foreign = round2(raw.foreignAmount);
                double local = round2(foreign * effectiveRate);
                if (local <= 0.0) continue;

                String sym = resolveCurrencySymbol(payCur != null ? payCur : boxCur, raw.currencySymbol);
                boolean sameAsBox;
                if (payCur != null && boxCur != null && payCur.id != null && boxCur.id != null) {
                    sameAsBox = payCur.id.equals(boxCur.id);
                } else {
                    sameAsBox = isSameCurrencyAsBox(sym, effectiveRate, boxCur, boxRate);
                }

                double boxAmount = (sameAsBox && foreign > 0.0) ? foreign : round2(local / boxRate);
                double boxLineRate = (sameAsBox && foreign > 0.0 && effectiveRate > 0.0) ? effectiveRate : boxRate;

                NormalizedLeg nl = new NormalizedLeg();
                nl.boxId = bId;
                nl.boxAccountId = resolveBoxAccountIdSync(bId);
                nl.boxCurrency = boxCur;
                nl.paymentCurrency = payCur;
                nl.boxRate = boxRate;
                nl.sameCurrencyAsBox = sameAsBox;
                nl.boxAmount = boxAmount;
                nl.boxLineRate = boxLineRate;
                nl.currencySymbol = sym;
                nl.exchangeRate = effectiveRate;
                nl.foreignAmount = foreign;
                nl.localEquivalent = local;
                result.add(nl);
                totalLocal = round2(totalLocal + local);
            }
        }

        if (!hasPartner) {
            if (result.isEmpty() && netAmount > 0.0) {
                String bId = resolveBoxIdSync(fallbackBoxId);
                if (bId == null) {
                    throw new IllegalStateException(appContext.getString(R.string.err_select_box));
                }
                Currency boxCur = resolveBoxCurrencySync(bId);
                double boxRate = (boxCur != null && boxCur.exchangeRate > 0.0) ? boxCur.exchangeRate : 1.0;
                double foreign = round2(netAmount / boxRate);
                NormalizedLeg nl = new NormalizedLeg();
                nl.boxId = bId;
                nl.boxAccountId = resolveBoxAccountIdSync(bId);
                nl.boxCurrency = boxCur;
                nl.paymentCurrency = boxCur;
                nl.boxRate = boxRate;
                nl.sameCurrencyAsBox = true;
                nl.boxAmount = foreign;
                nl.boxLineRate = boxRate;
                nl.currencySymbol = resolveCurrencySymbol(boxCur, null);
                nl.exchangeRate = boxRate;
                nl.foreignAmount = foreign;
                nl.localEquivalent = round2(netAmount);
                result.add(nl);
            } else if (!result.isEmpty()) {
                double diff = round2(netAmount - totalLocal);
                if (diff > 0.0 && diff <= 0.01) {
                    NormalizedLeg last = result.get(result.size() - 1);
                    last.localEquivalent = round2(last.localEquivalent + diff);
                    last.boxAmount = last.sameCurrencyAsBox
                            ? (Math.abs(last.exchangeRate - 1.0) < 0.0001 ? last.localEquivalent : last.boxAmount)
                            : round2(last.localEquivalent / last.boxRate);
                } else if (diff > 0.01) {
                    throw new IllegalStateException(appContext.getString(R.string.multi_payment_cash_exact_required));
                }
            }
        }
        return result;
    }

    @Nullable
    private Currency resolvePaymentCurrencySync(@NonNull PaymentLeg raw, @Nullable Currency boxCur) {
        if (raw.currencyId != null && !raw.currencyId.trim().isEmpty()) {
            Currency byId = db.currencyDao().getCurrencyByIdSync(raw.currencyId.trim());
            if (byId != null) return byId;
        }
        if (raw.currencySymbol != null && !raw.currencySymbol.trim().isEmpty()) {
            String key = raw.currencySymbol.trim();
            List<Currency> all = db.currencyDao().getAllActiveCurrenciesSync();
            if (all != null) {
                for (Currency c : all) {
                    if (c == null) continue;
                    if (c.symbol != null && c.symbol.trim().equalsIgnoreCase(key)) return c;
                    if (c.code != null && c.code.trim().equalsIgnoreCase(key)) return c;
                }
            }
        }
        return boxCur;
    }

    private String resolveCurrencySymbol(@Nullable Currency c, @Nullable String fallback) {
        if (c != null) {
            if (c.symbol != null && !c.symbol.trim().isEmpty()) return c.symbol.trim();
            if (c.code != null && !c.code.trim().isEmpty()) return c.code.trim();
        }
        if (fallback != null && !fallback.trim().isEmpty()) return fallback.trim();
        return appContext.getString(R.string.default_currency_symbol);
    }

    @Nullable
    private String resolveChangeBoxIdSync(@Nullable List<NormalizedLeg> legs, @Nullable String fallbackBoxId) {
        if (legs != null) {
            for (NormalizedLeg nl : legs) {
                if (nl.boxCurrency != null && nl.boxCurrency.isBaseCurrency && nl.boxId != null) {
                    return nl.boxId;
                }
            }
        }
        List<Box> allBoxes = db.boxDao().getAllActiveBoxesSync();
        if (allBoxes != null) {
            for (Box b : allBoxes) {
                if (b == null || b.id == null) continue;
                Currency c = resolveBoxCurrencySync(b.id);
                if (c != null && c.isBaseCurrency) {
                    return b.id;
                }
            }
        }
        if (legs != null && !legs.isEmpty() && legs.get(0).boxId != null) {
            return legs.get(0).boxId;
        }
        return resolveBoxIdSync(fallbackBoxId);
    }


    public InvoiceHeader postSalesInvoiceMultiSync(@NonNull InvoiceHeader header,
                                                   @Nullable List<InvoiceDetailItem> items,
                                                   @Nullable List<PaymentLeg> rawLegs,
                                                   @Nullable String note,
                                                   @Nullable String userName) {
        UsageLimitGuard.checkOperationLimit(appContext);
        return postSalesInvoiceMultiSync(header, items, rawLegs, note, userName, true);
    }

    public InvoiceHeader postSalesInvoiceMultiSync(@NonNull InvoiceHeader header,
                                                   @Nullable List<InvoiceDetailItem> items,
                                                   @Nullable List<PaymentLeg> rawLegs,
                                                   @Nullable String note,
                                                   @Nullable String userName,
                                                   boolean returnChangeInCash) {
        UsageLimitGuard.checkOperationLimit(appContext);
        if (InvoiceStatus.POSTED.name().equals(header.status)) {
            throw new IllegalStateException(appContext.getString(R.string.err_invoice_already_posted));
        }

        List<InvoiceDetailItem> effectiveItems = (items != null && !items.isEmpty())
                ? items
                : invoiceDao.getInvoiceDetailsSync(header.id);
        if (effectiveItems == null || effectiveItems.isEmpty()) {
            throw new IllegalStateException(appContext.getString(R.string.err_empty_invoice_items));
        }

        long now = System.currentTimeMillis();
        long invDate = (header.date != null && header.date > 0L) ? header.date : now;
        if (needsOfficialNumber(header.invoiceNumber, InvoiceType.SALES.name())) {
            header.invoiceNumber = nextDocumentNumberSync(InvoiceType.SALES.name(), invDate, header.userId);
        }

        double subTotal = 0.0;
        for (InvoiceDetailItem it : effectiveItems) {
            subTotal += it.total;
        }
        subTotal = round2(subTotal);
        double discount = round2(Math.min(subTotal, Math.max(0.0, header.discountAmount)));
        double tax = round2(Math.max(0.0, header.taxAmount));
        double netAmount = round2(subTotal - discount + tax);
        header.discountAmount = discount;
        header.taxAmount = tax;

        boolean hasPartner = header.partnerId != null && !header.partnerId.trim().isEmpty();
        boolean effectiveReturnChange = !hasPartner || returnChangeInCash;
        List<NormalizedLeg> legs = normalizePaymentLegsSync(rawLegs, netAmount, hasPartner, header.boxId);

        double totalTenderedLocal = 0.0;
        for (NormalizedLeg nl : legs) {
            totalTenderedLocal = round2(totalTenderedLocal + nl.localEquivalent);
        }

        double overpaidLocal = round2(Math.max(0.0, totalTenderedLocal - netAmount));
        double changeLocal = (effectiveReturnChange && overpaidLocal > 0.009) ? overpaidLocal : 0.0;
        double appliedPaidLocal = round2(totalTenderedLocal - changeLocal);
        double remaining = round2(Math.max(0.0, netAmount - appliedPaidLocal));
        if (remaining <= 0.009) remaining = 0.0;

        Currency baseCurrency = db.currencyDao().getBaseCurrencySync();
        String baseSymbol = resolveCurrencySymbol(baseCurrency, null);
        if (header.currencyId == null || header.currencyId.trim().isEmpty()) {
            header.currencyId = baseCurrency != null ? baseCurrency.id : null;
        }

        String changeBoxId = (changeLocal > 0.009) ? resolveChangeBoxIdSync(legs, header.boxId) : null;
        Currency changeBoxCur = changeBoxId != null ? resolveBoxCurrencySync(changeBoxId) : null;
        double changeBoxRate = (changeBoxCur != null && changeBoxCur.exchangeRate > 0.0) ? changeBoxCur.exchangeRate : 1.0;
        double changeBoxAmount = (changeLocal > 0.009) ? round2(changeLocal / changeBoxRate) : 0.0;
        String changeDesc = appContext.getString(R.string.voucher_desc_sales_change, header.invoiceNumber);

        NormalizedLeg firstLeg = legs.isEmpty() ? null : legs.get(0);
        header.type = InvoiceType.SALES.name();
        header.status = InvoiceStatus.POSTED.name();
        if (!hasPartner) {
            header.paymentType = "CASH";
        } else if (remaining > 0.009) {
            header.paymentType = "CREDIT";
        } else if (header.paymentType == null || header.paymentType.trim().isEmpty()) {
            header.paymentType = "CASH";
        }
        header.date = invDate;
        header.boxId = firstLeg != null ? firstLeg.boxId : resolveBoxIdSync(header.boxId);
        header.exchangeRate = (legs.size() == 1 && firstLeg != null) ? firstLeg.exchangeRate : 1.0;
        header.totalAmount = subTotal;
        header.netAmount = netAmount;
        header.paidAmount = appliedPaidLocal;
        header.remainingAmount = remaining;
        header.receivedAmount = (legs.size() == 1 && firstLeg != null) ? firstLeg.foreignAmount : totalTenderedLocal;
        header.localEquivalent = appliedPaidLocal;
        header.userId = resolveValidUserIdSync(header.userId);
        header.updatedAt = now;
        header.isSynced = false;
        header.shiftId = activeShift(header.userId);
        invoiceDao.updateHeader(header);

        // 1. خصم المخزون + كارت الصنف + احتساب COGS
        String defaultStoreId = resolveDefaultStoreIdSync();
        double totalCogs = 0.0;
        String stockNote = appContext.getString(R.string.stock_move_sale, header.invoiceNumber);

        for (InvoiceDetailItem item : effectiveItems) {
            Product product = productDao.getProductByIdSync(item.productId);
            if (product != null && "SERVICE".equals(product.type)) {
                continue;
            }
            String storeId = resolveItemStoreId(item.storeId, product != null ? product.defaultStoreId : null, defaultStoreId);
            double factor = resolveFactorSync(item);
            double baseQty = UnitConversionHelper.toBaseQuantity(item.quantity, factor);
            double baseUnitCost = product != null ? product.costPrice : 0.0;
            double newBalance = adjustStockBalanceSync(item.productId, storeId, -baseQty, now);
            recordStockMovementSync(item.productId, storeId, "SALE", 0.0, baseQty, baseUnitCost,
                    newBalance, InvoiceType.SALES.name(), header.id,
                    buildStockUnitNote(stockNote, item, factor), header.userId, invDate);
            totalCogs += baseQty * baseUnitCost;
        }
        totalCogs = round2(totalCogs);

        // 2. القيد المزدوج للفاتورة (بالعملة الأساسية دائماً)
        String salesRevAccId = requireSystemAccountId(AccountConstants.CODE_SALES_REVENUE);
        String discountAccId = getOptionalAccountId(AccountConstants.CODE_SALES_DISCOUNT, salesRevAccId);
        String vatAccId = getOptionalAccountId(AccountConstants.CODE_VAT_OUTPUT, salesRevAccId);
        String invDesc = appContext.getString(R.string.journal_desc_sales_invoice, header.invoiceNumber);

        if (netAmount > 0.0 || subTotal > 0.0) {
            List<JournalEntryLine> invoiceLines = new ArrayList<>();
            if (hasPartner) {
                String partnerAccountId = resolvePartnerAccountIdSync(header.partnerId, AccountConstants.CODE_CUSTOMERS);
                invoiceLines.add(new JournalEntryLine(partnerAccountId, header.partnerId, invDesc, netAmount, 0.0));
            } else {
                for (NormalizedLeg nl : legs) {
                    JournalEntryLine cashLine = new JournalEntryLine(nl.boxAccountId, null, invDesc, nl.localEquivalent, 0.0);
                    tagBoxLine(cashLine, nl.boxCurrency, nl.boxLineRate, nl.boxAmount);
                    invoiceLines.add(cashLine);
                }
                if (changeLocal > 0.009 && changeBoxId != null) {
                    String changeBoxAccId = resolveBoxAccountIdSync(changeBoxId);
                    JournalEntryLine changeLine = new JournalEntryLine(changeBoxAccId, null, changeDesc, 0.0, changeLocal);
                    tagBoxLine(changeLine, changeBoxCur, changeBoxRate, changeBoxAmount);
                    invoiceLines.add(changeLine);
                }
            }
            if (discount > 0.0) {
                invoiceLines.add(new JournalEntryLine(discountAccId, header.partnerId, invDesc, discount, 0.0));
            }
            if (subTotal > 0.0) {
                invoiceLines.add(new JournalEntryLine(salesRevAccId, header.partnerId, invDesc, 0.0, subTotal));
            }
            if (tax > 0.0) {
                invoiceLines.add(new JournalEntryLine(vatAccId, header.partnerId, invDesc, 0.0, tax));
            }

            JournalEntry salesEntry = new JournalEntry();
            salesEntry.entryDate = invDate;
            salesEntry.referenceType = InvoiceType.SALES.name();
            salesEntry.referenceId = header.id;
            salesEntry.description = invDesc;
            salesEntry.userId = header.userId;
            postJournalEntrySync(salesEntry, invoiceLines);
        }

        // 3. قيد تكلفة البضاعة المباعة (COGS)
        if (totalCogs > 0.0) {
            String cogsAccId = requireSystemAccountId(AccountConstants.CODE_COGS);
            String invAccId = requireSystemAccountId(AccountConstants.CODE_INVENTORY);
            String cogsDesc = appContext.getString(R.string.journal_desc_cogs_invoice, header.invoiceNumber);

            List<JournalEntryLine> cogsLines = new ArrayList<>();
            cogsLines.add(new JournalEntryLine(cogsAccId, null, cogsDesc, totalCogs, 0.0));
            cogsLines.add(new JournalEntryLine(invAccId, null, cogsDesc, 0.0, totalCogs));

            JournalEntry cogsEntry = new JournalEntry();
            cogsEntry.entryDate = invDate;
            cogsEntry.referenceType = "COGS";
            cogsEntry.referenceId = header.id;
            cogsEntry.description = cogsDesc;
            cogsEntry.userId = header.userId;
            postJournalEntrySync(cogsEntry, cogsLines);
        }

        try { // INTERNAL_VOUCHER_GUARD
            INTERNAL_VOUCHER.set(true);
            // 4. تحديث رصيد العميل وإصدار سندات القبض (وسند صرف الفكة عند إرجاعها نقداً)
            String cleanNote = (note != null) ? note.trim() : "";
            String baseVoucherDesc = appContext.getString(R.string.voucher_desc_sales_payment, header.invoiceNumber);
            if (hasPartner) {
                for (int i = 0; i < legs.size(); i++) {
                    NormalizedLeg nl = legs.get(i);
                    String desc = baseVoucherDesc
                            + (cleanNote.isEmpty() ? "" : " - " + cleanNote)
                            + (legs.size() > 1 ? " " + appContext.getString(R.string.voucher_leg_suffix_fmt, i + 1, legs.size()) : "");
                    Voucher v = buildInvoiceVoucher("RECEIPT", header, nl.boxId, nl.localEquivalent,
                            nl.foreignAmount, nl.exchangeRate, nl.currencySymbol, desc, invDate);
                    postVoucherSync(v, userName);
                }
                if (changeLocal > 0.009 && changeBoxId != null) {
                    Voucher cv = buildInvoiceVoucher("PAYMENT", header, changeBoxId, changeLocal,
                            changeBoxAmount, changeBoxRate, resolveCurrencySymbol(changeBoxCur, baseSymbol), changeDesc, invDate);
                    postVoucherSync(cv, userName);
                }
            } else {
                for (int i = 0; i < legs.size(); i++) {
                    NormalizedLeg nl = legs.get(i);
                    boxDao.updateBoxBalance(nl.boxId, nl.boxAmount);
                    String desc = baseVoucherDesc
                            + (cleanNote.isEmpty() ? "" : " - " + cleanNote)
                            + (legs.size() > 1 ? " " + appContext.getString(R.string.voucher_leg_suffix_fmt, i + 1, legs.size()) : "");
                    Voucher v = buildInvoiceVoucher("RECEIPT", header, nl.boxId, nl.localEquivalent,
                            nl.foreignAmount, nl.exchangeRate, nl.currencySymbol, desc, invDate);
                    v.voucherNumber = nextDocumentNumberSync("RECEIPT", invDate, v.userId);
                    v.shiftId = activeShift(v.userId);
                    voucherDao.insert(v);
                }
                if (changeLocal > 0.009 && changeBoxId != null) {
                    boxDao.updateBoxBalance(changeBoxId, -changeBoxAmount);
                    // P1-3: سند الفكة يحمل سعر ورمز عملة صندوق الفكة الفعليين
                    String changeBoxSymbol = resolveCurrencySymbol(changeBoxCur, baseSymbol);
                    Voucher cv = buildInvoiceVoucher("PAYMENT", header, changeBoxId, changeLocal,
                            changeBoxAmount, changeBoxRate, changeBoxSymbol, changeDesc, invDate);
                    cv.voucherNumber = nextDocumentNumberSync("PAYMENT", invDate, cv.userId);
                    cv.shiftId = activeShift(cv.userId);
                    voucherDao.insert(cv);
                }
            }

        } finally { INTERNAL_VOUCHER.set(false); } // INTERNAL_VOUCHER_GUARD_END

        UsageLimitGuard.recordOperationSuccess(appContext);
        logAuditSync(header.userId, userName, "POST_SALES",
                header.invoiceNumber + " (" + netAmount + ", legs=" + legs.size()
                        + (changeLocal > 0.009 ? ", change=" + changeLocal : "") + ")");
        return header;
    }


    public InvoiceHeader postPurchaseInvoiceMultiSync(@NonNull InvoiceHeader header,
                                                      @Nullable List<InvoiceDetailItem> items,
                                                      @Nullable List<PaymentLeg> rawLegs,
                                                      @Nullable String note,
                                                      @Nullable String userName) {
        UsageLimitGuard.checkOperationLimit(appContext);
        return postPurchaseInvoiceMultiSync(header, items, rawLegs, note, userName, true);
    }

    public InvoiceHeader postPurchaseInvoiceMultiSync(@NonNull InvoiceHeader header,
                                                      @Nullable List<InvoiceDetailItem> items,
                                                      @Nullable List<PaymentLeg> rawLegs,
                                                      @Nullable String note,
                                                      @Nullable String userName,
                                                      boolean returnChangeInCash) {
        UsageLimitGuard.checkOperationLimit(appContext);
        if (InvoiceStatus.POSTED.name().equals(header.status)) {
            throw new IllegalStateException(appContext.getString(R.string.err_invoice_already_posted));
        }

        List<InvoiceDetailItem> effectiveItems = (items != null && !items.isEmpty())
                ? items
                : invoiceDao.getInvoiceDetailsSync(header.id);

        if (effectiveItems == null || effectiveItems.isEmpty()) {
            throw new IllegalStateException(appContext.getString(R.string.err_empty_invoice_items));
        }

        long now = System.currentTimeMillis();
        long invDate = (header.date != null && header.date > 0L) ? header.date : now;
        if (needsOfficialNumber(header.invoiceNumber, InvoiceType.PURCHASE.name())) {
            header.invoiceNumber = nextDocumentNumberSync(InvoiceType.PURCHASE.name(), invDate, header.userId);
        }

        double subTotal = 0.0;
        for (InvoiceDetailItem it : effectiveItems) {
            subTotal += it.total;
        }
        subTotal = round2(subTotal);
        double discount = round2(Math.min(subTotal, Math.max(0.0, header.discountAmount)));
        double tax = round2(Math.max(0.0, header.taxAmount));
        double inventoryCostNet = round2(Math.max(0.0, subTotal - discount));
        double netAmount = round2(inventoryCostNet + tax);
        header.discountAmount = discount;
        header.taxAmount = tax;

        boolean hasSupplier = header.partnerId != null && !header.partnerId.trim().isEmpty();
        boolean effectiveReturnChange = !hasSupplier || returnChangeInCash;
        List<NormalizedLeg> legs = normalizePaymentLegsSync(rawLegs, netAmount, hasSupplier, header.boxId);

        double totalTenderedLocal = 0.0;
        for (NormalizedLeg nl : legs) {
            totalTenderedLocal = round2(totalTenderedLocal + nl.localEquivalent);
        }

        double overpaidLocal = round2(Math.max(0.0, totalTenderedLocal - netAmount));
        double changeLocal = (effectiveReturnChange && overpaidLocal > 0.009) ? overpaidLocal : 0.0;
        double appliedPaidLocal = round2(totalTenderedLocal - changeLocal);
        double remaining = round2(Math.max(0.0, netAmount - appliedPaidLocal));
        if (remaining <= 0.009) remaining = 0.0;

        Currency baseCurrency = db.currencyDao().getBaseCurrencySync();
        String baseSymbol = resolveCurrencySymbol(baseCurrency, null);
        if (header.currencyId == null || header.currencyId.trim().isEmpty()) {
            header.currencyId = baseCurrency != null ? baseCurrency.id : null;
        }

        String changeBoxId = (changeLocal > 0.009) ? resolveChangeBoxIdSync(legs, header.boxId) : null;
        Currency changeBoxCur = changeBoxId != null ? resolveBoxCurrencySync(changeBoxId) : null;
        double changeBoxRate = (changeBoxCur != null && changeBoxCur.exchangeRate > 0.0) ? changeBoxCur.exchangeRate : 1.0;
        double changeBoxAmount = (changeLocal > 0.009) ? round2(changeLocal / changeBoxRate) : 0.0;
        String changeDesc = appContext.getString(R.string.voucher_desc_purchase_change, header.invoiceNumber);

        NormalizedLeg firstLeg = legs.isEmpty() ? null : legs.get(0);
        header.type = InvoiceType.PURCHASE.name();
        header.status = InvoiceStatus.POSTED.name();
        if (!hasSupplier) {
            header.paymentType = "CASH";
        } else if (remaining > 0.009) {
            header.paymentType = "CREDIT";
        } else if (header.paymentType == null || header.paymentType.trim().isEmpty()) {
            header.paymentType = "CASH";
        }
        header.date = invDate;
        header.boxId = firstLeg != null ? firstLeg.boxId : resolveBoxIdSync(header.boxId);
        header.exchangeRate = (legs.size() == 1 && firstLeg != null) ? firstLeg.exchangeRate : 1.0;
        header.totalAmount = subTotal;
        header.netAmount = netAmount;
        header.paidAmount = appliedPaidLocal;
        header.remainingAmount = remaining;
        header.receivedAmount = (legs.size() == 1 && firstLeg != null) ? firstLeg.foreignAmount : totalTenderedLocal;
        header.localEquivalent = appliedPaidLocal;
        header.userId = resolveValidUserIdSync(header.userId);
        header.updatedAt = now;
        header.isSynced = false;
        header.shiftId = activeShift(header.userId);
        invoiceDao.updateHeader(header);

        // 1. زيادة المخزون + توزيع الخصم + تحديث متوسط التكلفة المرجح (WAC)
        String defaultStoreId = resolveDefaultStoreIdSync();
        String stockNote = appContext.getString(R.string.stock_move_purchase, header.invoiceNumber);

        double allocatableSubTotal = 0.0;
        int lastGoodsIndex = -1;
        for (int i = 0; i < effectiveItems.size(); i++) {
            InvoiceDetailItem it = effectiveItems.get(i);
            Product prod = productDao.getProductByIdSync(it.productId);
            if (prod != null && "SERVICE".equals(prod.type)) continue;
            if (it.total <= 0.0) continue;
            allocatableSubTotal += it.total;
            lastGoodsIndex = i;
        }
        allocatableSubTotal = round2(allocatableSubTotal);
        double discountToAllocate = Math.min(discount, allocatableSubTotal);
        double allocatedDiscountSoFar = 0.0;

        for (int i = 0; i < effectiveItems.size(); i++) {
            InvoiceDetailItem item = effectiveItems.get(i);
            Product product = productDao.getProductByIdSync(item.productId);
            if (product != null && "SERVICE".equals(product.type)) {
                continue;
            }
            String storeId = resolveItemStoreId(item.storeId, product != null ? product.defaultStoreId : null, defaultStoreId);
            double factor = resolveFactorSync(item);
            double baseQty = UnitConversionHelper.toBaseQuantity(item.quantity, factor);
            double itemDiscount = 0.0;
            if (discountToAllocate > 0.0 && allocatableSubTotal > 0.0 && item.total > 0.0) {
                if (i == lastGoodsIndex) {
                    itemDiscount = round2(discountToAllocate - allocatedDiscountSoFar);
                } else {
                    itemDiscount = round2(discountToAllocate * (item.total / allocatableSubTotal));
                    allocatedDiscountSoFar += itemDiscount;
                }
                itemDiscount = Math.max(0.0, Math.min(itemDiscount, item.total));
            }
            double netItemTotal = Math.max(0.0, item.total - itemDiscount);
            double baseUnitPurchaseCost = baseQty > 0.0
                    ? round4(netItemTotal / baseQty)
                    : UnitConversionHelper.calculateBaseUnitCost(item.price, factor);

            if (product != null) {
                double oldTotalQty = Math.max(0.0, stockDao.getQuantity(product.id));
                double denom = oldTotalQty + baseQty;
                double newAvgCost = denom > 0.0
                        ? round4(((oldTotalQty * product.costPrice) + (baseQty * baseUnitPurchaseCost)) / denom)
                        : baseUnitPurchaseCost;
                productDao.updateCostPrice(product.id, newAvgCost, now);
                productUnitDao.updateUnitCostsFromBaseSync(product.id, newAvgCost, now);
            }

            double newBalance = adjustStockBalanceSync(item.productId, storeId, baseQty, now);
            recordStockMovementSync(item.productId, storeId, "PURCHASE", baseQty, 0.0, baseUnitPurchaseCost,
                    newBalance, InvoiceType.PURCHASE.name(), header.id,
                    buildStockUnitNote(stockNote, item, factor), header.userId, invDate);
        }

        // 2. القيد المزدوج لفاتورة المشتريات
        String invAccId = requireSystemAccountId(AccountConstants.CODE_INVENTORY);
        String vatAccId = getOptionalAccountId(AccountConstants.CODE_VAT_OUTPUT, invAccId);
        String purDesc = appContext.getString(R.string.journal_desc_purchase_invoice, header.invoiceNumber);

        if (netAmount > 0.0) {
            List<JournalEntryLine> purLines = new ArrayList<>();
            if (inventoryCostNet > 0.0) {
                purLines.add(new JournalEntryLine(invAccId, header.partnerId, purDesc, inventoryCostNet, 0.0));
            }
            if (tax > 0.0) {
                purLines.add(new JournalEntryLine(vatAccId, header.partnerId, purDesc, tax, 0.0));
            }
            if (hasSupplier) {
                String supplierAccId = resolvePartnerAccountIdSync(header.partnerId, AccountConstants.CODE_SUPPLIERS);
                purLines.add(new JournalEntryLine(supplierAccId, header.partnerId, purDesc, 0.0, netAmount));
            } else {
                for (NormalizedLeg nl : legs) {
                    JournalEntryLine cashLine = new JournalEntryLine(nl.boxAccountId, null, purDesc, 0.0, nl.localEquivalent);
                    tagBoxLine(cashLine, nl.boxCurrency, nl.boxLineRate, nl.boxAmount);
                    purLines.add(cashLine);
                }
                if (changeLocal > 0.009 && changeBoxId != null) {
                    String changeBoxAccId = resolveBoxAccountIdSync(changeBoxId);
                    JournalEntryLine changeLine = new JournalEntryLine(changeBoxAccId, null, changeDesc, changeLocal, 0.0);
                    tagBoxLine(changeLine, changeBoxCur, changeBoxRate, changeBoxAmount);
                    purLines.add(changeLine);
                }
            }

            JournalEntry purEntry = new JournalEntry();
            purEntry.entryDate = invDate;
            purEntry.referenceType = InvoiceType.PURCHASE.name();
            purEntry.referenceId = header.id;
            purEntry.description = purDesc;
            purEntry.userId = header.userId;
            postJournalEntrySync(purEntry, purLines);
        }

        try { // INTERNAL_VOUCHER_GUARD
            INTERNAL_VOUCHER.set(true);
            // 3. تحديث رصيد المورد وإصدار سندات الصرف (وسند قبض الباقي المسترد نقداً)
            String cleanNote = (note != null) ? note.trim() : "";
            String baseVoucherDesc = appContext.getString(R.string.voucher_desc_purchase_payment, header.invoiceNumber);
            if (hasSupplier) {
                for (int i = 0; i < legs.size(); i++) {
                    NormalizedLeg nl = legs.get(i);
                    String desc = baseVoucherDesc
                            + (cleanNote.isEmpty() ? "" : " - " + cleanNote)
                            + (legs.size() > 1 ? " " + appContext.getString(R.string.voucher_leg_suffix_fmt, i + 1, legs.size()) : "");
                    Voucher v = buildInvoiceVoucher("PAYMENT", header, nl.boxId, nl.localEquivalent,
                            nl.foreignAmount, nl.exchangeRate, nl.currencySymbol, desc, invDate);
                    postVoucherSync(v, userName);
                }
                if (changeLocal > 0.009 && changeBoxId != null) {
                    Voucher cv = buildInvoiceVoucher("RECEIPT", header, changeBoxId, changeLocal,
                            changeBoxAmount, changeBoxRate, resolveCurrencySymbol(changeBoxCur, baseSymbol), changeDesc, invDate);
                    postVoucherSync(cv, userName);
                }
            } else {
                for (int i = 0; i < legs.size(); i++) {
                    NormalizedLeg nl = legs.get(i);
                    boxDao.updateBoxBalance(nl.boxId, -nl.boxAmount);
                    String desc = baseVoucherDesc
                            + (cleanNote.isEmpty() ? "" : " - " + cleanNote)
                            + (legs.size() > 1 ? " " + appContext.getString(R.string.voucher_leg_suffix_fmt, i + 1, legs.size()) : "");
                    Voucher v = buildInvoiceVoucher("PAYMENT", header, nl.boxId, nl.localEquivalent,
                            nl.foreignAmount, nl.exchangeRate, nl.currencySymbol, desc, invDate);
                    v.voucherNumber = nextDocumentNumberSync("PAYMENT", invDate, v.userId);
                    v.shiftId = activeShift(v.userId);
                    voucherDao.insert(v);
                }
                if (changeLocal > 0.009 && changeBoxId != null) {
                    boxDao.updateBoxBalance(changeBoxId, changeBoxAmount);
                    // P1-3: سند الفكة يحمل سعر ورمز عملة صندوق الفكة الفعليين
                    String changeBoxSymbol = resolveCurrencySymbol(changeBoxCur, baseSymbol);
                    Voucher cv = buildInvoiceVoucher("RECEIPT", header, changeBoxId, changeLocal,
                            changeBoxAmount, changeBoxRate, changeBoxSymbol, changeDesc, invDate);
                    cv.voucherNumber = nextDocumentNumberSync("RECEIPT", invDate, cv.userId);
                    cv.shiftId = activeShift(cv.userId);
                    voucherDao.insert(cv);
                }
            }

        } finally { INTERNAL_VOUCHER.set(false); } // INTERNAL_VOUCHER_GUARD_END

        UsageLimitGuard.recordOperationSuccess(appContext);
        logAuditSync(header.userId, userName, "POST_PURCHASE",
                header.invoiceNumber + " (" + netAmount + ", legs=" + legs.size()
                        + (changeLocal > 0.009 ? ", change=" + changeLocal : "") + ")");
        return header;
    }
}
