#!/usr/bin/env python3
# -*- coding: utf-8 -*-
import argparse
import datetime
import re
import shutil
import sys
from pathlib import Path
from xml.sax.saxutils import escape as xml_escape


# ---------------------------------------------------------------------------
# أدوات التحليل اللغوي الآمن لملفات Java (تتجاهل التعليقات والسلاسل النصية)
# ---------------------------------------------------------------------------

def skip_non_code(text: str, i: int) -> int:
    n = len(text)
    ch = text[i]
    if ch == "/" and i + 1 < n and text[i + 1] == "/":
        nl = text.find("\n", i + 2)
        return n if nl == -1 else nl + 1
    if ch == "/" and i + 1 < n and text[i + 1] == "*":
        end = text.find("*/", i + 2)
        return n if end == -1 else end + 2
    if ch == '"':
        i += 1
        while i < n:
            if text[i] == "\\":
                i += 2
                continue
            if text[i] == '"':
                return i + 1
            i += 1
        return n
    if ch == "'":
        i += 1
        while i < n:
            if text[i] == "\\":
                i += 2
                continue
            if text[i] == "'":
                return i + 1
            i += 1
        return n
    return -1


def find_matching_brace(text: str, open_idx: int) -> int:
    n = len(text)
    depth = 0
    i = open_idx
    while i < n:
        nxt = skip_non_code(text, i)
        if nxt != -1:
            i = nxt
            continue
        if text[i] == "{":
            depth += 1
        elif text[i] == "}":
            depth -= 1
            if depth == 0:
                return i
        i += 1
    return -1


def find_top_level_type_close(text: str, type_name: str) -> int:
    pattern = re.compile(rf"\b(?:class|interface)\s+{re.escape(type_name)}\b")
    n = len(text)
    i = 0
    while i < n:
        nxt = skip_non_code(text, i)
        if nxt != -1:
            i = nxt
            continue
        m = pattern.match(text, i)
        if m:
            brace_idx = text.find("{", m.end())
            if brace_idx != -1:
                return find_matching_brace(text, brace_idx)
        i += 1
    return -1


def extract_method(text: str, sig_regex: str):
    pattern = re.compile(sig_regex)
    n = len(text)
    i = 0
    while i < n:
        nxt = skip_non_code(text, i)
        if nxt != -1:
            i = nxt
            continue
        m = pattern.match(text, i)
        if m:
            brace_idx = text.find("{", m.end() - 1)
            semi_idx = text.find(";", m.end() - 1)
            if brace_idx != -1 and (semi_idx == -1 or brace_idx < semi_idx):
                end_idx = find_matching_brace(text, brace_idx)
                if end_idx != -1:
                    line_start = text.rfind("\n", 0, m.start()) + 1
                    return (line_start, end_idx + 1, brace_idx, text[line_start : end_idx + 1])
        i += 1
    return None


def ensure_imports(text: str, imports_list):
    added = []
    for imp in dict.fromkeys(imports_list):
        if imp.endswith(".Consumer") and re.search(
            r"^\s*import\s+(?:[\w.]+\.)?Consumer\s*;", text, flags=re.MULTILINE
        ):
            continue
        if not re.search(rf"^\s*import\s+{re.escape(imp)}\s*;", text, flags=re.MULTILINE):
            added.append(f"import {imp};")
    if not added:
        return text, []
    block = "\n".join(added)
    matches = list(re.finditer(r"^\s*import\s+[^;]+;\s*$", text, flags=re.MULTILINE))
    if matches:
        pos = matches[-1].end()
        return text[:pos] + "\n" + block + text[pos:], added
    pkg_m = re.search(r"^\s*package\s+[^;]+;\s*$", text, flags=re.MULTILINE)
    if pkg_m:
        pos = pkg_m.end()
        return text[:pos] + "\n\n" + block + "\n" + text[pos:], added
    return block + "\n\n" + text, added


class BackupWriter:
    def __init__(self, root: Path, dry_run: bool):
        self.root = root
        self.dry_run = dry_run
        ts = datetime.datetime.now().strftime("%Y%m%d_%H%M%S")
        self.backup_dir = root / f".backup_full_multi_payment_{ts}"
        self.created_dir = False

    def write(self, path: Path, content: str, is_new: bool = False):
        rel = path.relative_to(self.root)
        if self.dry_run:
            print(f"[DRY-RUN {'CREATE' if is_new else 'UPDATE'}] {rel}")
            return
        if path.exists():
            if not self.created_dir:
                self.backup_dir.mkdir(parents=True, exist_ok=True)
                self.created_dir = True
            dst = self.backup_dir / rel
            dst.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(path, dst)
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content, encoding="utf-8")
        print(f"[{'CREATED' if is_new else 'UPDATED'}] {rel}")


# ---------------------------------------------------------------------------
# محتويات الملفات الجديدة والمقاطع المحقونة
# ---------------------------------------------------------------------------

PAYMENT_LEG_JAVA = """package com.hpp.accountantpro.ui.sales;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.io.Serializable;

public class PaymentLeg implements Serializable {
    private static final long serialVersionUID = 1L;

    @NonNull public String boxId;
    public double foreignAmount;
    public double exchangeRate;
    @Nullable public String currencySymbol;
    public double localEquivalent;

    public PaymentLeg(@NonNull String boxId,
                      double foreignAmount,
                      double exchangeRate,
                      @Nullable String currencySymbol) {
        this.boxId = boxId;
        this.foreignAmount = foreignAmount;
        this.exchangeRate = (Double.isFinite(exchangeRate) && exchangeRate > 0.0) ? exchangeRate : 1.0;
        this.currencySymbol = currencySymbol;
        this.localEquivalent = Math.round(foreignAmount * this.exchangeRate * 100.0) / 100.0;
    }
}
"""

NORMALIZE_HELPERS_JAVA = """
    // =========================================================================
    // 5.ب الدفع المتعدد (توزيع الفاتورة على عدة صناديق وعملات)
    // =========================================================================

    private static final class NormalizedLeg {
        String boxId;
        String boxAccountId;
        Currency boxCurrency;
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
                if (raw == null || !Double.isFinite(raw.foreignAmount) || raw.foreignAmount <= 0.0) continue;
                String bId = resolveBoxIdSync(raw.boxId);
                if (bId == null) {
                    throw new IllegalStateException(appContext.getString(R.string.err_select_box));
                }
                Currency boxCur = resolveBoxCurrencySync(bId);
                boolean isBase = (boxCur == null || boxCur.isBaseCurrency);
                double boxRate = (!isBase && boxCur.exchangeRate > 0.0) ? boxCur.exchangeRate : 1.0;

                boolean sameCur = isSameCurrencyAsBox(raw.currencySymbol, raw.exchangeRate, boxCur, boxRate);
                double effectiveRate = isBase
                        ? 1.0
                        : ((Double.isFinite(raw.exchangeRate) && raw.exchangeRate > 0.0 && sameCur)
                        ? raw.exchangeRate : boxRate);
                double foreign = round2(raw.foreignAmount);
                double local = round2(foreign * effectiveRate);
                if (local <= 0.0) continue;

                NormalizedLeg nl = new NormalizedLeg();
                nl.boxId = bId;
                nl.boxAccountId = resolveBoxAccountIdSync(bId);
                nl.boxCurrency = boxCur;
                nl.currencySymbol = (boxCur != null && boxCur.symbol != null && !boxCur.symbol.trim().isEmpty())
                        ? boxCur.symbol.trim()
                        : (boxCur != null && boxCur.code != null && !boxCur.code.trim().isEmpty()
                        ? boxCur.code.trim()
                        : raw.currencySymbol);
                nl.exchangeRate = effectiveRate;
                nl.foreignAmount = foreign;
                nl.localEquivalent = local;
                result.add(nl);
                totalLocal = round2(totalLocal + local);
            }
        }

        if (!hasPartner) {
            if (result.isEmpty() && netAmount > 0.0 && fallbackBoxId != null) {
                String bId = resolveBoxIdSync(fallbackBoxId);
                if (bId == null) {
                    throw new IllegalStateException(appContext.getString(R.string.err_select_box));
                }
                Currency boxCur = resolveBoxCurrencySync(bId);
                boolean isBase = (boxCur == null || boxCur.isBaseCurrency);
                double boxRate = (!isBase && boxCur.exchangeRate > 0.0) ? boxCur.exchangeRate : 1.0;
                NormalizedLeg nl = new NormalizedLeg();
                nl.boxId = bId;
                nl.boxAccountId = resolveBoxAccountIdSync(bId);
                nl.boxCurrency = boxCur;
                nl.currencySymbol = (boxCur != null && boxCur.symbol != null && !boxCur.symbol.trim().isEmpty())
                        ? boxCur.symbol.trim()
                        : (boxCur != null && boxCur.code != null && !boxCur.code.trim().isEmpty() ? boxCur.code.trim() : null);
                nl.exchangeRate = boxRate;
                nl.foreignAmount = round2(netAmount / boxRate);
                nl.localEquivalent = netAmount;
                result.add(nl);
                totalLocal = netAmount;
            }
            double diff = round2(netAmount - totalLocal);
            if (Math.abs(diff) > 0.01) {
                throw new IllegalStateException(appContext.getString(R.string.err_cash_must_match_net));
            }
            if (diff != 0.0 && !result.isEmpty()) {
                NormalizedLeg last = result.get(result.size() - 1);
                last.localEquivalent = round2(last.localEquivalent + diff);
            }
        } else {
            if (totalLocal > round2(netAmount + 0.01)) {
                throw new IllegalStateException(appContext.getString(R.string.err_paid_exceeds_net));
            }
            if (totalLocal > netAmount && !result.isEmpty()) {
                double excess = round2(totalLocal - netAmount);
                NormalizedLeg last = result.get(result.size() - 1);
                if (last.localEquivalent > excess) {
                    last.localEquivalent = round2(last.localEquivalent - excess);
                }
            }
        }
        return result;
    }
"""

POST_SALES_MULTI_JAVA = """
    public InvoiceHeader postSalesInvoiceMultiSync(@NonNull InvoiceHeader header,
                                                   @Nullable List<InvoiceDetailItem> items,
                                                   @Nullable List<PaymentLeg> rawLegs,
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
        long invDate = (header.date != null && header.date > 0L) ? header.date : now;
        if (needsOfficialNumber(header.invoiceNumber, InvoiceType.SALES.name())) {
            header.invoiceNumber = nextDocumentNumberSync(InvoiceType.SALES.name(), invDate);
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
        List<NormalizedLeg> legs = normalizePaymentLegsSync(rawLegs, netAmount, hasPartner, header.boxId);

        double totalPaidLocal = 0.0;
        for (NormalizedLeg nl : legs) {
            totalPaidLocal = round2(totalPaidLocal + nl.localEquivalent);
        }
        if (!hasPartner) {
            totalPaidLocal = netAmount;
        }
        double remaining = round2(Math.max(0.0, netAmount - totalPaidLocal));
        if (remaining <= 0.009) remaining = 0.0;

        if (header.currencyId == null || header.currencyId.trim().isEmpty()) {
            Currency baseCurrency = db.currencyDao().getBaseCurrencySync();
            header.currencyId = baseCurrency != null ? baseCurrency.id : null;
        }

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
        header.paidAmount = totalPaidLocal;
        header.remainingAmount = remaining;
        header.receivedAmount = (legs.size() == 1 && firstLeg != null) ? firstLeg.foreignAmount : totalPaidLocal;
        header.localEquivalent = totalPaidLocal;
        header.userId = resolveValidUserIdSync(header.userId);
        header.updatedAt = now;
        header.isSynced = false;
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

        // 2. القيد المزدوج للفاتورة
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
                    tagBoxLine(cashLine, nl.boxCurrency, nl.exchangeRate, nl.foreignAmount);
                    invoiceLines.add(cashLine);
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

        // 4. تحديث رصيد العميل وإصدار سندات القبض (سند لكل صندوق/دفعة)
        String cleanNote = (note != null) ? note.trim() : "";
        String baseVoucherDesc = appContext.getString(R.string.voucher_desc_sales_payment, header.invoiceNumber);
        if (hasPartner) {
            applyPartnerBalanceDeltaSync(header.partnerId, netAmount, 0.0);
            for (int i = 0; i < legs.size(); i++) {
                NormalizedLeg nl = legs.get(i);
                String desc = baseVoucherDesc
                        + (cleanNote.isEmpty() ? "" : " - " + cleanNote)
                        + (legs.size() > 1 ? " " + appContext.getString(R.string.voucher_leg_suffix_fmt, i + 1, legs.size()) : "");
                Voucher v = buildInvoiceVoucher("RECEIPT", header, nl.boxId, nl.localEquivalent,
                        nl.foreignAmount, nl.exchangeRate, nl.currencySymbol, desc, invDate);
                postVoucherSync(v, userName);
            }
        } else {
            for (int i = 0; i < legs.size(); i++) {
                NormalizedLeg nl = legs.get(i);
                boxDao.updateBoxBalance(nl.boxId, nl.foreignAmount);
                String desc = baseVoucherDesc
                        + (cleanNote.isEmpty() ? "" : " - " + cleanNote)
                        + (legs.size() > 1 ? " " + appContext.getString(R.string.voucher_leg_suffix_fmt, i + 1, legs.size()) : "");
                Voucher v = buildInvoiceVoucher("RECEIPT", header, nl.boxId, nl.localEquivalent,
                        nl.foreignAmount, nl.exchangeRate, nl.currencySymbol, desc, invDate);
                v.voucherNumber = nextDocumentNumberSync("RECEIPT", invDate);
                voucherDao.insert(v);
            }
        }

        logAuditSync(header.userId, userName, "POST_SALES",
                header.invoiceNumber + " (" + netAmount + ", legs=" + legs.size() + ")");
        return header;
    }
"""

