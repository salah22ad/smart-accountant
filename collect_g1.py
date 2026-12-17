import pathlib

targets = {
    "AppDatabase.java",
    "AccountingEngine.java",
    "AppRepository.java",
    "InvoiceHeader.java",
    "Box.java",
    "Currency.java",
    "Partner.java",
    "Shift.java",
    "InvoiceDao.java",
    "ReportsDao.java",
    "DashboardDao.java",
    "BoxDao.java",
    "ProductDao.java",
    "StoreDao.java",
    "CurrencyDao.java",
    "ShiftDao.java",
    "CashTransferBottomSheet.java",
    "QuickVoucherBottomSheet.java",
    "ShiftClosingBottomSheet.java",
    "InvoiceFragment.java",
    "SalesViewModel.java",
    "fragment_invoice.xml",
    "bottom_sheet_shift_closing.xml",
}

root = pathlib.Path("app/src/main")
out = []
found = set()

for p in sorted(root.rglob("*")):
    if p.is_file() and p.name in targets:
        found.add(p.name)
        out.append(f"\n{'='*70}\nFILE: {p.as_posix()}\n{'='*70}\n")
        out.append(p.read_text(encoding="utf-8", errors="replace"))

pathlib.Path("g1_targets.txt").write_text("".join(out), encoding="utf-8")
missing = sorted(targets - found)
print(f"✅ تم تجميع {len(found)} ملفاً في g1_targets.txt ({pathlib.Path('g1_targets.txt').stat().st_size // 1024} KB)")
if missing:
    print("ℹ️ أسماء ملفات غير موجودة بهذا الاسم بالضبط:", ", ".join(missing))
