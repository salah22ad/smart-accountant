# فهرس تغييرات صافي برو حتى 26 ديسمبر 2026

التواريخ حسب Git. تُقارن عمليات الدمج بالأب الأول. افتح رابط الكوميت لعرض الفروق. الأسماء مختصرة بمسار المجلد المشترك لكل مجموعة.

A إضافة · M تعديل · D حذف · R نقل أو إعادة تسمية. لا يدل تسجيل التغيير على نجاح البناء أو نشره.

## استكمال مراجع القسم الخامس حتى P1-1 (45)

### 2026-12-17 · [8c4fd62](https://github.com/salah22ad/smart-accountant/commit/8c4fd62cc4d5389cbd28ecbc500221980724c024) · docs(handover): record G1-09b/11/17..20 ViewModel & UI commit fca55f8 - Phase G.1 complete

- `./` — `M PROJECT_HANDOVER_LOG.md`

### 2026-12-18 · [954ddf4](https://github.com/salah22ad/smart-accountant/commit/954ddf445945d222e1c77e972526203c5db1e1e9) · feat(payment): add multi-box/multi-currency invoice payment and voucher breakdown printing

- `.backup_full_multi_payment_20261218_030819/app/src/main/java/com/hpp/accountantpro/accounting/` — `A AccountingEngine.java`
- `.backup_full_multi_payment_20261218_030819/app/src/main/java/com/hpp/accountantpro/data/` — `A AppRepository.java`
- `.backup_full_multi_payment_20261218_030819/app/src/main/java/com/hpp/accountantpro/data/dao/` — `A VoucherDao.java`
- `.backup_full_multi_payment_20261218_030819/app/src/main/java/com/hpp/accountantpro/ui/sales/` — `A InvoiceFragment.java`، `A SalesViewModel.java`
- `.backup_full_multi_payment_20261218_030819/app/src/main/java/com/hpp/accountantpro/utils/` — `A PdfReportManager.java`، `A ThermalPrinterManager.java`
- `.backup_full_multi_payment_20261218_030819/app/src/main/res/values-ar/` — `A strings.xml`
- `.backup_full_multi_payment_20261218_030819/app/src/main/res/values/` — `A strings.xml`
- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`
- `app/src/main/java/com/hpp/accountantpro/data/` — `M AppRepository.java`
- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M VoucherDao.java`
- `app/src/main/java/com/hpp/accountantpro/ui/sales/` — `M InvoiceFragment.java`، `A MultiPaymentBottomSheetFragment.java`، `A PaymentLeg.java`، `M SalesViewModel.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PdfReportManager.java`، `M ThermalPrinterManager.java`
- `app/src/main/res/layout/` — `A item_payment_leg.xml`، `A sheet_multi_payment.xml`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`
- `./` — `A apply_full_multi_payment.py`، `A bundle_for_patch.txt`، `A mc_final_slices.txt`، `A mc_missing_slices.txt`، `A mc_phase1_details.txt`، `A mc_phase2_details.txt`، `A multi_currency_context.txt`، `A patch_multi_payment.py`

### 2026-12-18 · [bdc66d7](https://github.com/salah22ad/smart-accountant/commit/bdc66d74b370a8d62d5799fac9253991b8d7e90e) · fix(payment): make multi-payment sheet opaque and improve box currency matching

- `app/src/main/java/com/hpp/accountantpro/ui/sales/` — `M MultiPaymentBottomSheetFragment.java`
- `app/src/main/res/drawable/` — `A bg_multi_payment_sheet.xml`، `M bg_sheet_handle.xml`
- `app/src/main/res/layout/` — `M item_payment_leg.xml`، `M sheet_multi_payment.xml`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values-night/` — `M colors.xml`
- `app/src/main/res/values/` — `M colors.xml`، `M strings.xml`

### 2026-12-18 · [72a6d14](https://github.com/salah22ad/smart-accountant/commit/72a6d14d680a990a93d2c6dd22ee7625f4566035) · feat(payment): support all active currencies per box, cash change toggle, IME inset fix, and shift drawer breakdown

- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`
- `app/src/main/java/com/hpp/accountantpro/data/` — `M AppRepository.java`
- `app/src/main/java/com/hpp/accountantpro/ui/sales/` — `M InvoiceFragment.java`، `M MultiPaymentBottomSheetFragment.java`، `M PaymentLeg.java`، `M SalesViewModel.java`
- `app/src/main/java/com/hpp/accountantpro/ui/vouchers/` — `M ShiftClosingBottomSheet.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PdfReportManager.java`، `M ShiftClosingHelper.java`، `M ThermalPrinterManager.java`
- `app/src/main/res/layout/` — `M sheet_multi_payment.xml`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-18 · [3b9c603](https://github.com/salah22ad/smart-accountant/commit/3b9c6032038fffc8816bdc2b5eeeba96db002c9c) · fix(res): escape ampersand in multi_payment_confirm_with_change_fmt

- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-18 · [0282e98](https://github.com/salah22ad/smart-accountant/commit/0282e981d21aa52b418de26001c4976ce0550b25) · fix(accounts): parse opening balance with NumericInputHelper to support commas and Arabic digits

- `app/src/main/java/com/hpp/accountantpro/ui/accounts/` — `M AccountsActivity.java`

### 2026-12-18 · [aa0a3ea](https://github.com/salah22ad/smart-accountant/commit/aa0a3eabe60daa1ebf4dfe1ead8a724d4decf862) · fix(inventory): parse stock audit quantity with NumericInputHelper

- `app/src/main/java/com/hpp/accountantpro/ui/inventory/` — `M StockAuditBottomSheet.java`

### 2026-12-18 · [85e5992](https://github.com/salah22ad/smart-accountant/commit/85e5992b826ee1a15c6d0924569ec988cd4de0fb) · fix(vouchers): parse voucher amount with NumericInputHelper

- `app/src/main/java/com/hpp/accountantpro/ui/vouchers/` — `M VoucherActivity.java`

### 2026-12-18 · [149b5af](https://github.com/salah22ad/smart-accountant/commit/149b5af45f358afadf9463d39f38a8ef20df174c) · fix(multi-payment): display box balance hint with the selected option currency symbol

- `app/src/main/java/com/hpp/accountantpro/ui/sales/` — `M MultiPaymentBottomSheetFragment.java`

### 2026-12-18 · [992fb43](https://github.com/salah22ad/smart-accountant/commit/992fb431a1fa24b18da2f3d7760934f2049794f2) · fix(vouchers): apply selected cash box currency and exchange rate in QuickExpenseBottomSheet

- `app/src/main/java/com/hpp/accountantpro/ui/vouchers/` — `M QuickExpenseBottomSheet.java`

### 2026-12-19 · [e4e2e44](https://github.com/salah22ad/smart-accountant/commit/e4e2e4438ac113e90a20462efd32d4956b3e2d59) · fix(partners): include BOTH/creditor negative balances in getPartnersWithDebtSync

- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M PartnerDao.java`

### 2026-12-19 · [9a52a64](https://github.com/salah22ad/smart-accountant/commit/9a52a648cfc67a2a71759fa55e368279ef02a157) · fix(returns): block duplicate returns on already returned invoices in preselect and submitReturn

- `app/src/main/java/com/hpp/accountantpro/ui/sales/` — `M InvoiceReturnBottomSheet.java`

### 2026-12-19 · [10896a5](https://github.com/salah22ad/smart-accountant/commit/10896a5055e92af3b142dad7a868d8d04d752326) · feat(invoice-dao): add queries to count posted returns and sum returned quantities per line

- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M InvoiceDao.java`

### 2026-12-19 · [14c7e69](https://github.com/salah22ad/smart-accountant/commit/14c7e69c67519a7d278f8f81055e075a1f629166) · fix(returns): hide already returned invoices from pick list in loadPostedInvoices

- `app/src/main/java/com/hpp/accountantpro/data/` — `M AppDatabase.java`
- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M AccountDao.java`، `M AuditLogDao.java`
- `app/src/main/java/com/hpp/accountantpro/ui/sales/` — `M InvoiceReturnBottomSheet.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M DemoDataSeeder.java`

### 2026-12-19 · [d0a6400](https://github.com/salah22ad/smart-accountant/commit/d0a64006a0f00b779ade860d6f57edf96ebdeae2) · upload missing commits

- `.backup_full_multi_payment_20261218_030819/app/src/main/java/com/hpp/accountantpro/accounting/` — `D AccountingEngine.java`
- `.backup_full_multi_payment_20261218_030819/app/src/main/java/com/hpp/accountantpro/data/` — `D AppRepository.java`
- `.backup_full_multi_payment_20261218_030819/app/src/main/java/com/hpp/accountantpro/data/dao/` — `D VoucherDao.java`
- `.backup_full_multi_payment_20261218_030819/app/src/main/java/com/hpp/accountantpro/ui/sales/` — `D InvoiceFragment.java`، `D SalesViewModel.java`
- `.backup_full_multi_payment_20261218_030819/app/src/main/java/com/hpp/accountantpro/utils/` — `D PdfReportManager.java`، `D ThermalPrinterManager.java`
- `.backup_full_multi_payment_20261218_030819/app/src/main/res/values-ar/` — `D strings.xml`
- `.backup_full_multi_payment_20261218_030819/app/src/main/res/values/` — `D strings.xml`
- `./` — `D apply_full_multi_payment.py`، `D bundle_for_patch.txt`، `D collect_g1.py`، `D fix_build_f.py`، `D g1_targets.txt`، `D mc_final_slices.txt`، `D mc_missing_slices.txt`، `D mc_phase1_details.txt`، `D mc_phase2_details.txt`، `D multi_currency_context.txt`، `D patch_multi_payment.py`

### 2026-12-19 · [9a6d80b](https://github.com/salah22ad/smart-accountant/commit/9a6d80ba26659dc25f95fbfc4c931171b2f334ed) · fix(vouchers): use data.entities.Box and boxDao in QuickExpenseBottomSheet

- `app/src/main/java/com/hpp/accountantpro/ui/vouchers/` — `M QuickExpenseBottomSheet.java`

### 2026-12-19 · [32987db](https://github.com/salah22ad/smart-accountant/commit/32987dbd41195084e3439cdb48812acf862ddb90) · fix(vouchers): replace cur.isBase with cur.isBaseCurrency in QuickExpenseBottomSheet

- `app/src/main/java/com/hpp/accountantpro/ui/vouchers/` — `M QuickExpenseBottomSheet.java`

### 2026-12-19 · [f94a37d](https://github.com/salah22ad/smart-accountant/commit/f94a37d7ba56f7913213939121a31bd62e363a56) · feat(accounts): add accountant warning banner and restrict parent accounts to ranks 2-3

- `app/src/main/java/com/hpp/accountantpro/ui/accounts/` — `M AccountsActivity.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M SapAccountGuard.java`
- `app/src/main/res/layout/` — `M dialog_add_account.xml`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values-night/` — `M colors.xml`
- `app/src/main/res/values/` — `M colors.xml`، `M strings.xml`

### 2026-12-19 · [3258504](https://github.com/salah22ad/smart-accountant/commit/3258504d8d87f6f6faccd85364cef3d5fbf7ae87) · feat(db): enforce rank-4 hierarchy seeding and safe historical journal reassignment

- `app/src/main/java/com/hpp/accountantpro/data/` — `M AppDatabase.java`

### 2026-12-19 · [34a6e90](https://github.com/salah22ad/smart-accountant/commit/34a6e90df578ed083553d3725a944aea8c80ff09) · feat(account-dao): add reassignJournalAccountSync for rank-4 migration

- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M AccountDao.java`

### 2026-12-19 · [0b36bcc](https://github.com/salah22ad/smart-accountant/commit/0b36bcc9a73dc1b6c28b0c439e2a9f39315bec72) · fix(accounts): enforce ancestry parent guard, async save errors, and English warning string