POST_PURCHASE_MULTI_JAVA = """
    public InvoiceHeader postPurchaseInvoiceMultiSync(@NonNull InvoiceHeader header,
                                                      @Nullable List<InvoiceDetailItem> items,
                                                      @Nullable List<PaymentLeg> rawLegs,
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
        long invDate = (header.date != null && header.date > 0L) ? header.date : now;
        if (needsOfficialNumber(header.invoiceNumber, InvoiceType.PURCHASE.name())) {
            header.invoiceNumber = nextDocumentNumberSync(InvoiceType.PURCHASE.name(), invDate);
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
        List<NormalizedLeg> legs = normalizePaymentLegsSync(rawLegs, netAmount, hasSupplier, header.boxId);

        double totalPaidLocal = 0.0;
        for (NormalizedLeg nl : legs) {
            totalPaidLocal = round2(totalPaidLocal + nl.localEquivalent);
        }
        if (!hasSupplier) {
            totalPaidLocal = netAmount;
        }
        double remaining = round2(Math.max(0.0, netAmount - totalPaidLocal));
        if (remaining <= 0.009) remaining = 0.0;

        if (header.currencyId == null || header.currencyId.trim().isEmpty()) {
            Currency baseCurrency = db.currencyDao().getBaseCurrencySync();
            header.currencyId = baseCurrency != null ? baseCurrency.id : null;
        }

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
        header.paidAmount = totalPaidLocal;
        header.remainingAmount = remaining;
        header.receivedAmount = (legs.size() == 1 && firstLeg != null) ? firstLeg.foreignAmount : totalPaidLocal;
        header.localEquivalent = totalPaidLocal;
        header.userId = resolveValidUserIdSync(header.userId);
        header.updatedAt = now;
        header.isSynced = false;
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
                    tagBoxLine(cashLine, nl.boxCurrency, nl.exchangeRate, nl.foreignAmount);
                    purLines.add(cashLine);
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

        // 3. تحديث رصيد المورد وإصدار سندات الصرف (سند لكل صندوق/دفعة)
        String cleanNote = (note != null) ? note.trim() : "";
        String baseVoucherDesc = appContext.getString(R.string.voucher_desc_purchase_payment, header.invoiceNumber);
        if (hasSupplier) {
            applyPartnerBalanceDeltaSync(header.partnerId, 0.0, netAmount);
            for (int i = 0; i < legs.size(); i++) {
                NormalizedLeg nl = legs.get(i);
                String desc = baseVoucherDesc
                        + (cleanNote.isEmpty() ? "" : " - " + cleanNote)
                        + (legs.size() > 1 ? " " + appContext.getString(R.string.voucher_leg_suffix_fmt, i + 1, legs.size()) : "");
                Voucher v = buildInvoiceVoucher("PAYMENT", header, nl.boxId, nl.localEquivalent,
                        nl.foreignAmount, nl.exchangeRate, nl.currencySymbol, desc, invDate);
                postVoucherSync(v, userName);
            }
        } else {
            for (int i = 0; i < legs.size(); i++) {
                NormalizedLeg nl = legs.get(i);
                boxDao.updateBoxBalance(nl.boxId, -nl.foreignAmount);
                String desc = baseVoucherDesc
                        + (cleanNote.isEmpty() ? "" : " - " + cleanNote)
                        + (legs.size() > 1 ? " " + appContext.getString(R.string.voucher_leg_suffix_fmt, i + 1, legs.size()) : "");
                Voucher v = buildInvoiceVoucher("PAYMENT", header, nl.boxId, nl.localEquivalent,
                        nl.foreignAmount, nl.exchangeRate, nl.currencySymbol, desc, invDate);
                v.voucherNumber = nextDocumentNumberSync("PAYMENT", invDate);
                voucherDao.insert(v);
            }
        }

        logAuditSync(header.userId, userName, "POST_PURCHASE",
                header.invoiceNumber + " (" + netAmount + ", legs=" + legs.size() + ")");
        return header;
    }
"""

APP_REPO_MULTI_JAVA = """
    public void processInvoicePostingMulti(@NonNull String invoiceId,
                                           @Nullable List<PaymentLeg> legs,
                                           @Nullable String note,
                                           @Nullable Runnable onSuccess,
                                           @Nullable Consumer<String> onError) {
        executor.execute(() -> {
            try {
                db.runInTransaction(() -> {
                    InvoiceHeader header = invoiceDao.getInvoiceHeaderByIdSync(invoiceId);
                    if (header == null) {
                        throw new IllegalStateException(app.getString(R.string.err_invoice_not_found));
                    }
                    List<InvoiceDetailItem> items = invoiceDao.getInvoiceDetailsSync(invoiceId);
                    if (InvoiceType.PURCHASE.name().equals(header.type)) {
                        accountingEngine.postPurchaseInvoiceMultiSync(header, items, legs, note, getCurrentUserName());
                    } else {
                        accountingEngine.postSalesInvoiceMultiSync(header, items, legs, note, getCurrentUserName());
                    }
                });
                if (onSuccess != null) onSuccess.run();
            } catch (Exception e) {
                e.printStackTrace();
                if (onError != null) onError.accept(e.getMessage() != null ? e.getMessage() : "Error");
            }
        });
    }
"""

SALES_VM_MULTI_JAVA = """
    public void confirmPostingMulti(@Nullable List<PaymentLeg> legs, @Nullable String note) {
        confirmPostingMulti(null, legs, note);
    }

    public void confirmPostingMulti(@Nullable String targetInvoiceId,
                                    @Nullable List<PaymentLeg> legs,
                                    @Nullable String note) {
        String invId = (targetInvoiceId != null && !targetInvoiceId.trim().isEmpty())
                ? targetInvoiceId.trim()
                : activeInvoiceId.getValue();
        if (invId == null || invId.isEmpty()) return;

        executor.execute(() -> {
            InvoiceHeader header = db.invoiceDao().getInvoiceHeaderByIdSync(invId);
            if (header == null) return;
            boolean isPurchase = InvoiceType.PURCHASE.name().equals(header.type);
            int legCount = legs != null ? legs.size() : 0;

            repository.processInvoicePostingMulti(
                    invId,
                    legs,
                    note != null ? note.trim() : "",
                    () -> {
                        if (legCount > 1) {
                            int fmt = isPurchase ? R.string.msg_purchase_multi_posted_fmt : R.string.msg_multi_payment_posted_fmt;
                            toastMessage.postValue(getApplication().getString(fmt, legCount));
                        } else if (isPurchase) {
                            toastMessage.postValue(getApplication().getString(R.string.msg_purchase_posted));
                        } else if (legCount == 1) {
                            toastMessage.postValue(getApplication().getString(R.string.msg_invoice_posted_with_voucher));
                        } else {
                            toastMessage.postValue(getApplication().getString(R.string.msg_invoice_posted));
                        }
                    },
                    err -> toastMessage.postValue(getApplication().getString(R.string.err_generic, err))
            );
        });
    }
"""

SALES_VM_PRINT_JAVA = """    public void printInvoice(String invoiceId) {
        String targetId = invoiceId != null ? invoiceId : activeInvoiceId.getValue();
        if (targetId == null) return;
        executor.execute(() -> {
            InvoiceHeader header = db.invoiceDao().getInvoiceHeaderByIdSync(targetId);
            List<InvoiceDetailItem> details = db.invoiceDao().getInvoiceDetailsSync(targetId);
            if (header == null || details == null || details.isEmpty()) {
                toastMessage.postValue(getApplication().getString(R.string.msg_wait_or_empty_invoice));
                return;
            }
            String partnerName = null;
            if (header.partnerId != null && !header.partnerId.trim().isEmpty()) {
                Partner partner = db.partnerDao().getPartnerByIdSync(header.partnerId);
                if (partner != null) partnerName = partner.name;
            }
            List<Voucher> vouchers = db.voucherDao().getVouchersByInvoiceIdSync(targetId);
            Map<String, String> boxNames = new HashMap<>();
            List<Box> allBoxes = db.boxDao().getAllBoxesSync();
            if (allBoxes != null) {
                for (Box b : allBoxes) {
                    if (b != null && b.id != null) {
                        boxNames.put(b.id, b.name != null ? b.name : "");
                    }
                }
            }
            ThermalPrinterManager thermal = new ThermalPrinterManager(getApplication());
            if (thermal.isThermalConfigured()) {
                thermal.printInvoiceReceipt(header, details, currentUser, partnerName, vouchers, boxNames,
                        new ThermalPrinterManager.PrintCallback() {
                            @Override public void onSuccess(String message) { toastMessage.postValue(message); }
                            @Override public void onError(String error) { toastMessage.postValue(error); }
                        });
            } else {
                new PdfReportManager(getApplication()).printInvoice(header, details, currentUser, partnerName, vouchers, boxNames);
            }
        });
    }
"""

FRAG_LISTENER_JAVA = """        if (invoiceId != null && !invoiceId.trim().isEmpty()) {
            getParentFragmentManager().setFragmentResultListener(
                    "REQ_MULTI_PAYMENT_" + invoiceId,
                    getViewLifecycleOwner(),
                    (requestKey, bundle) -> {
                        String targetInvId = bundle.getString("invoice_id", invoiceId);
                        if (targetInvId == null || !targetInvId.equals(invoiceId)) return;
                        Object rawObj = bundle.getSerializable("legs");
                        ArrayList<PaymentLeg> legs = new ArrayList<>();
                        if (rawObj instanceof ArrayList<?>) {
                            for (Object obj : (ArrayList<?>) rawObj) {
                                if (obj instanceof PaymentLeg) {
                                    legs.add((PaymentLeg) obj);
                                }
                            }
                        }
                        String note = bundle.getString("note", "");
                        viewModel.setActiveInvoice(invoiceId);
                        viewModel.confirmPostingMulti(invoiceId, legs, note);
                    }
            );
        }
"""

FRAG_SHOW_SHEET_JAVA = """    private void showPaymentBottomSheet() {
        boolean hasPartner = observedPartnerId != null && !observedPartnerId.trim().isEmpty();
        String partnerName = (binding != null && binding.tvCustomerName.getText() != null)
                ? binding.tvCustomerName.getText().toString() : "";

        MultiPaymentBottomSheetFragment sheet = MultiPaymentBottomSheetFragment.newInstance(
                invoiceId,
                currentInvoiceNet,
                isPurchaseInvoice,
                hasPartner,
                partnerName,
                observedPartnerType,
                customerPreviousBalance
        );
        sheet.show(getParentFragmentManager(), "MULTI_PAYMENT_" + invoiceId);
    }
"""

