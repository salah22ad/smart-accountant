package com.hpp.accountantpro.ui.auth;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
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
import com.hpp.accountantpro.utils.RoleManager;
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

        binding.btnLoginLanguage.setOnClickListener(v -> showLanguagePickerDialog());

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

        binding.btnOpenEmailSheet.setOnClickListener(v -> openEmailAuthSheet());
        binding.btnContinueGuest.setOnClickListener(v -> loginAsGuest());
    }

    private void openEmailAuthSheet() {
        EmailAuthBottomSheet sheet = EmailAuthBottomSheet.newInstance();
        sheet.setEmailAuthListener(new EmailAuthBottomSheet.EmailAuthListener() {
            @Override
            public void onEmailSignIn(@NonNull String email, @NonNull String password) {
                performEmailSignIn(email, password);
            }

            @Override
            public void onEmailRegister(@NonNull String fullName, @NonNull String email, @NonNull String password) {
                performEmailRegister(fullName, email, password);
            }

            @Override
            public void onPasswordReset(@NonNull String email) {
                performPasswordReset(email);
            }
        });
        sheet.show(getSupportFragmentManager(), "sheet_email_auth");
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
    // 2. البريد الإلكتروني عبر Expressive BottomSheet
    // =========================================================================
    private void performEmailSignIn(String email, String pass) {
        if (firebaseAuth == null) {
            Toast.makeText(this, getString(R.string.err_google_not_configured), Toast.LENGTH_LONG).show();
            return;
        }
        setLoading(true);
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

    private void performEmailRegister(String ownerName, String email, String pass) {
        if (firebaseAuth == null) {
            Toast.makeText(this, getString(R.string.err_google_not_configured), Toast.LENGTH_LONG).show();
            return;
        }
        setLoading(true);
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
    }

    private void performPasswordReset(String targetEmail) {
        if (firebaseAuth == null) {
            Toast.makeText(this, getString(R.string.err_google_not_configured), Toast.LENGTH_LONG).show();
            return;
        }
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
    // إنشاء / ربط جلسة المالك المحلية ثم فحص الموقع للعملة التلقائية عبر شيت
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
        RoleManager.grantAllPermissions(u);
        u.roleCode = RoleManager.ROLE_ADMIN;
    }

    private void handleFirstTimeCurrencyDetection() {
        if (!isGmsAvailable) {
            applyLocalCurrencyAndProceed();
            return;
        }
        LocationCurrencyBottomSheet sheet = LocationCurrencyBottomSheet.newInstance();
        sheet.setOnCurrencyChoiceListener(new LocationCurrencyBottomSheet.OnCurrencyChoiceListener() {
            @Override
            public void onEnableLocation() {
                requestLocationForCurrency();
            }

            @Override
            public void onUseLocalCurrency() {
                applyLocalCurrencyAndProceed();
            }
        });
        sheet.show(getSupportFragmentManager(), "sheet_location_currency");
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
        Intent intent = new Intent(this, MainActivity.class);
        intent.putExtra(MainActivity.EXTRA_SHOW_ONBOARDING, true);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void setLoading(boolean loading) {
        binding.progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.btnGoogleSignIn.setEnabled(!loading);
        binding.btnOpenEmailSheet.setEnabled(!loading);
        binding.btnContinueGuest.setEnabled(!loading);
        binding.btnEmployeeLogin.setEnabled(!loading);
    }

    private void goToMain() {
        Intent intent = new Intent(this, MainActivity.class);
        startActivity(intent);
        finish();
    }
}
