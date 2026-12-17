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
import com.hpp.accountantpro.utils.UnitConversionHelper;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * المحرك المحاسبي الموحد (Double-Entry Accounting Engine).
 * يتولى الترقيم التسلسلي، توازن القيود، تحديث أرصدة الحسابات هرمياً،
 * إدارة كارت الصنف ومتوسط التكلفة المرجح (WAC)، والقيد العكسي وسجل التدقيق.
 * ملاحظة: جميع دوال *Sync مخصصة للتشغيل داخل db.runInTransaction() على خيط خلفي.
 */
public class AccountingEngine {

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
        int fiscalYear = extractFiscalYear(timestamp);
        String prefix = resolvePrefix(docType);
        DocumentSequence seq = sequenceDao.getSequenceSync(docType, fiscalYear);
        long nextNum;
        if (seq == null) {
            nextNum = 1L;
            seq = new DocumentSequence(docType, fiscalYear, prefix, nextNum);
            sequenceDao.insert(seq);
        } else {
            nextNum = seq.lastNumber + 1L;
            seq.lastNumber = nextNum;
            seq.updatedAt = System.currentTimeMillis();
            sequenceDao.update(seq);
        }
        return String.format(Locale.US, "%s-%d-%04d", prefix, fiscalYear, nextNum);
    }

    private String resolvePrefix(String docType) {
        if (docType == null) return "DOC";
        switch (docType) {
            case "SALES": return "SAL";
            case "PURCHASE": return "PUR";
            case "SALES_RETURN": return "SR";
            case "PURCHASE_RETURN": return "PR";
            case "QUOTATION": return "QT";
            case "RECEIPT": return "RV";
            case "PAYMENT": return "PV";
            case "TRANSFER": return "TRF";
            case "SHIFT_CLOSE": return "SHF";
            case "STOCK_AUDIT": return "ADJ";
            case "JOURNAL": return "JE";
            default: return "DOC";
        }
    }

    private int extractFiscalYear(long timestamp) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(timestamp > 0 ? timestamp : System.currentTimeMillis());
        return cal.get(Calendar.YEAR);
    }

    private boolean needsOfficialNumber(@Nullable String currentNumber, @NonNull String docType) {
        if (currentNumber == null || currentNumber.trim().isEmpty()) return true;
        // G1-01: لا يُعتمد الرقم إلا إذا طابق الصيغة الرسمية PREFIX-YYYY-NNNN (وليس مجرد البادئة)
        String expectedPrefix = resolvePrefix(docType);
        return !currentNumber.trim().matches("^" + java.util.regex.Pattern.quote(expectedPrefix) + "-\\d{4}-\\d{4,}$");
    }

    // =========================================================================
    // 2. محرك القيد المزدوج (التحقق من التوازن + الحفظ + التصعيد الهرمي للأرصدة)
    // =========================================================================

    public JournalEntry postJournalEntrySync(@NonNull JournalEntry entry,
                                             @NonNull List<JournalEntryLine> lines) {
        if (lines.size() < 2) {
            throw new IllegalStateException(appContext.getString(R.string.err_empty_journal_lines));
        }

        double sumDebit = 0.0;
        double sumCredit = 0.0;
        List<JournalEntryLine> validLines = new ArrayList<>();

        for (JournalEntryLine line : lines) {
            if (line == null) continue;
            double d = round2(Math.max(0.0, line.debit));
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

        long now = System.currentTimeMillis();
        if (entry.entryDate <= 0) entry.entryDate = now;
        entry.fiscalYear = extractFiscalYear(entry.entryDate);
        if (entry.entryNumber == null || entry.entryNumber.trim().isEmpty()) {
            entry.entryNumber = nextDocumentNumberSync("JOURNAL", entry.entryDate);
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
        }

        return entry;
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
        JournalEntry original = journalDao.getEntryByIdSync(entryId);
        if (original == null) {
            throw new IllegalStateException(appContext.getString(R.string.err_entry_not_found));
        }
        if ("REVERSED".equals(original.status)) {
            throw new IllegalStateException(appContext.getString(R.string.err_already_reversed));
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
        journalDao.updateEntry(original);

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
        long invDate = now; // اعتماد لحظة الترحيل الفعلية لظهور الفاتورة في اليوم والوردية وكشف الحساب
        if (needsOfficialNumber(header.invoiceNumber, InvoiceType.SALES.name())) {
            header.invoiceNumber = nextDocumentNumberSync(InvoiceType.SALES.name(), invDate);
        }

        double subTotal = 0.0;
        for (InvoiceDetailItem it : effectiveItems) {
            subTotal += it.total;
        }
        subTotal = round2(subTotal);
        double discount = round2(Math.max(0.0, header.discountAmount));
        double tax = round2(Math.max(0.0, header.taxAmount));
        double netAmount = round2(subTotal - discount + tax);

        // للعميل النقدي بدون شريك مسجل، يُعتبر السداد مساوياً لصافي الفاتورة دائماً للحفاظ على التوازن
        boolean hasPartner = header.partnerId != null && !header.partnerId.trim().isEmpty();
        double effectivePaidLocal = round2(Math.max(0.0, paidAmountLocal));
        if (!hasPartner) {
            effectivePaidLocal = netAmount;
        }

        String resolvedBoxId = resolveBoxIdSync(boxId != null ? boxId : header.boxId);
        double boxRate = resolveBoxRateSync(resolvedBoxId);
        double effectiveRate = (exchangeRate > 0 && Math.abs(exchangeRate - 1.0) > 0.0001) ? exchangeRate : boxRate;
        double effectiveForeign = (!hasPartner)
                ? round2(effectivePaidLocal / effectiveRate)
                : (foreignAmount > 0 ? round2(foreignAmount) : round2(effectivePaidLocal / effectiveRate));

        header.type = InvoiceType.SALES.name();
        header.status = InvoiceStatus.POSTED.name();
        header.date = invDate;
        header.boxId = resolvedBoxId;
        header.exchangeRate = effectiveRate;
        header.totalAmount = subTotal;
        header.netAmount = netAmount;
        header.paidAmount = effectivePaidLocal;
        header.remainingAmount = round2(netAmount - effectivePaidLocal);
        header.receivedAmount = effectiveForeign;
        header.localEquivalent = effectivePaidLocal;
        header.userId = resolveValidUserIdSync(header.userId);
        header.updatedAt = now;
        header.isSynced = false;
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
            invoiceLines.add(new JournalEntryLine(cashAccId, null, invDesc, netAmount, 0.0));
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

        // 4. تحديث رصيد العميل وسند القبض والصندوق
        if (hasPartner) {
            partnerDao.increaseBalance(header.partnerId, netAmount);
            if (effectivePaidLocal > 0.0) {
                Voucher v = buildInvoiceVoucher("RECEIPT", header, resolvedBoxId, effectivePaidLocal,
                        effectiveForeign, effectiveRate, currencySymbol,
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
                    effectiveForeign, effectiveRate, currencySymbol,
                    appContext.getString(R.string.voucher_desc_sales_payment, header.invoiceNumber)
                            + (note != null && !note.trim().isEmpty() ? " - " + note.trim() : ""),
                    invDate);
            v.voucherNumber = nextDocumentNumberSync("RECEIPT", invDate);
            voucherDao.insert(v);
        }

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
        long invDate = now; // اعتماد لحظة الترحيل الفعلية لظهور الفاتورة في اليوم والوردية وكشف الحساب
        if (needsOfficialNumber(header.invoiceNumber, InvoiceType.PURCHASE.name())) {
            header.invoiceNumber = nextDocumentNumberSync(InvoiceType.PURCHASE.name(), invDate);
        }

        double subTotal = 0.0;
        for (InvoiceDetailItem it : effectiveItems) {
            subTotal += it.total;
        }
        subTotal = round2(subTotal);
        double discount = round2(Math.max(0.0, header.discountAmount));
        double tax = round2(Math.max(0.0, header.taxAmount));
        double inventoryCostNet = round2(Math.max(0.0, subTotal - discount));
        double netAmount = round2(inventoryCostNet + tax);

        boolean hasSupplier = header.partnerId != null && !header.partnerId.trim().isEmpty();
        double effectivePaidLocal = round2(Math.max(0.0, paidAmountLocal));
        if (!hasSupplier) {
            effectivePaidLocal = netAmount;
        }

        String resolvedBoxId = resolveBoxIdSync(boxId != null ? boxId : header.boxId);
        double boxRate = resolveBoxRateSync(resolvedBoxId);
        double effectiveRate = (exchangeRate > 0 && Math.abs(exchangeRate - 1.0) > 0.0001) ? exchangeRate : boxRate;
        double effectiveForeign = (!hasSupplier)
                ? round2(effectivePaidLocal / effectiveRate)
                : (foreignAmount > 0 ? round2(foreignAmount) : round2(effectivePaidLocal / effectiveRate));

        header.type = InvoiceType.PURCHASE.name();
        header.status = InvoiceStatus.POSTED.name();
        header.date = invDate;
        header.boxId = resolvedBoxId;
        header.exchangeRate = effectiveRate;
        header.totalAmount = subTotal;
        header.netAmount = netAmount;
        header.paidAmount = effectivePaidLocal;
        header.remainingAmount = round2(netAmount - effectivePaidLocal);
        header.receivedAmount = effectiveForeign;
        header.localEquivalent = effectivePaidLocal;
        header.userId = resolveValidUserIdSync(header.userId);
        header.updatedAt = now;
        header.isSynced = false;
        invoiceDao.updateHeader(header);

        // 1. زيادة المخزون + تحديث متوسط التكلفة المرجح (WAC) + تسجيل كارت الصنف
        String defaultStoreId = resolveDefaultStoreIdSync();
        String stockNote = appContext.getString(R.string.stock_move_purchase, header.invoiceNumber);

        for (InvoiceDetailItem item : effectiveItems) {
            Product product = productDao.getProductByIdSync(item.productId);
            if (product != null && "SERVICE".equals(product.type)) {
                continue;
            }
            String storeId = resolveItemStoreId(item.storeId, product != null ? product.defaultStoreId : null, defaultStoreId);
            double factor = resolveFactorSync(item);
            double baseQty = UnitConversionHelper.toBaseQuantity(item.quantity, factor);
            double baseUnitPurchaseCost = baseQty > 0.0
                    ? round4(item.total / baseQty)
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
            purLines.add(new JournalEntryLine(cashAccId, null, purDesc, 0.0, netAmount));
        }

        JournalEntry purEntry = new JournalEntry();
        purEntry.entryDate = invDate;
        purEntry.referenceType = InvoiceType.PURCHASE.name();
        purEntry.referenceId = header.id;
        purEntry.description = purDesc;
        purEntry.userId = header.userId;
        postJournalEntrySync(purEntry, purLines);

        // 3. تحديث رصيد المورد وسند الصرف والصندوق
        if (hasSupplier) {
            partnerDao.increaseBalance(header.partnerId, netAmount);
            if (effectivePaidLocal > 0.0) {
                Voucher v = buildInvoiceVoucher("PAYMENT", header, resolvedBoxId, effectivePaidLocal,
                        effectiveForeign, effectiveRate, currencySymbol,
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
                    effectiveForeign, effectiveRate, currencySymbol,
                    appContext.getString(R.string.voucher_desc_purchase_payment, header.invoiceNumber)
                            + (note != null && !note.trim().isEmpty() ? " - " + note.trim() : ""),
                    invDate);
            v.voucherNumber = nextDocumentNumberSync("PAYMENT", invDate);
            voucherDao.insert(v);
        }

        logAuditSync(header.userId, userName, "POST_PURCHASE", header.invoiceNumber + " (" + netAmount + ")");
        return header;
    }

    // =========================================================================
    // 6. مرتجع المبيعات ومرتجع المشتريات
    // =========================================================================

    public InvoiceHeader postSalesReturnSync(@NonNull InvoiceHeader header,
                                             @Nullable List<InvoiceDetailItem> items,
                                             boolean isCashRefund,
                                             @Nullable String boxId,
                                             @Nullable String userName) {
        if (InvoiceStatus.POSTED.name().equals(header.status)) {
            throw new IllegalStateException(appContext.getString(R.string.err_invoice_already_posted));
        }
        List<InvoiceDetailItem> effectiveItems = (items != null && !items.isEmpty())
                ? items : invoiceDao.getInvoiceDetailsSync(header.id);
        if (effectiveItems == null || effectiveItems.isEmpty()) {
            throw new IllegalStateException(appContext.getString(R.string.err_empty_invoice_items));
        }

        long now = System.currentTimeMillis();
        long invDate = now; // اعتماد لحظة الترحيل الفعلية لظهور الفاتورة في اليوم والوردية وكشف الحساب
        if (needsOfficialNumber(header.invoiceNumber, InvoiceType.SALES_RETURN.name())) {
            header.invoiceNumber = nextDocumentNumberSync(InvoiceType.SALES_RETURN.name(), invDate);
        }

        double subTotal = 0.0;
        for (InvoiceDetailItem it : effectiveItems) subTotal += it.total;
        subTotal = round2(subTotal);
        double discount = round2(Math.max(0.0, header.discountAmount));
        double tax = round2(Math.max(0.0, header.taxAmount));
        double returnNet = round2(Math.max(0.0, subTotal - discount));
        double grandNet = round2(returnNet + tax);

        String resolvedBoxId = resolveBoxIdSync(boxId != null ? boxId : header.boxId);
        header.type = InvoiceType.SALES_RETURN.name();
        header.status = InvoiceStatus.POSTED.name();
        header.date = invDate;
        header.totalAmount = subTotal;
        header.netAmount = grandNet;
        header.paidAmount = isCashRefund ? grandNet : 0.0;
        header.remainingAmount = isCashRefund ? 0.0 : grandNet;
        header.userId = resolveValidUserIdSync(header.userId);
        header.updatedAt = now;
        header.isSynced = false;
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
            double baseUnitCost = product != null ? product.costPrice : 0.0;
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

        boolean hasPartner = header.partnerId != null && !header.partnerId.trim().isEmpty();
        if (isCashRefund || !hasPartner) {
            String cashAccId = resolveBoxAccountIdSync(resolvedBoxId);
            lines.add(new JournalEntryLine(cashAccId, header.partnerId, desc, 0.0, grandNet));
            if (resolvedBoxId != null) boxDao.updateBoxBalance(resolvedBoxId, -round2(grandNet / resolveBoxRateSync(resolvedBoxId)));
        } else {
            String custAccId = resolvePartnerAccountIdSync(header.partnerId, AccountConstants.CODE_CUSTOMERS);
            lines.add(new JournalEntryLine(custAccId, header.partnerId, desc, 0.0, grandNet));
            partnerDao.decreaseBalance(header.partnerId, grandNet);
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

        logAuditSync(header.userId, userName, "POST_SALES_RETURN", header.invoiceNumber + " (" + grandNet + ")");
        return header;
    }

    public InvoiceHeader postPurchaseReturnSync(@NonNull InvoiceHeader header,
                                                @Nullable List<InvoiceDetailItem> items,
                                                boolean isCashRefund,
                                                @Nullable String boxId,
                                                @Nullable String userName) {
        if (InvoiceStatus.POSTED.name().equals(header.status)) {
            throw new IllegalStateException(appContext.getString(R.string.err_invoice_already_posted));
        }
        List<InvoiceDetailItem> effectiveItems = (items != null && !items.isEmpty())
                ? items : invoiceDao.getInvoiceDetailsSync(header.id);
        if (effectiveItems == null || effectiveItems.isEmpty()) {
            throw new IllegalStateException(appContext.getString(R.string.err_empty_invoice_items));
        }

        long now = System.currentTimeMillis();
        long invDate = now; // اعتماد لحظة الترحيل الفعلية لظهور الفاتورة في اليوم والوردية وكشف الحساب
        if (needsOfficialNumber(header.invoiceNumber, InvoiceType.PURCHASE_RETURN.name())) {
            header.invoiceNumber = nextDocumentNumberSync(InvoiceType.PURCHASE_RETURN.name(), invDate);
        }

        double subTotal = 0.0;
        for (InvoiceDetailItem it : effectiveItems) subTotal += it.total;
        subTotal = round2(subTotal);
        double discount = round2(Math.max(0.0, header.discountAmount));
        double tax = round2(Math.max(0.0, header.taxAmount));
        double returnNet = round2(Math.max(0.0, subTotal - discount));
        double grandNet = round2(returnNet + tax);

        String resolvedBoxId = resolveBoxIdSync(boxId != null ? boxId : header.boxId);
        header.type = InvoiceType.PURCHASE_RETURN.name();
        header.status = InvoiceStatus.POSTED.name();
        header.date = invDate;
        header.totalAmount = subTotal;
        header.netAmount = grandNet;
        header.paidAmount = isCashRefund ? grandNet : 0.0;
        header.remainingAmount = isCashRefund ? 0.0 : grandNet;
        header.userId = resolveValidUserIdSync(header.userId);
        header.updatedAt = now;
        header.isSynced = false;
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
            double newBal = adjustStockBalanceSync(item.productId, storeId, -baseQty, now);
            recordStockMovementSync(item.productId, storeId, "PURCHASE_RETURN", 0.0, baseQty, baseUnitCost,
                    newBal, InvoiceType.PURCHASE_RETURN.name(), header.id,
                    buildStockUnitNote(stockNote, item, factor), header.userId, invDate);
        }

        String invAccId = requireSystemAccountId(AccountConstants.CODE_INVENTORY);
        String vatAccId = getOptionalAccountId(AccountConstants.CODE_VAT_OUTPUT, invAccId);
        String desc = appContext.getString(R.string.journal_desc_purchase_return, header.invoiceNumber);

        List<JournalEntryLine> lines = new ArrayList<>();
        boolean hasSupplier = header.partnerId != null && !header.partnerId.trim().isEmpty();
        if (isCashRefund || !hasSupplier) {
            String cashAccId = resolveBoxAccountIdSync(resolvedBoxId);
            lines.add(new JournalEntryLine(cashAccId, header.partnerId, desc, grandNet, 0.0));
            if (resolvedBoxId != null) boxDao.updateBoxBalance(resolvedBoxId, round2(grandNet / resolveBoxRateSync(resolvedBoxId)));
        } else {
            String supAccId = resolvePartnerAccountIdSync(header.partnerId, AccountConstants.CODE_SUPPLIERS);
            lines.add(new JournalEntryLine(supAccId, header.partnerId, desc, grandNet, 0.0));
            partnerDao.decreaseBalance(header.partnerId, grandNet);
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

        logAuditSync(header.userId, userName, "POST_PURCHASE_RETURN", header.invoiceNumber + " (" + grandNet + ")");
        return header;
    }

    // =========================================================================
    // 7. ترحيل سند القبض / سند الصرف (تحديث الصندوق + الشريك + القيد المزدوج)
    // =========================================================================

    public Voucher postVoucherSync(@NonNull Voucher voucher, @Nullable String userName) {
        long now = System.currentTimeMillis();
        long vDate = voucher.date != null ? voucher.date : now;
        String type = "PAYMENT".equals(voucher.type) ? "PAYMENT" : "RECEIPT";
        voucher.type = type;
        voucher.date = vDate;
        voucher.amount = round2(voucher.amount);
        if (voucher.exchangeRate <= 0) voucher.exchangeRate = 1.0;

        if (needsOfficialNumber(voucher.voucherNumber, type)) {
            voucher.voucherNumber = nextDocumentNumberSync(type, vDate);
        }

        String resolvedBoxId = resolveBoxIdSync(voucher.boxId);
        voucher.boxId = resolvedBoxId;
        voucher.userId = resolveValidUserIdSync(voucher.userId);
        voucher.updatedAt = now;
        voucherDao.insert(voucher);

        double boxAmount = voucher.currencyAmount > 0 ? round2(voucher.currencyAmount) : voucher.amount;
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
            if (isSupplier) {
                // المورد: سند الصرف يُنقص دينه، وسند القبض (استرداد) يزيده
                if (isReceipt) partnerDao.increaseBalance(voucher.partnerId, voucher.amount);
                else partnerDao.decreaseBalance(voucher.partnerId, voucher.amount);
            } else {
                // العميل: سند القبض يُنقص دينه، وسند الصرف (استرداد) يزيده
                if (isReceipt) partnerDao.decreaseBalance(voucher.partnerId, voucher.amount);
                else partnerDao.increaseBalance(voucher.partnerId, voucher.amount);
            }
            counterpartAccountId = resolvePartnerAccountIdSync(voucher.partnerId,
                    isSupplier ? AccountConstants.CODE_SUPPLIERS : AccountConstants.CODE_CUSTOMERS);
        } else if (voucher.accountId != null && !voucher.accountId.trim().isEmpty()) {
            counterpartAccountId = voucher.accountId;
        }

        // 3. توليد القيد المزدوج للسند
        if (counterpartAccountId != null && voucher.amount > 0.0) {
            String boxAccountId = resolveBoxAccountIdSync(resolvedBoxId);
            String desc = (voucher.description != null && !voucher.description.trim().isEmpty())
                    ? voucher.description.trim()
                    : appContext.getString(isReceipt ? R.string.journal_desc_receipt_voucher : R.string.journal_desc_payment_voucher, voucher.voucherNumber);

            List<JournalEntryLine> lines = new ArrayList<>();
            if (isReceipt) {
                lines.add(new JournalEntryLine(boxAccountId, voucher.partnerId, desc, voucher.amount, 0.0));
                lines.add(new JournalEntryLine(counterpartAccountId, voucher.partnerId, desc, 0.0, voucher.amount));
            } else {
                lines.add(new JournalEntryLine(counterpartAccountId, voucher.partnerId, desc, voucher.amount, 0.0));
                lines.add(new JournalEntryLine(boxAccountId, voucher.partnerId, desc, 0.0, voucher.amount));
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

        double fromRate = 1.0;
        if (fromBox.currencyId != null) {
            Currency c = db.currencyDao().getCurrencyByIdSync(fromBox.currencyId);
            if (c != null && c.exchangeRate > 0) fromRate = c.exchangeRate;
        }
        double toRate = 1.0;
        if (toBox.currencyId != null) {
            Currency c = db.currencyDao().getCurrencyByIdSync(toBox.currencyId);
            if (c != null && c.exchangeRate > 0) toRate = c.exchangeRate;
        }

        double localEquivalent = round2(cleanAmount * fromRate);
        double toBoxAmount = (Math.abs(fromRate - toRate) < 0.0001)
                ? cleanAmount
                : round2(localEquivalent / toRate);

        long now = System.currentTimeMillis();
        String transferNumber = nextDocumentNumberSync("TRANSFER", now);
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
        lines.add(new JournalEntryLine(toAccId, null, fullDesc, localEquivalent, 0.0));
        lines.add(new JournalEntryLine(fromAccId, null, fullDesc, 0.0, localEquivalent));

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

    public void postAccountOpeningBalanceSync(@NonNull Account account,
                                              double openingAmount,
                                              @Nullable String userId) {
        double absVal = round2(Math.abs(openingAmount));
        if (absVal < 0.01) return;
        Account capAcc = accountDao.getAccountByCodeSync(AccountConstants.CODE_CAPITAL);
        boolean isCreditNature = AccountNature.CREDIT.name().equals(account.nature);
        if (capAcc == null || capAcc.id.equals(account.id)) {
            applyBalanceHierarchySync(account.id,
                    isCreditNature ? 0.0 : openingAmount,
                    isCreditNature ? openingAmount : 0.0);
            return;
        }
        boolean creditTarget = (isCreditNature && openingAmount > 0.0) || (!isCreditNature && openingAmount < 0.0);
        String desc = appContext.getString(R.string.opening_balance_row) + " - " + account.name;
        List<JournalEntryLine> lines = new ArrayList<>();
        if (creditTarget) {
            lines.add(new JournalEntryLine(capAcc.id, null, desc, absVal, 0.0));
            lines.add(new JournalEntryLine(account.id, null, desc, 0.0, absVal));
        } else {
            lines.add(new JournalEntryLine(account.id, null, desc, absVal, 0.0));
            lines.add(new JournalEntryLine(capAcc.id, null, desc, 0.0, absVal));
        }
        JournalEntry entry = new JournalEntry();
        entry.entryDate = System.currentTimeMillis();
        entry.referenceType = "OPENING";
        entry.referenceId = account.id;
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
        String closingNumber = nextDocumentNumberSync("SHIFT_CLOSE", now);
        String validUserId = resolveValidUserIdSync(userId);
        double cleanExpected = round2(expectedBalance);
        double cleanActual = round2(actualCounted);
        double variance = round2(cleanActual - cleanExpected);

        double boxRate = 1.0;
        if (box.currencyId != null) {
            Currency c = db.currencyDao().getCurrencyByIdSync(box.currencyId);
            if (c != null && c.exchangeRate > 0) boxRate = c.exchangeRate;
        }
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
                lines.add(new JournalEntryLine(boxAccId, null, desc, 0.0, localVarianceAbs));
            } else {
                String surplusAccId = ensureSystemLeafAccountSync(
                        AccountConstants.CODE_CASH_SURPLUS,
                        appContext.getString(R.string.acc_cash_surplus),
                        "42", AccountConstants.CODE_REVENUE,
                        com.hpp.accountantpro.data.enums.AccountType.REVENUE.name(),
                        AccountNature.CREDIT.name());
                lines.add(new JournalEntryLine(boxAccId, null, desc, localVarianceAbs, 0.0));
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
        String auditNumber = nextDocumentNumberSync("STOCK_AUDIT", now);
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
        if (existing != null) return existing.id;

        Account parent = preferredParentCode != null ? accountDao.getAccountByCodeSync(preferredParentCode) : null;
        if (parent == null) {
            parent = accountDao.getAccountByCodeSync(fallbackRootCode);
        }
        String parentId = parent != null ? parent.id : null;
        int level = parent != null ? (parent.level + 1) : 2;

        Account created = new Account(name, code, accountType, accountNature, level, true, parentId);
        accountDao.insert(created);
        return created.id;
    }

    // =========================================================================
    // أدوات داخلية مساعدة
    // =========================================================================

    private double adjustStockBalanceSync(String productId, String storeId, double deltaQty, long timestamp) {
        StockBalance sb = stockDao.getStockBalanceSync(productId, storeId);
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
        List<Store> stores = storeDao.getAllStoresSync();
        if (stores != null && !stores.isEmpty()) {
            return stores.get(0).id;
        }
        Store s = new Store();
        s.name = appContext.getString(R.string.seed_main_store_name);
        s.location = appContext.getString(R.string.seed_main_store_location);
        storeDao.insert(s);
        return s.id;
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
        if (boxId != null && !boxId.trim().isEmpty() && boxDao.getBoxByIdSync(boxId) != null) {
            return boxId;
        }
        List<Box> boxes = boxDao.getAllBoxesSync();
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
        return requireSystemAccountId(fallbackParentCode);
    }

    private String requireSystemAccountId(@NonNull String code) {
        Account acc = accountDao.getAccountByCodeSync(code);
        if (acc == null) {
            throw new IllegalStateException(appContext.getString(R.string.err_missing_system_account, code));
        }
        return acc.id;
    }

    private String getOptionalAccountId(@NonNull String code, @NonNull String fallbackAccountId) {
        Account acc = accountDao.getAccountByCodeSync(code);
        return acc != null ? acc.id : fallbackAccountId;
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
        db.runInTransaction(() -> {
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

            // 2. إعادة بناء أرصدة دليل الحسابات هرمياً من قيود اليومية (journal_entry_lines)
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

            // 4. إعادة احتساب أرصدة الصناديق (السندات + المرتجعات النقدية + التحويلات + تسويات الوردية)
            List<Box> allBoxes = boxDao.getAllBoxesSync();
            if (allBoxes != null && !allBoxes.isEmpty()) {
                java.util.Map<String, Double> boxBalances = new java.util.HashMap<>();
                java.util.Map<String, Double> boxRates = new java.util.HashMap<>();
                java.util.Map<String, String> boxAccountIds = new java.util.HashMap<>();

                for (Box b : allBoxes) {
                    boxBalances.put(b.id, 0.0);
                    boxRates.put(b.id, resolveBoxRateSync(b.id));
                    boxAccountIds.put(b.id, resolveBoxAccountIdSync(b.id));
                }

                boolean hasBoxActivity = false;

                List<Voucher> vouchers = voucherDao.getAllActiveVouchersSync();
                if (vouchers != null && !vouchers.isEmpty()) {
                    hasBoxActivity = true;
                    for (Voucher v : vouchers) {
                        if (v.boxId == null || !boxBalances.containsKey(v.boxId)) continue;
                        double amt = v.currencyAmount > 0.0 ? round2(v.currencyAmount) : round2(v.amount);
                        double signed = "PAYMENT".equals(v.type) ? -amt : amt;
                        boxBalances.put(v.boxId, boxBalances.get(v.boxId) + signed);
                    }
                }

                List<InvoiceHeader> cashReturns = invoiceDao.getPostedCashReturnsSync();
                if (cashReturns != null && !cashReturns.isEmpty()) {
                    hasBoxActivity = true;
                    for (InvoiceHeader h : cashReturns) {
                        if (h.boxId == null || !boxBalances.containsKey(h.boxId)) continue;
                        double rate = boxRates.get(h.boxId) != null ? boxRates.get(h.boxId) : 1.0;
                        double foreignVal = round2(h.paidAmount / rate);
                        double signed = InvoiceType.SALES_RETURN.name().equals(h.type) ? -foreignVal : foreignVal;
                        boxBalances.put(h.boxId, boxBalances.get(h.boxId) + signed);
                    }
                }

                List<JournalEntry> transfers = journalDao.getEntriesByReferenceTypeSync("TRANSFER");
                if (transfers != null && !transfers.isEmpty()) {
                    hasBoxActivity = true;
                    for (JournalEntry tr : transfers) {
                        if (tr.referenceId == null || !tr.referenceId.contains("->")) continue;
                        String[] parts = tr.referenceId.split("->");
                        if (parts.length != 2) continue;
                        String fromId = parts[0].trim();
                        String toId = parts[1].trim();
                        double localVal = round2(tr.totalDebit);
                        if (boxBalances.containsKey(fromId)) {
                            double rFrom = boxRates.get(fromId) != null ? boxRates.get(fromId) : 1.0;
                            boxBalances.put(fromId, boxBalances.get(fromId) - round2(localVal / rFrom));
                        }
                        if (boxBalances.containsKey(toId)) {
                            double rTo = boxRates.get(toId) != null ? boxRates.get(toId) : 1.0;
                            boxBalances.put(toId, boxBalances.get(toId) + round2(localVal / rTo));
                        }
                    }
                }

                List<JournalEntry> shiftCloses = journalDao.getEntriesByReferenceTypeSync("SHIFT_CLOSE");
                if (shiftCloses != null && !shiftCloses.isEmpty()) {
                    hasBoxActivity = true;
                    for (JournalEntry sc : shiftCloses) {
                        if (sc.referenceId == null || !boxBalances.containsKey(sc.referenceId)) continue;
                        String bId = sc.referenceId;
                        String bAccId = boxAccountIds.get(bId);
                        double rate = boxRates.get(bId) != null ? boxRates.get(bId) : 1.0;
                        List<JournalEntryLine> lines = journalDao.getLinesByEntryIdSync(sc.id);
                        if (lines != null) {
                            for (JournalEntryLine l : lines) {
                                if (bAccId != null && bAccId.equals(l.accountId)) {
                                    double localDelta = l.debit - l.credit;
                                    boxBalances.put(bId, boxBalances.get(bId) + round2(localDelta / rate));
                                }
                            }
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
}