PDF_PRINT_INVOICE_JAVA = """    public void printInvoice(InvoiceHeader header, List<InvoiceDetailItem> details, User user) {
        if (header == null || details == null) return;
        if (Looper.myLooper() == Looper.getMainLooper()) {
            final Context appCtx = context.getApplicationContext() != null ? context.getApplicationContext() : context;
            new Thread(() -> {
                String partnerName = null;
                List<Voucher> vouchers = null;
                Map<String, String> boxNames = new HashMap<>();
                try {
                    AppDatabase db = AppDatabase.getDatabase(appCtx);
                    if (header.partnerId != null && !header.partnerId.trim().isEmpty()) {
                        Partner partner = db.partnerDao().getPartnerByIdSync(header.partnerId);
                        if (partner != null) partnerName = partner.name;
                    }
                    vouchers = db.voucherDao().getVouchersByInvoiceIdSync(header.id);
                    List<Box> boxes = db.boxDao().getAllBoxesSync();
                    if (boxes != null) {
                        for (Box b : boxes) {
                            if (b != null && b.id != null) boxNames.put(b.id, b.name != null ? b.name : "");
                        }
                    }
                } catch (Exception ignored) {}
                printInvoice(header, details, user, partnerName, vouchers, boxNames);
            }).start();
            return;
        }
        String partnerName = null;
        List<Voucher> vouchers = null;
        Map<String, String> boxNames = new HashMap<>();
        try {
            AppDatabase db = AppDatabase.getDatabase(context);
            if (header.partnerId != null && !header.partnerId.trim().isEmpty()) {
                Partner partner = db.partnerDao().getPartnerByIdSync(header.partnerId);
                if (partner != null) partnerName = partner.name;
            }
            vouchers = db.voucherDao().getVouchersByInvoiceIdSync(header.id);
            List<Box> boxes = db.boxDao().getAllBoxesSync();
            if (boxes != null) {
                for (Box b : boxes) {
                    if (b != null && b.id != null) boxNames.put(b.id, b.name != null ? b.name : "");
                }
            }
        } catch (Exception ignored) {}
        printInvoice(header, details, user, partnerName, vouchers, boxNames);
    }

    public void printInvoice(InvoiceHeader header,
                             List<InvoiceDetailItem> details,
                             User user,
                             @Nullable String partnerName,
                             @Nullable List<Voucher> vouchers,
                             @Nullable Map<String, String> boxNames) {
        if (header == null || details == null) return;
        PdfDocument document = new PdfDocument();
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(AppFontHelper.getAppTypeface(context, false));

        String invType = header.type != null ? header.type : InvoiceType.SALES.name();
        boolean isPurchaseLike = InvoiceType.PURCHASE.name().equals(invType)
                || InvoiceType.PURCHASE_RETURN.name().equals(invType);
        String docTitle;
        if (InvoiceType.PURCHASE.name().equals(invType)) {
            docTitle = context.getString(R.string.pdf_purchase_invoice);
        } else if (InvoiceType.SALES_RETURN.name().equals(invType)) {
            docTitle = context.getString(R.string.pdf_sales_return_invoice);
        } else if (InvoiceType.PURCHASE_RETURN.name().equals(invType)) {
            docTitle = context.getString(R.string.pdf_purchase_return_invoice);
        } else {
            docTitle = context.getString(R.string.pdf_sales_tax_invoice);
        }

        int pageNumber = 1;
        PdfDocument.Page page = document.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create());
        Canvas canvas = page.getCanvas();
        int y = drawHeader(canvas, paint, MARGIN, docTitle);

        long invDate = header.date != null ? header.date : System.currentTimeMillis();
        String invNumber = header.invoiceNumber != null ? header.invoiceNumber : "-";
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);

        paint.setColor(Color.BLACK);
        paint.setFakeBoldText(false);
        paint.setTextSize(12);
        paint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(context.getString(R.string.label_invoice_number_colon) + " " + invNumber, PAGE_WIDTH - MARGIN, y, paint);
        canvas.drawText(context.getString(R.string.label_date_colon) + " " + sdf.format(new Date(invDate)), PAGE_WIDTH - MARGIN, y + 20, paint);

        paint.setTextAlign(Paint.Align.LEFT);
        String displayPartner = (partnerName != null && !partnerName.trim().isEmpty())
                ? partnerName.trim()
                : ((header.partnerId != null && !header.partnerId.trim().isEmpty())
                ? context.getString(isPurchaseLike ? R.string.registered_supplier : R.string.registered_customer)
                : context.getString(isPurchaseLike ? R.string.cash_supplier : R.string.cash_customer));
        String partnerLabel = context.getString(isPurchaseLike ? R.string.label_supplier_colon : R.string.label_customer_colon);
        canvas.drawText(partnerLabel + " " + displayPartner, MARGIN, y, paint);
        canvas.drawText(context.getString(R.string.label_user_colon) + " " + (user != null && user.fullName != null ? user.fullName : "-"), MARGIN, y + 20, paint);

        y += 48;
        y = drawInvoiceTableHeader(canvas, paint, y);

        int col1 = PAGE_WIDTH - MARGIN;
        int col2 = PAGE_WIDTH / 2;
        int col3 = PAGE_WIDTH / 2 - 80;
        int col4 = MARGIN + 20;

        paint.setColor(Color.BLACK);
        paint.setTextSize(11);
        paint.setFakeBoldText(false);

        for (InvoiceDetailItem item : details) {
            if (y > PAGE_HEIGHT - 120) {
                drawStatementPageFooter(canvas, paint, pageNumber);
                document.finishPage(page);
                pageNumber++;
                page = document.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create());
                canvas = page.getCanvas();
                y = MARGIN + 25;
                y = drawInvoiceTableHeader(canvas, paint, y);
                paint.setColor(Color.BLACK);
                paint.setTextSize(11);
                paint.setFakeBoldText(false);
            }
            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(item.productName != null ? item.productName : "-", col1, y, paint);

            paint.setTextAlign(Paint.Align.CENTER);
            String qtyWithUnit = UnitConversionHelper.formatQty(item.quantity)
                    + (item.unitName != null && !item.unitName.trim().isEmpty() ? (" " + item.unitName.trim()) : "");
            canvas.drawText(qtyWithUnit, col2, y, paint);
            canvas.drawText(UIHelper.formatSmartAmount(item.price), col3, y, paint);

            paint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(UIHelper.formatSmartAmount(item.total), col4, y, paint);
            y += 22;
        }

        if (y > PAGE_HEIGHT - 180) {
            drawStatementPageFooter(canvas, paint, pageNumber);
            document.finishPage(page);
            pageNumber++;
            page = document.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create());
            canvas = page.getCanvas();
            y = MARGIN + 25;
        }

        y += 10;
        paint.setColor(Color.GRAY);
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, paint);
        y += 24;

        paint.setColor(Color.BLACK);
        paint.setTextSize(12);
        paint.setFakeBoldText(true);
        paint.setTextAlign(Paint.Align.LEFT);

        canvas.drawText(context.getString(R.string.label_total_colon) + " " + UIHelper.formatSmartAmount(header.totalAmount), MARGIN, y, paint);
        y += 18;
        if (header.discountAmount > 0.001) {
            canvas.drawText(context.getString(R.string.label_discount_colon) + " " + UIHelper.formatSmartAmount(header.discountAmount), MARGIN, y, paint);
            y += 18;
        }
        if (header.taxAmount > 0.001) {
            canvas.drawText(context.getString(R.string.label_tax_colon) + " " + UIHelper.formatSmartAmount(header.taxAmount), MARGIN, y, paint);
            y += 18;
        }
        paint.setTextSize(14);
        paint.setColor(Color.parseColor("#006C50"));
        canvas.drawText(context.getString(R.string.label_net_colon) + " " + UIHelper.formatSmartAmount(header.netAmount), MARGIN, y, paint);
        y += 20;

        paint.setTextSize(12);
        paint.setColor(Color.DKGRAY);
        canvas.drawText(context.getString(R.string.label_paid_colon) + " " + UIHelper.formatSmartAmount(header.paidAmount), MARGIN, y, paint);
        y += 18;
        if (header.remainingAmount > 0.009) {
            paint.setColor(Color.parseColor("#DC2626"));
            canvas.drawText(context.getString(R.string.label_remaining_colon) + " " + UIHelper.formatSmartAmount(header.remainingAmount), MARGIN, y, paint);
            y += 20;
        }

        if (vouchers != null && !vouchers.isEmpty()) {
            y += 10;
            if (y > PAGE_HEIGHT - 120) {
                drawStatementPageFooter(canvas, paint, pageNumber);
                document.finishPage(page);
                pageNumber++;
                page = document.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create());
                canvas = page.getCanvas();
                y = MARGIN + 25;
            }
            paint.setColor(Color.parseColor("#EEF3F1"));
            canvas.drawRect(MARGIN, y - 14, PAGE_WIDTH - MARGIN, y + 6, paint);
            paint.setColor(Color.BLACK);
            paint.setTextSize(11);
            paint.setFakeBoldText(true);
            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(context.getString(R.string.label_payments_breakdown), PAGE_WIDTH - MARGIN - 4, y, paint);
            y += 22;
            paint.setFakeBoldText(false);
            paint.setTextSize(10);

            for (Voucher v : vouchers) {
                if (v == null) continue;
                if (y > PAGE_HEIGHT - 95) {
                    drawStatementPageFooter(canvas, paint, pageNumber);
                    document.finishPage(page);
                    pageNumber++;
                    page = document.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create());
                    canvas = page.getCanvas();
                    y = MARGIN + 25;
                    paint.setColor(Color.BLACK);
                    paint.setTextSize(10);
                    paint.setFakeBoldText(false);
                }
                String vNum = v.voucherNumber != null ? v.voucherNumber : "-";
                String bName = (boxNames != null && v.boxId != null && boxNames.containsKey(v.boxId))
                        ? boxNames.get(v.boxId) : "-";
                String sym = (v.currencySymbol != null && !v.currencySymbol.trim().isEmpty())
                        ? (" " + v.currencySymbol.trim()) : "";
                String rightText = vNum + "  |  " + bName;
                String leftText;
                if (v.exchangeRate > 0.0 && Math.abs(v.exchangeRate - 1.0) > 0.0001 && v.currencyAmount > 0.0) {
                    leftText = UIHelper.formatSmartAmount(v.currencyAmount) + sym
                            + " (@ " + UIHelper.formatSmartAmount(v.exchangeRate) + ") = "
                            + UIHelper.formatSmartAmount(v.amount);
                } else {
                    leftText = UIHelper.formatSmartAmount(v.amount) + sym;
                }
                paint.setColor(Color.BLACK);
                paint.setTextAlign(Paint.Align.RIGHT);
                canvas.drawText(rightText, PAGE_WIDTH - MARGIN, y, paint);
                paint.setTextAlign(Paint.Align.LEFT);
                canvas.drawText(leftText, MARGIN, y, paint);
                y += 18;
            }
        }

        drawStatementPageFooter(canvas, paint, pageNumber);
        document.finishPage(page);
        savePdf(document, "Invoice_" + invNumber);
    }

    private int drawInvoiceTableHeader(Canvas canvas, Paint paint, int y) {
        int col1 = PAGE_WIDTH - MARGIN;
        int col2 = PAGE_WIDTH / 2;
        int col3 = PAGE_WIDTH / 2 - 80;
        int col4 = MARGIN + 20;

        paint.setColor(Color.LTGRAY);
        canvas.drawRect(MARGIN, y - 15, PAGE_WIDTH - MARGIN, y + 6, paint);
        paint.setColor(Color.BLACK);
        paint.setTextSize(12);
        paint.setFakeBoldText(true);

        paint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(context.getString(R.string.col_item), col1, y, paint);
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(context.getString(R.string.quantity), col2, y, paint);
        canvas.drawText(context.getString(R.string.price), col3, y, paint);
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(context.getString(R.string.total), col4, y, paint);
        return y + 26;
    }
"""