- `.audit_backups/20261219_044218/app/src/main/java/com/hpp/accountantpro/ui/sales/` — `A SalesViewModel.java`
- `.audit_backups/20261219_044218/app/src/main/java/com/hpp/accountantpro/ui/settings/` — `A UserEditorBottomSheet.java`
- `.audit_backups/20261219_044218/app/src/main/java/com/hpp/accountantpro/ui/vouchers/` — `A CashTransferBottomSheet.java`، `A QuickExpenseBottomSheet.java`، `A QuickVoucherBottomSheet.java`، `A ShiftClosingBottomSheet.java`، `A VoucherActivity.java`
- `.audit_backups/20261219_044218/app/src/main/res/values-ar/` — `A strings.xml`
- `.audit_backups/20261219_044218/app/src/main/res/values-night/` — `A colors.xml`
- `.audit_backups/20261219_044218/app/src/main/res/values/` — `A strings.xml`
- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`
- `app/src/main/java/com/hpp/accountantpro/data/` — `M AppDatabase.java`، `M AppRepository.java`
- `app/src/main/java/com/hpp/accountantpro/ui/accounts/` — `M AccountsViewModel.java`
- `app/src/main/java/com/hpp/accountantpro/ui/sales/` — `M SalesViewModel.java`
- `app/src/main/java/com/hpp/accountantpro/ui/settings/` — `M UserEditorBottomSheet.java`
- `app/src/main/java/com/hpp/accountantpro/ui/vouchers/` — `M CashTransferBottomSheet.java`، `M QuickExpenseBottomSheet.java`، `M QuickVoucherBottomSheet.java`، `M ShiftClosingBottomSheet.java`، `M VoucherActivity.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M SapAccountGuard.java`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values-night/` — `M colors.xml`
- `app/src/main/res/values/` — `M strings.xml`
- `./` — `A apply_fixes_part5.py`، `A audit_missing_snippets.txt`، `A patch_step0_item1_hotfix.py`، `A split_audit.py`

### 2026-12-19 · [aa33487](https://github.com/salah22ad/smart-accountant/commit/aa33487c4a8c5cdb2c1629d15162718df6b1217b) · fix(vouchers): filter control subtrees in vouchers and validate counterpart selection

- `app/src/main/java/com/hpp/accountantpro/utils/` — `M SapAccountGuard.java`

### 2026-12-19 · [78b663b](https://github.com/salah22ad/smart-accountant/commit/78b663bfd6a012c1aa8a5623546275a2c60a0fa2) · feat(boxes): add BoxesBanksBottomSheet with balanced opening entries and Settings/Drawer access

