#!/usr/bin/env python3
# -*- coding: utf-8 -*-
import argparse
import datetime
import re
import shutil
import sys
from pathlib import Path


def find_java_file(java_root: Path, filename: str):
    matches = sorted(java_root.rglob(filename))
    if not matches:
        return None
    if len(matches) > 1:
        hpp = [p for p in matches if "hpp" in p.parts]
        chosen = hpp[0] if hpp else matches[0]
        print(f"[WARN] تم العثور على أكثر من نسخة من {filename}، تم اختيار: {chosen}")
        return chosen
    return matches[0]


def get_package(text: str):
    m = re.search(r"^\s*package\s+([\w.]+)\s*;", text, flags=re.MULTILINE)
    return m.group(1) if m else None


def find_matching_brace(text: str, open_idx: int) -> int:
    n = len(text)
    depth = 0
    i = open_idx
    while i < n:
        ch = text[i]
        if ch == "/" and i + 1 < n and text[i + 1] == "/":
            nl = text.find("\n", i + 2)
            i = n if nl == -1 else nl + 1
            continue
        if ch == "/" and i + 1 < n and text[i + 1] == "*":
            end = text.find("*/", i + 2)
            if end == -1:
                return -1
            i = end + 2
            continue
        if ch == '"':
            i += 1
            while i < n:
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == '"':
                    i += 1
                    break
                i += 1
            continue
        if ch == "'":
            i += 1
            while i < n:
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == "'":
                    i += 1
                    break
                i += 1
            continue
        if ch == "{":
            depth += 1
        elif ch == "}":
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
        ch = text[i]
        if ch == "/" and i + 1 < n and text[i + 1] == "/":
            nl = text.find("\n", i + 2)
            i = n if nl == -1 else nl + 1
            continue
        if ch == "/" and i + 1 < n and text[i + 1] == "*":
            end = text.find("*/", i + 2)
            i = n if end == -1 else end + 2
            continue
        if ch == '"':
            i += 1
            while i < n:
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == '"':
                    i += 1
                    break
                i += 1
            continue
        if ch == "'":
            i += 1
            while i < n:
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == "'":
                    i += 1
                    break
                i += 1
            continue
        m = pattern.match(text, i)
        if m:
            brace_idx = text.find("{", m.end())
            if brace_idx != -1:
                return find_matching_brace(text, brace_idx)
        i += 1
    return -1


def extract_method(text: str, sig_regex: str):
    """يعيد (start_idx, end_idx, open_brace_idx, snippet) متجاوزاً التعليقات والنصوص."""
    pattern = re.compile(sig_regex)
    n = len(text)
    i = 0
    while i < n:
        ch = text[i]
        if ch == "/" and i + 1 < n and text[i + 1] == "/":
            nl = text.find("\n", i + 2)
            i = n if nl == -1 else nl + 1
            continue
        if ch == "/" and i + 1 < n and text[i + 1] == "*":
            end = text.find("*/", i + 2)
            i = n if end == -1 else end + 2
            continue
        if ch == '"':
            i += 1
            while i < n:
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == '"':
                    i += 1
                    break
                i += 1
            continue
        if ch == "'":
            i += 1
            while i < n:
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == "'":
                    i += 1
                    break
                i += 1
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
    for imp in imports_list:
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
        self.backup_dir = root / f".backup_multi_payment_{ts}"
        self.created_dir = False

    def write(self, path: Path, content: str, is_new: bool = False):
        if self.dry_run:
            tag = "[DRY-RUN CREATE]" if is_new else "[DRY-RUN UPDATE]"
            print(f"{tag} {path.relative_to(self.root)}")
            return
        if path.exists():
            if not self.created_dir:
                self.backup_dir.mkdir(parents=True, exist_ok=True)
                self.created_dir = True
            rel = path.relative_to(self.root)
            dst = self.backup_dir / rel
            dst.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(path, dst)
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content, encoding="utf-8")
        tag = "[CREATED]" if is_new else "[UPDATED]"
        print(f"{tag} {path.relative_to(self.root)}")