THERMAL_PRINT_METHODS_JAVA = """    public void printInvoiceReceipt(InvoiceHeader header, List<InvoiceDetailItem> details, User user, PrintCallback callback) {
        if (header == null) return;
        if (Looper.myLooper() == Looper.getMainLooper()) {
            new Thread(() -> {
                String partnerName = null;
                List<Voucher> vouchers = null;
                Map<String, String> boxNames = new HashMap<>();
                try {
                    AppDatabase db = AppDatabase.getDatabase(context);
                    if (header.partnerId != null && !header.partnerId.trim().isEmpty()) {
                        Partner partner = db.partnerDao().getPartnerByIdSync(header.partnerId);
                        if (partner != null) partnerName = partner.name;
                    }
                    vouchers = db.voucherDao().getVouchersByInvoiceIdSync(header.id);
                    List<Box> boxes = db.boxDao().getAllBoxesSync();
                    if (boxes != null) {
                        for (Box b : boxes) {
                            if (b != null && b.id != null) boxNames.put(b.id, b.name != null ? b.name : "");
                        }
                    }
                } catch (Exception ignored) {}
                printInvoiceReceipt(header, details, user, partnerName, vouchers, boxNames, callback);
            }).start();
            return;
        }
        String partnerName = null;
        List<Voucher> vouchers = null;
        Map<String, String> boxNames = new HashMap<>();
        try {
            AppDatabase db = AppDatabase.getDatabase(context);
            if (header.partnerId != null && !header.partnerId.trim().isEmpty()) {
                Partner partner = db.partnerDao().getPartnerByIdSync(header.partnerId);
                if (partner != null) partnerName = partner.name;
            }
            vouchers = db.voucherDao().getVouchersByInvoiceIdSync(header.id);
            List<Box> boxes = db.boxDao().getAllBoxesSync();
            if (boxes != null) {
                for (Box b : boxes) {
                    if (b != null && b.id != null) boxNames.put(b.id, b.name != null ? b.name : "");
                }
            }
        } catch (Exception ignored) {}
        printInvoiceReceipt(header, details, user, partnerName, vouchers, boxNames, callback);
    }

    public void printInvoiceReceipt(InvoiceHeader header,
                                    List<InvoiceDetailItem> details,
                                    User user,
                                    @Nullable String partnerName,
                                    @Nullable List<Voucher> vouchers,
                                    @Nullable Map<String, String> boxNames,
                                    PrintCallback callback) {
        int paperSize = prefs.getInt(PrefsManager.KEY_PAPER_SIZE, 0);
        int widthChars = (paperSize == 1) ? 32 : 48;
        int printerType = prefs.getInt(PrefsManager.KEY_PRINTER_TYPE, 0);

        byte[] payload = buildEscPosInvoiceBytes(header, details, user, partnerName, vouchers, boxNames, widthChars);

        if (printerType == 1) {
            String ip = prefs.getString(PrefsManager.KEY_LOCAL_SERVER_IP, "").trim();
            if (ip.isEmpty()) {
                if (callback != null) callback.onError(context.getString(R.string.err_printer_connection_failed, "IP"));
                return;
            }
            sendTcpAsync(ip, 9100, payload, callback);
        } else {
            sendBluetoothAsync(payload, callback);
        }
    }
"""

THERMAL_BUILD_BYTES_JAVA = """    private byte[] buildEscPosInvoiceBytes(InvoiceHeader header,
                                           List<InvoiceDetailItem> details,
                                           User user,
                                           @Nullable String partnerName,
                                           @Nullable List<Voucher> vouchers,
                                           @Nullable Map<String, String> boxNames,
                                           int cols) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            out.write(new byte[]{0x1B, 0x40});
            out.write(new byte[]{0x1B, 0x61, 0x01});

            String shopName = prefs.getString(PrefsManager.KEY_SHOP_NAME_AR, context.getString(R.string.app_name));
            String address = prefs.getString(PrefsManager.KEY_ADDRESS, "");
            String phone = prefs.getString(PrefsManager.KEY_PHONE, "");
            String taxNo = prefs.getString(PrefsManager.KEY_TAX_NUMBER, "");

            StringBuilder sb = new StringBuilder();
            String div = repeatChar('-', cols);
            sb.append(shopName).append("\\n");
            if (!address.isEmpty()) sb.append(address).append("\\n");
            if (!phone.isEmpty()) sb.append(phone).append("\\n");
            if (!taxNo.isEmpty()) sb.append(context.getString(R.string.tax_number)).append(": ").append(taxNo).append("\\n");
            sb.append(div).append("\\n");

            if (header != null) {
                String invType = header.type != null ? header.type : InvoiceType.SALES.name();
                boolean isPurchaseLike = InvoiceType.PURCHASE.name().equals(invType)
                        || InvoiceType.PURCHASE_RETURN.name().equals(invType);
                if (InvoiceType.PURCHASE.name().equals(invType)) {
                    sb.append(context.getString(R.string.pdf_purchase_invoice)).append("\\n");
                } else if (InvoiceType.SALES_RETURN.name().equals(invType)) {
                    sb.append(context.getString(R.string.pdf_sales_return_invoice)).append("\\n");
                } else if (InvoiceType.PURCHASE_RETURN.name().equals(invType)) {
                    sb.append(context.getString(R.string.pdf_purchase_return_invoice)).append("\\n");
                } else {
                    sb.append(context.getString(R.string.pdf_sales_tax_invoice)).append("\\n");
                }
                String invNum = header.invoiceNumber != null ? header.invoiceNumber : "-";
                long dt = header.date != null ? header.date : System.currentTimeMillis();
                String dateStr = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(dt));
                sb.append(context.getString(R.string.label_invoice_number_colon)).append(" ").append(invNum).append("\\n");
                sb.append(context.getString(R.string.label_date_colon)).append(" ").append(dateStr).append("\\n");
                String displayPartner = (partnerName != null && !partnerName.trim().isEmpty())
                        ? partnerName.trim()
                        : ((header.partnerId != null && !header.partnerId.trim().isEmpty())
                        ? context.getString(isPurchaseLike ? R.string.registered_supplier : R.string.registered_customer)
                        : context.getString(isPurchaseLike ? R.string.cash_supplier : R.string.cash_customer));
                sb.append(context.getString(isPurchaseLike ? R.string.label_supplier_colon : R.string.label_customer_colon))
                        .append(" ").append(displayPartner).append("\\n");
            }
            if (user != null && user.fullName != null) {
                sb.append(context.getString(R.string.label_user_colon)).append(" ").append(user.fullName).append("\\n");
            }
            sb.append(div).append("\\n");

            if (details != null) {
                for (InvoiceDetailItem item : details) {
                    String name = item.productName != null ? item.productName : "-";
                    String uSuffix = (item.unitName != null && !item.unitName.trim().isEmpty())
                            ? (" " + item.unitName.trim()) : "";
                    String line2 = String.format(Locale.US, "%s%s x %s = %s",
                            formatQty(item.quantity),
                            uSuffix,
                            UIHelper.formatSmartAmount(item.price),
                            UIHelper.formatSmartAmount(item.total));
                    sb.append(name).append("\\n");
                    sb.append(line2).append("\\n");
                }
            }

            sb.append(div).append("\\n");
            if (header != null) {
                sb.append(context.getString(R.string.label_total_colon)).append(" ")
                        .append(UIHelper.formatSmartAmount(header.totalAmount)).append("\\n");
                if (header.discountAmount > 0.001) {
                    sb.append(context.getString(R.string.label_discount_colon)).append(" ")
                            .append(UIHelper.formatSmartAmount(header.discountAmount)).append("\\n");
                }
                if (header.taxAmount > 0.001) {
                    sb.append(context.getString(R.string.label_tax_colon)).append(" ")
                            .append(UIHelper.formatSmartAmount(header.taxAmount)).append("\\n");
                }
                sb.append(context.getString(R.string.label_net_colon)).append(" ")
                        .append(UIHelper.formatSmartAmount(header.netAmount)).append("\\n");
                sb.append(context.getString(R.string.label_paid_colon)).append(" ")
                        .append(UIHelper.formatSmartAmount(header.paidAmount)).append("\\n");
                if (header.remainingAmount > 0.009) {
                    sb.append(context.getString(R.string.label_remaining_colon)).append(" ")
                            .append(UIHelper.formatSmartAmount(header.remainingAmount)).append("\\n");
                }
            }

            if (vouchers != null && !vouchers.isEmpty()) {
                sb.append(div).append("\\n");
                sb.append(context.getString(R.string.label_payments_breakdown)).append("\\n");
                for (Voucher v : vouchers) {
                    if (v == null) continue;
                    String bName = (boxNames != null && v.boxId != null && boxNames.containsKey(v.boxId))
                            ? boxNames.get(v.boxId) : "-";
                    String sym = (v.currencySymbol != null && !v.currencySymbol.trim().isEmpty())
                            ? (" " + v.currencySymbol.trim()) : "";
                    if (v.exchangeRate > 0.0 && Math.abs(v.exchangeRate - 1.0) > 0.0001 && v.currencyAmount > 0.0) {
                        sb.append(bName).append(": ")
                                .append(UIHelper.formatSmartAmount(v.currencyAmount)).append(sym)
                                .append(" (= ").append(UIHelper.formatSmartAmount(v.amount)).append(")\\n");
                    } else {
                        sb.append(bName).append(": ")
                                .append(UIHelper.formatSmartAmount(v.amount)).append(sym).append("\\n");
                    }
                }
            }

            String footerMsg = prefs.getString(PrefsManager.KEY_INVOICE_FOOTER_MSG, "").trim();
            if (!footerMsg.isEmpty()) {
                sb.append(div).append("\\n");
                sb.append(footerMsg).append("\\n");
            }
            sb.append("\\n\\n");

            out.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            out.write(new byte[]{0x1D, 0x56, 0x42, 0x00});
        } catch (IOException ignored) {}
        return out.toByteArray();
    }
"""

ITEM_PAYMENT_LEG_XML = """<?xml version="1.0" encoding="utf-8"?>
<com.google.android.material.card.MaterialCardView xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:app="http://schemas.android.com/apk/res-auto"
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:layout_marginBottom="10dp"
    app:cardBackgroundColor="@color/card_surface_bg"
    app:cardCornerRadius="16dp"
    app:cardElevation="0dp"
    app:strokeColor="@color/card_stroke_color"
    app:strokeWidth="1dp">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:orientation="vertical"
        android:padding="12dp">

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:gravity="center_vertical"
            android:orientation="horizontal"
            android:layout_marginBottom="8dp">

            <TextView
                android:id="@+id/tvLegTitle"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:textColor="?attr/colorOnSurface"
                android:textSize="13sp"
                android:textStyle="bold" />

            <TextView
                android:id="@+id/tvCurrencyBadge"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginStart="8dp"
                android:background="@color/pastel_emerald_bg"
                android:paddingHorizontal="8dp"
                android:paddingVertical="2dp"
                android:textColor="@color/primary_color"
                android:textSize="11sp"
                android:textStyle="bold" />

            <View
                android:layout_width="0dp"
                android:layout_height="0dp"
                android:layout_weight="1" />

            <ImageButton
                android:id="@+id/btnRemoveLeg"
                android:layout_width="32dp"
                android:layout_height="32dp"
                android:background="?attr/selectableItemBackgroundBorderless"
                android:contentDescription="@string/multi_payment_remove_leg"
                android:src="@drawable/ic_delete"
                app:tint="@color/icon_danger" />
        </LinearLayout>

        <com.google.android.material.textfield.TextInputLayout
            android:id="@+id/tilBox"
            style="@style/Widget.Material3.TextInputLayout.OutlinedBox.ExposedDropdownMenu"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:hint="@string/multi_payment_box_hint"
            app:boxCornerRadiusBottomEnd="12dp"
            app:boxCornerRadiusBottomStart="12dp"
            app:boxCornerRadiusTopEnd="12dp"
            app:boxCornerRadiusTopStart="12dp">

            <AutoCompleteTextView
                android:id="@+id/actBox"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:inputType="none"
                android:textAlignment="viewStart"
                android:textSize="13sp" />
        </com.google.android.material.textfield.TextInputLayout>

        <TextView
            android:id="@+id/tvBoxBalanceHint"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginTop="3dp"
            android:layout_marginBottom="8dp"
            android:paddingHorizontal="4dp"
            android:textColor="@color/secondary_text_color"
            android:textSize="11sp" />

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:baselineAligned="false"
            android:orientation="horizontal">

            <com.google.android.material.textfield.TextInputLayout
                android:id="@+id/tilForeignAmount"
                style="@style/Widget.Material3.TextInputLayout.OutlinedBox"
                android:layout_width="0dp"
                android:layout_height="wrap_content"
                android:layout_weight="1.35"
                android:layout_marginEnd="8dp"
                android:hint="@string/multi_payment_amount_hint"
                app:boxCornerRadiusBottomEnd="12dp"
                app:boxCornerRadiusBottomStart="12dp"
                app:boxCornerRadiusTopEnd="12dp"
                app:boxCornerRadiusTopStart="12dp">

                <com.google.android.material.textfield.TextInputEditText
                    android:id="@+id/etForeignAmount"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:inputType="numberDecimal"
                    android:textAlignment="viewStart"
                    android:textSize="15sp"
                    android:textStyle="bold" />
            </com.google.android.material.textfield.TextInputLayout>

            <com.google.android.material.textfield.TextInputLayout
                android:id="@+id/tilExchangeRate"
                style="@style/Widget.Material3.TextInputLayout.OutlinedBox"
                android:layout_width="0dp"
                android:layout_height="wrap_content"
                android:layout_weight="0.95"
                android:hint="@string/exchange_rate"
                app:boxCornerRadiusBottomEnd="12dp"
                app:boxCornerRadiusBottomStart="12dp"
                app:boxCornerRadiusTopEnd="12dp"
                app:boxCornerRadiusTopStart="12dp">

                <com.google.android.material.textfield.TextInputEditText
                    android:id="@+id/etExchangeRate"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:inputType="numberDecimal"
                    android:text="1.0"
                    android:textAlignment="viewStart"
                    android:textSize="14sp" />
            </com.google.android.material.textfield.TextInputLayout>
        </LinearLayout>

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginTop="6dp"
            android:gravity="center_vertical"
            android:orientation="horizontal">

            <TextView
                android:id="@+id/tvLegLocalEq"
                android:layout_width="0dp"
                android:layout_height="wrap_content"
                android:layout_weight="1"
                android:textColor="@color/primary_color"
                android:textSize="12sp"
                android:textStyle="bold" />

            <com.google.android.material.button.MaterialButton
                android:id="@+id/btnFillRemaining"
                style="@style/Widget.Material3.Button.TextButton"
                android:layout_width="wrap_content"
                android:layout_height="34dp"
                android:insetTop="0dp"
                android:insetBottom="0dp"
                android:minHeight="0dp"
                android:paddingHorizontal="10dp"
                android:text="@string/multi_payment_fill_remaining"
                android:textColor="@color/primary_color"
                android:textSize="12sp" />
        </LinearLayout>
    </LinearLayout>
</com.google.android.material.card.MaterialCardView>
"""