- `app/src/main/java/com/hpp/accountantpro/ui/main/` — `M MainActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/settings/` — `M SettingsActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/vouchers/` — `A BoxesBanksBottomSheet.java`
- `app/src/main/res/layout/` — `M activity_settings.xml`، `A item_box_bank_row.xml`، `A sheet_boxes_banks.xml`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-19 · [c00bc6e](https://github.com/salah22ad/smart-accountant/commit/c00bc6e554ded662c68189426d66f4b1087728f9) · chore: untrack temp audit backups and patch scripts

- `.audit_backups/20261219_044218/app/src/main/java/com/hpp/accountantpro/ui/sales/` — `D SalesViewModel.java`
- `.audit_backups/20261219_044218/app/src/main/java/com/hpp/accountantpro/ui/settings/` — `D UserEditorBottomSheet.java`
- `.audit_backups/20261219_044218/app/src/main/java/com/hpp/accountantpro/ui/vouchers/` — `D CashTransferBottomSheet.java`، `D QuickExpenseBottomSheet.java`، `D QuickVoucherBottomSheet.java`، `D ShiftClosingBottomSheet.java`، `D VoucherActivity.java`
- `.audit_backups/20261219_044218/app/src/main/res/values-ar/` — `D strings.xml`
- `.audit_backups/20261219_044218/app/src/main/res/values-night/` — `D colors.xml`
- `.audit_backups/20261219_044218/app/src/main/res/values/` — `D strings.xml`
- `./` — `M .gitignore`، `D apply_fixes_part5.py`، `D audit_missing_snippets.txt`، `D patch_step0_item1_hotfix.py`، `D split_audit.py`

### 2026-12-19 · [d89c914](https://github.com/salah22ad/smart-accountant/commit/d89c9142ef30ab7a56239f922ac390a0981e5368) · fix(accounts): wire async save callbacks, ancestry guard, numeric validation, and collision-safe codes

- `app/src/main/java/com/hpp/accountantpro/ui/accounts/` — `M AccountsActivity.java`، `M AccountsViewModel.java`

### 2026-12-19 · [bcfe680](https://github.com/salah22ad/smart-accountant/commit/bcfe680d47026e51d9458f7eb4ca38734ae52226) · fix(accounting): resolve rank-4 leaf accounts in opening stock and opening balance entries

- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`

### 2026-12-19 · [9754253](https://github.com/salah22ad/smart-accountant/commit/975425384c3825b43f61af7737f9c6451f7a7543) · fix(vouchers): filter COGS subtree and inactive accounts in QuickExpenseBottomSheet

- `app/src/main/java/com/hpp/accountantpro/ui/vouchers/` — `M QuickExpenseBottomSheet.java`

### 2026-12-19 · [cf0068a](https://github.com/salah22ad/smart-accountant/commit/cf0068a5da712f68387673f06639b64e73002a9b) · fix(strings): add missing err_account_code_exists resource

- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-19 · [5606116](https://github.com/salah22ad/smart-accountant/commit/56061163b7d5ae014cefb9d7312fff407f143e4f) · chore: untrack temp audit scripts and backups and update .gitignore

- `./` — `M .gitignore`

### 2026-12-19 · [0520842](https://github.com/salah22ad/smart-accountant/commit/0520842ba3922969ad7c3489234a641ec60d1904) · fix(accounts): enforce ancestry parent guard, safe numeric parse, async save callbacks, and unique code check

- `app/src/main/java/com/hpp/accountantpro/ui/accounts/` — `M AccountsActivity.java`، `M AccountsViewModel.java`

### 2026-12-19 · [e2a3cbd](https://github.com/salah22ad/smart-accountant/commit/e2a3cbd10761977554ac723b781c5f3f74f996b7) · fix(accounting): resolve rank-4 leaf accounts in opening stock and account opening balance entries

- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`

### 2026-12-19 · [730689b](https://github.com/salah22ad/smart-accountant/commit/730689b0a8bb5a611596a97e0b6a43f29815171a) · fix(accounts): remove duplicate guard variable in AccountsViewModel and redundant line in AccountingEngine

- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`
- `app/src/main/java/com/hpp/accountantpro/ui/accounts/` — `M AccountsViewModel.java`

### 2026-12-19 · [eb8ce31](https://github.com/salah22ad/smart-accountant/commit/eb8ce31c4adaded4dc6edcff13edf5e412e64662) · fix(db): seed 110101 main box and 110401 main store statically and remove ' - فرعي' suffix

- `app/src/main/java/com/hpp/accountantpro/data/` — `M AppDatabase.java`

### 2026-12-19 · [6870625](https://github.com/salah22ad/smart-accountant/commit/68706259af1c9d601600bfa976ee368d27104cef) · chore(accounting): remove redundant capAcc resolve block in recordOpeningStockSync

- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`

### 2026-12-19 · [216e412](https://github.com/salah22ad/smart-accountant/commit/216e41264d380281718e55f23279aa0b35516933) · chore(accounts): remove unused parentById map in AccountsActivity

- `app/src/main/java/com/hpp/accountantpro/ui/accounts/` — `M AccountsActivity.java`

### 2026-12-19 · [65159c1](https://github.com/salah22ad/smart-accountant/commit/65159c1797309e53ca9ba5273a74f870411fe6f7) · feat(inventory): allow creating a warehouse directly from AddProductActivity

- `app/src/main/java/com/hpp/accountantpro/ui/inventory/` — `M AddProductActivity.java`، `M ProductViewModel.java`
- `app/src/main/res/layout/` — `M activity_add_product.xml`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-19 · [213280b](https://github.com/salah22ad/smart-accountant/commit/213280b22a01781ab7d6e6be8e5af04deb121554) · add bag and backet units

- `app/src/main/java/com/hpp/accountantpro/utils/` — `M CatalogPrefsHelper.java`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-19 · [a9cebae](https://github.com/salah22ad/smart-accountant/commit/a9cebae06b073080131e6a207c02437af8c28254) · fix unit bag

- `app/src/main/java/com/hpp/accountantpro/utils/` — `M CatalogPrefsHelper.java`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`
- `app/src/test/java/com/hpp/accountantpro/` — `D PhaseAVerificationTest.java`، `D PhaseBVerificationTest.java`، `D PhaseCVerificationTest.java`، `D UnitConversionVerificationTest.java`

### 2026-12-19 · [b6f05bf](https://github.com/salah22ad/smart-accountant/commit/b6f05bf9152719ad183c0d33313955c419cd52cf) · readd test

- `app/src/test/java/com/hpp/accountantpro/` — `A PhaseAVerificationTest.java`، `A PhaseBVerificationTest.java`، `A PhaseCVerificationTest.java`، `A UnitConversionVerificationTest.java`

### 2026-12-19 · [3dac62c](https://github.com/salah22ad/smart-accountant/commit/3dac62cb35447301150e74edb34c15b7101908de) · fix unit_packet

- `app/src/main/java/com/hpp/accountantpro/utils/` — `M CatalogPrefsHelper.java`

### 2026-12-19 · [a9163d3](https://github.com/salah22ad/smart-accountant/commit/a9163d3bcea45b0283f9598b0e8c14d533905f48) · fix QuickVoucherBottomSheet

- `app/src/main/java/com/hpp/accountantpro/ui/vouchers/` — `M QuickVoucherBottomSheet.java`، `M VoucherActivity.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M SapAccountGuard.java`
- `app/src/test/java/com/hpp/accountantpro/` — `M UnitConversionVerificationTest.java`

### 2026-12-19 · [e5e509e](https://github.com/salah22ad/smart-accountant/commit/e5e509ed62bf9e3243d84ec32206fd11cbaad040) · update handover and fix audit md

- `./` — `M PROJECT_HANDOVER_LOG.md`، `A SAFI_PRO_FIX_PLAN_2026-12-19.md`، `A SAFI_PRO_FULL_AUDIT_2026-12-19.md`

### 2026-12-19 · [bd17ad4](https://github.com/salah22ad/smart-accountant/commit/bd17ad4a94dedc50fd5eb62560b318db01d99b30) · update handover 1& 2

- `./` — `A PROJECT_HANDOVER_LOG_PHASE_1.md`، `R100 PROJECT_HANDOVER_LOG.md → PROJECT_HANDOVER_LOG_PHASE_2.md`

### 2026-12-19 · [69bce09](https://github.com/salah22ad/smart-accountant/commit/69bce0979eff8b71b0089c405d4db93def036ef5) · repairin b0.3

- `./` — `A DELIVERY_CRITICAL_FIXES.md`
- `app/src/main/java/com/hpp/accountantpro/sync/` — `M CloudSyncEngine.java`

### 2026-12-19 · [051aade](https://github.com/salah22ad/smart-accountant/commit/051aade7310ac89dfc63c416ba273fd02d8e583f) · P1-1 finished

- `.idea/` — `M .gitignore`، `M AndroidProjectSystem.xml`، `M appInsightsSettings.xml`، `M compiler.xml`، `M deploymentTargetSelector.xml`، `M gradle.xml`، `M migrations.xml`، `M misc.xml`، `M runConfigurations.xml`، `M vcs.xml`
- `./` — `M PROJECT_HANDOVER_LOG_PHASE_2.md`، `D Task`، `A Task.py`
- `app/src/main/assets/` — `M adi-registration.properties`
- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`
- `app/src/main/java/com/hpp/accountantpro/data/` — `M AppDatabase.java`
- `app/src/main/java/com/hpp/accountantpro/ui/vouchers/` — `M QuickExpenseBottomSheet.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M AccountConstants.java`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

## بعد آخر تدوين (128)

### 2026-12-19 · [ecdab53](https://github.com/salah22ad/smart-accountant/commit/ecdab535a85c5cc9dbe8ea80d302be432cfacc73) · P1-2: isolate general ledger, reverse payment vouchers update invoice settlement atomically, RBAC-guard reverse button

- `./` — `M Task.py`
- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`
- `app/src/main/java/com/hpp/accountantpro/data/` — `M AppRepository.java`
- `app/src/main/java/com/hpp/accountantpro/ui/reports/` — `M JournalEntriesActivity.java`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-19 · [5f26dae](https://github.com/salah22ad/smart-accountant/commit/5f26dae85200369639a7b83226413266cda1edaa) ·  Batch 4: P1-3 single-path invoices, P1-4 returns, P1-5 sheet-first vouchers, P1-6 product fixes / Batch 5: P1-7 Z-report, P1-8 balances, P1-9 RBAC, P1-10 print/export, P1-11 code collisions, P1-12 UI fixes

- `./` — `M Task.py`
- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`
- `app/src/main/java/com/hpp/accountantpro/data/` — `M AppRepository.java`
- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M DashboardDao.java`
- `app/src/main/java/com/hpp/accountantpro/ui/employees/` — `M EmployeeEditorBottomSheet.java`
- `app/src/main/java/com/hpp/accountantpro/ui/inventory/` — `M AddProductActivity.java`، `M ProductListActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/main/` — `M MainActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/partners/` — `M DebtCollectionBottomSheet.java`، `M PartnersListActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/purchases/` — `M PurchasesActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/reports/` — `M ReportListFragment.java`
- `app/src/main/java/com/hpp/accountantpro/ui/sales/` — `M InvoiceReturnBottomSheet.java`، `M MultiPaymentBottomSheetFragment.java`، `M SalesActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/sales/adapter/` — `M SalesPagerAdapter.java`
- `app/src/main/java/com/hpp/accountantpro/ui/settings/` — `M CurrencyManagerBottomSheet.java`
- `app/src/main/java/com/hpp/accountantpro/ui/vouchers/` — `M CashTransferBottomSheet.java`، `M ShiftClosingBottomSheet.java`، `M VoucherActivity.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M CatalogPrefsHelper.java`، `M ExportHelper.java`، `M PrefsManager.java`، `M ThermalPrinterManager.java`
- `app/src/main/res/layout/` — `M activity_main.xml`، `M activity_print_settings.xml`
- `app/src/main/res/menu/` — `M menu_accounts.xml`، `M menu_statement.xml`

### 2026-12-20 · [67ff1f9](https://github.com/salah22ad/smart-accountant/commit/67ff1f9a88692d10ad3e839eaeb524825108b1eb) · Batch 6: P2-1 dead libs, P2-2 dead files, P2-3 R8 hardening, P2-4 AppExecutors+Singleton, P2-5 memory

- `./` — `D Compilation`
- `app/schemas/com.hpp.accountantpro.data.AppDatabase/` — `A 7.json`
- `app/src/main/java/com/hpp/accountantpro/ui/adapters/` — `D CartAdapter.java`، `D ProductGridAdapter.java`
- `app/src/main/java/com/hpp/accountantpro/ui/purchases/` — `D PurchasesViewModel.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `D NotificationHelper.java`
- `app/src/main/res/layout/` — `D activity_sales_enhanced.xml`، `D content_sales_enhanced.xml`، `D dialog_add_partner.xml`، `D dialog_invoice_settings.xml`، `D dialog_payment_bottom_sheet.xml`، `D dialog_product_search.xml`
- `app/src/main/res/menu/` — `D bottom_nav_menu.xml`، `D menu_reports.xml`، `D menu_users.xml`، `D reports_menu.xml`
- `app/src/main/res/raw/` — `D click.mp3`، `D error.mp3`

### 2026-12-20 · [24c1626](https://github.com/salah22ad/smart-accountant/commit/24c162633c4239d3d1507ee8166a57cd366f5d9c) · Batch 6 finalize: remaining dead files removed, Room schema 7.json exporte

- `app/src/main/java/com/hpp/accountantpro/ui/sales/` — `D PaymentBottomSheetFragment.java`
- `app/src/main/res/raw/` — `R100 app/src/main/res/raw/beep.mp3 → app/src/main/res/raw/click.mp3`، `A error.mp3`

### 2026-12-20 · [3a10744](https://github.com/salah22ad/smart-accountant/commit/3a107448eff0535b427331de002b96658f061560) · Batch 6-v3: strictFullMode+useConstraints, R8 daftree rules, AppExecutors, memory

- `app/` — `M build.gradle.kts`، `M proguard-rules.pro`
- `app/src/main/java/com/hpp/accountantpro/data/` — `M AppRepository.java`
- `app/src/main/java/com/hpp/accountantpro/data/cloud/` — `M CloudAuthRepository.java`، `M CloudEmployeeRepository.java`، `M DeviceSessionWatcher.java`
- `app/src/main/java/com/hpp/accountantpro/data/entities/` — `M Account.java`، `M AppNotification.java`، `M AuditLog.java`، `M BaseEntity.java`، `M Box.java`، `M Currency.java`، `M DocumentSequence.java`، `M Employee.java`، `M InvoiceDetail.java`، `M InvoiceHeader.java`، `M JournalEntry.java`، `M JournalEntryLine.java`، `M Partner.java`، `M Product.java`، `M ProductUnit.java`، `M StockBalance.java`، `M StockMovement.java`، `M Store.java`، `M User.java`، `M Voucher.java`
- `app/src/main/java/com/hpp/accountantpro/data/relations/` — `M InvoiceDetailItem.java`
- `app/src/main/java/com/hpp/accountantpro/ui/accounts/` — `M AccountsActivity.java`، `M AccountsViewModel.java`
- `app/src/main/java/com/hpp/accountantpro/ui/auth/` — `M AuthViewModel.java`
- `app/src/main/java/com/hpp/accountantpro/ui/employees/` — `M EmployeeEditorBottomSheet.java`
- `app/src/main/java/com/hpp/accountantpro/ui/inventory/` — `M AddProductActivity.java`، `M ProductViewModel.java`، `M StockAuditBottomSheet.java`
- `app/src/main/java/com/hpp/accountantpro/ui/main/` — `M MainActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/onboarding/` — `M OnboardingBottomSheet.java`
- `app/src/main/java/com/hpp/accountantpro/ui/partners/` — `M DebtCollectionBottomSheet.java`، `M PartnersViewModel.java`
- `app/src/main/java/com/hpp/accountantpro/ui/reports/` — `M JournalEntriesActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/sales/` — `M InvoiceReturnBottomSheet.java`، `M SalesViewModel.java`
- `app/src/main/java/com/hpp/accountantpro/ui/settings/` — `M CurrencyManagerBottomSheet.java`، `M ResetPasswordBottomSheet.java`، `M ShopProfileActivity.java`، `M UserAuditLogBottomSheet.java`، `M UserEditorBottomSheet.java`
- `app/src/main/java/com/hpp/accountantpro/ui/vouchers/` — `M BoxesBanksBottomSheet.java`، `M CashTransferBottomSheet.java`، `M QuickVoucherBottomSheet.java`، `M ShiftClosingBottomSheet.java`، `M VoucherViewModel.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `A AppExecutors.java`، `M CountryCurrencyResolver.java`، `M ImageMediaManager.java`
- `./` — `M gradle.properties`

### 2026-12-20 · [478b35f](https://github.com/salah22ad/smart-accountant/commit/478b35f67d7020b32d7aca2cd3b81286a1ed2991) · Batch 6-v4: gradle caching in workflows (fix Maven 429)

- `.github/workflows/` — `M Build Debug & Signed APK & AAB.yml`، `M Build Signed APK & AAB.yml`، `M R8 Config Analysis & Reports.yml`

### 2026-12-20 · [654a1af](https://github.com/salah22ad/smart-accountant/commit/654a1afccf61f8b6f9877cd4ca74258d4f6a085f) · Batch 6-v6: fix checkout step injection (duplicate with:)

- `.github/workflows/` — `M Build Debug & Signed APK & AAB.yml`، `M Build Signed APK & AAB.yml`، `M R8 Config Analysis & Reports.yml`

### 2026-12-20 · [3cbe383](https://github.com/salah22ad/smart-accountant/commit/3cbe383f1751e05f776a602dcbc13fa25484f15a) · Batch 6-v7: fix FQN callers, ListenableFuture dep, sticky prefix

- `app/` — `M build.gradle.kts`
- `app/src/main/java/com/hpp/accountantpro/ui/inventory/` — `M AddProductActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/vouchers/` — `M QuickExpenseBottomSheet.java`

### 2026-12-20 · [17ab771](https://github.com/salah22ad/smart-accountant/commit/17ab77131a56f035b5f169bdce6b2ba18e67a510) · Batch 6-v8: explicit ListenableFuture on compile classpath

- `app/` — `M build.gradle.kts`

### 2026-12-20 · [6788cee](https://github.com/salah22ad/smart-accountant/commit/6788cee37a8bf7f46512d787d13bf25c77023039) · remove log from pro-guard

- `app/` — `M proguard-rules.pro`

### 2026-12-20 · [c7ce730](https://github.com/salah22ad/smart-accountant/commit/c7ce730e2cacc211b3ecb4f1b1b77d3eaa1464ed) · Batch 7: P2-7 migration+balance tests, P2-6 phase-1 picker+inventory

- `./` — `A DIALOG_INVENTORY_REPORT.md`
- `app/` — `M build.gradle.kts`
- `app/src/androidTest/java/com/hpp/accountantpro/` — `A AccountingEngineBalanceTest.java`، `A DatabaseMigrationTest.java`
- `app/src/main/java/com/hpp/accountantpro/ui/common/` — `A ListPickerBottomSheet.java`

### 2026-12-20 · [3329454](https://github.com/salah22ad/smart-accountant/commit/3329454d70370d5b364cc6bf01aef789bbd87d3f) · Batch 8: P3-4 financial reports (i18n via resources) with RTL, androidTest schemas fix

- `app/` — `M build.gradle.kts`
- `app/src/main/` — `M AndroidManifest.xml`
- `app/src/main/java/com/hpp/accountantpro/reports/` — `A FinancialReports.java`
- `app/src/main/java/com/hpp/accountantpro/ui/reports/` — `A FinancialReportsActivity.java`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-20 · [1ca31e7](https://github.com/salah22ad/smart-accountant/commit/1ca31e7c1f11565c58843b8204e77ad40151b1b7) · Batch 9: wire financial reports into reports list (i18n via resources)

- `app/src/main/java/com/hpp/accountantpro/ui/reports/` — `M FinancialReportsActivity.java`، `M ReportListFragment.java`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-20 · [04ba7d3](https://github.com/salah22ad/smart-accountant/commit/04ba7d395c718d92cfa39298685e5bf88f010fb5) · Fix Batch 9 release compile errors (ListPicker, FinancialReports, Guava ListenableFuture)

- `app/` — `M build.gradle.kts`
- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M StockMovementDao.java`
- `app/src/main/java/com/hpp/accountantpro/reports/` — `M FinancialReports.java`
- `app/src/main/java/com/hpp/accountantpro/ui/common/` — `M ListPickerBottomSheet.java`
- `app/src/main/res/layout/` — `A sheet_list_picker.xml`

### 2026-12-20 · [442c995](https://github.com/salah22ad/smart-accountant/commit/442c995a3a9b31d9ea639439ec773ef8d6aa66e6) · Fix silent exit on launch (remove P1-9 finish guard, show CrashLogger before MainViewModel)

- `app/src/main/java/com/hpp/accountantpro/ui/main/` — `M MainActivity.java`

### 2026-12-20 · [41d43c9](https://github.com/salah22ad/smart-accountant/commit/41d43c9976755db88a141f28d28b1d8f6c2ff69d) · Batch 10-v2: resource-driven Tafqeet (ar/latin/south_asian/cjk) with fa/ur/zh

- `./` — `A Task`، `D Task.py`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `A Tafqeet.java`
- `app/src/main/res/values-ar/` — `A tafqeet.xml`
- `app/src/main/res/values-fa/` — `A tafqeet.xml`
- `app/src/main/res/values-ur/` — `A tafqeet.xml`
- `app/src/main/res/values-zh/` — `A tafqeet.xml`
- `app/src/main/res/values/` — `A tafqeet.xml`

### 2026-12-20 · [99ffe99](https://github.com/salah22ad/smart-accountant/commit/99ffe99be39ef05c3d9f313f0305d3037ea15978) · P3-7: استكمال التفقيط بكل اللغات (TafqeetCore نواة قابلة للاختبار + tafqeet_and مورد لكل لغة + حماية الفهارس + عملة المنشأة)

- `app/src/main/java/com/hpp/accountantpro/utils/` — `M Tafqeet.java`، `A TafqeetCore.java`، `A TafqeetWords.java`
- `app/src/main/res/values-ar/` — `M tafqeet.xml`
- `app/src/main/res/values-fa/` — `M tafqeet.xml`
- `app/src/main/res/values-ur/` — `M tafqeet.xml`
- `app/src/main/res/values-zh/` — `M tafqeet.xml`
- `app/src/main/res/values/` — `M tafqeet.xml`
- `app/src/test/java/com/hpp/accountantpro/` — `A TafqeetCoreTest.java`

### 2026-12-20 · [927b957](https://github.com/salah22ad/smart-accountant/commit/927b957537b6e620472f9ca1f3c772376ee62d92) · restore NotificationHelper.java

- `app/src/main/java/com/hpp/accountantpro/utils/` — `A NotificationHelper.java`

### 2026-12-20 · [4c7da68](https://github.com/salah22ad/smart-accountant/commit/4c7da68dd10ba0c19d36572145ba006b2f2d3f51) · P3-4/P3-5: rebuild report screens on shared app components (floating toolbar, surface cards, table header, filter chips, ListPickerBottomSheet); locale-driven direction; fix buildLine arity

- `app/src/main/` — `M AndroidManifest.xml`
- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M ReportsDao.java`، `M StockMovementDao.java`
- `app/src/main/java/com/hpp/accountantpro/reports/` — `M FinancialReports.java`
- `app/src/main/java/com/hpp/accountantpro/ui/reports/` — `M FinancialReportsActivity.java`، `M ReportListFragment.java`، `M ReportsViewModel.java`، `A StockCardActivity.java`
- `app/src/main/res/layout/` — `A activity_financial_reports.xml`، `A activity_stock_card.xml`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-20 · [3f9d96a](https://github.com/salah22ad/smart-accountant/commit/3f9d96ae09872d239a3936ca6740c4f7369e6d49) · fix(reports): fix unclickable report cards, wire all 17 reports to in-app details, fix LIABILITY balance sheet & date bounds

- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M ReportsDao.java`
- `app/src/main/java/com/hpp/accountantpro/reports/` — `M FinancialReports.java`
- `app/src/main/java/com/hpp/accountantpro/ui/accounts/` — `M AccountsActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/reports/` — `M FinancialReportsActivity.java`، `M ReportAdapter.java`، `M ReportListFragment.java`، `M ReportsActivity.java`، `M ReportsViewModel.java`، `M StockCardActivity.java`
- `app/src/main/res/layout/` — `M activity_financial_reports.xml`، `M item_report_card.xml`

### 2026-12-21 · [debc209](https://github.com/salah22ad/smart-accountant/commit/debc2099deaf8e479b0f9d58a02249a9ca11b4ae) · modufied and devloped sync cloud firestore

- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`
- `app/src/main/java/com/hpp/accountantpro/data/cloud/` — `M CloudAuthRepository.java`، `M DeviceSessionWatcher.java`
- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M StockMovementDao.java`
- `app/src/main/java/com/hpp/accountantpro/sync/` — `M CloudBeaconWatcher.java`، `M CloudSyncEngine.java`، `A SyncScopeHelper.java`
- `app/src/main/java/com/hpp/accountantpro/ui/auth/` — `M LoginActivity.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PrefsManager.java`
- `./` — `A firestore.indexes.json`

### 2026-12-21 · [84e09a7](https://github.com/salah22ad/smart-accountant/commit/84e09a785c49b379fa3e30bcb7eb4d2fdad68fac) · feat(g1): apply Stage G.1 steps 1-4 entities, DAOs, migration v8, and sync patches

- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`
- `app/src/main/java/com/hpp/accountantpro/data/` — `M AppDatabase.java`
- `app/src/main/java/com/hpp/accountantpro/data/cloud/` — `M CloudAuthRepository.java`، `M CloudEmployeeRepository.java`
- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `A BalanceSnapshotDao.java`، `A FiscalYearDao.java`، `M UserDao.java`
- `app/src/main/java/com/hpp/accountantpro/data/entities/` — `M Account.java`، `A BalanceSnapshot.java`، `A FiscalYear.java`، `M User.java`
- `app/src/main/java/com/hpp/accountantpro/sync/` — `M CloudSyncEngine.java`
- `app/src/main/java/com/hpp/accountantpro/ui/auth/` — `M LoginActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/reports/` — `M JournalEntriesActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/settings/` — `M UserEditorBottomSheet.java`، `M UsersActivity.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `A EmployeeCodeHelper.java`
- `app/src/test/java/com/hpp/accountantpro/` — `M UnitConversionVerificationTest.java`
- `./` — `M firestore.rules`

### 2026-12-21 · [d837d39](https://github.com/salah22ad/smart-accountant/commit/d837d3934abe59d2208e64bfc0d3050fadb71b97) · fix: wrong symboles

- `__pycache__/` — `A apply_g1_steps_1_4.cpython-313.pyc`، `A apply_g1_steps_1_4_v2.cpython-313.pyc`، `A apply_g1_steps_1_4_v3.cpython-313.pyc`
- `app/src/androidTest/java/com/hpp/accountantpro/` — `M AccountingEngineBalanceTest.java`
- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M StockMovementDao.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PrefsManager.java`

### 2026-12-21 · [3096084](https://github.com/salah22ad/smart-accountant/commit/3096084c89e14beac9dd96ae1e826139f5357c41) · add: generated 8.json

- `./` — `M .gitignore`
- `__pycache__/` — `D apply_g1_steps_1_4.cpython-313.pyc`، `D apply_g1_steps_1_4_v2.cpython-313.pyc`، `D apply_g1_steps_1_4_v3.cpython-313.pyc`
- `app/` — `M build.gradle.kts`
- `app/schemas/com.hpp.accountantpro.data.AppDatabase/` — `A 8.json`

### 2026-12-21 · [9352f89](https://github.com/salah22ad/smart-accountant/commit/9352f896764552366b3758b38c34e99138f300ea) · Add: P0_1_employee_auth_function

- `P0_1_employee_auth_function/` — `A README_AR.md`، `A مصادقة الموظفين برمز بريد — حزمة Firebase Functions مستقلة.md`
- `P0_1_employee_auth_function/functions/` — `A index.js`، `A package.json`

### 2026-12-21 · [86a388f](https://github.com/salah22ad/smart-accountant/commit/86a388f169ff1ab1a08fcee15f185e989ded90f3) · add: Steps of YearClosingEngine.md

- `./` — `A YearClosingEngine.md`

### 2026-12-21 · [626970f](https://github.com/salah22ad/smart-accountant/commit/626970f490316b2b27e8d96133d427e19d5b5703) · fix(currency): add KEY_CURRENCY_SUBUNIT and defer fiscal year guards

- `app/src/main/java/com/hpp/accountantpro/ui/settings/` — `M CurrencyManagerBottomSheet.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PrefsManager.java`

### 2026-12-21 · [e88411b](https://github.com/salah22ad/smart-accountant/commit/e88411bcec20829f430ad06b92c859fd6724ef4e) · chore: include remaining local updates

- `./` — `A fix_subunit_and_prefs.py`

### 2026-12-21 · [ab00cec](https://github.com/salah22ad/smart-accountant/commit/ab00cec4330b72061d698803816b5f1cc68b2b1c) · Fix dashboard routing, add document preview & RTL/LTR PDF/thermal printing using string resources

- `app/src/main/java/com/hpp/accountantpro/ui/main/` — `M MainActivity.java`، `M MainViewModel.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `A DocumentPreviewHelper.java`، `M PdfReportManager.java`، `M ThermalPrinterManager.java`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-21 · [2534e29](https://github.com/salah22ad/smart-accountant/commit/2534e2990729a1a0b5bc3747a24939b126a861e2) · Fix missing card_background_color reference in DocumentPreviewHelper

- `app/src/main/java/com/hpp/accountantpro/utils/` — `M DocumentPreviewHelper.java`

### 2026-12-21 · [719c7a8](https://github.com/salah22ad/smart-accountant/commit/719c7a8e7f6782fe66b54cff4a06518ce19d03d1) · feat(print): add i18n strings, A4/A5 PaperSize, and unified RTL/LTR desktop PDF footer

- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PdfReportManager.java`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-21 · [233c531](https://github.com/salah22ad/smart-accountant/commit/233c531667e3b05d339569b95c6b631026a723cd) · Link A4/A5 paper size picker to DocumentPreviewHelper and scan UI print hooks

- `./` — `A Compilation`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M DocumentPreviewHelper.java`، `M PdfReportManager.java`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-21 · [3ad5af6](https://github.com/salah22ad/smart-accountant/commit/3ad5af64beb4f96d60c603bf49a0d4ad436af33d) · Bind DocumentPreviewHelper and A4/A5 picker to sales, purchases, and financial reports

- `./` — `D Compilation`
- `app/src/main/java/com/hpp/accountantpro/ui/purchases/` — `M PurchasesActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/reports/` — `M FinancialReportsActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/sales/` — `M SalesActivity.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PdfReportManager.java`

### 2026-12-21 · [7826b64](https://github.com/salah22ad/smart-accountant/commit/7826b6483db98d7bc62167318897f3710a5e3b79) · fix(pdf): use List&lt;ReportRow> in createReportPdfFile PaperSize overload

- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PdfReportManager.java`

### 2026-12-21 · [5f77492](https://github.com/salah22ad/smart-accountant/commit/5f77492ae8f3b3c6066f9f8290cb82ce78f231de) · fix(pdf): match ReportRow type signature in createReportPdfFile overload

- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PdfReportManager.java`

### 2026-12-21 · [155cfbe](https://github.com/salah22ad/smart-accountant/commit/155cfbe9c4a1e554b00f7201e9a049852b0ae92f) · feat(pdf): redesign invoice/return/voucher PDF layouts to match approved A4/A5 templates

- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PdfReportManager.java`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-21 · [874b09c](https://github.com/salah22ad/smart-accountant/commit/874b09ca96b67a9f22d336e0dc393446acd10714) · fix(pdf): add missing ArrayList import in PdfReportManager

- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PdfReportManager.java`

### 2026-12-21 · [33362f5](https://github.com/salah22ad/smart-accountant/commit/33362f5a7fc797ec071723ef45d9e5b6431eafc4) · fix(pdf): apply app locale/direction to PDF reports

- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PdfReportManager.java`

### 2026-12-21 · [ac752dc](https://github.com/salah22ad/smart-accountant/commit/ac752dc9e4c72687960b3e8d196dc5b62783d182) · fix(r8): restore firebase-auth consumer keep rules and prevent JsonResponse obfuscation

- `app/` — `M build.gradle.kts`، `M proguard-rules.pro`

### 2026-12-21 · [ebffe67](https://github.com/salah22ad/smart-accountant/commit/ebffe6745eb178a20787b3bcf793774ddb625c38) · fix(print): add print mode ito setting activity and fix thermal printing mode

- `./` — `D Task`، `D fix_subunit_and_prefs.py`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M DocumentPreviewHelper.java`، `M PrefsManager.java`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-21 · [57cca69](https://github.com/salah22ad/smart-accountant/commit/57cca690d7341e141e78749be592117faafc8a70) · fix(pdf): repair broken isRtl() method braces in PdfReportManager

- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PdfReportManager.java`

### 2026-12-21 · [d1b0b6a](https://github.com/salah22ad/smart-accountant/commit/d1b0b6ac6e7aa922be2adeccd6ef315d3a136311) · add: numbers and codes

- `./` — `A numbers and codes.txt`

### 2026-12-21 · [8e553df](https://github.com/salah22ad/smart-accountant/commit/8e553df3ff2f15af459ab110798f1e8527b8cbd8) · fix: numbering of documents to Type-YY-XXX-0000

- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`
- `app/src/main/java/com/hpp/accountantpro/data/cloud/` — `M CloudEmployeeRepository.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M EmployeeCodeHelper.java`

### 2026-12-21 · [9c2d641](https://github.com/salah22ad/smart-accountant/commit/9c2d64143e47b5ae07c25ea0d8a3973cbb54d374) · fix(db,reports): add document_sequences unique index, fix PrefsManager saveString, unify A4/A5 and print settings

- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`
- `app/src/main/java/com/hpp/accountantpro/data/` — `M AppDatabase.java`
- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M SequenceDao.java`
- `app/src/main/java/com/hpp/accountantpro/data/entities/` — `M DocumentSequence.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M EmployeeCodeHelper.java`، `M PdfReportManager.java`، `M PrefsManager.java`

### 2026-12-21 · [629432e](https://github.com/salah22ad/smart-accountant/commit/629432ed013c5cec1ab2fa28a72131ee18a916b6) · fix(i18n,reports,db): extract PDF paper size label, align report print settings, and add document_sequences unique index

- `app/src/main/java/com/hpp/accountantpro/ui/settings/` — `M PrintSettingsActivity.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PdfReportManager.java`
- `app/src/main/res/layout/` — `M activity_print_settings.xml`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-21 · [6dea76a](https://github.com/salah22ad/smart-accountant/commit/6dea76ac153a984c28d56f8c12b715885a48790a) · fix(entity): add missing employee_code column to DocumentSequence

- `app/src/main/java/com/hpp/accountantpro/data/entities/` — `M DocumentSequence.java`

### 2026-12-22 · [da6e51a](https://github.com/salah22ad/smart-accountant/commit/da6e51afa8eeec4f7d90a9b8d731445597f6fbb7) · fix(accounting): use cv.userId instead of v.userId for counter-voucher numbering

- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`

### 2026-12-22 · [8b2ac7d](https://github.com/salah22ad/smart-accountant/commit/8b2ac7dac94e8a6b7f086ac1026d8f936216ec7f) · fix(core): apply P0/P1 critical fixes for data isolation and accounting logic

- `app/src/main/java/com/hpp/accountantpro/ui/auth/` — `M LoginActivity.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M SapAccountGuard.java`
- `./` — `A diagnostic_report.txt`، `A sync_diagnostic_report.txt`

### 2026-12-22 · [490a7b7](https://github.com/salah22ad/smart-accountant/commit/490a7b775ce9c8844ed204ffc3465db90b93235b) · feat(reports): wire executive reports & statements to live Room data, exports, thermal printing, and routes

- `./` — `A EXEC_REPORTS_WIRING_CONTEXT.txt`، `A journal_sync_diagnostic.txt`، `A returns_diagnostic.txt`، `A returns_full_methods.txt`، `A tax_fields_diagnostic.txt`
- `app/src/main/` — `M AndroidManifest.xml`
- `app/src/main/java/com/hpp/accountantpro/data/` — `A AppRepository.java.backup`
- `app/src/main/java/com/hpp/accountantpro/ui/accounts/` — `M AccountsActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/auth/` — `A LoginActivity.java.backup`
- `app/src/main/java/com/hpp/accountantpro/ui/employees/` — `M EmployeesActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/partners/` — `M PartnersListActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/reports/` — `M ReportListFragment.java`
- `app/src/main/java/com/hpp/accountantpro/ui/reports/executive/` — `A ExecutiveChartHelper.java`، `A ExecutiveDateRangeHelper.java`، `A ExecutiveFinancialReportActivity.java`، `A ExecutiveGroupViewBinder.java`، `A ExecutiveReportBridge.java`، `A ExecutiveReportModels.java`، `A ExecutiveReportsLiveBinder.java`، `A ExecutiveStatementActivity.java`، `A ExecutiveStatementAdapter.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `A SapAccountGuard.java.backup`
- `app/src/main/res/drawable/` — `A bg_exec_badge_info.xml`، `A bg_exec_badge_negative.xml`، `A bg_exec_badge_positive.xml`، `A bg_exec_badge_warning.xml`، `A bg_exec_card.xml`، `A bg_exec_chart_fill_exp.xml`، `A bg_exec_chart_fill_rev.xml`، `A bg_exec_chart_fill_tax.xml`، `A bg_exec_chip_active.xml`، `A bg_exec_chip_inactive.xml`، `A bg_exec_date_pill.xml`، `A bg_exec_dot_exp.xml`، `A bg_exec_dot_rev.xml`، `A bg_exec_dot_tax.xml`، `A bg_exec_gross_profit.xml`، `A bg_exec_group_header.xml`، `A bg_exec_header.xml`، `A bg_exec_net_bar.xml`، `A bg_exec_search.xml`، `A bg_exec_sticky_bottom.xml`، `A bg_exec_subtotal_row.xml`، `A ic_exec_back.xml`، `A ic_exec_calendar.xml`، `A ic_exec_check_circle.xml`، `A ic_exec_chevron_down.xml`، `A ic_exec_excel.xml`، `A ic_exec_pdf.xml`، `A ic_exec_print.xml`، `A ic_exec_search.xml`، `A ic_exec_share.xml`، `A ic_exec_trend_up.xml`
- `app/src/main/res/layout/` — `A activity_executive_financial_report.xml`، `A activity_executive_statement.xml`، `A item_exec_report_group.xml`، `A item_exec_report_line.xml`، `A item_exec_statement_row.xml`
- `app/src/main/res/values-ar/` — `A strings_reports_executive.xml`
- `app/src/main/res/values-night/` — `A colors_reports.xml`
- `app/src/main/res/values/` — `A colors_reports.xml`، `A strings_reports_executive.xml`

### 2026-12-22 · [74b47aa](https://github.com/salah22ad/smart-accountant/commit/74b47aa4eeea7e987330cbc036dd552bd9f8eca9) · fix(reports): balance sheet profit closure, honest VAT chart, 2x2 KPI grid, bezier markers, trial balance badges & searchable statement picker

- `app/src/main/java/com/hpp/accountantpro/ui/reports/executive/` — `M ExecutiveChartHelper.java`، `M ExecutiveFinancialReportActivity.java`، `M ExecutiveGroupViewBinder.java`، `M ExecutiveReportModels.java`، `M ExecutiveReportsLiveBinder.java`، `M ExecutiveStatementActivity.java`
- `app/src/main/res/drawable/` — `A bg_exec_group_header_closed.xml`، `A bg_exec_marker.xml`
- `app/src/main/res/layout/` — `M activity_executive_financial_report.xml`، `M activity_executive_statement.xml`، `M item_exec_report_line.xml`، `M item_exec_statement_row.xml`، `A view_exec_chart_marker.xml`
- `app/src/main/res/values-ar/` — `M strings_reports_executive.xml`
- `app/src/main/res/values/` — `M strings_reports_executive.xml`

### 2026-12-22 · [22e47dc](https://github.com/salah22ad/smart-accountant/commit/22e47dc87dd9d605d75d7013fed94bbb0eba850e) · polish(reports): nice chart axis ceiling, sequential group numbering, VAT total dedup, dd/MM/yyyy as-of date & neutral empty statement badge

- `app/src/main/java/com/hpp/accountantpro/ui/reports/executive/` — `M ExecutiveChartHelper.java`، `M ExecutiveFinancialReportActivity.java`، `M ExecutiveGroupViewBinder.java`، `M ExecutiveReportsLiveBinder.java`، `M ExecutiveStatementActivity.java`
- `app/src/main/res/values-ar/` — `M strings_reports_executive.xml`
- `app/src/main/res/values/` — `M strings_reports_executive.xml`

### 2026-12-22 · [08ccf8b](https://github.com/salah22ad/smart-accountant/commit/08ccf8b5789418bdb54895a801eb77631f8d5d4b) · fix: status bar color, default Today for chart reports, executive journal entries UI

- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M JournalDao.java`
- `app/src/main/java/com/hpp/accountantpro/ui/reports/` — `M JournalEntriesActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/reports/executive/` — `M ExecutiveDateRangeHelper.java`، `M ExecutiveFinancialReportActivity.java`، `M ExecutiveReportsLiveBinder.java`، `M ExecutiveStatementActivity.java`
- `app/src/main/res/layout/` — `M activity_journal_entries.xml`، `A item_exec_journal_line.xml`، `M item_journal_entry.xml`
- `app/src/main/res/values-ar/` — `M strings_reports_executive.xml`
- `app/src/main/res/values/` — `M strings_reports_executive.xml`

### 2026-12-22 · [711a081](https://github.com/salah22ad/smart-accountant/commit/711a08181529548e4317355253dab0f6d28c8d83) · feat(reports): link home summaries, refine statement picker & floating header, use saved PDF paper size

- `./` — `D EXEC_REPORTS_WIRING_CONTEXT.txt`، `D diagnostic_report.txt`، `D journal_sync_diagnostic.txt`، `D numbers and codes.txt`، `D returns_diagnostic.txt`، `D returns_full_methods.txt`، `D sync_diagnostic_report.txt`، `D tax_fields_diagnostic.txt`
- `P0_1_employee_auth_function/` — `D README_AR.md`، `D مصادقة الموظفين برمز بريد — حزمة Firebase Functions مستقلة.md`
- `P0_1_employee_auth_function/functions/` — `D index.js`، `D package.json`
- `app/src/main/res/drawable/` — `M bg_exec_header.xml`
- `app/src/main/res/layout/` — `M activity_executive_financial_report.xml`، `M activity_executive_statement.xml`، `M activity_journal_entries.xml`

### 2026-12-22 · [6ed7352](https://github.com/salah22ad/smart-accountant/commit/6ed7352b4d0c4ca66352f9083ffdb7ca9a8918c2) · hide printing on account report activity

- `app/src/main/res/layout/` — `M activity_executive_statement.xml`

### 2026-12-22 · [e400cc2](https://github.com/salah22ad/smart-accountant/commit/e400cc25383b2622323a26b86947f903157af39c) · hide printing on account report activity

- `app/src/main/res/layout/` — `M activity_executive_statement.xml`

### 2026-12-22 · [1656838](https://github.com/salah22ad/smart-accountant/commit/16568385007cccd05ff2ba10c725c534b19fac7c) · feat(reports): Sheet-First account picker (rank 3+) for detailed statement, replaces nested dialogs

- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M AccountDao.java`
- `app/src/main/java/com/hpp/accountantpro/ui/reports/executive/` — `A AccountPickerBottomSheet.java`، `M ExecutiveReportsLiveBinder.java`، `M ExecutiveStatementActivity.java`
- `app/src/main/res/drawable/` — `A bg_account_code_chip.xml`
- `app/src/main/res/layout/` — `A item_account_picker_row.xml`، `A sheet_account_picker.xml`
- `app/src/main/res/values-ar/` — `M strings_reports_executive.xml`
- `app/src/main/res/values/` — `M strings_reports_executive.xml`

### 2026-12-22 · [edf84ed](https://github.com/salah22ad/smart-accountant/commit/edf84ed613a991c0bbd66bfe358943822ae103ec) · feat(reports): elegant account cards in statement picker (code chip, name, balance, chevron) aligned with chart of accounts

- `app/src/main/java/com/hpp/accountantpro/ui/reports/executive/` — `M AccountPickerBottomSheet.java`، `M ExecutiveReportsLiveBinder.java`
- `app/src/main/res/drawable/` — `A ic_account_picker_chevron.xml`
- `app/src/main/res/layout/` — `M item_account_picker_row.xml`

### 2026-12-22 · [ef23090](https://github.com/salah22ad/smart-accountant/commit/ef2309027177af805c8f28343aa2ed64720e6251) · feat(data): stock card aggregates, paged products and per-store range queries for executive stock card

- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M ProductDao.java`، `M StockMovementDao.java`
- `app/src/main/java/com/hpp/accountantpro/data/models/` — `A ProductStoreFlow.java`، `A ProductStoreNetQty.java`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-22 · [cc7cfeb](https://github.com/salah22ad/smart-accountant/commit/cc7cfebae289b46380a09790e481eb2f62322d31) · feat(reports): rebuild stock card executive UI (all-products default, store filter, search, progressive load, expandable cards, per-product PDF, fix duplicate opening)

- `app/src/main/java/com/hpp/accountantpro/ui/reports/` — `M StockCardActivity.java`
- `app/src/main/res/layout/` — `M activity_stock_card.xml`، `A item_stock_card_movement.xml`، `A item_stock_card_product.xml`
- `app/src/main/res/values/` — `M styles.xml`

### 2026-12-22 · [cb0f53a](https://github.com/salah22ad/smart-accountant/commit/cb0f53ae7ffe529290e1cea831585e9e84a25599) · fix(reports): stock card store filter shows only that store's products; aligned fixed columns and hidden per-row date in expanded movements

- `app/src/main/java/com/hpp/accountantpro/ui/reports/` — `M StockCardActivity.java`
- `app/src/main/res/layout/` — `M item_stock_card_movement.xml`، `M item_stock_card_product.xml`

### 2026-12-22 · [35915aa](https://github.com/salah22ad/smart-accountant/commit/35915aa214a35d27c87d2b19bd5c45c67c35e6a6) · feat(reports): unified executive PDF design engine (shared header/footer kit) for trial balance, statement, balance sheet & income statement; settings toggle + identity color; QR/stamp/tafqeet per decisions; invoices untouched

- `app/src/main/java/com/hpp/accountantpro/ui/reports/` — `M AccountStatementActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/reports/executive/` — `M ExecutiveReportModels.java`، `M ExecutiveReportsLiveBinder.java`
- `app/src/main/java/com/hpp/accountantpro/ui/settings/` — `M PrintSettingsActivity.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `A PdfReportDesign.java`، `M PdfReportManager.java`، `M PrefsManager.java`
- `app/src/main/res/layout/` — `A include_pdf_design_settings.xml`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-22 · [dec3729](https://github.com/salah22ad/smart-accountant/commit/dec3729386321bc76250aacbfa2d287de8ce1ea5) · fix(reports): correct ZXing reflection signature (int.class) in PdfReportDesign QR generator

- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PdfReportDesign.java`

### 2026-12-22 · [4d069fa](https://github.com/salah22ad/smart-accountant/commit/4d069faf96e5c51d686bb2ed0b48993bc8780bbf) · fix(reports): correct ZXing reflection signature (int.class) in PdfReportDesign QR generator

- `./` — `A apply_g1_steps_1_4_v3.py`
- `phase 8/` — `A 2.sh`، `A 3.sh`، `A 4.sh`، `A Qwen_markdown_20261222_efgg1ekvu.md`

### 2026-12-22 · [5749eea](https://github.com/salah22ad/smart-accountant/commit/5749eea91255a0ccae5f9c45865e06413af54cec) · fix(reports): use FIRSTSTRONG_LTR text direction and rename page counter to pageIdx in PdfReportDesign

- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PdfReportDesign.java`

### 2026-12-22 · [b7fa99a](https://github.com/salah22ad/smart-accountant/commit/b7fa99a353b4caa16fc31c00466985e3006d1ee5) · fix(reports): open/share generated executive PDF after paper pick and surface export errors (was silently discarding file)

- `app/src/main/java/com/hpp/accountantpro/ui/reports/executive/` — `M ExecutiveReportsLiveBinder.java`

### 2026-12-22 · [a09038a](https://github.com/salah22ad/smart-accountant/commit/a09038a207fc6d6e5b91796803a27fe704a03c4d) · fix(reports): regenerate PdfReportDesign (opaque backgrounds, per-column alignment, centered numerics, RTL fix) + localize financial export + stock-card & journal renderers

- `app/src/main/java/com/hpp/accountantpro/ui/reports/` — `M JournalEntriesActivity.java`، `M StockCardActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/reports/executive/` — `M ExecutiveReportsLiveBinder.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PdfReportDesign.java`

### 2026-12-22 · [9bac488](https://github.com/salah22ad/smart-accountant/commit/9bac4886b97efa4390fc917f42a1bf407539634b) · fix(reports): localize executive report payloads (titles/KPIs/groups/columns) via saved-language context wrapper in ExecutiveReportsLiveBinder

- `app/src/main/java/com/hpp/accountantpro/ui/reports/executive/` — `M ExecutiveReportsLiveBinder.java`

### 2026-12-23 · [bcec1bd](https://github.com/salah22ad/smart-accountant/commit/bcec1bdfb39f79e027d55c108ae7057271d9d6c5) · fix(reports): import outer ExecutiveReportModels in PdfReportDesign (release compile) + keep ZXing for release QR

- `app/` — `M proguard-rules.pro`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PdfReportDesign.java`

### 2026-12-23 · [5af52b1](https://github.com/salah22ad/smart-accountant/commit/5af52b11fc551183d8116c993f5b6115884e906c) · fix(reports): root fixes - KPI labels inside cards, stock-card 5 aligned columns with date in PDF, journal centered date col + translated types, localize all PDF renderers, default chart reports to this-month + respect caller range (restores data)

- `app/src/main/java/com/hpp/accountantpro/ui/reports/executive/` — `M ExecutiveFinancialReportActivity.java`، `M ExecutiveReportsLiveBinder.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PdfReportDesign.java`

### 2026-12-23 · [6ef0209](https://github.com/salah22ad/smart-accountant/commit/6ef020991763c2e3596550062b96a0c51ed7bb70) · fix(reports): add missing journalTypeLabel definition in PdfReportDesign (release compile)

- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PdfReportDesign.java`

### 2026-12-23 · [7ad5c9f](https://github.com/salah22ad/smart-accountant/commit/7ad5c9fbf6c5837d51e12aaa5570f86287471334) · feat(reports): final PDF polish - period under title, tax in header, 3-part footer with user, RTL/LTR card alignment, centered columns + 1.5cm account indent, currency in journal/stock header, auto paper size from prefs, fix PrintSettings ScrollView crash

- `app/src/main/java/com/hpp/accountantpro/ui/reports/` — `M AccountStatementActivity.java`، `M JournalEntriesActivity.java`، `M StockCardActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/reports/executive/` — `M ExecutiveReportsLiveBinder.java`
- `app/src/main/java/com/hpp/accountantpro/ui/settings/` — `M PrintSettingsActivity.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PdfReportDesign.java`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-23 · [676b5ea](https://github.com/salah22ad/smart-accountant/commit/676b5ea414e7e2deb5f57393b620079858c6558e) · fix(reports): make executive PDF design mandatory (remove transition toggle gate that fell back to old template); hide toggle in print settings, keep identity color

- `app/src/main/java/com/hpp/accountantpro/ui/settings/` — `M PrintSettingsActivity.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PdfReportManager.java`
- `app/src/main/res/layout/` — `M include_pdf_design_settings.xml`

### 2026-12-23 · [4b200e0](https://github.com/salah22ad/smart-accountant/commit/4b200e037de7429725c8b4f8f332ca41acd6d3f3) · fix(reports): RTL KPI title right-aligned; wire all print-settings toggles (header/logo/name/address/phone/tax/CR/date/time/footer/footer-msg/QR/stamp) to PDF sections; add stamp toggle in settings

- `app/src/main/java/com/hpp/accountantpro/ui/settings/` — `M PrintSettingsActivity.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PdfReportDesign.java`
- `app/src/main/res/layout/` — `M include_pdf_design_settings.xml`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-23 · [8142f42](https://github.com/salah22ad/smart-accountant/commit/8142f421148efcd9e60cb5d099e8bb7b5d3c1b9a) · feat(scanner): centered embedded barcode scanner dialog wired to product barcode fields, sales/purchases add-or-alert, barcode print queue; invoice date picker in sales/purchases

- `app/` — `M build.gradle.kts`
- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M InvoiceDao.java`
- `app/src/main/java/com/hpp/accountantpro/ui/common/` — `A BarcodeScannerDialogFragment.java`
- `app/src/main/java/com/hpp/accountantpro/ui/inventory/` — `M AddProductActivity.java`، `M BarcodePrintActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/purchases/` — `M PurchasesActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/sales/` — `M InvoiceFragment.java`، `M SalesActivity.java`، `M SalesViewModel.java`
- `app/src/main/res/layout/` — `A dialog_barcode_scanner.xml`
- `app/src/main/res/menu/` — `M menu_purchases.xml`، `M menu_sales.xml`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-23 · [dc4678a](https://github.com/salah22ad/smart-accountant/commit/dc4678abf65d8ab6cb40dc79fa0045612867b4fb) · fix(db): place InvoiceDao.updateDateSync inside interface body (repair misplaced insertion)

- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M InvoiceDao.java`

### 2026-12-23 · [baf2107](https://github.com/salah22ad/smart-accountant/commit/baf2107bb982805aa7b29fe39e339b7b12073f44) · fix(scanner): add missing openCenteredScanner definition in AddProductActivity (release compile)

- `app/src/main/java/com/hpp/accountantpro/ui/inventory/` — `M AddProductActivity.java`

### 2026-12-23 · [9545996](https://github.com/salah22ad/smart-accountant/commit/9545996915424c179c04ead388763ea6cd7b01d6) · fix(scanner): request CAMERA permission at runtime before resuming DecoratedBarcodeView (camera was not connecting)

- `app/src/main/java/com/hpp/accountantpro/ui/common/` — `M BarcodeScannerDialogFragment.java`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-23 · [9b4447a](https://github.com/salah22ad/smart-accountant/commit/9b4447aeff44dcd0022fd7cf2b228404dfd0e761) · feat(scanner): surface barcode scan as first always-visible toolbar action in sales/purchases + embedded scan button in product picker that adds to invoice or alerts new product

- `app/src/main/java/com/hpp/accountantpro/ui/sales/` — `M ProductPickerBottomSheet.java`
- `app/src/main/res/layout/` — `M sheet_product_picker.xml`
- `app/src/main/res/menu/` — `M menu_purchases.xml`، `M menu_sales.xml`

### 2026-12-23 · [5d51231](https://github.com/salah22ad/smart-accountant/commit/5d512319f9954ac524b546f59e2cee70c1dd91d0) · refactor(scanner): drop toolbar scan action; existing invoice-header barcode button now opens centered scanner (sales toast / purchases add-new on missing); remove picker scan additions

- `app/src/main/java/com/hpp/accountantpro/ui/purchases/` — `M PurchasesActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/sales/` — `M ProductPickerBottomSheet.java`، `M SalesActivity.java`
- `app/src/main/res/layout/` — `M sheet_product_picker.xml`
- `app/src/main/res/menu/` — `M menu_purchases.xml`، `M menu_sales.xml`
- `app/src/main/res/values/` — `M ids.xml`

### 2026-12-23 · [7096904](https://github.com/salah22ad/smart-accountant/commit/709690474cd6c934c9c95fe163e8a9ce164f3504) · Fix post-verification onSaveInstanceState crash and restore currency setup sheet

- `app/src/main/` — `M AndroidManifest.xml`
- `app/src/main/java/com/hpp/accountantpro/ui/auth/` — `M EmailVerificationBottomSheet.java`، `M LocationCurrencyBottomSheet.java`، `M LoginActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/main/` — `M MainActivity.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PrefsManager.java`
- `app/src/main/res/xml/` — `M backup_rules.xml`، `M data_extraction_rules.xml`

### 2026-12-23 · [37b49af](https://github.com/salah22ad/smart-accountant/commit/37b49affa878855331c6b466d94c6d6faf2c572b) · Fix missing listener helper methods and currency guard in LoginActivity

- `app/src/main/java/com/hpp/accountantpro/ui/auth/` — `M LoginActivity.java`

### 2026-12-23 · [2732f99](https://github.com/salah22ad/smart-accountant/commit/2732f990e3173fdcff1d3be2c474805107401daa) · Fix country currency detection without GMS (native GPS, HTTPS reverse geocode & IP fallback)

- `app/src/main/java/com/hpp/accountantpro/ui/auth/` — `M LoginActivity.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M CountryCurrencyResolver.java`

### 2026-12-23 · [c5176f1](https://github.com/salah22ad/smart-accountant/commit/c5176f1fb57e8a5589ae2377a312afccb02a0eee) · fix(labels): remove unsupported android:gravity from MaterialButton

- `app/src/main/res/layout/` — `M activity_barcode_print.xml`

### 2026-12-23 · [be2361b](https://github.com/salah22ad/smart-accountant/commit/be2361b493f6a428c161b085f219f24d94ddcef3) · feat(phase1): add usage limit infrastructure - PrefsManager keys, DAO count queries, UsageLimitGuard & Exception for guest (1000) and free company (2000) limits

- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M InvoiceDao.java`، `M JournalDao.java`، `M VoucherDao.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PrefsManager.java`، `A UsageLimitExceededException.java`، `A UsageLimitGuard.java`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-23 · [873b769](https://github.com/salah22ad/smart-accountant/commit/873b769996a503af0ae977f32f7163d0ed690039) · feat(phase2): add guest login button to drawer menu (visible only for GUEST users) that opens LoginActivity with EXTRA_UPGRADE_FROM_GUEST flag

- `app/src/main/java/com/hpp/accountantpro/ui/auth/` — `M LoginActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/main/` — `M MainActivity.java`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-23 · [a27b04f](https://github.com/salah22ad/smart-accountant/commit/a27b04fa02a947ce1b8f3893a06ebc62b52ce20b) · feat(phase2.2): guest upgrade decision logic - dialogs for new/old accounts, migration/clear methods in CloudAuthRepository, guest data check in UsageLimitGuard

- `app/src/main/java/com/hpp/accountantpro/data/cloud/` — `M CloudAuthRepository.java`
- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M InvoiceDao.java`، `M JournalDao.java`، `M PartnerDao.java`، `M ProductDao.java`، `M StockMovementDao.java`، `M VoucherDao.java`
- `app/src/main/java/com/hpp/accountantpro/ui/auth/` — `M LoginActivity.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M UsageLimitGuard.java`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-24 · [c2283f4](https://github.com/salah22ad/smart-accountant/commit/c2283f4d3f4016704836a6133e729e50223ac8aa) · feat(phase3): enforce UsageLimitGuard at real save points (invoices/journals/standalone vouchers) with internal-voucher isolation, Firestore atomic increment, and centralized limit dialog (guest->login, free->subscription)

- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`
- `app/src/main/java/com/hpp/accountantpro/ui/sales/` — `M InvoiceFragment.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M UsageLimitGuard.java`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-24 · [1aa059d](https://github.com/salah22ad/smart-accountant/commit/1aa059d3f79afc3a78458493d4dc0e333faf6d90) · fix(dao): use user_id instead of non-existent created_by column in product/partner owner migration queries

- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M PartnerDao.java`، `M ProductDao.java`

### 2026-12-24 · [4c7278f](https://github.com/salah22ad/smart-accountant/commit/4c7278f00542d930afca75e9a7a53d250a60862d) · fix(phase2.2): products/partners have no owner column - replace owner-migration queries with mark-unsynced (company-scoped ownership via sync); unblocks Room compile

- `app/src/main/java/com/hpp/accountantpro/data/cloud/` — `M CloudAuthRepository.java`
- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M PartnerDao.java`، `M ProductDao.java`

### 2026-12-24 · [f0d4525](https://github.com/salah22ad/smart-accountant/commit/f0d4525a343cc04ddf759ca4a8f1fae958a0f055) · fix phase2.2 problems

- `app/schemas/com.hpp.accountantpro.data.AppDatabase/` — `M 8.json`
- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`
- `app/src/main/java/com/hpp/accountantpro/ui/vouchers/` — `M QuickExpenseBottomSheet.java`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-24 · [80a02f3](https://github.com/salah22ad/smart-accountant/commit/80a02f3820ecc3307729b6bed2bbe1f4c61d7a3d) · fix(phase2.2): actually wire guest-upgrade decision - guest-aware login redirect, capture identity, branch onComplete to handleGuestUpgradeDecision with real ownerId/companyId, delegate session completion to completeOwnerLocalSession

- `app/src/main/java/com/hpp/accountantpro/ui/auth/` — `M LoginActivity.java`

### 2026-12-24 · [cdcdd64](https://github.com/salah22ad/smart-accountant/commit/cdcdd646909be6d431101d85e0fae05504dccbde) · fix(phase3): close usage-limit gaps - internal-voucher flag on single-path invoices & returns (no double count), guard on 6-arg multi-post entry, POS pre-check with limit dialog

- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`

### 2026-12-24 · [da2d195](https://github.com/salah22ad/smart-accountant/commit/da2d19501ff5f208a6b3963413bbc8cda35eb01c) · feat(phase4.1): employee-per-role usage guard infrastructure (local JSON cache + Firestore atomic increment/decrement + cloud refresh + limit dialog reason)

- `app/src/main/java/com/hpp/accountantpro/utils/` — `M UsageLimitExceededException.java`، `M UsageLimitGuard.java`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-24 · [e83ea73](https://github.com/salah22ad/smart-accountant/commit/e83ea739a9e0651e2824ee43d779f201d5297725) · fix(phase4): resolve unhandled JSONException in cloud refresh lambda (putSafe) + wire employee-login counter refresh with flexible anchor

- `app/src/main/java/com/hpp/accountantpro/ui/auth/` — `M LoginActivity.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M UsageLimitGuard.java`

### 2026-12-24 · [631e21f](https://github.com/salah22ad/smart-accountant/commit/631e21f263de8fa05ba2a0c8170ee42fa43e522d) · feat(phase5): add DiagnosticBottomSheet for comprehensive testing of usage limits and guards

- `app/src/main/java/com/hpp/accountantpro/ui/common/` — `A DiagnosticBottomSheet.java`
- `app/src/main/res/layout/` — `A sheet_diagnostic.xml`

### 2026-12-24 · [a977b79](https://github.com/salah22ad/smart-accountant/commit/a977b79167c9095b80c103c6100de55ed2c015ec) · create test mode

- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M UserDao.java`
- `app/src/main/java/com/hpp/accountantpro/ui/settings/` — `M UserEditorBottomSheet.java`

### 2026-12-24 · [754dff9](https://github.com/salah22ad/smart-accountant/commit/754dff9e8c2e25c17b2a9cf5dd37e30806cc9524) · fix(phase4/5): commit missing UserDao role count + UserEditor guard wiring; rebuild DiagnosticBottomSheet with confirmed DAO methods (voucher insert / journal insertEntry, MANUAL+synced flags); wire theme long-press robustly

- `app/src/main/java/com/hpp/accountantpro/ui/common/` — `M DiagnosticBottomSheet.java`
- `app/src/main/java/com/hpp/accountantpro/ui/main/` — `M MainActivity.java`

### 2026-12-24 · [62479bd](https://github.com/salah22ad/smart-accountant/commit/62479bdbff83bd9ac54f88bfdc9f9e872a27d487) · fix(phase5): make UsageLimitGuard main-thread-safe (cache on main, Room on IO) + async recompute; DiagnosticBottomSheet refresh via recompute callback - fixes main-thread Room crash on theme long-press

- `app/src/main/java/com/hpp/accountantpro/ui/common/` — `M DiagnosticBottomSheet.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PrefsManager.java`، `M UsageLimitGuard.java`

### 2026-12-24 · [465e503](https://github.com/salah22ad/smart-accountant/commit/465e503e066eb3322c6e584112017198d9379908) · fix(dashboard): route summary stat cards to their dedicated executive reports (sales->SALES_CUSTOMER, orders->SALES_SUMMARY, profit->INCOME_STATEMENT, cash->CASHFLOW, inventory->STOCK_LOW) instead of legacy FinancialReportsActivity

- `app/src/main/java/com/hpp/accountantpro/ui/main/` — `M MainActivity.java`

### 2026-12-24 · [37ca450](https://github.com/salah22ad/smart-accountant/commit/37ca450c70388f977aa9a84c306757c9403508f4) · fix(phaseA): P0 critical fixes - firestore rules, guest upgrade logic, usage guard (synced/serverTimestamp/path), voucher count, diagnostic debug-only, logout cleanup, executive report routing

- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M VoucherDao.java`
- `app/src/main/java/com/hpp/accountantpro/ui/auth/` — `M LoginActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/common/` — `M DiagnosticBottomSheet.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M UsageLimitGuard.java`
- `./` — `M firestore.rules`

### 2026-12-24 · [490abb4](https://github.com/salah22ad/smart-accountant/commit/490abb49d179d07a05586dd157b7a70707eb1e9e) · fix(phaseA-final): route dashboard stat cards to matching executive reports; clear usage-limit counters on logout & remote revoke; commit INTERNAL_VOUCHER try/finally guard

- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`

### 2026-12-24 · [ff1e214](https://github.com/salah22ad/smart-accountant/commit/ff1e2140d4d92f88d35160436b01008e5677c0d1) · fix(engine): apply Phase A guards (try/finally for INTERNAL_VOUCHER) and syntax repairs on clean base

- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`

### 2026-12-24 · [b184846](https://github.com/salah22ad/smart-accountant/commit/b1848466ec8f81ed7f4c5dff72eb038c212bfe07) · fix(build): move logAuditSync before finally in return methods; define prefs in UsageLimitGuard lambda

- `app/src/main/java/com/hpp/accountantpro/utils/` — `M UsageLimitGuard.java`

### 2026-12-24 · [480a2c1](https://github.com/salah22ad/smart-accountant/commit/480a2c1185cb17272276438c7a36fda0f4701fd4) · fix(build): hoist grandNet before try in return methods; replace non-generated BuildConfig gate with runtime FLAG_DEBUGGABLE in DiagnosticBottomSheet + onViewCreated/long-press guards

- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`
- `app/src/main/java/com/hpp/accountantpro/ui/common/` — `M DiagnosticBottomSheet.java`
- `app/src/main/java/com/hpp/accountantpro/ui/main/` — `M MainActivity.java`

### 2026-12-24 · [ebd00c6](https://github.com/salah22ad/smart-accountant/commit/ebd00c655f5b37c83a1a0c602bbcb13b59c615d8) · feat(phaseB): per-employee document sequencing; accept level-3/4 posting leaves; guard zero-net purchase journal; validate journal line accounts; mark WAC updates unsynced for cross-device propagation

- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`
- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M ProductDao.java`، `M ProductUnitDao.java`

### 2026-12-24 · [7087545](https://github.com/salah22ad/smart-accountant/commit/70875454ed946497a021072b2403354b6fe301bc) · feat(phaseB): per-employee document sequencing; accept level-3/4 posting leaves; guard zero-net purchase journal; validate journal line accounts; mark WAC updates unsynced

- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`
- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M ProductDao.java`، `M ProductUnitDao.java`

### 2026-12-24 · [35f28d0](https://github.com/salah22ad/smart-accountant/commit/35f28d093e1149389d4f71b652262c3ce8641d78) · fix(engine): comprehensive cleanup - fix imports, split identifiers, operators, generics, try/finally wrapping, duplicate set(false), posting account level 3/4

- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`

### 2026-12-24 · [874462f](https://github.com/salah22ad/smart-accountant/commit/874462f20a160b34fda71412cbc1c223b5dac896) · feat(phaseB): per-employee document sequencing; accept level-3/4 posting leaves; guard zero-net purchase journal; validate journal line accounts; mark WAC updates unsynced

- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`

### 2026-12-24 · [9ad54e3](https://github.com/salah22ad/smart-accountant/commit/9ad54e3b126dcf4617b4b69ea1c59a6dd57bebb7) · feat(phaseC): activate PRO via PrefsManager+Firestore; remove zxing reflection; narrow R8 rules; filter shift closing by boxId; check account code collisions

- `app/` — `M proguard-rules.pro`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M PdfReportDesign.java`

### 2026-12-24 · [2cf0e35](https://github.com/salah22ad/smart-accountant/commit/2cf0e358c319182bd930572782868b6201b74ca2) · fix(proguard): remove invalid dontwarn flag, fix dashes, and apply minimal safe Firebase Auth rules

- `app/` — `M proguard-rules.pro`

### 2026-12-24 · [4a1c4c1](https://github.com/salah22ad/smart-accountant/commit/4a1c4c1409dcee5b5ae6fb038d45038c82ae7130) · chore(r8): apply high-obfuscation R8 rules (repackage to c.h.d, aggressive overload, strict keep rules) adapted from daftree project

- `app/` — `M build.gradle.kts`، `M proguard-rules.pro`

### 2026-12-24 · [977ff9d](https://github.com/salah22ad/smart-accountant/commit/977ff9dbdd8a3987e95c4a89e229ade467837ecd) · chore(gradle): update gradle.properties for Gradle 9.x.x compatibility (R8 strict mode, configuration cache, dependency constraints)

- `./` — `M gradle.properties`

### 2026-12-24 · [978e759](https://github.com/salah22ad/smart-accountant/commit/978e759774a218739a8d1d4f0f0b7e5de0c3b143) · fix(proguard): adapt rules to actual smart-accountant components (DAOs/Entities/Models)

- `app/` — `M proguard-rules.pro`

### 2026-12-24 · [7b416a6](https://github.com/salah22ad/smart-accountant/commit/7b416a66ce8a121308dc5d402862c5d50418ec08) · chore(proguard): collapse per-entity keep rules into one wildcard entities rule + precise User/Currency/models exceptions (reduces IDE cannot-resolve warnings)

- `app/` — `M proguard-rules.pro`

### 2026-12-24 · [39c0800](https://github.com/salah22ad/smart-accountant/commit/39c0800053efcfd52a1a076b9cd121857d7f9564) · fix proguard

- `app/` — `M proguard-rules.pro`

### 2026-12-24 · [3b55904](https://github.com/salah22ad/smart-accountant/commit/3b559049ed637998dcf97515a477a8e599b0e9b7) · fix(phaseD): fix proguard-rules (daftree→accountantpro), build.gradle (namespace/applicationId/keystore), AccountingEngine (syntax errors, duplicate finally, B2 level 3/4)

- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`

### 2026-12-25 · [2965709](https://github.com/salah22ad/smart-accountant/commit/29657094b9c6600ab83ede911bc0040830711fd4) · Complete multi-currency change display across invoices, PDF, thermal receipts, journal, and shift closing

- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M AccountingEngine.java`
- `app/src/main/java/com/hpp/accountantpro/ui/reports/` — `M JournalEntriesActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/vouchers/` — `M ShiftClosingBottomSheet.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M DocumentPreviewHelper.java`، `A InvoicePaymentDisplayHelper.java`، `M PdfReportDesign.java`، `M PdfReportManager.java`، `M ThermalPrinterManager.java`
- `app/src/main/res/layout/` — `M sheet_shift_closing.xml`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-25 · [1b8a133](https://github.com/salah22ad/smart-accountant/commit/1b8a13393d8b4b6c7d44fdf2738f0f3bd3e938b9) · fix(phase8): harden DAO queries, guest migration, and product unit alerts

- `app/src/main/java/com/hpp/accountantpro/data/` — `M AppDatabase.java`، `M AppRepository.java`
- `app/src/main/java/com/hpp/accountantpro/data/cloud/` — `M CloudAuthRepository.java`، `M CloudEmployeeRepository.java`
- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `M BoxDao.java`، `M CurrencyDao.java`، `M DashboardDao.java`، `M PartnerDao.java`، `M ProductDao.java`، `M ProductUnitDao.java`، `M ReportsDao.java`، `M StoreDao.java`
- `app/src/main/java/com/hpp/accountantpro/data/entities/` — `M Product.java`
- `app/src/main/java/com/hpp/accountantpro/ui/inventory/` — `M AddProductActivity.java`، `M ProductListActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/main/` — `M MainActivity.java`، `M MainViewModel.java`
- `app/src/main/java/com/hpp/accountantpro/ui/reports/executive/` — `M ExecutiveReportsLiveBinder.java`
- `app/src/main/java/com/hpp/accountantpro/ui/sales/` — `M InvoiceFragment.java`، `M MultiPaymentBottomSheetFragment.java`
- `app/src/main/java/com/hpp/accountantpro/ui/settings/` — `M UsersActivity.java`
- `app/src/main/java/com/hpp/accountantpro/ui/vouchers/` — `M BoxesBanksBottomSheet.java`
- `./` — `M firestore.rules`

### 2026-12-25 · [1055b26](https://github.com/salah22ad/smart-accountant/commit/1055b26a8385d27da36f38bd610cab5efe8934fe) · delete phase 8 folder

- `phase 8/` — `D 2.sh`، `D 3.sh`، `D 4.sh`، `D Qwen_markdown_20261222_efgg1ekvu.md`
- `./` — `A دفتر_اليومية__القيود__1798153667232.pdf`

### 2026-12-25 · [cb57a66](https://github.com/salah22ad/smart-accountant/commit/cb57a66973d66f78e3c20786127c6291e37795ac) · Bump gradle to (1.0.1)2

- `app/` — `M build.gradle.kts`

### 2026-12-26 · [ef5f4d4](https://github.com/salah22ad/smart-accountant/commit/ef5f4d4c2830a3c29c6b49189872e6b41f7c0d0f) · feat(cloud): wire saveEmployee, resolveEmployeeLogin, reverseJournalEntry, and YearClosingEngine

- `app/` — `M build.gradle.kts`
- `app/src/main/java/com/hpp/accountantpro/accounting/` — `A YearClosingEngine.java`
- `app/src/main/java/com/hpp/accountantpro/data/` — `M AppRepository.java`
- `app/src/main/java/com/hpp/accountantpro/data/cloud/` — `M CloudEmployeeRepository.java`، `A CloudFunctionsClient.java`

### 2026-12-26 · [ca36f07](https://github.com/salah22ad/smart-accountant/commit/ca36f07530cfc1aa6c2a88aeb72677dcdf8341d3) · fix(compile): restore stripped generic types in cloud functions client and year closing

- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M YearClosingEngine.java`
- `app/src/main/java/com/hpp/accountantpro/data/cloud/` — `M CloudEmployeeRepository.java`، `M CloudFunctionsClient.java`

### 2026-12-26 · [222284d](https://github.com/salah22ad/smart-accountant/commit/222284deb1e097299ab932702ea45708fc267881) ·  adding 9.json

- `app/schemas/com.hpp.accountantpro.data.AppDatabase/` — `A 9.json`

### 2026-12-26 · [c83d75a](https://github.com/salah22ad/smart-accountant/commit/c83d75a3a74f5b07296c06e32895994401e7dc80) · feat(shift): add CashShift v10, ShiftOpeningBottomSheet, ShiftGuard, and 110199 transit accounting

- `app/src/main/java/com/hpp/accountantpro/accounting/` — `A ShiftAccountingHelper.java`
- `app/src/main/java/com/hpp/accountantpro/data/` — `M AppDatabase.java`
- `app/src/main/java/com/hpp/accountantpro/data/cloud/` — `M CloudEmployeeRepository.java`
- `app/src/main/java/com/hpp/accountantpro/data/dao/` — `A ShiftDao.java`
- `app/src/main/java/com/hpp/accountantpro/data/entities/` — `A CashShift.java`، `M User.java`
- `app/src/main/java/com/hpp/accountantpro/ui/settings/` — `M UserEditorBottomSheet.java`
- `app/src/main/java/com/hpp/accountantpro/ui/vouchers/` — `A ShiftOpeningBottomSheet.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M AccountConstants.java`، `M RoleManager.java`، `A ShiftGuard.java`
- `app/src/main/res/layout/` — `A sheet_shift_opening.xml`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-26 · [2291ea0](https://github.com/salah22ad/smart-accountant/commit/2291ea034516c6b4da25526e383495692c976a38) · fix(shift): declare CODE_CASH_IN_TRANSIT and match JournalDao lines insert method

- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M ShiftAccountingHelper.java`
- `app/src/main/java/com/hpp/accountantpro/utils/` — `M AccountConstants.java`

### 2026-12-26 · [844a630](https://github.com/salah22ad/smart-accountant/commit/844a6303fc3df35fce30ad7aba2eedf7b4062ddb) · fix

- `.shift_backups/20261226_033802/app/src/main/java/com/hpp/accountantpro/data/entities/` — `A User.java`
- `.shift_backups/20261226_033802/app/src/main/java/com/hpp/accountantpro/ui/settings/` — `A UserEditorBottomSheet.java`
- `.shift_backups/20261226_033802/app/src/main/java/com/hpp/accountantpro/utils/` — `A AccountConstants.java`، `A RoleManager.java`
- `.shift_backups/phase2_20261226_034002/app/src/main/java/com/hpp/accountantpro/data/` — `A AppDatabase.java`
- `.shift_backups/phase2_20261226_034002/app/src/main/java/com/hpp/accountantpro/ui/settings/` — `A UserEditorBottomSheet.java`
- `.shift_backups/phase2_20261226_034002/app/src/main/res/values-ar/` — `A strings.xml`
- `.shift_backups/phase2_20261226_034002/app/src/main/res/values/` — `A strings.xml`
- `.shift_backups/phase3_20261226_034146/app/src/main/java/com/hpp/accountantpro/data/cloud/` — `A CloudEmployeeRepository.java`
- `.shift_backups/phase3_20261226_034146/` — `A employeeAuth.js`
- `app/schemas/com.hpp.accountantpro.data.AppDatabase/` — `A 10.json`
- `app/src/main/java/com/hpp/accountantpro/accounting/` — `M ShiftAccountingHelper.java`
- `app/src/main/java/com/hpp/accountantpro/data/` — `M AppDatabase.java`
- `app/src/main/java/com/hpp/accountantpro/data/entities/` — `M User.java`
- `app/src/main/res/values/` — `M strings.xml`
- `./` — `A diff_since_yesterday.txt`

### 2026-12-26 · [1881ec8](https://github.com/salah22ad/smart-accountant/commit/1881ec8a38d85b1cdc3c037b6a6bc8807bd0becd) · Align employee sign-in with Firebase callable and distinguish cloud errors

- `app/src/main/java/com/hpp/accountantpro/data/cloud/` — `M CloudEmployeeRepository.java`، `M CloudFunctionsClient.java`
- `app/src/main/java/com/hpp/accountantpro/ui/auth/` — `M LoginActivity.java`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`

### 2026-12-26 · [4f00248](https://github.com/salah22ad/smart-accountant/commit/4f002482c24016f06b922f94eeb7049c03be1673) · Distinguish Firebase Auth errors from callable and token signing errors

- `app/src/main/java/com/hpp/accountantpro/data/cloud/` — `M CloudEmployeeRepository.java`
- `app/src/main/java/com/hpp/accountantpro/ui/auth/` — `M LoginActivity.java`
- `app/src/main/res/values-ar/` — `M strings.xml`
- `app/src/main/res/values/` — `M strings.xml`
