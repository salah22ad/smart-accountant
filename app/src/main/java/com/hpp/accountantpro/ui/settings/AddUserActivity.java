package com.hpp.accountantpro.ui.settings;

import com.hpp.accountantpro.ui.base.BasicActivity;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.databinding.ActivityAddUserBinding;
import com.hpp.accountantpro.utils.RoleManager;
import com.hpp.accountantpro.utils.SecurityHelper;
import java.util.concurrent.Executors;

public class AddUserActivity extends BasicActivity {

    private ActivityAddUserBinding binding;
    private User tempUser = new User(); // مستخدم مؤقت لتخزين الاختيارات
    private final String[] ROLES = {"CASHIER", "STORE_KEEPER", "ACCOUNTANT", "ADMIN"};
    private String[] ROLES_DISPLAY;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAddUserBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(R.string.user_details), R.drawable.ic_back_arrow, null);

        // إعداد القائمة المنسدلة
        ROLES_DISPLAY = new String[]{
                getString(R.string.role_cashier),
                getString(R.string.role_store_keeper),
                getString(R.string.role_accountant),
                getString(R.string.system_admin)
        };
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, ROLES_DISPLAY);
        binding.actRoleTemplate.setAdapter(adapter);

        binding.actRoleTemplate.setOnItemClickListener((parent, view, position, id) -> {
            String roleCode = ROLES[position];
            RoleManager.applyTemplate(this, tempUser, roleCode);
            refreshCheckboxesState(); // تحديث الواجهة بناءً على القالب
        });

        // تهيئة مجموعات الـ Checkboxes (كود إنشاء الـ UI ديناميكياً)
        // ... (نفس الكود الذي شرحناه سابقاً لإنشاء الـ Checkboxes)

        binding.btnSaveUser.setOnClickListener(v -> saveUserToDb());
    }

    // دالة لتحديث حالة الـ Checkboxes عندما نختار قالب
    private void refreshCheckboxesState() {
        // مثال: تحديث قسم المبيعات
        updateCheckboxState("POS_OPEN", tempUser.canOpenPOS);
        updateCheckboxState("POS_DISCOUNT", tempUser.canApplyDiscount);
        // ... وهكذا لباقي الصلاحيات
    }
    
    private void updateCheckboxState(String tag, boolean checked) {
        CheckBox cb = binding.getRoot().findViewWithTag(tag);
        if (cb != null) cb.setChecked(checked);
    }

    private void saveUserToDb() {
        tempUser.fullName = binding.etFullName.getText().toString();
        tempUser.username = binding.etUsername.getText().toString();
        String rawPass = binding.etPassword.getText().toString();
        
        if (rawPass.isEmpty()) {
            Toast.makeText(this, getString(R.string.err_password_required), Toast.LENGTH_SHORT).show();
            return;
        }
        
        tempUser.passwordHash = SecurityHelper.hashPassword(rawPass);
        tempUser.isActive = binding.swIsActive.isChecked();

        // قراءة القيم النهائية من الـ Checkboxes (في حال عدلها المستخدم يدوياً بعد اختيار القالب)
        // tempUser.canOpenPOS = ((CheckBox)binding.getRoot().findViewWithTag("POS_OPEN")).isChecked();
        // ... تكرار لكل الحقول

        Executors.newSingleThreadExecutor().execute(() -> {
            AppDatabase.getDatabase(this).userDao().insert(tempUser);
            runOnUiThread(() -> {
                Toast.makeText(this, getString(R.string.msg_user_added_successfully), Toast.LENGTH_SHORT).show();
                finish();
            });
        });
    }
}