SHEET_MULTI_PAYMENT_XML = """<?xml version="1.0" encoding="utf-8"?>
<androidx.core.widget.NestedScrollView xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:app="http://schemas.android.com/apk/res-auto"
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:fillViewport="true">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:orientation="vertical"
        android:paddingHorizontal="20dp"
        android:paddingTop="8dp"
        android:paddingBottom="18dp">

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginBottom="14dp"
            android:gravity="center_vertical"
            android:orientation="horizontal">

            <com.google.android.material.card.MaterialCardView
                android:id="@+id/cardHeaderIcon"
                android:layout_width="44dp"
                android:layout_height="44dp"
                app:cardBackgroundColor="@color/pastel_emerald_bg"
                app:cardCornerRadius="14dp"
                app:cardElevation="0dp"
                app:strokeWidth="0dp">

                <ImageView
                    android:id="@+id/ivHeaderIcon"
                    android:layout_width="22dp"
                    android:layout_height="22dp"
                    android:layout_gravity="center"
                    android:contentDescription="@null"
                    android:src="@drawable/ic_account_balance_wallet"
                    app:tint="@color/primary_color" />
            </com.google.android.material.card.MaterialCardView>

            <LinearLayout
                android:layout_width="0dp"
                android:layout_height="wrap_content"
                android:layout_marginStart="12dp"
                android:layout_weight="1"
                android:orientation="vertical">

                <TextView
                    android:id="@+id/tvSheetTitle"
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:text="@string/multi_payment_title_sales"
                    android:textColor="?attr/colorOnSurface"
                    android:textSize="17sp"
                    android:textStyle="bold" />

                <TextView
                    android:id="@+id/tvSheetSubtitle"
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="2dp"
                    android:textColor="@color/secondary_text_color"
                    android:textSize="12sp" />
            </LinearLayout>

            <ImageButton
                android:id="@+id/btnCloseSheet"
                android:layout_width="36dp"
                android:layout_height="36dp"
                android:background="?attr/selectableItemBackgroundBorderless"
                android:contentDescription="@string/close"
                android:src="@drawable/ic_close"
                app:tint="@color/secondary_text_color" />
        </LinearLayout>

        <com.google.android.material.card.MaterialCardView
            android:id="@+id/cardSummary"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginBottom="12dp"
            app:cardBackgroundColor="?attr/colorSurfaceVariant"
            app:cardCornerRadius="16dp"
            app:cardElevation="0dp"
            app:strokeColor="@color/card_stroke_color"
            app:strokeWidth="1dp">

            <LinearLayout
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:orientation="vertical"
                android:padding="14dp">

                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:orientation="horizontal"
                    android:layout_marginBottom="6dp">

                    <TextView
                        android:layout_width="0dp"
                        android:layout_height="wrap_content"
                        android:layout_weight="1"
                        android:text="@string/total_invoice_due"
                        android:textColor="?attr/colorOnSurface"
                        android:textSize="13sp" />

                    <TextView
                        android:id="@+id/tvInvoiceNet"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="0.00"
                        android:textColor="?attr/colorOnSurface"
                        android:textSize="15sp"
                        android:textStyle="bold" />
                </LinearLayout>

                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:orientation="horizontal"
                    android:layout_marginBottom="6dp">

                    <TextView
                        android:layout_width="0dp"
                        android:layout_height="wrap_content"
                        android:layout_weight="1"
                        android:text="@string/multi_payment_total_paid"
                        android:textColor="@color/secondary_text_color"
                        android:textSize="13sp" />

                    <TextView
                        android:id="@+id/tvTotalPaidLocal"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="0.00"
                        android:textColor="@color/credit_color"
                        android:textSize="15sp"
                        android:textStyle="bold" />
                </LinearLayout>

                <View
                    android:layout_width="match_parent"
                    android:layout_height="1dp"
                    android:layout_marginVertical="6dp"
                    android:background="@color/divider_color" />

                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:orientation="horizontal">

                    <TextView
                        android:id="@+id/tvRemainingLabel"
                        android:layout_width="0dp"
                        android:layout_height="wrap_content"
                        android:layout_weight="1"
                        android:text="@string/multi_payment_remaining_due"
                        android:textColor="?attr/colorOnSurface"
                        android:textSize="13sp"
                        android:textStyle="bold" />

                    <TextView
                        android:id="@+id/tvRemainingLocal"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="0.00"
                        android:textColor="@color/debit_color"
                        android:textSize="16sp"
                        android:textStyle="bold" />
                </LinearLayout>

                <LinearLayout
                    android:id="@+id/rowProjectedBalance"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="6dp"
                    android:orientation="horizontal"
                    android:visibility="gone">

                    <TextView
                        android:layout_width="0dp"
                        android:layout_height="wrap_content"
                        android:layout_weight="1"
                        android:text="@string/multi_payment_projected_balance"
                        android:textColor="@color/secondary_text_color"
                        android:textSize="12sp" />

                    <TextView
                        android:id="@+id/tvProjectedBalance"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="0.00"
                        android:textColor="?attr/colorOnSurface"
                        android:textSize="13sp"
                        android:textStyle="bold" />
                </LinearLayout>
            </LinearLayout>
        </com.google.android.material.card.MaterialCardView>

        <TextView
            android:id="@+id/tvValidationError"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginBottom="10dp"
            android:background="@color/pastel_rose_bg"
            android:paddingHorizontal="12dp"
            android:paddingVertical="8dp"
            android:textColor="@color/debit_color"
            android:textSize="12sp"
            android:textStyle="bold"
            android:visibility="gone" />

        <LinearLayout
            android:id="@+id/llLegsContainer"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:orientation="vertical" />

        <com.google.android.material.button.MaterialButton
            android:id="@+id/btnAddLeg"
            style="@style/Widget.Material3.Button.OutlinedButton"
            android:layout_width="match_parent"
            android:layout_height="46dp"
            android:layout_marginTop="2dp"
            android:layout_marginBottom="12dp"
            android:text="@string/multi_payment_add_leg"
            android:textColor="@color/primary_color"
            android:textSize="13sp"
            android:textStyle="bold"
            app:cornerRadius="14dp"
            app:strokeColor="@color/primary_color" />

        <com.google.android.material.textfield.TextInputLayout
            android:id="@+id/tilNote"
            style="@style/Widget.Material3.TextInputLayout.OutlinedBox"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginBottom="16dp"
            android:hint="@string/multi_payment_note_hint"
            app:boxCornerRadiusBottomEnd="14dp"
            app:boxCornerRadiusBottomStart="14dp"
            app:boxCornerRadiusTopEnd="14dp"
            app:boxCornerRadiusTopStart="14dp">

            <com.google.android.material.textfield.TextInputEditText
                android:id="@+id/etNote"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:inputType="text"
                android:textAlignment="viewStart" />
        </com.google.android.material.textfield.TextInputLayout>

        <com.google.android.material.button.MaterialButton
            android:id="@+id/btnConfirmMultiPayment"
            android:layout_width="match_parent"
            android:layout_height="52dp"
            android:insetTop="0dp"
            android:insetBottom="0dp"
            android:paddingVertical="0dp"
            android:text="@string/multi_payment_confirm_post"
            android:textColor="@android:color/white"
            android:textSize="14sp"
            android:textStyle="bold"
            app:backgroundTint="@color/primary_color"
            app:cornerRadius="16dp"
            app:icon="@drawable/ic_check"
            app:iconGravity="textStart"
            app:iconTint="@android:color/white" />
    </LinearLayout>
</androidx.core.widget.NestedScrollView>
"""

