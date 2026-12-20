# تقرير جرد الحوارات لتحويلها إلى Sheet-First (Batch 7)

## AccountsActivity.java — سطر 115
```java
        actions.add(2);

        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(account.code + " - " + account.name)
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    int act = actions.get(which);
                    if (act == 0) {
                        Intent intent = new Intent(this, AccountStatementActivity.class);
                        intent.putExtra(AccountStatementActivity.EXTRA_ACCOUNT_ID, account.id);
                        intent.putExtra(AccountStatementActivity.EXTRA_TITLE, account.code + " - " + account.name);
                        startActivity(intent);
                    } else if (act == 1) {
                        showRenameAccountDialog(account);
                    } else if (act == 2) {
                        confirmDeleteAccount(account);
                    }
```

## AccountsActivity.java — سطر 143
```java
        container.addView(etNewName);

        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.action_edit_account_name)
                .setView(container)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String newName = etNewName.getText() != null ? etNewName.getText().toString().trim() : "";
                    if (newName.isEmpty()) {
                        Toast.makeText(this, R.string.err_required, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    viewModel.renameCustomAccount(
                            account.id,
                            newName,
                            () -> runOnUiThread(() -> Toast.makeText(this, R.string.msg_account_renamed, Toast.LENGTH_SHORT).show()),
                            err -> runOnUiThread(() -> Toast.makeText(this, err, Toast.LENGTH_LONG).show())
```

## AccountsActivity.java — سطر 164
```java

    private void confirmDeleteAccount(Account account) {
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.confirm_delete_account_title)
                .setMessage(getString(R.string.confirm_delete_account_msg, account.code + " - " + account.name))
                .setPositiveButton(R.string.action_delete_account, (d, w) -> viewModel.deleteCustomAccount(
                        account.id,
                        () -> runOnUiThread(() -> Toast.makeText(this, R.string.msg_account_deleted, Toast.LENGTH_SHORT).show()),
                        err -> runOnUiThread(() -> Toast.makeText(this, err, Toast.LENGTH_LONG).show())
                ))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void setupSearch() {
        binding.etSearch.addTextChangedListener(new TextWatcher() {
```

## AccountsActivity.java — سطر 187
```java

    private void showAddAccountDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View view = getLayoutInflater().inflate(R.layout.dialog_add_account, null);
        builder.setView(view);
        AlertDialog dialog = builder.create();
        if (dialog.getWindow() != null)
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));

        final Account[] selectedParent = new Account[1];

        AutoCompleteTextView actParent = view.findViewById(R.id.act_parent_account);
        TextInputLayout tilParent = view.findViewById(R.id.til_parent_account);
        AutoCompleteTextView actType = view.findViewById(R.id.act_account_type);
        AutoCompleteTextView actNature = view.findViewById(R.id.act_account_nature);
        TextInputEditText etName = view.findViewById(R.id.et_account_name);
```

## JournalEntriesActivity.java — سطر 100
```java

            runOnUiThread(() -> {
                MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this)
                        .setTitle(getString(R.string.entry_lines_title, entry.entryNumber))
                        .setMessage(sb.toString())
                        .setPositiveButton(R.string.close, null);

                // P1-2: حجب زر العكس عن القيود المولدة آلياً + فرض صلاحية canManageJournals
                java.util.Set<String> blockedReverseTypes = new java.util.HashSet<>(java.util.Arrays.asList(
                        "SALES", "PURCHASE", "SALES_RETURN", "PURCHASE_RETURN",
                        "COGS", "COGS_RETURN", "STOCK_AUDIT", "OPENING_STOCK", "REVERSAL"));
                String refTypeForUi = entry.referenceType != null
                        ? entry.referenceType.trim().toUpperCase(java.util.Locale.US) : "";
                User rbacUser = SessionManager.getInstance(this).getCurrentUser();
                boolean canManageJournals = rbacUser != null
                        && (rbacUser.canManageJournals || rbacUser.isSuperAdmin);
```

## JournalEntriesActivity.java — سطر 133
```java
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.confirm_reverse_entry_title)
                .setMessage(getString(R.string.confirm_reverse_entry_msg, entry.entryNumber))
                .setPositiveButton(R.string.action_reverse_entry, (d, w) -> {
                    User u = SessionManager.getInstance(this).getCurrentUser();
                    repository.reverseJournalEntry(
                            entry.id,
                            u != null ? u.id : "SYSTEM",
                            u != null ? u.fullName : "System",
                            "",
                            () -> runOnUiThread(() -> Toast.makeText(this, getString(R.string.msg_entry_reversed), Toast.LENGTH_SHORT).show()),
                            err -> runOnUiThread(() -> Toast.makeText(this, getString(R.string.err_generic, err), Toast.LENGTH_LONG).show())
                    );
                })
```

## AddProductActivity.java — سطر 348
```java
        til.addView(et);

        new MaterialAlertDialogBuilder(this)
                .setTitle(isUnit ? R.string.title_add_custom_unit : R.string.title_add_custom_category)
                .setView(til)
                .setPositiveButton(R.string.action_add, (d, w) -> {
                    String val = et.getText() != null ? et.getText().toString().trim() : "";
                    if (val.isEmpty()) {
                        Toast.makeText(this, R.string.err_required, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    boolean added = isUnit
                            ? CatalogPrefsHelper.addCustomUnit(this, val)
                            : CatalogPrefsHelper.addCustomCategory(this, val);
                    if (!added) {
                        Toast.makeText(this, R.string.err_custom_item_exists, Toast.LENGTH_SHORT).show();
```

