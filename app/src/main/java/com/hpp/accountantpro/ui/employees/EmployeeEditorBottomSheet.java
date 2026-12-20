package com.hpp.accountantpro.ui.employees;
import com.hpp.accountantpro.utils.AppExecutors;
import com.hpp.accountantpro.utils.NumericInputHelper;

import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.AppRepository;
import com.hpp.accountantpro.data.entities.Employee;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.utils.EmployeeAuthHelper;

import java.util.Locale;
import java.util.concurrent.Executors;

public class EmployeeEditorBottomSheet extends ExpressiveBottomSheetDialogFragment {

    private static final String ARG_EMP_ID = "arg_emp_id";

    private boolean isEditMode = false;
    private Employee editingEmployee = new Employee();

    private TextView tvTitle;
    private TextInputEditText etName, etPhone, etEmail, etJobTitle, etJobDesc, etSalary;
    private MaterialSwitch swActive;
    private View btnSave;

    public static EmployeeEditorBottomSheet newInstance(@Nullable String employeeId) {
        EmployeeEditorBottomSheet sheet = new EmployeeEditorBottomSheet();
        Bundle args = new Bundle();
        if (employeeId != null && !employeeId.trim().isEmpty()) {
            args.putString(ARG_EMP_ID, employeeId);
        }
        sheet.setArguments(args);
        return sheet;
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_employee_editor;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        String editId = getArguments() != null ? getArguments().getString(ARG_EMP_ID) : null;
        isEditMode = editId != null && !editId.trim().isEmpty();

        tvTitle = v.findViewById(R.id.tvEmpEditorTitle);
        etName = v.findViewById(R.id.etEmpFullName);
        etPhone = v.findViewById(R.id.etEmpPhone);
        etEmail = v.findViewById(R.id.etEmpEmail);
        etJobTitle = v.findViewById(R.id.etEmpJobTitle);
        etJobDesc = v.findViewById(R.id.etEmpJobDesc);
        etSalary = v.findViewById(R.id.etEmpBaseSalary);
        swActive = v.findViewById(R.id.swEmpActive);
        btnSave = v.findViewById(R.id.btnSaveEmployee);
        ImageButton btnClose = v.findViewById(R.id.btnCloseEmpSheet);

        tvTitle.setText(isEditMode ? R.string.edit_employee : R.string.add_employee);
        btnClose.setOnClickListener(btn -> dismiss());
        btnSave.setOnClickListener(btn -> saveEmployee());

        if (isEditMode) {
            AppExecutors.get().io().execute(() -> {
                Employee found = AppDatabase.getDatabase(requireContext().getApplicationContext())
                        .employeeDao().getEmployeeByIdSync(editId);
                if (found != null && isAdded() && getActivity() != null) {
                    editingEmployee = found;
                    getActivity().runOnUiThread(() -> {
                        etName.setText(found.fullName);
                        etPhone.setText(found.phone != null ? found.phone : "");
                        etEmail.setText(found.email != null ? found.email : "");
                        etJobTitle.setText(found.jobTitle != null ? found.jobTitle : "");
                        etJobDesc.setText(found.jobDescription != null ? found.jobDescription : "");
                        if (found.baseSalary > 0.0) {
                            etSalary.setText(String.format(Locale.US, "%.2f", found.baseSalary));
                        }
                        swActive.setChecked(found.isActive);
                    });
                }
            });
        }
    }

    private void saveEmployee() {
        String name = etName.getText() != null ? etName.getText().toString().trim() : "";
        String phone = etPhone.getText() != null ? etPhone.getText().toString().trim() : "";
        String email = etEmail.getText() != null ? etEmail.getText().toString().trim() : "";
        String jobTitle = etJobTitle.getText() != null ? etJobTitle.getText().toString().trim() : "";
        String jobDesc = etJobDesc.getText() != null ? etJobDesc.getText().toString().trim() : "";
        String salStr = etSalary.getText() != null ? etSalary.getText().toString().trim() : "";

        if (name.isEmpty()) {
            etName.setError(getString(R.string.err_fullname_required));
            etName.requestFocus();
            return;
        }
        if (!phone.isEmpty() && !EmployeeAuthHelper.isValidPhone(phone)) {
            etPhone.setError(getString(R.string.err_valid_phone_required));
            etPhone.requestFocus();
            return;
        }
        if (!email.isEmpty() && !EmployeeAuthHelper.isValidEmail(email)) {
            etEmail.setError(getString(R.string.err_valid_email_required));
            etEmail.requestFocus();
            return;
        }

        double salary = 0.0;
        if (!salStr.isEmpty()) {
            try {
                salary = NumericInputHelper.parseDouble(salStr);
            } catch (Exception ignored) {}
        }

        editingEmployee.fullName = name;
        editingEmployee.phone = phone.isEmpty() ? null : EmployeeAuthHelper.normalizePhone(phone);
        editingEmployee.email = email.isEmpty() ? null : EmployeeAuthHelper.normalizeEmail(email);
        editingEmployee.jobTitle = jobTitle.isEmpty() ? null : jobTitle;
        editingEmployee.jobDescription = jobDesc.isEmpty() ? null : jobDesc;
        editingEmployee.baseSalary = Math.max(0.0, salary);
        editingEmployee.isActive = swActive.isChecked();

        btnSave.setEnabled(false);
        AppRepository.getInstance(requireActivity().getApplication()).saveEmployee(editingEmployee, isEditMode, () -> {
            if (!isAdded() || getActivity() == null) return;
            getActivity().runOnUiThread(() -> {
                Toast.makeText(requireContext(),
                        isEditMode ? R.string.msg_employee_updated : R.string.msg_employee_saved,
                        Toast.LENGTH_SHORT).show();
                dismissAllowingStateLoss();
            });
        });
    }
}