MULTI_PAYMENT_SHEET_JAVA = """package com.hpp.accountantpro.ui.sales;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.Box;
import com.hpp.accountantpro.data.entities.Currency;
import com.hpp.accountantpro.databinding.ItemPaymentLegBinding;
import com.hpp.accountantpro.databinding.SheetMultiPaymentBinding;
import com.hpp.accountantpro.utils.NumericInputHelper;
import com.hpp.accountantpro.utils.UIHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MultiPaymentBottomSheetFragment extends BottomSheetDialogFragment {

    private static final String ARG_INVOICE_ID = "arg_invoice_id";
    private static final String ARG_INVOICE_NET = "arg_invoice_net";
    private static final String ARG_IS_PURCHASE = "arg_is_purchase";
    private static final String ARG_HAS_PARTNER = "arg_has_partner";
    private static final String ARG_PARTNER_NAME = "arg_partner_name";
    private static final String ARG_PARTNER_TYPE = "arg_partner_type";
    private static final String ARG_PREV_BALANCE = "arg_prev_balance";

    private SheetMultiPaymentBinding binding;
    private SalesViewModel salesViewModel;

    private String invoiceId = "";
    private double invoiceNet = 0.0;
    private boolean isPurchase = false;
    private boolean hasPartner = false;
    private String partnerName = "";
    private String partnerType = "";
    private double prevBalance = 0.0;

    private final List<Box> boxes = new ArrayList<>();
    private final Map<String, Currency> currencyById = new HashMap<>();
    private final List<LegRow> legRows = new ArrayList<>();

    private boolean boxesLoaded = false;
    private boolean currenciesLoaded = false;
    private boolean initialLegAdded = false;
    private boolean updatingText = false;
    private boolean confirmSubmitted = false;

    private static final class LegRow {
        ItemPaymentLegBinding rowBinding;
        @Nullable Box selectedBox;
        boolean isBase = true;
        String currencySymbol = "";
    }

    public static MultiPaymentBottomSheetFragment newInstance(@NonNull String invoiceId,
                                                              double invoiceNet,
                                                              boolean isPurchase,
                                                              boolean hasPartner,
                                                              @Nullable String partnerName,
                                                              @Nullable String partnerType,
                                                              double prevBalance) {
        MultiPaymentBottomSheetFragment f = new MultiPaymentBottomSheetFragment();
        Bundle args = new Bundle();
        args.putString(ARG_INVOICE_ID, invoiceId);
        args.putDouble(ARG_INVOICE_NET, invoiceNet);
        args.putBoolean(ARG_IS_PURCHASE, isPurchase);
        args.putBoolean(ARG_HAS_PARTNER, hasPartner);
        args.putString(ARG_PARTNER_NAME, partnerName != null ? partnerName : "");
        args.putString(ARG_PARTNER_TYPE, partnerType != null ? partnerType : "");
        args.putDouble(ARG_PREV_BALANCE, prevBalance);
        f.setArguments(args);
        return f;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Bundle args = getArguments();
        if (args != null) {
            invoiceId = args.getString(ARG_INVOICE_ID, "");
            invoiceNet = round2(Math.max(0.0, args.getDouble(ARG_INVOICE_NET, 0.0)));
            isPurchase = args.getBoolean(ARG_IS_PURCHASE, false);
            hasPartner = args.getBoolean(ARG_HAS_PARTNER, false);
            partnerName = args.getString(ARG_PARTNER_NAME, "");
            partnerType = args.getString(ARG_PARTNER_TYPE, "");
            prevBalance = args.getDouble(ARG_PREV_BALANCE, 0.0);
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = SheetMultiPaymentBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        salesViewModel = new ViewModelProvider(requireActivity()).get(SalesViewModel.class);

        setupHeaderAndSummary();

        binding.btnCloseSheet.setOnClickListener(v -> dismissAllowingStateLoss());
        binding.btnAddLeg.setOnClickListener(v -> {
            if (boxes.isEmpty()) {
                Toast.makeText(requireContext(), R.string.multi_payment_no_boxes, Toast.LENGTH_SHORT).show();
                return;
            }
            addLegRow(pickNextUnusedBox(), false);
        });
        binding.btnConfirmMultiPayment.setOnClickListener(v -> submitPayments());

        salesViewModel.getBoxes().observe(getViewLifecycleOwner(), list -> {
            boxes.clear();
            if (list != null) {
                for (Box b : list) {
                    if (b != null && !b.isDeleted) boxes.add(b);
                }
            }
            boxesLoaded = true;
            onReferenceDataChanged();
        });

        salesViewModel.getCurrencies().observe(getViewLifecycleOwner(), list -> {
            currencyById.clear();
            if (list != null) {
                for (Currency c : list) {
                    if (c != null && c.id != null) currencyById.put(c.id, c);
                }
            }
            currenciesLoaded = true;
            onReferenceDataChanged();
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        legRows.clear();
        binding = null;
    }

    private void setupHeaderAndSummary() {
        if (binding == null) return;
        int accentRes = isPurchase ? R.color.icon_purchases : R.color.primary_color;
        int pastelRes = isPurchase ? R.color.pastel_amber_bg : R.color.pastel_emerald_bg;
        int accentColor = ContextCompat.getColor(requireContext(), accentRes);

        binding.cardHeaderIcon.setCardBackgroundColor(ContextCompat.getColor(requireContext(), pastelRes));
        binding.ivHeaderIcon.setImageTintList(ColorStateList.valueOf(accentColor));
        binding.btnConfirmMultiPayment.setBackgroundTintList(ColorStateList.valueOf(accentColor));
        binding.tvSheetTitle.setText(isPurchase ? R.string.multi_payment_title_purchase : R.string.multi_payment_title_sales);

        String displayPartner = (partnerName != null && !partnerName.trim().isEmpty())
                ? partnerName.trim()
                : getString(isPurchase ? R.string.cash_supplier : R.string.cash_customer);
        binding.tvSheetSubtitle.setText(hasPartner
                ? getString(R.string.multi_payment_subtitle_partner, displayPartner, UIHelper.formatSmartAmount(prevBalance))
                : displayPartner);

        binding.tvInvoiceNet.setText(UIHelper.formatSmartAmount(invoiceNet));
        binding.rowProjectedBalance.setVisibility(hasPartner ? View.VISIBLE : View.GONE);
        recalculateTotals();
    }

    private void onReferenceDataChanged() {
        if (binding == null || !isAdded()) return;
        if (!boxesLoaded || !currenciesLoaded) return;

        if (boxes.isEmpty()) {
            binding.tvValidationError.setText(R.string.multi_payment_no_boxes);
            binding.tvValidationError.setVisibility(View.VISIBLE);
            binding.btnConfirmMultiPayment.setEnabled(false);
            binding.btnAddLeg.setEnabled(false);
            return;
        }
        binding.btnAddLeg.setEnabled(true);

        if (!initialLegAdded) {
            initialLegAdded = true;
            addLegRow(boxes.get(0), !hasPartner);
        } else {
            for (LegRow lr : legRows) {
                bindBoxDropdown(lr);
                applyBoxCurrencyToRow(lr, false);
            }
        }
        recalculateTotals();
    }

    @Nullable
    private Box pickNextUnusedBox() {
        if (boxes.isEmpty()) return null;
        for (Box candidate : boxes) {
            boolean used = false;
            for (LegRow lr : legRows) {
                if (lr.selectedBox != null && candidate.id.equals(lr.selectedBox.id)) {
                    used = true;
                    break;
                }
            }
            if (!used) return candidate;
        }
        return boxes.get(0);
    }

    private void addLegRow(@Nullable Box defaultBox, boolean autoFillRemaining) {
        if (binding == null || !isAdded()) return;
        ItemPaymentLegBinding rowBinding = ItemPaymentLegBinding.inflate(
                getLayoutInflater(), binding.llLegsContainer, false);

        LegRow lr = new LegRow();
        lr.rowBinding = rowBinding;
        lr.selectedBox = defaultBox != null ? defaultBox : (boxes.isEmpty() ? null : boxes.get(0));

        legRows.add(lr);
        binding.llLegsContainer.addView(rowBinding.getRoot());

        bindBoxDropdown(lr);
        applyBoxCurrencyToRow(lr, true);

        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (updatingText) return;
                recalculateTotals();
            }
        };
        rowBinding.etForeignAmount.addTextChangedListener(watcher);
        rowBinding.etExchangeRate.addTextChangedListener(watcher);

        rowBinding.btnFillRemaining.setOnClickListener(v -> fillRemainingForRow(lr));
        rowBinding.btnRemoveLeg.setOnClickListener(v -> removeLegRow(lr));

        if (autoFillRemaining) {
            fillRemainingForRow(lr);
        }
        refreshLegHeaders();
        recalculateTotals();
    }

    private void removeLegRow(LegRow lr) {
        if (binding == null) return;
        if (!hasPartner && legRows.size() <= 1) {
            return;
        }
        if (hasPartner && legRows.size() <= 1) {
            updatingText = true;
            lr.rowBinding.etForeignAmount.setText("");
            updatingText = false;
            recalculateTotals();
            return;
        }
        legRows.remove(lr);
        binding.llLegsContainer.removeView(lr.rowBinding.getRoot());
        refreshLegHeaders();
        recalculateTotals();
    }

    private void refreshLegHeaders() {
        for (int i = 0; i < legRows.size(); i++) {
            LegRow lr = legRows.get(i);
            lr.rowBinding.tvLegTitle.setText(getString(R.string.multi_payment_leg_label_fmt, i + 1));
            boolean showRemove = hasPartner || legRows.size() > 1;
            lr.rowBinding.btnRemoveLeg.setVisibility(showRemove ? View.VISIBLE : View.INVISIBLE);
        }
    }

    private String formatBoxLabel(@NonNull Box box) {
        Currency cur = box.currencyId != null ? currencyById.get(box.currencyId) : null;
        String sym = getCurrencySymbol(cur);
        return box.name + (sym.isEmpty() ? "" : " (" + sym + ")");
    }

    private String getCurrencySymbol(@Nullable Currency cur) {
        if (cur == null) return getString(R.string.default_currency_symbol);
        if (cur.symbol != null && !cur.symbol.trim().isEmpty()) return cur.symbol.trim();
        if (cur.code != null && !cur.code.trim().isEmpty()) return cur.code.trim();
        return getString(R.string.default_currency_symbol);
    }

    private void bindBoxDropdown(LegRow lr) {
        if (!isAdded()) return;
        List<String> labels = new ArrayList<>();
        int selectedIndex = -1;
        for (int i = 0; i < boxes.size(); i++) {
            Box b = boxes.get(i);
            labels.add(formatBoxLabel(b));
            if (lr.selectedBox != null && b.id.equals(lr.selectedBox.id)) {
                selectedIndex = i;
            }
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, labels);
        lr.rowBinding.actBox.setAdapter(adapter);
        if (selectedIndex >= 0) {
            lr.selectedBox = boxes.get(selectedIndex);
            lr.rowBinding.actBox.setText(labels.get(selectedIndex), false);
        }
        lr.rowBinding.actBox.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < boxes.size()) {
                lr.selectedBox = boxes.get(position);
                applyBoxCurrencyToRow(lr, true);
                recalculateTotals();
            }
        });
    }

    private void applyBoxCurrencyToRow(LegRow lr, boolean resetRate) {
        Currency cur = (lr.selectedBox != null && lr.selectedBox.currencyId != null)
                ? currencyById.get(lr.selectedBox.currencyId) : null;
        lr.isBase = (cur == null || cur.isBaseCurrency);
        lr.currencySymbol = getCurrencySymbol(cur);
        lr.rowBinding.tvCurrencyBadge.setText(lr.currencySymbol);

        if (lr.selectedBox != null) {
            lr.rowBinding.tvBoxBalanceHint.setText(getString(R.string.box_balance_fmt,
                    UIHelper.formatSmartAmount(lr.selectedBox.balance) + " " + lr.currencySymbol));
        } else {
            lr.rowBinding.tvBoxBalanceHint.setText("");
        }

        if (lr.isBase) {
            lr.rowBinding.etExchangeRate.setEnabled(false);
            lr.rowBinding.tilExchangeRate.setHelperText(getString(R.string.multi_payment_base_rate_locked));
            if (resetRate || lr.rowBinding.etExchangeRate.getText() == null || lr.rowBinding.etExchangeRate.getText().toString().trim().isEmpty()) {
                updatingText = true;
                lr.rowBinding.etExchangeRate.setText("1");
                updatingText = false;
            }
        } else {
            lr.rowBinding.etExchangeRate.setEnabled(true);
            lr.rowBinding.tilExchangeRate.setHelperText(null);
            double defaultRate = (cur.exchangeRate > 0.0) ? cur.exchangeRate : 1.0;
            if (resetRate || lr.rowBinding.etExchangeRate.getText() == null || lr.rowBinding.etExchangeRate.getText().toString().trim().isEmpty()) {
                updatingText = true;
                lr.rowBinding.etExchangeRate.setText(formatInputNumber(defaultRate));
                updatingText = false;
            }
        }
    }

    private void fillRemainingForRow(LegRow target) {
        double otherLocal = 0.0;
        for (LegRow lr : legRows) {
            if (lr == target) continue;
            double f = parseSafe(lr.rowBinding.etForeignAmount.getText() != null ? lr.rowBinding.etForeignAmount.getText().toString() : "");
            double r = lr.isBase ? 1.0 : parseSafe(lr.rowBinding.etExchangeRate.getText() != null ? lr.rowBinding.etExchangeRate.getText().toString() : "");
            if (f > 0.0 && r > 0.0) {
                otherLocal = round2(otherLocal + round2(f * r));
            }
        }
        double neededLocal = round2(Math.max(0.0, invoiceNet - otherLocal));
        double rate = target.isBase ? 1.0 : parseSafe(target.rowBinding.etExchangeRate.getText() != null ? target.rowBinding.etExchangeRate.getText().toString() : "");
        if (rate <= 0.0) {
            Toast.makeText(requireContext(), R.string.multi_payment_bad_rate_err, Toast.LENGTH_SHORT).show();
            return;
        }
        double foreignVal = target.isBase ? neededLocal : floor2(neededLocal / rate);
        updatingText = true;
        target.rowBinding.etForeignAmount.setText(foreignVal > 0.0 ? formatInputNumber(foreignVal) : "");
        updatingText = false;
        recalculateTotals();
    }

    private void recalculateTotals() {
        if (binding == null || !isAdded()) return;
        double totalPaidLocal = 0.0;
        int validCount = 0;
        String errorMsg = null;

        for (LegRow lr : legRows) {
            String fStr = lr.rowBinding.etForeignAmount.getText() != null ? lr.rowBinding.etForeignAmount.getText().toString().trim() : "";
            String rStr = lr.rowBinding.etExchangeRate.getText() != null ? lr.rowBinding.etExchangeRate.getText().toString().trim() : "";
            double f = parseSafe(fStr);
            double r = lr.isBase ? 1.0 : parseSafe(rStr);

            if (!fStr.isEmpty() && f < 0.0) {
                errorMsg = getString(R.string.multi_payment_empty_leg_err);
            }
            if (f > 0.0) {
                if (lr.selectedBox == null) {
                    errorMsg = getString(R.string.err_select_box);
                } else if (r <= 0.0 || !Double.isFinite(r)) {
                    errorMsg = getString(R.string.multi_payment_bad_rate_err);
                } else {
                    double legLocal = round2(f * r);
                    totalPaidLocal = round2(totalPaidLocal + legLocal);
                    validCount++;
                    lr.rowBinding.tvLegLocalEq.setText(getString(R.string.multi_payment_local_eq_fmt, UIHelper.formatSmartAmount(legLocal)));
                    continue;
                }
            }
            lr.rowBinding.tvLegLocalEq.setText(getString(R.string.multi_payment_local_eq_fmt, UIHelper.formatSmartAmount(0.0)));
        }

        double diff = round2(invoiceNet - totalPaidLocal);
        binding.tvTotalPaidLocal.setText(UIHelper.formatSmartAmount(totalPaidLocal));

        int creditColor = ContextCompat.getColor(requireContext(), R.color.credit_color);
        int debitColor = ContextCompat.getColor(requireContext(), R.color.debit_color);

        if (diff < -0.01) {
            binding.tvRemainingLabel.setText(R.string.multi_payment_overpaid_warning);
            binding.tvRemainingLocal.setText(UIHelper.formatSmartAmount(Math.abs(diff)));
            binding.tvRemainingLocal.setTextColor(debitColor);
        } else {
            binding.tvRemainingLabel.setText(R.string.multi_payment_remaining_due);
            binding.tvRemainingLocal.setText(UIHelper.formatSmartAmount(Math.max(0.0, diff)));
            binding.tvRemainingLocal.setTextColor(Math.abs(diff) <= 0.01 ? creditColor : debitColor);
        }

        if (hasPartner) {
            double sign = (isPurchase && "BOTH".equals(partnerType)) ? -1.0 : 1.0;
            double projected = prevBalance + sign * invoiceNet - sign * totalPaidLocal;
            binding.tvProjectedBalance.setText(UIHelper.formatSmartAmount(projected));
            binding.tvProjectedBalance.setTextColor(projected > 0.01 ? debitColor : creditColor);
        }

        if (errorMsg == null) {
            if (boxes.isEmpty()) {
                errorMsg = getString(R.string.multi_payment_no_boxes);
            } else if (!hasPartner && invoiceNet > 0.0 && (validCount == 0 || Math.abs(diff) > 0.01)) {
                errorMsg = getString(R.string.multi_payment_cash_exact_required);
            } else if (hasPartner && diff < -0.01) {
                errorMsg = getString(R.string.multi_payment_exceeds_net);
            }
        }

        if (errorMsg != null) {
            binding.tvValidationError.setText(errorMsg);
            binding.tvValidationError.setVisibility(View.VISIBLE);
            binding.btnConfirmMultiPayment.setEnabled(false);
        } else {
            binding.tvValidationError.setVisibility(View.GONE);
            binding.btnConfirmMultiPayment.setEnabled(true);
            binding.btnConfirmMultiPayment.setText((hasPartner && validCount == 0)
                    ? R.string.multi_payment_confirm_credit_zero
                    : R.string.multi_payment_confirm_post);
        }
    }

    private void submitPayments() {
        if (binding == null || confirmSubmitted) return;
        ArrayList<PaymentLeg> legs = new ArrayList<>();
        double totalLocal = 0.0;

        for (LegRow lr : legRows) {
            String fStr = lr.rowBinding.etForeignAmount.getText() != null ? lr.rowBinding.etForeignAmount.getText().toString().trim() : "";
            if (fStr.isEmpty()) continue;
            double f = parseSafe(fStr);
            if (f <= 0.0) continue;
            if (lr.selectedBox == null) {
                Toast.makeText(requireContext(), R.string.err_select_box, Toast.LENGTH_SHORT).show();
                return;
            }
            double r = lr.isBase ? 1.0 : parseSafe(lr.rowBinding.etExchangeRate.getText() != null ? lr.rowBinding.etExchangeRate.getText().toString().trim() : "");
            if (r <= 0.0 || !Double.isFinite(r)) {
                Toast.makeText(requireContext(), R.string.multi_payment_bad_rate_err, Toast.LENGTH_SHORT).show();
                return;
            }
            PaymentLeg leg = new PaymentLeg(lr.selectedBox.id, round2(f), r, lr.currencySymbol);
            legs.add(leg);
            totalLocal = round2(totalLocal + leg.localEquivalent);
        }

        double diff = round2(invoiceNet - totalLocal);
        if (!hasPartner && invoiceNet > 0.0 && (legs.isEmpty() || Math.abs(diff) > 0.01)) {
            Toast.makeText(requireContext(), R.string.multi_payment_cash_exact_required, Toast.LENGTH_SHORT).show();
            return;
        }
        if (hasPartner && diff < -0.01) {
            Toast.makeText(requireContext(), R.string.multi_payment_exceeds_net, Toast.LENGTH_SHORT).show();
            return;
        }

        String note = binding.etNote.getText() != null ? binding.etNote.getText().toString().trim() : "";
        Bundle result = new Bundle();
        result.putString("invoice_id", invoiceId);
        result.putSerializable("legs", legs);
        result.putString("note", note);

        confirmSubmitted = true;
        getParentFragmentManager().setFragmentResult("REQ_MULTI_PAYMENT_" + invoiceId, result);
        dismissAllowingStateLoss();
    }

    private double parseSafe(String raw) {
        if (raw == null || raw.trim().isEmpty()) return 0.0;
        try {
            return NumericInputHelper.parseDouble(raw.trim(), 0.0);
        } catch (Exception e) {
            return 0.0;
        }
    }

    private static String formatInputNumber(double value) {
        if (Math.abs(value - Math.rint(value)) < 1e-6) {
            return String.format(Locale.US, "%d", Math.round(value));
        }
        return String.format(Locale.US, "%.2f", value);
    }

    private static double round2(double val) {
        return Math.round(val * 100.0) / 100.0;
    }

    private static double floor2(double val) {
        return Math.floor(val * 100.0 + 1e-9) / 100.0;
    }
}
"""