## AddProductActivity.java — سطر 406
```java
        container.addView(tilLocation);

        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.title_add_store)
                .setView(container)
                .setPositiveButton(R.string.action_add, null)
                .setNegativeButton(R.string.cancel, null)
                .create();
        dialog.show();

        android.widget.Button positiveBtn = dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE);
        positiveBtn.setOnClickListener(v -> {
            String storeName = etName.getText() != null ? etName.getText().toString().trim() : "";
            String storeLocation = etLocation.getText() != null ? etLocation.getText().toString().trim() : "";
            if (storeName.isEmpty()) {
                tilName.setError(getString(R.string.err_required));
```

## AddProductActivity.java — سطر 815
```java
    private void showImageSourceDialog() {
        String[] options = {getString(R.string.option_take_photo), getString(R.string.option_choose_gallery)};
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.product_image))
                .setItems(options, (dialog, which) -> {
                    if (which == 0) checkCameraPermission();
                    else pickImageLauncher.launch("image/*");
                })
                .show();
    }

    private void checkCameraPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            openCamera();
        } else {
            requestPermissionLauncher.launch(Manifest.permission.CAMERA);
```

## BarcodePrintActivity.java — سطر 219
```java
                    labels[i] = p.name + " — " + UIHelper.formatSmartAmount(p.sellPriceRetail) + " " + config.currencySymbol + bcHint;
                }
                new MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.pick_product_for_label_title)
                        .setItems(labels, (d, which) -> promptUnitOrEnqueue(active.get(which)))
                        .show();
            });
        });
    }

    private void promptUnitOrEnqueue(Product product) {
        executor.execute(() -> {
            List<ProductUnit> units = db.productUnitDao().getUnitsForProductSync(product.id);
            if (units == null || units.isEmpty()) {
                String bc = ensureProductBarcodeSync(product);
                BarcodeLabelManager.LabelItem item = new BarcodeLabelManager.LabelItem(
```

## BarcodePrintActivity.java — سطر 250
```java
                    opts[i + 1] = u.unitName + " — " + UIHelper.formatSmartAmount(u.sellPriceRetail) + " " + config.currencySymbol;
                }
                new MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.pick_unit_for_label_title)
                        .setItems(opts, (d, which) -> executor.execute(() -> {
                            if (which == 0) {
                                String bc = ensureProductBarcodeSync(product);
                                BarcodeLabelManager.LabelItem it = new BarcodeLabelManager.LabelItem(
                                        product.id, product.name, baseName, bc, product.sellPriceRetail, product.expiryDate, 1);
                                runOnUiThread(() -> { enqueueOrIncrement(it); refreshPreviewAndTotals(); });
                            } else {
                                ProductUnit u = units.get(which - 1);
                                String bc = (u.barcode != null && !u.barcode.trim().isEmpty())
                                        ? u.barcode.trim() : ensureProductBarcodeSync(product);
                                BarcodeLabelManager.LabelItem it = new BarcodeLabelManager.LabelItem(
                                        product.id, product.name, u.unitName, bc, u.sellPriceRetail, product.expiryDate, 1);
```

## BarcodePrintActivity.java — سطر 288
```java
                            + "  (" + dt + ")  •  " + UIHelper.formatSmartAmount(h.netAmount) + " " + config.currencySymbol;
                }
                new MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.pick_purchase_invoice_title)
                        .setItems(labels, (d, which) -> importPurchaseInvoiceAsync(invoices.get(which).id))
                        .show();
            });
        });
    }

    private void importPurchaseInvoiceAsync(String invoiceId) {
        executor.execute(() -> {
            List<InvoiceDetailItem> details = db.invoiceDao().getInvoiceDetailsSync(invoiceId);
            if (details == null || details.isEmpty()) return;
            List<BarcodeLabelManager.LabelItem> imported = new ArrayList<>();
            for (InvoiceDetailItem d : details) {
```

## BoxesBanksBottomSheet.java — سطر 280
```java
        container.addView(etAmt);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.box_set_opening_title)
                .setMessage(getString(R.string.box_set_opening_msg, box.name, sym))
                .setView(container)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String raw = etAmt.getText() != null ? etAmt.getText().toString().trim() : "";
                    double amount = NumericInputHelper.parseDouble(raw, 0.0);
                    if (amount < 0.01) {
                        Toast.makeText(appContext, R.string.err_invalid_amount, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    postOpeningForExistingBox(box.id, amount);
                })
                .setNegativeButton(R.string.cancel, null)
```

## AccountStatementActivity.java — سطر 187
```java
            names[i] = partnersCache.get(i).name;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.select_partner_title)
                .setItems(names, (d, which) -> {
                    Partner p = partnersCache.get(which);
                    selectedPartnerId = p.id;
                    selectedAccountId = p.accountId;
                    reloadStatement();
                })
                .show();
    }

    private void shareStatementText() {
        if (currentData == null) {
            Toast.makeText(this, getString(R.string.msg_no_data_to_export), Toast.LENGTH_SHORT).show();
```

## DeviceLimitBottomSheet.java — سطر 118
```java
        if (isBusy) return;
        String displayName = !device.deviceName.isEmpty() ? device.deviceName : getString(R.string.device_unknown_name);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.confirm_remove_device_title)
                .setMessage(getString(R.string.confirm_remove_device_msg, displayName))
                .setPositiveButton(R.string.btn_remove_device, (d, w) -> performRemoval(device))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void performRemoval(@NonNull ActiveDeviceInfo device) {
        if (targetDocPath == null || targetDocPath.isEmpty()) return;
        isBusy = true;
        adapter.notifyDataSetChanged();

        CloudAuthRepository.removeDeviceFromDoc(targetDocPath, device.deviceId, isMemberDoc, (success, errorMsg) -> {
```
