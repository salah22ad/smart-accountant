package com.hpp.accountantpro.ui.auth;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.InputType;
import android.util.Patterns;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.Task;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.UserDao;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.databinding.ActivityLoginBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.ui.main.MainActivity;
import com.hpp.accountantpro.utils.CountryCurrencyResolver;
import com.hpp.accountantpro.utils.GmsHelper;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SecurityHelper;
import com.hpp.accountantpro.utils.SessionManager;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class LoginActivity extends BasicActivity {

    private ActivityLoginBinding binding;
    private AuthViewModel viewModel;
    private PrefsManager prefs;
    private FirebaseAuth firebaseAuth;
    private GoogleSignInClient googleSignInClient;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private boolean isGmsAvailable = false;
    private boolean isRegisterMode = false;

    private final ActivityResultLauncher<Intent> googleSignInLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                Task<GoogleSignInAccount> task = GoogleSignIn.getSignedInAccountFromIntent(result.getData());
                try {
                    GoogleSignInAccount account = task.getResult(ApiException.class);
                    if (account != null && account.getIdToken() != null) {
                        firebaseAuthWithGoogle(account);
                    } else {
                        setLoading(false);
                        Toast.makeText(this, getString(R.string.err_google_not_configured), Toast.LENGTH_LONG).show();
                    }
                } catch (ApiException e) {
                    setLoading(false);
                    Toast.makeText(this, getString(R.string.err_generic, String.valueOf(e.getStatusCode())), Toast.LENGTH_SHORT).show();
                }
            });

    private final ActivityResultLauncher<String[]> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                boolean coarse = Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_COARSE_LOCATION));
                boolean fine = Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_FINE_LOCATION));
                if (coarse || fine) {
                    detectCurrencyFromLocationAndProceed();
                } else {
                    applyLocalCurrencyAndProceed();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setupEdgeToEdge(binding.getRoot(), null, null);

        if (SessionManager.getInstance(this).isLoggedIn()) {
            goToMain();
            return;
        }

        prefs = PrefsManager.getInstance(this);
        viewModel = new ViewModelProvider(this).get(AuthViewModel.class);

        try {
            firebaseAuth = FirebaseAuth.getInstance();
        } catch (Throwable ignored) {
            firebaseAuth = null;
        }

        checkGoogleServices();
        setupModeSwitcher();
        setupOwnerAuthListeners();
        setupEmployeeAuthListeners();
    }

    private void checkGoogleServices() {
        isGmsAvailable = GmsHelper.isGmsAvailable(this);
        binding.tvGmsBadge.setText(isGmsAvailable ? R.string.gms_available_badge : R.string.gms_unavailable_badge);
        binding.btnGoogleSignIn.setVisibility(isGmsAvailable ? View.VISIBLE : View.GONE);

        if (isGmsAvailable) {
            int webClientIdRes = getResources().getIdentifier("default_web_client_id", "string", getPackageName());
            if (webClientIdRes != 0) {
                GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                        .requestIdToken(getString(webClientIdRes))
                        .requestEmail()
                        .build();
                googleSignInClient = GoogleSignIn.getClient(this, gso);
            }
        }
    }

    private void setupModeSwitcher() {
        applyAuthTabSelection(false);
        binding.btnTabOwner.setOnClickListener(v -> applyAuthTabSelection(false));
        binding.btnTabEmployee.setOnClickListener(v -> applyAuthTabSelection(true));
    }

    private void applyAuthTabSelection(boolean isEmployee) {
        binding.cardOwnerAuth.setVisibility(isEmployee ? View.GONE : View.VISIBLE);
        binding.cardEmployeeAuth.setVisibility(isEmployee ? View.VISIBLE : View.GONE);

        int white = ContextCompat.getColor(this, android.R.color.white);
        int muted = ContextCompat.getColor(this, R.color.secondary_text_color);

        binding.btnTabOwner.setBackgroundResource(isEmployee ? android.R.color.transparent : R.drawable.bg_currency_pill_selected);
        binding.btnTabOwner.setTextColor(isEmployee ? muted : white);

        binding.btnTabEmployee.setBackgroundResource(isEmployee ? R.drawable.bg_currency_pill_selected : android.R.color.transparent);
        binding.btnTabEmployee.setTextColor(isEmployee ? white : muted);
    }

    private void setupOwnerAuthListeners() {
        binding.btnGoogleSignIn.setOnClickListener(v -> {
            if (!isGmsAvailable || googleSignInClient == null || firebaseAuth == null) {
                Toast.makeText(this, getString(R.string.err_google_not_configured), Toast.LENGTH_LONG).show();
                return;
            }
            setLoading(true);
            googleSignInLauncher.launch(googleSignInClient.getSignInIntent());
        });

        binding.btnToggleEmailForm.setOnClickListener(v -> {
            boolean willShow = binding.layoutEmailForm.getVisibility() != View.VISIBLE;
            binding.layoutEmailForm.setVisibility(willShow ? View.VISIBLE : View.GONE);
        });

        binding.btnToggleRegisterMode.setOnClickListener(v -> {
            isRegisterMode = !isRegisterMode;
            binding.tilOwnerName.setVisibility(isRegisterMode ? View.VISIBLE : View.GONE);
            binding.btnEmailSubmit.setText(isRegisterMode ? R.string.create_new_account : R.string.login);
            binding.btnToggleRegisterMode.setText(isRegisterMode ? R.string.already_have_account : R.string.create_new_account);
            binding.btnForgotPassword.setVisibility(isRegisterMode ? View.GONE : View.VISIBLE);
        });

        binding.btnForgotPassword.setOnClickListener(v -> showForgotPasswordDialog());
        binding.btnEmailSubmit.setOnClickListener(v -> attemptEmailAuth());
        binding.btnContinueGuest.setOnClickListener(v -> loginAsGuest());
    }

    private void setupEmployeeAuthListeners() {
        binding.btnEmployeeLogin.setOnClickListener(v -> attemptEmployeeLogin());
    }

    // =========================================================================
    // 1. الدخول بجوجل (Firebase Auth + GoogleSignIn)
    // =========================================================================
    private void firebaseAuthWithGoogle(GoogleSignInAccount account) {
        if (firebaseAuth == null) {
            setLoading(false);
            return;
        }
        AuthCredential credential = GoogleAuthProvider.getCredential(account.getIdToken(), null);
        firebaseAuth.signInWithCredential(credential)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser fUser = authResult.getUser();
                    String name = (fUser != null && fUser.getDisplayName() != null && !fUser.getDisplayName().isEmpty())
                            ? fUser.getDisplayName() : getString(R.string.guest_owner_name);
                    String email = (fUser != null && fUser.getEmail() != null) ? fUser.getEmail() : "google_owner";
                    completeOwnerLocalSession(name, email, "GOOGLE");
                })
                .addOnFailureListener(e -> {
                    setLoading(false);
                    Toast.makeText(this, getString(R.string.err_generic, e.getMessage()), Toast.LENGTH_LONG).show();
                });
    }

    // =========================================================================
    // 2. البريد الإلكتروني (تسجيل دخول / حساب جديد / استعادة كلمة المرور)
    // =========================================================================
    private void attemptEmailAuth() {
        String email = binding.etEmail.getText() != null ? binding.etEmail.getText().toString().trim() : "";
        String pass = binding.etEmailPassword.getText() != null ? binding.etEmailPassword.getText().toString().trim() : "";
        String ownerName = binding.etOwnerName.getText() != null ? binding.etOwnerName.getText().toString().trim() : "";

        if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.etEmail.setError(getString(R.string.err_invalid_email));
            return;
        }
        if (pass.length() < 6) {
            binding.etEmailPassword.setError(getString(R.string.err_weak_password));
            return;
        }
        if (firebaseAuth == null) {
            Toast.makeText(this, getString(R.string.err_google_not_configured), Toast.LENGTH_LONG).show();
            return;
        }

        setLoading(true);
        if (isRegisterMode) {
            firebaseAuth.createUserWithEmailAndPassword(email, pass)
                    .addOnSuccessListener(authResult -> {
                        FirebaseUser fUser = authResult.getUser();
                        String finalName = !ownerName.isEmpty() ? ownerName : email.split("@")[0];
                        if (fUser != null && !ownerName.isEmpty()) {
                            fUser.updateProfile(new UserProfileChangeRequest.Builder().setDisplayName(ownerName).build());
                        }
                        completeOwnerLocalSession(finalName, email, "EMAIL");
                    })
                    .addOnFailureListener(e -> {
                        setLoading(false);
                        Toast.makeText(this, getString(R.string.err_generic, e.getMessage()), Toast.LENGTH_LONG).show();
                    });
        } else {
            firebaseAuth.signInWithEmailAndPassword(email, pass)
                    .addOnSuccessListener(authResult -> {
                        FirebaseUser fUser = authResult.getUser();
                        String finalName = (fUser != null && fUser.getDisplayName() != null && !fUser.getDisplayName().isEmpty())
                                ? fUser.getDisplayName() : email.split("@")[0];
                        completeOwnerLocalSession(finalName, email, "EMAIL");
                    })
                    .addOnFailureListener(e -> {
                        setLoading(false);
                        Toast.makeText(this, getString(R.string.err_generic, e.getMessage()), Toast.LENGTH_LONG).show();
                    });
        }
    }

    private void showForgotPasswordDialog() {
        EditText etResetEmail = new EditText(this);
        etResetEmail.setInputType(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        etResetEmail.setHint(R.string.email_address);
        if (binding.etEmail.getText() != null) {
            etResetEmail.setText(binding.etEmail.getText().toString().trim());
        }

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(48, 24, 48, 8);
        wrap.addView(etResetEmail);

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.reset_password_title)
                .setMessage(R.string.reset_password_hint)
                .setView(wrap)
                .setPositiveButton(R.string.send_reset_link, (d, w) -> {
                    String targetEmail = etResetEmail.getText().toString().trim();
                    if (targetEmail.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(targetEmail).matches()) {
                        Toast.makeText(this, getString(R.string.err_invalid_email), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (firebaseAuth == null) return;
                    setLoading(true);
                    firebaseAuth.sendPasswordResetEmail(targetEmail)
                            .addOnSuccessListener(unused -> {
                                setLoading(false);
                                Toast.makeText(this, getString(R.string.msg_reset_email_sent), Toast.LENGTH_LONG).show();
                            })
                            .addOnFailureListener(e -> {
                                setLoading(false);
                                Toast.makeText(this, getString(R.string.err_generic, e.getMessage()), Toast.LENGTH_LONG).show();
                            });
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    // =========================================================================
    // 3. المتابعة كضيف (Offline-First Owner)
    // =========================================================================
    private void loginAsGuest() {
        setLoading(true);
        completeOwnerLocalSession(getString(R.string.guest_owner_name), "admin", "GUEST");
    }

    // =========================================================================
    // 4. دخول الموظف ببيانات مدير النظام
    // =========================================================================
    private void attemptEmployeeLogin() {
        String username = binding.etUsername.getText() != null ? binding.etUsername.getText().toString().trim() : "";
        String password = binding.etPassword.getText() != null ? binding.etPassword.getText().toString().trim() : "";

        if (username.isEmpty()) {
            binding.etUsername.setError(getString(R.string.err_required));
            return;
        }
        if (password.isEmpty()) {
            binding.etPassword.setError(getString(R.string.err_required));
            return;
        }

        setLoading(true);
        String passwordHash = SecurityHelper.hashPassword(password);
        LiveData<User> loginLive = viewModel.login(username, passwordHash);
        loginLive.removeObservers(this);
        loginLive.observe(this, user -> {
            setLoading(false);
            if (user != null) {
                if (!user.isActive) {
                    Toast.makeText(this, getString(R.string.err_account_disabled), Toast.LENGTH_LONG).show();
                    return;
                }
                prefs.saveString(PrefsManager.KEY_AUTH_TYPE, "EMPLOYEE");
                prefs.saveBoolean(PrefsManager.KEY_ONBOARDING_DONE, true);
                SessionManager.getInstance(this).loginUser(user);
                goToMain();
            } else {
                Toast.makeText(this, getString(R.string.err_invalid_credentials), Toast.LENGTH_SHORT).show();
            }
        });
    }

    // =========================================================================
    // إنشاء / ربط جلسة المالك المحلية ثم فحص الموقع للعملة التلقائية
    // =========================================================================
    private void completeOwnerLocalSession(String fullName, String emailOrUsername, String authType) {
        executor.execute(() -> {
            AppDatabase db = AppDatabase.getDatabase(this);
            UserDao userDao = db.userDao();
            User owner = userDao.getFirstSuperAdminSync();
            if (owner == null) {
                owner = new User();
                owner.fullName = fullName;
                owner.username = emailOrUsername;
                owner.passwordHash = SecurityHelper.hashPassword("123456");
                owner.isSuperAdmin = true;
                owner.isActive = true;
                owner.roleTitle = getString(R.string.system_admin);
                grantFullOwnerPermissions(owner);
                userDao.insert(owner);
            } else if (!"GUEST".equals(authType)) {
                owner.fullName = fullName;
                owner.updatedAt = System.currentTimeMillis();
                userDao.update(owner);
            }

            prefs.saveString(PrefsManager.KEY_AUTH_TYPE, authType);
            if (!"GUEST".equals(authType)) {
                prefs.saveString(PrefsManager.KEY_AUTH_EMAIL, emailOrUsername);
            }
            SessionManager.getInstance(this).loginUser(owner);

            runOnUiThread(() -> {
                setLoading(false);
                if (!prefs.getBoolean(PrefsManager.KEY_ONBOARDING_DONE, false)) {
                    handleFirstTimeCurrencyDetection();
                } else {
                    goToMain();
                }
            });
        });
    }

    private void grantFullOwnerPermissions(User u) {
        com.hpp.accountantpro.utils.RoleManager.grantAllPermissions(u);
        u.roleCode = "ADMIN";
    }

    private void handleFirstTimeCurrencyDetection() {
        if (!isGmsAvailable) {
            applyLocalCurrencyAndProceed();
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.location_currency_title)
                .setIcon(R.drawable.ic_location_on)
                .setMessage(R.string.location_currency_message)
                .setCancelable(false)
                .setPositiveButton(R.string.enable_location_btn, (d, w) -> requestLocationForCurrency())
                .setNegativeButton(R.string.use_local_currency_btn, (d, w) -> applyLocalCurrencyAndProceed())
                .show();
    }

    private void requestLocationForCurrency() {
        boolean hasCoarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean hasFine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        if (hasCoarse || hasFine) {
            detectCurrencyFromLocationAndProceed();
        } else {
            locationPermissionLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
            });
        }
    }

    @SuppressLint("MissingPermission")
    private void detectCurrencyFromLocationAndProceed() {
        setLoading(true);
        Toast.makeText(this, getString(R.string.detecting_location_currency), Toast.LENGTH_SHORT).show();
        try {
            FusedLocationProviderClient client = LocationServices.getFusedLocationProviderClient(this);
            client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
                    .addOnSuccessListener(location -> executor.execute(() -> {
                        String iso = CountryCurrencyResolver.extractCountryIsoFromLocation(this, location);
                        CountryCurrencyResolver.CurrencySpec spec = CountryCurrencyResolver.resolveByCountryIso(this, iso);
                        CountryCurrencyResolver.applyBaseCurrencySync(this, spec);
                        runOnUiThread(() -> {
                            setLoading(false);
                            Toast.makeText(this, getString(R.string.msg_currency_detected, spec.getDisplayName(this), spec.symbol), Toast.LENGTH_LONG).show();
                            proceedAfterCurrencySetup();
                        });
                    }))
                    .addOnFailureListener(e -> fallbackViaNetworkOrLocal());
        } catch (Throwable t) {
            fallbackViaNetworkOrLocal();
        }
    }

    private void fallbackViaNetworkOrLocal() {
        executor.execute(() -> {
            String iso = CountryCurrencyResolver.extractCountryIsoFromLocation(this, null);
            CountryCurrencyResolver.CurrencySpec spec = CountryCurrencyResolver.resolveByCountryIso(this, iso);
            CountryCurrencyResolver.applyBaseCurrencySync(this, spec);
            runOnUiThread(() -> {
                setLoading(false);
                Toast.makeText(this, getString(R.string.msg_currency_detected, spec.getDisplayName(this), spec.symbol), Toast.LENGTH_LONG).show();
                proceedAfterCurrencySetup();
            });
        });
    }

    private void applyLocalCurrencyAndProceed() {
        setLoading(true);
        executor.execute(() -> {
            CountryCurrencyResolver.CurrencySpec localSpec = CountryCurrencyResolver.getLocalFallbackSpec(this);
            CountryCurrencyResolver.applyBaseCurrencySync(this, localSpec);
            runOnUiThread(() -> {
                setLoading(false);
                Toast.makeText(this, getString(R.string.msg_local_currency_set), Toast.LENGTH_SHORT).show();
                proceedAfterCurrencySetup();
            });
        });
    }

    private void proceedAfterCurrencySetup() {
        Intent intent = new Intent(this, com.hpp.accountantpro.ui.onboarding.OnboardingActivity.class);
        startActivity(intent);
        finish();
    }

    private void setLoading(boolean loading) {
        binding.progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.btnGoogleSignIn.setEnabled(!loading);
        binding.btnEmailSubmit.setEnabled(!loading);
        binding.btnContinueGuest.setEnabled(!loading);
        binding.btnEmployeeLogin.setEnabled(!loading);
    }

    private void goToMain() {
        Intent intent = new Intent(this, MainActivity.class);
        startActivity(intent);
        finish();
    }
}