STRINGS_EN = {
    "multi_payment_title_sales": "Multi-Box Receipt & Posting",
    "multi_payment_title_purchase": "Multi-Box Payment & Posting",
    "multi_payment_subtitle_partner": "%1$s • Previous Balance: %2$s",
    "multi_payment_add_leg": "+ Add Another Cashbox / Currency",
    "multi_payment_leg_label_fmt": "Payment #%d",
    "multi_payment_fill_remaining": "Fill Remaining",
    "multi_payment_total_paid": "Total Paid (Base):",
    "multi_payment_remaining_due": "Remaining:",
    "multi_payment_overpaid_warning": "Exceeds Invoice Net by:",
    "multi_payment_projected_balance": "Projected Balance After Posting:",
    "multi_payment_cash_exact_required": "For walk-in cash invoices, total payments must equal the invoice net.",
    "multi_payment_exceeds_net": "Total payments cannot exceed the invoice net.",
    "multi_payment_no_boxes": "No active cashboxes found. Please add a cashbox first.",
    "multi_payment_confirm_credit_zero": "Post as Full Credit (0 Paid)",
    "multi_payment_confirm_post": "Confirm & Post Invoice",
    "multi_payment_local_eq_fmt": "Base equivalent: %s",
    "multi_payment_base_rate_locked": "Base = 1",
    "multi_payment_remove_leg": "Remove payment row",
    "multi_payment_box_hint": "Cashbox / Bank",
    "multi_payment_amount_hint": "Amount in box currency",
    "multi_payment_note_hint": "Payment / Voucher notes (optional)",
    "multi_payment_empty_leg_err": "Payment amount cannot be negative.",
    "multi_payment_bad_rate_err": "Exchange rate must be greater than zero.",
    "pdf_purchase_invoice": "Purchase Invoice",
    "pdf_sales_return_invoice": "Sales Return Invoice",
    "pdf_purchase_return_invoice": "Purchase Return Invoice",
    "label_supplier_colon": "Supplier:",
    "label_tax_colon": "Tax:",
    "label_paid_colon": "Paid:",
    "label_remaining_colon": "Remaining:",
    "label_payments_breakdown": "Payment Breakdown",
    "msg_multi_payment_posted_fmt": "Invoice posted with %d receipt voucher(s)",
    "msg_purchase_multi_posted_fmt": "Purchase posted with %d payment voucher(s)",
    "voucher_leg_suffix_fmt": "[%1$d/%2$d]",
    "err_paid_exceeds_net": "Total payments exceed the invoice net amount.",
    "err_cash_must_match_net": "Walk-in cash payments must equal the invoice net amount.",
}

STRINGS_AR = {
    "multi_payment_title_sales": "قبض وترحيل متعدد الصناديق",
    "multi_payment_title_purchase": "صرف وترحيل متعدد الصناديق",
    "multi_payment_subtitle_partner": "%1$s • الرصيد السابق: %2$s",
    "multi_payment_add_leg": "+ إضافة صندوق / عملة أخرى",
    "multi_payment_leg_label_fmt": "دفعة #%d",
    "multi_payment_fill_remaining": "ملء المتبقي",
    "multi_payment_total_paid": "إجمالي المدفوع (محلي):",
    "multi_payment_remaining_due": "المتبقي:",
    "multi_payment_overpaid_warning": "يتجاوز الصافي بمقدار:",
    "multi_payment_projected_balance": "الرصيد المتوقع بعد الترحيل:",
    "multi_payment_cash_exact_required": "في الفاتورة النقدية بدون شريك يجب أن يطابق مجموع الدفعات صافي الفاتورة.",
    "multi_payment_exceeds_net": "مجموع الدفعات لا يمكن أن يتجاوز صافي الفاتورة.",
    "multi_payment_no_boxes": "لا توجد صناديق نشطة. أضف صندوقاً أولاً.",
    "multi_payment_confirm_credit_zero": "ترحيل كآجل بالكامل (دفع 0)",
    "multi_payment_confirm_post": "تأكيد وترحيل الفاتورة",
    "multi_payment_local_eq_fmt": "المعادل المحلي: %s",
    "multi_payment_base_rate_locked": "أساسية = 1",
    "multi_payment_remove_leg": "حذف سطر الدفعة",
    "multi_payment_box_hint": "الصندوق / البنك",
    "multi_payment_amount_hint": "المبلغ بعملة الصندوق",
    "multi_payment_note_hint": "ملاحظات الدفع / السند (اختياري)",
    "multi_payment_empty_leg_err": "مبلغ الدفعة لا يمكن أن يكون سالباً.",
    "multi_payment_bad_rate_err": "سعر الصرف يجب أن يكون أكبر من صفر.",
    "pdf_purchase_invoice": "فاتورة مشتريات",
    "pdf_sales_return_invoice": "مرتجع مبيعات",
    "pdf_purchase_return_invoice": "مرتجع مشتريات",
    "label_supplier_colon": "المورد:",
    "label_tax_colon": "الضريبة:",
    "label_paid_colon": "المدفوع:",
    "label_remaining_colon": "المتبقي:",
    "label_payments_breakdown": "تفاصيل الدفعات والسندات",
    "msg_multi_payment_posted_fmt": "تم ترحيل الفاتورة وإنشاء %d سندات قبض",
    "msg_purchase_multi_posted_fmt": "تم ترحيل المشتريات وإنشاء %d سندات صرف",
    "voucher_leg_suffix_fmt": "[%1$d/%2$d]",
    "err_paid_exceeds_net": "مجموع الدفعات يتجاوز صافي الفاتورة.",
    "err_cash_must_match_net": "مجموع الدفعات النقدية لا يطابق صافي الفاتورة.",
}


def merge_strings_xml(path: Path, mapping: dict, comment_title: str, writer: BackupWriter):
    if not path.exists():
        print(f"[SKIPPED] غير موجود: {path}")
        return
    text = path.read_text(encoding="utf-8")
    existing = set(re.findall(r'<string\s+name="([^"]+)"', text))
    lines_to_add = []
    for k, v in mapping.items():
        if k in existing:
            continue
        safe_v = xml_escape(v).replace("'", "\\'")
        lines_to_add.append(f'    <string name="{k}">{safe_v}</string>')
    if not lines_to_add:
        print(f"[SKIPPED] كل المفاتيح موجودة مسبقاً في: {path.name}")
        return
    close_idx = text.rfind("</resources>")
    if close_idx == -1:
        print(f"[ERROR] تعذّر العثور على </resources> في: {path}")
        return
    block = f"\n    <!-- {comment_title} -->\n" + "\n".join(lines_to_add) + "\n"
    writer.write(path, text[:close_idx] + block + text[close_idx:])


def check_drawables(res_dir: Path, names):
    drawable_dirs = [p for p in res_dir.iterdir() if p.is_dir() and p.name.startswith("drawable")]
    missing = []
    for name in names:
        found = False
        for d in drawable_dirs:
            if any(p.stem == name for p in d.iterdir() if p.is_file()):
                found = True
                break
        if not found:
            missing.append(name)
    if missing:
        print(f"[WARN] أيقونات غير موجودة في drawable*: {', '.join(missing)}")
    else:
        print(f"[OK] تم التحقق من وجود الأيقونات: {', '.join(names)}")