def payment_leg_source(sales_pkg: str) -> str:
    return f"""package {sales_pkg};

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.io.Serializable;

public class PaymentLeg implements Serializable {{
    private static final long serialVersionUID = 1L;

    @NonNull public String boxId;
    public double foreignAmount;
    public double exchangeRate;
    @Nullable public String currencySymbol;
    public double localEquivalent;

    public PaymentLeg(@NonNull String boxId,
                      double foreignAmount,
                      double exchangeRate,
                      @Nullable String currencySymbol) {{
        this.boxId = boxId;
        this.foreignAmount = foreignAmount;
        this.exchangeRate = exchangeRate > 0.0 ? exchangeRate : 1.0;
        this.currencySymbol = currencySymbol;
        this.localEquivalent = Math.round(foreignAmount * this.exchangeRate * 100.0) / 100.0;
    }}
}}
"""


NORMALIZE_HELPERS_JAVA = """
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
                double effectiveRate = isBase ? 1.0 : ((Double.isFinite(raw.exchangeRate) && raw.exchangeRate > 0.0 && sameCur) ? raw.exchangeRate : boxRate);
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
            if (result.isEmpty() && fallbackBoxId != null) {
                String bId = resolveBoxIdSync(fallbackBoxId);
                if (bId == null) {
                    throw new IllegalStateException(appContext.getString(R.string.err_select_box));
                }
                Currency boxCur = resolveBoxCurrencySync(bId);
                double boxRate = (boxCur != null && !boxCur.isBaseCurrency && boxCur.exchangeRate > 0.0) ? boxCur.exchangeRate : 1.0;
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
                throw new IllegalStateException("مجموع الدفعات لا يطابق صافي الفاتورة النقدية.");
            }
            if (diff != 0.0 && !result.isEmpty()) {
                NormalizedLeg last = result.get(result.size() - 1);
                last.localEquivalent = round2(last.localEquivalent + diff);
            }
        } else if (totalLocal > round2(netAmount + 0.01)) {
            throw new IllegalStateException("مجموع الدفعات يتجاوز صافي الفاتورة.");
        }
        return result;
    }
"""

APP_REPO_METHOD_JAVA = """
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

SALES_VM_METHOD_JAVA = """
    public void confirmPostingMulti(@Nullable List<PaymentLeg> legs, @Nullable String note) {
        String invId = activeInvoiceId.getValue();
        if (invId == null || invId.isEmpty()) return;

        executor.execute(() -> {
            InvoiceHeader header = db.invoiceDao().getInvoiceHeaderByIdSync(invId);
            if (header == null) return;
            boolean isPurchase = InvoiceType.PURCHASE.name().equals(header.type);
            int okMsg = isPurchase ? R.string.msg_purchase_posted : R.string.msg_invoice_posted;

            repository.processInvoicePostingMulti(
                    invId,
                    legs,
                    note != null ? note.trim() : "",
                    () -> toastMessage.postValue(getApplication().getString(okMsg)),
                    err -> toastMessage.postValue(getApplication().getString(R.string.err_generic, err))
            );
        });
    }
"""

FRAGMENT_LISTENER_JAVA = """        getParentFragmentManager().setFragmentResultListener(
                "REQ_MULTI_PAYMENT",
                getViewLifecycleOwner(),
                (requestKey, bundle) -> {
                    @SuppressWarnings("unchecked")
                    ArrayList<PaymentLeg> legs = (ArrayList<PaymentLeg>) bundle.getSerializable("legs");
                    String note = bundle.getString("note", "");
                    viewModel.setActiveInvoice(invoiceId);
                    viewModel.confirmPostingMulti(legs, note);
                }
        );