def main():
    parser = argparse.ArgumentParser(description="تطبيق نظام الدفع المتعدد الكامل على smart-accountant")
    parser.add_argument("--root", default=".", help="جذر المشروع")
    parser.add_argument("--dry-run", action="store_true", help="معاينة التغييرات دون تعديل أي ملف")
    args = parser.parse_args()

    root = Path(args.root).resolve()
    base_java = root / "app" / "src" / "main" / "java" / "com" / "hpp" / "accountantpro"
    res_dir = root / "app" / "src" / "main" / "res"

    if not base_java.is_dir():
        print(f"[ERROR] المسار غير موجود: {base_java}")
        sys.exit(1)

    writer = BackupWriter(root, args.dry_run)

    p_leg = base_java / "ui" / "sales" / "PaymentLeg.java"
    p_sheet_java = base_java / "ui" / "sales" / "MultiPaymentBottomSheetFragment.java"
    p_sheet_xml = res_dir / "layout" / "sheet_multi_payment.xml"
    p_item_xml = res_dir / "layout" / "item_payment_leg.xml"
    p_vdao = base_java / "data" / "dao" / "VoucherDao.java"
    p_ae = base_java / "accounting" / "AccountingEngine.java"
    p_repo = base_java / "data" / "AppRepository.java"
    p_vm = base_java / "ui" / "sales" / "SalesViewModel.java"
    p_frag = base_java / "ui" / "sales" / "InvoiceFragment.java"
    p_pdf = base_java / "utils" / "PdfReportManager.java"
    p_thermal = base_java / "utils" / "ThermalPrinterManager.java"
    p_str_en = res_dir / "values" / "strings.xml"
    p_str_ar = res_dir / "values-ar" / "strings.xml"

    print("=== فحص الأيقونات ===")
    check_drawables(res_dir, ["ic_account_balance_wallet", "ic_close", "ic_check", "ic_delete"])

    # 1. PaymentLeg.java
    print("\n=== 1) PaymentLeg.java ===")
    writer.write(p_leg, PAYMENT_LEG_JAVA, is_new=not p_leg.exists())

    # 2. XML Layouts
    print("\n=== 2) ملفات XML لشاشة الدفع المتعدد ===")
    writer.write(p_item_xml, ITEM_PAYMENT_LEG_XML, is_new=not p_item_xml.exists())
    writer.write(p_sheet_xml, SHEET_MULTI_PAYMENT_XML, is_new=not p_sheet_xml.exists())

    # 3. MultiPaymentBottomSheetFragment.java
    print("\n=== 3) MultiPaymentBottomSheetFragment.java ===")
    writer.write(p_sheet_java, MULTI_PAYMENT_SHEET_JAVA, is_new=not p_sheet_java.exists())

    # 4. Strings (values + values-ar)
    print("\n=== 4) strings.xml (EN + AR) ===")
    merge_strings_xml(p_str_en, STRINGS_EN, "Multi-Payment & Invoice Print", writer)
    merge_strings_xml(p_str_ar, STRINGS_AR, "الدفع المتعدد وطباعة الفواتير", writer)

    # 5. VoucherDao.java
    print("\n=== 5) VoucherDao.java ===")
    vtxt = p_vdao.read_text(encoding="utf-8")
    v_snips = []
    if "getVouchersByInvoiceIdSync" not in vtxt:
        v_snips.append(
            '    @Query("SELECT * FROM vouchers WHERE invoice_id = :invoiceId AND is_deleted = 0 ORDER BY created_at ASC")\n'
            "    List<Voucher> getVouchersByInvoiceIdSync(String invoiceId);\n"
        )
    if "getVouchersByInvoiceId(" not in vtxt:
        v_snips.append(
            '    @Query("SELECT * FROM vouchers WHERE invoice_id = :invoiceId AND is_deleted = 0 ORDER BY created_at ASC")\n'
            "    LiveData<List<Voucher>> getVouchersByInvoiceId(String invoiceId);\n"
        )
    if not v_snips:
        print("[SKIPPED] استعلامات الفاتورة موجودة مسبقاً.")
    else:
        close_idx = find_top_level_type_close(vtxt, "VoucherDao")
        if close_idx == -1:
            print("[ERROR] تعذّر تحديد نهاية VoucherDao")
            sys.exit(1)
        new_vtxt = vtxt[:close_idx] + "\n" + "\n".join(v_snips) + vtxt[close_idx:]
        new_vtxt, _ = ensure_imports(new_vtxt, ["androidx.lifecycle.LiveData", "androidx.room.Query", "java.util.List"])
        writer.write(p_vdao, new_vtxt)

    # 6. AccountingEngine.java
    print("\n=== 6) AccountingEngine.java ===")
    aetxt = p_ae.read_text(encoding="utf-8")
    ae_add = []
    if "normalizePaymentLegsSync" not in aetxt:
        ae_add.append(NORMALIZE_HELPERS_JAVA)
    if "postSalesInvoiceMultiSync" not in aetxt:
        ae_add.append(POST_SALES_MULTI_JAVA)
    if "postPurchaseInvoiceMultiSync" not in aetxt:
        ae_add.append(POST_PURCHASE_MULTI_JAVA)
    if not ae_add:
        print("[SKIPPED] دوال الدفع المتعدد موجودة مسبقاً في AccountingEngine.")
    else:
        close_idx = find_top_level_type_close(aetxt, "AccountingEngine")
        if close_idx == -1:
            print("[ERROR] تعذّر تحديد نهاية AccountingEngine")
            sys.exit(1)
        new_aetxt = aetxt[:close_idx] + "\n".join(ae_add) + aetxt[close_idx:]
        new_aetxt, _ = ensure_imports(new_aetxt, [
            "androidx.annotation.NonNull",
            "androidx.annotation.Nullable",
            "com.hpp.accountantpro.ui.sales.PaymentLeg",
            "java.util.ArrayList",
            "java.util.List",
        ])
        writer.write(p_ae, new_aetxt)

    # 7. AppRepository.java
    print("\n=== 7) AppRepository.java ===")
    rtxt = p_repo.read_text(encoding="utf-8")
    if "processInvoicePostingMulti" in rtxt:
        print("[SKIPPED] processInvoicePostingMulti موجودة مسبقاً.")
    else:
        close_idx = find_top_level_type_close(rtxt, "AppRepository")
        if close_idx == -1:
            print("[ERROR] تعذّر تحديد نهاية AppRepository")
            sys.exit(1)
        new_rtxt = rtxt[:close_idx] + APP_REPO_MULTI_JAVA + rtxt[close_idx:]
        new_rtxt, _ = ensure_imports(new_rtxt, [
            "androidx.annotation.NonNull",
            "androidx.annotation.Nullable",
            "com.hpp.accountantpro.ui.sales.PaymentLeg",
            "java.util.List",
            "java.util.function.Consumer",
        ])
        writer.write(p_repo, new_rtxt)

    # 8. SalesViewModel.java
    print("\n=== 8) SalesViewModel.java ===")
    vmtxt = p_vm.read_text(encoding="utf-8")
    vm_changed = False
    if "confirmPostingMulti" not in vmtxt:
        close_idx = find_top_level_type_close(vmtxt, "SalesViewModel")
        if close_idx == -1:
            print("[ERROR] تعذّر تحديد نهاية SalesViewModel")
            sys.exit(1)
        vmtxt = vmtxt[:close_idx] + SALES_VM_MULTI_JAVA + vmtxt[close_idx:]
        vm_changed = True
    if "printInvoiceReceipt(header, details, currentUser, partnerName" not in vmtxt:
        pm = extract_method(vmtxt, r"\bvoid\s+printInvoice\s*\(")
        if not pm:
            print("[ERROR] تعذّر العثور على printInvoice في SalesViewModel")
            sys.exit(1)
        s, e, _, _ = pm
        vmtxt = vmtxt[:s] + SALES_VM_PRINT_JAVA + vmtxt[e:]
        vm_changed = True
    if vm_changed:
        vmtxt, _ = ensure_imports(vmtxt, [
            "androidx.annotation.Nullable",
            "java.util.HashMap",
            "java.util.List",
            "java.util.Map",
        ])
        writer.write(p_vm, vmtxt)
    else:
        print("[SKIPPED] SalesViewModel محدّث مسبقاً.")

    # 9. InvoiceFragment.java
    print("\n=== 9) InvoiceFragment.java ===")
    ftxt = p_frag.read_text(encoding="utf-8")
    f_changed = False
    if "REQ_MULTI_PAYMENT_" not in ftxt:
        ovc = extract_method(ftxt, r"\bvoid\s+onViewCreated\s*\(")
        if not ovc:
            print("[ERROR] تعذّر العثور على onViewCreated في InvoiceFragment")
            sys.exit(1)
        s, e, open_b, body = ovc
        sup_m = re.search(r"super\.onViewCreated\([^;]*\);\s*", body)
        ins_pos = (s + sup_m.end()) if sup_m else (open_b + 1)
        prefix = "" if sup_m else "\n"
        ftxt = ftxt[:ins_pos] + prefix + FRAG_LISTENER_JAVA + ftxt[ins_pos:]
        f_changed = True

    old_vis_pattern = re.compile(
        r"(if\s*\(\s*isCashPayment\s*\)\s*\{[\s\S]*?binding\.btnAddVoucher\.setVisibility\()\s*View\.GONE\s*(\)\s*;)"
    )
    if old_vis_pattern.search(ftxt):
        ftxt = old_vis_pattern.sub(r"\1isPosted ? View.GONE : View.VISIBLE\2", ftxt, count=1)
        f_changed = True

    if "MultiPaymentBottomSheetFragment.newInstance" not in ftxt:
        spm = extract_method(ftxt, r"\bvoid\s+showPaymentBottomSheet\s*\(")
        if not spm:
            print("[ERROR] تعذّر العثور على showPaymentBottomSheet في InvoiceFragment")
            sys.exit(1)
        s, e, _, _ = spm
        ftxt = ftxt[:s] + FRAG_SHOW_SHEET_JAVA + ftxt[e:]
        f_changed = True

    if f_changed:
        ftxt, _ = ensure_imports(ftxt, ["java.util.ArrayList"])
        writer.write(p_frag, ftxt)
    else:
        print("[SKIPPED] InvoiceFragment محدّث مسبقاً.")

    # 10. PdfReportManager.java
    print("\n=== 10) PdfReportManager.java ===")
    pdftxt = p_pdf.read_text(encoding="utf-8")
    if "drawInvoiceTableHeader" in pdftxt:
        print("[SKIPPED] PdfReportManager محدّث مسبقاً.")
    else:
        pm = extract_method(pdftxt, r"\bvoid\s+printInvoice\s*\(")
        if not pm:
            print("[ERROR] تعذّر العثور على printInvoice في PdfReportManager")
            sys.exit(1)
        s, e, _, _ = pm
        new_pdftxt = pdftxt[:s] + PDF_PRINT_INVOICE_JAVA + pdftxt[e:]
        new_pdftxt, _ = ensure_imports(new_pdftxt, [
            "android.os.Looper",
            "androidx.annotation.Nullable",
            "com.hpp.accountantpro.data.AppDatabase",
            "com.hpp.accountantpro.data.entities.Box",
            "com.hpp.accountantpro.data.entities.Partner",
            "com.hpp.accountantpro.data.entities.Voucher",
            "com.hpp.accountantpro.data.enums.InvoiceType",
            "java.util.HashMap",
            "java.util.Map",
        ])
        writer.write(p_pdf, new_pdftxt)

    # 11. ThermalPrinterManager.java
    print("\n=== 11) ThermalPrinterManager.java ===")
    ttxt = p_thermal.read_text(encoding="utf-8")
    if "Map<String, String> boxNames" in ttxt:
        print("[SKIPPED] ThermalPrinterManager محدّث مسبقاً.")
    else:
        pm = extract_method(ttxt, r"\bvoid\s+printInvoiceReceipt\s*\(")
        bm = extract_method(ttxt, r"\bbyte\[\]\s+buildEscPosInvoiceBytes\s*\(")
        if not pm or not bm:
            print("[ERROR] تعذّر العثور على دوال طباعة الفاتورة في ThermalPrinterManager")
            sys.exit(1)
        # نستبدل الأبعد أولاً حتى لا تتغير الإزاحات
        replacements = sorted([
            (pm[0], pm[1], THERMAL_PRINT_METHODS_JAVA),
            (bm[0], bm[1], THERMAL_BUILD_BYTES_JAVA),
        ], key=lambda x: x[0], reverse=True)
        new_ttxt = ttxt
        for s, e, rep in replacements:
            new_ttxt = new_ttxt[:s] + rep + new_ttxt[e:]
        new_ttxt, _ = ensure_imports(new_ttxt, [
            "android.os.Looper",
            "androidx.annotation.Nullable",
            "com.hpp.accountantpro.data.AppDatabase",
            "com.hpp.accountantpro.data.entities.Box",
            "com.hpp.accountantpro.data.entities.Partner",
            "com.hpp.accountantpro.data.entities.Voucher",
            "com.hpp.accountantpro.data.enums.InvoiceType",
            "java.util.HashMap",
            "java.util.Map",
        ])
        writer.write(p_thermal, new_ttxt)

    print("\n=== اكتمل التنفيذ ===")
    if writer.created_dir:
        print(f"[BACKUP] النسخة الاحتياطية في: {writer.backup_dir.relative_to(root)}")


if __name__ == "__main__":
    main()