"""

SHOW_MULTI_SHEET_JAVA = """    private void showPaymentBottomSheet() {
        boolean hasPartner = observedPartnerId != null && !observedPartnerId.trim().isEmpty();
        String partnerName = binding.tvCustomerName.getText() != null
                ? binding.tvCustomerName.getText().toString() : "";

        MultiPaymentBottomSheetFragment sheet = MultiPaymentBottomSheetFragment.newInstance(
                currentInvoiceNet,
                isPurchaseInvoice,
                hasPartner,
                partnerName,
                customerPreviousBalance
        );
        sheet.show(getParentFragmentManager(), "MULTI_PAYMENT");
    }
"""


def main():
    parser = argparse.ArgumentParser(description="حقن مكونات الدفع المتعدد بأمان واستخراج الأجزاء الناقصة")
    parser.add_argument("--root", default=".", help="مسار جذر المشروع (الافتراضي: المجلد الحالي)")
    parser.add_argument("--dry-run", action="store_true", help="معاينة التغييرات دون تعديل أي ملف")
    parser.add_argument("--apply-wiring", action="store_true", help="حقن ربط AppRepository وSalesViewModel وInvoiceFragment أيضاً")
    parser.add_argument("--force-sheet-swap", action="store_true", help="استبدال showPaymentBottomSheet حتى لو لم يوجد MultiPaymentBottomSheetFragment.java")
    args = parser.parse_args()

    root = Path(args.root).resolve()
    java_root = root / "app" / "src" / "main" / "java"
    if not java_root.is_dir():
        print(f"[ERROR] لم يتم العثور على {java_root} — شغّل السكريبت من جذر المشروع أو مرّر --root <path>.")
        sys.exit(1)

    writer = BackupWriter(root, args.dry_run)

    files = {
        "VoucherDao": find_java_file(java_root, "VoucherDao.java"),
        "AccountingEngine": find_java_file(java_root, "AccountingEngine.java"),
        "AppRepository": find_java_file(java_root, "AppRepository.java"),
        "SalesViewModel": find_java_file(java_root, "SalesViewModel.java"),
        "InvoiceFragment": find_java_file(java_root, "InvoiceFragment.java"),
        "MultiPaymentSheet": find_java_file(java_root, "MultiPaymentBottomSheetFragment.java"),
        "OldPaymentSheet": find_java_file(java_root, "PaymentBottomSheetFragment.java"),
        "PdfReportManager": find_java_file(java_root, "PdfReportManager.java"),
        "ThermalPrinterManager": find_java_file(java_root, "ThermalPrinterManager.java"),
    }

    print("=== الملفات المكتشفة ===")
    for k, p in files.items():
        print(f"  {k}: {p.relative_to(root) if p else 'غير موجود'}")

    # تحديد حزمة PaymentLeg بالاعتماد على InvoiceFragment
    if files["InvoiceFragment"]:
        frag_text = files["InvoiceFragment"].read_text(encoding="utf-8")
        sales_pkg = get_package(frag_text)
        payment_leg_path = files["InvoiceFragment"].parent / "PaymentLeg.java"
    else:
        print("[ERROR] InvoiceFragment.java غير موجود لتحديد حزمة ui.sales.")
        sys.exit(1)

    if not sales_pkg:
        print("[ERROR] تعذّر استخراج package من InvoiceFragment.java.")
        sys.exit(1)

    payment_leg_fqn = f"{sales_pkg}.PaymentLeg"

    # 1. إنشاء PaymentLeg.java
    print("\n=== 1) PaymentLeg.java ===")
    if payment_leg_path.exists():
        print(f"[SKIPPED] موجود مسبقاً: {payment_leg_path.relative_to(root)}")
    else:
        writer.write(payment_leg_path, payment_leg_source(sales_pkg), is_new=True)

    # 2. تحديث VoucherDao.java
    print("\n=== 2) VoucherDao.java ===")
    vdao_path = files["VoucherDao"]
    if vdao_path:
        text = vdao_path.read_text(encoding="utf-8")
        snippets = []
        imports = []
        if "getVouchersByInvoiceIdSync" not in text:
            snippets.append(
                '    @Query("SELECT * FROM vouchers WHERE invoice_id = :invoiceId AND is_deleted = 0 ORDER BY created_at ASC")\n'
                "    List<Voucher> getVouchersByInvoiceIdSync(String invoiceId);\n"
            )
            imports.extend(["androidx.room.Query", "java.util.List"])
        if "getVouchersByInvoiceId(" not in text:
            snippets.append(
                '    @Query("SELECT * FROM vouchers WHERE invoice_id = :invoiceId AND is_deleted = 0 ORDER BY created_at ASC")\n'
                "    LiveData<List<Voucher>> getVouchersByInvoiceId(String invoiceId);\n"
            )
            imports.extend(["androidx.lifecycle.LiveData", "androidx.room.Query", "java.util.List"])
        if not snippets:
            print("[SKIPPED] استعلامات getVouchersByInvoiceId موجودة مسبقاً.")
        else:
            close_idx = find_top_level_type_close(text, "VoucherDao")
            if close_idx == -1:
                print("[ERROR] تعذّر تحديد نهاية interface VoucherDao — لم يُعدَّل الملف.")
            else:
                new_text = text[:close_idx] + "\n" + "\n".join(snippets) + text[close_idx:]
                new_text, added = ensure_imports(new_text, dict.fromkeys(imports))
                if added:
                    print(f"  + imports: {', '.join(added)}")
                writer.write(vdao_path, new_text)
    else:
        print("[SKIPPED] VoucherDao.java غير موجود.")

    # 3. حقن NormalizedLeg + normalizePaymentLegsSync داخل AccountingEngine.java
    print("\n=== 3) AccountingEngine.java (الدوال المساعدة المستقلة فقط) ===")
    ae_path = files["AccountingEngine"]
    ae_text = ""
    if ae_path:
        ae_text = ae_path.read_text(encoding="utf-8")
        needed_symbols = [
            "resolveBoxIdSync",
            "resolveBoxCurrencySync",
            "resolveBoxAccountIdSync",
            "isSameCurrencyAsBox",
            "round2",
            "appContext",
            "err_select_box",
        ]
        missing_sym = [s for s in needed_symbols if not re.search(rf"\b{re.escape(s)}\b", ae_text)]
        if missing_sym:
            print(f"[WARN] تحقق يدوياً من أسماء/توقيعات هذه الرموز في AccountingEngine: {', '.join(missing_sym)}")

        if "normalizePaymentLegsSync" in ae_text:
            print("[SKIPPED] normalizePaymentLegsSync موجودة مسبقاً.")
        else:
            close_idx = find_top_level_type_close(ae_text, "AccountingEngine")
            if close_idx == -1:
                print("[ERROR] تعذّر تحديد نهاية class AccountingEngine — لم يُعدَّل الملف.")
            else:
                ae_pkg = get_package(ae_text)
                imports = ["androidx.annotation.Nullable", "java.util.ArrayList", "java.util.List"]
                if ae_pkg != sales_pkg:
                    imports.append(payment_leg_fqn)
                new_text = ae_text[:close_idx] + NORMALIZE_HELPERS_JAVA + ae_text[close_idx:]
                new_text, added = ensure_imports(new_text, imports)
                if added:
                    print(f"  + imports: {', '.join(added)}")
                writer.write(ae_path, new_text)
    else:
        print("[SKIPPED] AccountingEngine.java غير موجود.")

    # 4. الربط الاختياري (--apply-wiring)
    if args.apply_wiring:
        print("\n=== 4) AppRepository.java (--apply-wiring) ===")
        repo_path = files["AppRepository"]
        if repo_path:
            rtext = repo_path.read_text(encoding="utf-8")
            if "processInvoicePostingMulti" in rtext:
                print("[SKIPPED] processInvoicePostingMulti موجودة مسبقاً.")
            else:
                close_idx = find_top_level_type_close(rtext, "AppRepository")
                if close_idx == -1:
                    print("[ERROR] تعذّر تحديد نهاية class AppRepository.")
                else:
                    rpkg = get_package(rtext)
                    imports = [
                        "androidx.annotation.NonNull",
                        "androidx.annotation.Nullable",
                        "java.util.List",
                        "java.util.function.Consumer",
                    ]
                    if rpkg != sales_pkg:
                        imports.append(payment_leg_fqn)
                    new_text = rtext[:close_idx] + APP_REPO_METHOD_JAVA + rtext[close_idx:]
                    new_text, added = ensure_imports(new_text, imports)
                    if added:
                        print(f"  + imports: {', '.join(added)}")
                    writer.write(repo_path, new_text)
                    print("[WARN] تذكير: يحتاج AppRepository إلى تعريف postPurchaseInvoiceMultiSync وpostSalesInvoiceMultiSync داخل AccountingEngine قبل البناء.")

        print("\n=== 5) SalesViewModel.java (--apply-wiring) ===")
        vm_path = files["SalesViewModel"]
        if vm_path:
            vtext = vm_path.read_text(encoding="utf-8")
            if "confirmPostingMulti" in vtext:
                print("[SKIPPED] confirmPostingMulti موجودة مسبقاً.")
            else:
                close_idx = find_top_level_type_close(vtext, "SalesViewModel")
                if close_idx == -1:
                    print("[ERROR] تعذّر تحديد نهاية class SalesViewModel.")
                else:
                    vpkg = get_package(vtext)
                    imports = ["androidx.annotation.Nullable", "java.util.List"]
                    if vpkg != sales_pkg:
                        imports.append(payment_leg_fqn)
                    new_text = vtext[:close_idx] + SALES_VM_METHOD_JAVA + vtext[close_idx:]
                    new_text, added = ensure_imports(new_text, imports)
                    if added:
                        print(f"  + imports: {', '.join(added)}")
                    writer.write(vm_path, new_text)

        print("\n=== 6) InvoiceFragment.java (--apply-wiring) ===")
        if_path = files["InvoiceFragment"]
        ftext = if_path.read_text(encoding="utf-8")
        changed = False
        if "REQ_MULTI_PAYMENT" not in ftext:
            if not re.search(r"\binvoiceId\b", ftext):
                print("[WARN] تحقق يدوياً من اسم متغير invoiceId داخل InvoiceFragment.java قبل البناء.")
            ovc = extract_method(ftext, r"\bvoid\s+onViewCreated\s*\(")
            if ovc:
                s, e, open_b, body = ovc
                sup_m = re.search(r"super\.onViewCreated\([^;]*\);\s*", body)
                insert_pos = (s + sup_m.end()) if sup_m else (open_b + 1)
                prefix = "\n" if not sup_m else ""
                ftext = ftext[:insert_pos] + prefix + FRAGMENT_LISTENER_JAVA + ftext[insert_pos:]
                ftext, added = ensure_imports(ftext, ["java.util.ArrayList"])
                if added:
                    print(f"  + imports: {', '.join(added)}")
                changed = True
                print("  + تم حقن FragmentResultListener (REQ_MULTI_PAYMENT)")
            else:
                print("[ERROR] لم يتم العثور على onViewCreated داخل InvoiceFragment.java.")
        else:
            print("[SKIPPED] REQ_MULTI_PAYMENT موجود مسبقاً.")

        if files["MultiPaymentSheet"] or args.force_sheet_swap:
            spm = extract_method(ftext, r"\bvoid\s+showPaymentBottomSheet\s*\(")
            if spm:
                s, e, _, _ = spm
                needed_fields = ["observedPartnerId", "isPurchaseInvoice", "currentInvoiceNet", "customerPreviousBalance"]
                miss_f = [f for f in needed_fields if not re.search(rf"\b{f}\b", ftext)]
                if miss_f:
                    print(f"[WARN] تحقق يدوياً من أسماء الحقول التالية في InvoiceFragment: {', '.join(miss_f)}")
                ftext = ftext[:s] + SHOW_MULTI_SHEET_JAVA + ftext[e:]
                changed = True
                print("  + تم تحديث showPaymentBottomSheet()")
            else:
                print("[ERROR] لم يتم العثور على showPaymentBottomSheet() داخل InvoiceFragment.java.")
        else:
            print("[SKIPPED] showPaymentBottomSheet(): لم يُستبدل لأن MultiPaymentBottomSheetFragment.java غير موجود بعد (مرّر --force-sheet-swap عند الحاجة).")

        if changed:
            writer.write(if_path, ftext)

    # 5. استخراج الأجزاء الناقصة لإعداد الحقن النهائي الكامل دون TODO
    report_lines = [
        f"=== Extracted context for full multi-payment patch ===",
        f"Sales package: {sales_pkg}",
        f"MultiPaymentBottomSheetFragment: {files['MultiPaymentSheet'] or 'NOT FOUND'}",
        f"PaymentBottomSheetFragment: {files['OldPaymentSheet'] or 'NOT FOUND'}",
        f"PdfReportManager: {files['PdfReportManager'] or 'NOT FOUND'}",
        f"ThermalPrinterManager: {files['ThermalPrinterManager'] or 'NOT FOUND'}",
        "",
    ]

    if ae_path:
        raw_ae = ae_path.read_text(encoding="utf-8")
        for mname in [
            "postPurchaseInvoiceSync",
            "postSalesInvoiceSync",
            "postVoucherSync",
            "buildInvoiceVoucher",
            "recalculateDerivedBalancesSync",
        ]:
            res = extract_method(raw_ae, rf"\b{mname}\s*\(")
            report_lines.append(f"--- AccountingEngine.{mname} ---")
            report_lines.append(res[3] if res else "[NOT FOUND]")
            report_lines.append("")

        rev_matches = re.findall(r"\b(?:reverse|cancel)\w*Invoice\w*\s*\(", raw_ae)
        for sig in dict.fromkeys(rev_matches):
            name = sig.split("(")[0].strip()
            res = extract_method(raw_ae, rf"\b{re.escape(name)}\s*\(")
            report_lines.append(f"--- AccountingEngine.{name} ---")
            report_lines.append(res[3] if res else "[NOT FOUND]")
            report_lines.append("")

    if files["AppRepository"]:
        raw_repo = files["AppRepository"].read_text(encoding="utf-8")
        for mname in ["processPurchasePosting", "processSalesPosting", "processInvoicePosting"]:
            res = extract_method(raw_repo, rf"\b{mname}\s*\(")
            if res:
                report_lines.append(f"--- AppRepository.{mname} ---")
                report_lines.append(res[3])
                report_lines.append("")

    if files["InvoiceFragment"]:
        raw_if = files["InvoiceFragment"].read_text(encoding="utf-8")
        for mname in ["showPaymentBottomSheet", "onViewCreated"]:
            res = extract_method(raw_if, rf"\bvoid\s+{mname}\s*\(")
            report_lines.append(f"--- InvoiceFragment.{mname} ---")
            report_lines.append(res[3] if res else "[NOT FOUND]")
            report_lines.append("")

    if files["PdfReportManager"]:
        pdf_lines = files["PdfReportManager"].read_text(encoding="utf-8").splitlines()
        report_lines.append("--- PdfReportManager.java (lines 200-270) ---")
        report_lines.extend(f"{idx+1}: {pdf_lines[idx]}" for idx in range(199, min(270, len(pdf_lines))))
        report_lines.append("")

    report_path = root / "extracted_for_full_patch.txt"
    if args.dry_run:
        print(f"\n[DRY-RUN] سيتم إنشاء التقرير: {report_path.name}")
    else:
        report_path.write_text("\n".join(report_lines), encoding="utf-8")
        print(f"\n[REPORT] تم استخراج الأجزاء الناقصة إلى: {report_path.name}")
        if writer.created_dir:
            print(f"[BACKUP] حُفظت النسخة الاحتياطية في: {writer.backup_dir.relative_to(root)}")


if __name__ == "__main__":
    main()
