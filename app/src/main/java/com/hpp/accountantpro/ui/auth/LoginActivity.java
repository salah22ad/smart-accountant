package com.hpp.accountantpro.ui.auth;

import android.Manifest;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.auth.api.signin.GoogleSignInStatusCodes;
import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailability;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.tasks.Task;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.cloud.CloudAuthRepository;
import com.hpp.accountantpro.data.dao.UserDao;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.databinding.ActivityLoginBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.ui.main.MainActivity;
import com.hpp.accountantpro.utils.CountryCurrencyResolver;
import com.hpp.accountantpro.utils.DeviceInfoHelper;
import com.hpp.accountantpro.utils.GmsHelper;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.RoleManager;
import com.hpp.accountantpro.utils.SecurityHelper;
import com.hpp.accountantpro.utils.SessionManager;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * شاشة تسجيل الدخول — المقترح 1 المعتمد (الهيبة المصرفية العائمة).
 * تطبق المنطق الكامل المعتمد في تطبيق محفظتي:
 * 1) فحص الشبكة قبل أي عملية سحابية (مع استثناء الضيف الذي يعمل أوفلاين بالكامل).
 * 2) الدخول بحساب Google عبر Firebase Auth + مزامنة `users/{uid}` في Firestore.
 * 3) التسجيل والدخول بالبريد الإلكتروني عبر `EmailAuthBottomSheet` + تفعيل البريد التلقائي
 *    عبر `EmailVerificationBottomSheet` (فحص كل 3 ثوانٍ) قبل إنشاء مستند `users/{uid}`.
 * 4) المتابعة كضيف بمستند وحيد فقط في `guests/{deviceId}` دون أي مجموعات أخرى.
 * 5) اكتشاف عملة البلد بـ 4 طبقات (FusedLocation + LocationManager + API 33+ Geocoder + Telephony/TimeZone).
 */
public class LoginActivity extends BasicActivity {

    private static final int REQ_GMS_RESOLUTION = 9001;

    private ActivityLoginBinding binding;
    private AuthViewModel viewModel;
    private PrefsManager prefs;
    private FirebaseAuth firebaseAuth;
    private GoogleSignInClient googleSignInClient;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private boolean isGmsAvailable = false;
    private int gmsStatusCode = ConnectionResult.SERVICE_MISSING;

    private final ActivityResultLauncher<Intent> googleSignInLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                Task<GoogleSignInAccount> task = GoogleSignIn.getSignedInAccountFromIntent(result.getData());
                try {
                    GoogleSignInAccount account = task.getResult(ApiException.class);
                    if (account != null && account.getIdToken() != null) {
                        firebaseAuthWithGoogle(account);
                    } else {
                        setLoading(false, null);
                        Toast.makeText(this, getString(R.string.err_google_not_configured), Toast.LENGTH_LONG).show();
                    }
                } catch (ApiException e) {
                    setLoading(false, null);
                    int code = e.getStatusCode();
                    if (code == GoogleSignInStatusCodes.SIGN_IN_CANCELLED || code == 12501) {
                        Toast.makeText(this, getString(R.string.err_google_signin_cancelled), Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, getString(R.string.err_generic, String.valueOf(code)), Toast.LENGTH_LONG).show();
                    }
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
        setupEdgeToEdge(binding.getRoot(), binding.loginTopSection, binding.loginBottomSheetSurface);

        WindowInsetsControllerCompat insetsCtrl = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (insetsCtrl != null) {
            insetsCtrl.setAppearanceLightStatusBars(false);
        }

        if (SessionManager.getInstance(this).isLoggedIn()) {
            goToMain();
            return;
        }

        prefs = PrefsManager.getInstance(this);
        viewModel = new ViewModelProvider(this).get(AuthViewModel.class);

        binding.tvVersionFooter.setText(getString(R.string.login_footer_security, DeviceInfoHelper.getAppVersionName(this)));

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
        gmsStatusCode = GmsHelper.getGmsStatusCode(this);
        isGmsAvailable = GmsHelper.isGmsAvailable(this);
        boolean canShowGoogle = GmsHelper.canShowGoogleSignIn(this);

        binding.tvGmsBadge.setText(isGmsAvailable ? R.string.gms_cloud_ready_badge : R.string.gms_local_only_badge);
        binding.btnGoogleSignIn.setVisibility(canShowGoogle ? View.VISIBLE : View.GONE);

        if (canShowGoogle) {
            int webClientIdRes = getResources().getIdentifier("default_web_client_id", "string", getPackageName());
            if (webClientIdRes != 0) {
                GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                        .requestIdToken(getString(webClientIdRes))
                        .requestEmail()
                        .requestProfile()
                        .build();
                googleSignInClient = GoogleSignIn.getClient(this, gso);
            }
        }
    }

    private boolean isNetworkAvailable() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            Network active = cm.getActiveNetwork();
            if (active == null) return false;
            NetworkCapabilities caps = cm.getNetworkCapabilities(active);
            return caps != null && (
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                            || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                            || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                            || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            );
        } catch (Throwable t) {
            return true;
        }
    }

    private String formatAuthError(@Nullable Exception e) {
        if (e instanceof FirebaseNetworkException) {
            return getString(R.string.err_no_internet);
        }
        if (e instanceof FirebaseAuthUserCollisionException) {
            return getString(R.string.err_email_already_in_use);
        }
        if (e instanceof FirebaseAuthInvalidUserException) {
            return getString(R.string.err_user_not_found);
        }
        if (e instanceof FirebaseAuthInvalidCredentialsException) {
            return getString(R.string.err_wrong_email_or_password);
        }
        String raw = (e != null && e.getMessage() != null) ? e.getMessage() : "Unknown";
        return getString(R.string.err_generic, raw);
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
        binding.btnGoogleSignIn.setOnClickListener(v -> startGoogleSignInFlow());
        binding.btnOpenEmailSheet.setOnClickListener(v -> openEmailAuthSheet());
        binding.btnContinueGuest.setOnClickListener(v -> loginAsGuest());
    }

    private void startGoogleSignInFlow() {
        if (!isNetworkAvailable()) {
            Toast.makeText(this, getString(R.string.err_no_internet), Toast.LENGTH_LONG).show();
            return;
        }

        gmsStatusCode = GmsHelper.getGmsStatusCode(this);
        isGmsAvailable = (gmsStatusCode == ConnectionResult.SUCCESS);

        if (!isGmsAvailable) {
            if (GmsHelper.isUserResolvable(this)) {
                Dialog errDialog = GoogleApiAvailability.getInstance()
                        .getErrorDialog(this, gmsStatusCode, REQ_GMS_RESOLUTION);
                if (errDialog != null) {
                    errDialog.show();
                } else {
                    Toast.makeText(this, getString(R.string.err_gms_update_needed), Toast.LENGTH_LONG).show();
                }
            } else {
                Toast.makeText(this, getString(R.string.err_google_not_configured), Toast.LENGTH_LONG).show();
            }
            return;
        }

        if (googleSignInClient == null || firebaseAuth == null) {
            Toast.makeText(this, getString(R.string.err_google_not_configured), Toast.LENGTH_LONG).show();
            return;
        }

        setLoading(true, getString(R.string.login_syncing_cloud));
        googleSignInClient.signOut().addOnCompleteListener(this, task ->
                googleSignInLauncher.launch(googleSignInClient.getSignInIntent()));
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
    // 1. الدخول بحساب Google (Firebase Auth + Firestore users/{uid})
    // =========================================================================
    private void firebaseAuthWithGoogle(GoogleSignInAccount account) {
        if (firebaseAuth == null) {
            setLoading(false, null);
            return;
        }
        setLoading(true, getString(R.string.login_syncing_cloud));
        AuthCredential credential = GoogleAuthProvider.getCredential(account.getIdToken(), null);
        firebaseAuth.signInWithCredential(credential)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser fUser = authResult.getUser();
                    boolean isAdditionalNew = authResult.getAdditionalUserInfo() != null
                            && authResult.getAdditionalUserInfo().isNewUser();
                    String name = (fUser != null && fUser.getDisplayName() != null && !fUser.getDisplayName().isEmpty())
                            ? fUser.getDisplayName()
                            : (account.getDisplayName() != null && !account.getDisplayName().isEmpty()
                            ? account.getDisplayName() : getString(R.string.guest_owner_name));
                    String email = (fUser != null && fUser.getEmail() != null)
                            ? fUser.getEmail()
                            : (account.getEmail() != null ? account.getEmail() : "google_owner");

                    syncRegisteredUserAndFinish(fUser, name, email, "GOOGLE", isAdditionalNew);
                })
                .addOnFailureListener(e -> {
                    setLoading(false, null);
                    Toast.makeText(this, formatAuthError(e), Toast.LENGTH_LONG).show();
                });
    }

    // =========================================================================
    // 2. البريد الإلكتروني (دخول + تسجيل + تفعيل تلقائي بالرابط كما في محفظتي)
    // =========================================================================
    private void performEmailSignIn(String email, String pass) {
        if (!isNetworkAvailable()) {
            Toast.makeText(this, getString(R.string.err_no_internet), Toast.LENGTH_LONG).show();
            return;
        }
        if (firebaseAuth == null) {
            Toast.makeText(this, getString(R.string.err_google_not_configured), Toast.LENGTH_LONG).show();
            return;
        }
        setLoading(true, getString(R.string.login_syncing_cloud));
        firebaseAuth.signInWithEmailAndPassword(email, pass)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser fUser = authResult.getUser();
                    if (fUser == null) {
                        setLoading(false, null);
                        return;
                    }
                    String finalName = (fUser.getDisplayName() != null && !fUser.getDisplayName().isEmpty())
                            ? fUser.getDisplayName() : email.split("@")[0];

                    // التحقق من تفعيل البريد الإلكتروني كما في تطبيق محفظتي
                    if (!fUser.isEmailVerified()) {
                        fUser.sendEmailVerification();
                        setLoading(false, null);
                        showEmailVerificationSheet(email, finalName, false);
                        return;
                    }

                    boolean isAdditionalNew = authResult.getAdditionalUserInfo() != null
                            && authResult.getAdditionalUserInfo().isNewUser();
                    syncRegisteredUserAndFinish(fUser, finalName, email, "EMAIL", isAdditionalNew);
                })
                .addOnFailureListener(e -> {
                    setLoading(false, null);
                    Toast.makeText(this, formatAuthError(e), Toast.LENGTH_LONG).show();
                });
    }

    private void performEmailRegister(String ownerName, String email, String pass) {
        if (!isNetworkAvailable()) {
            Toast.makeText(this, getString(R.string.err_no_internet), Toast.LENGTH_LONG).show();
            return;
        }
        if (firebaseAuth == null) {
            Toast.makeText(this, getString(R.string.err_google_not_configured), Toast.LENGTH_LONG).show();
            return;
        }
        setLoading(true, getString(R.string.login_syncing_cloud));
        firebaseAuth.createUserWithEmailAndPassword(email, pass)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser fUser = authResult.getUser();
                    if (fUser == null) {
                        setLoading(false, null);
                        return;
                    }
                    String finalName = !ownerName.isEmpty() ? ownerName : email.split("@")[0];
                    fUser.updateProfile(new UserProfileChangeRequest.Builder().setDisplayName(finalName).build());
                    fUser.sendEmailVerification()
                            .addOnCompleteListener(verifyTask -> {
                                setLoading(false, null);
                                showEmailVerificationSheet(email, finalName, true);
                            });
                })
                .addOnFailureListener(e -> {
                    setLoading(false, null);
                    Toast.makeText(this, formatAuthError(e), Toast.LENGTH_LONG).show();
                });
    }

    private void showEmailVerificationSheet(@NonNull String email, @NonNull String ownerName, boolean isNewAccount) {
        EmailVerificationBottomSheet sheet = EmailVerificationBottomSheet.newInstance(email);
        sheet.setVerificationListener(new EmailVerificationBottomSheet.VerificationListener() {
            @Override
            public void onEmailVerified(@NonNull FirebaseUser verifiedUser) {
                setLoading(true, getString(R.string.login_syncing_cloud));
                syncRegisteredUserAndFinish(verifiedUser, ownerName, email, "EMAIL", isNewAccount);
            }

            @Override
            public void onVerificationCancelled() {
                if (firebaseAuth != null) {
                    firebaseAuth.signOut();
                }
                setLoading(false, null);
            }
        });
        sheet.show(getSupportFragmentManager(), "sheet_email_verification");
    }

    private void syncRegisteredUserAndFinish(
            @Nullable FirebaseUser fUser,
            @NonNull String fullName,
            @NonNull String email,
            @NonNull String authProvider,
            boolean hintIsNewUser
    ) {
        CloudAuthRepository.syncRegisteredUser(
                this,
                fUser,
                fullName,
                email,
                authProvider,
                hintIsNewUser,
                (isNewAccount, syncedWithCloud) -> {
                    boolean forceShowOnboarding = isNewAccount || !prefs.getBoolean(PrefsManager.KEY_ONBOARDING_DONE, false);
                    if (!isNewAccount && syncedWithCloud) {
                        prefs.saveBoolean(PrefsManager.KEY_ONBOARDING_DONE, true);
                        forceShowOnboarding = false;
                    }
                    completeOwnerLocalSession(fullName, email, authProvider, forceShowOnboarding);
                }
        );
    }

    private void performPasswordReset(String targetEmail) {
        if (!isNetworkAvailable()) {
            Toast.makeText(this, getString(R.string.err_no_internet), Toast.LENGTH_LONG).show();
            return;
        }
        if (firebaseAuth == null) {
            Toast.makeText(this, getString(R.string.err_google_not_configured), Toast.LENGTH_LONG).show();
            return;
        }
        setLoading(true, null);
        firebaseAuth.sendPasswordResetEmail(targetEmail)
                .addOnSuccessListener(unused -> {
                    setLoading(false, null);
                    Toast.makeText(this, getString(R.string.msg_reset_email_sent), Toast.LENGTH_LONG).show();
                })
                .addOnFailureListener(e -> {
                    setLoading(false, null);
                    Toast.makeText(this, formatAuthError(e), Toast.LENGTH_LONG).show();
                });
    }

    // =========================================================================
    // 3. المتابعة كضيف (Offline-First + مستند وحيد في guests/{deviceId} فقط)
    // =========================================================================
    private void loginAsGuest() {
        setLoading(true, null);
        CloudAuthRepository.syncGuestDevice(this);
        boolean shouldShowOnboarding = !prefs.getBoolean(PrefsManager.KEY_ONBOARDING_DONE, false);
        completeOwnerLocalSession(getString(R.string.guest_owner_name), "admin", "GUEST", shouldShowOnboarding);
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

        setLoading(true, null);
        String passwordHash = SecurityHelper.hashPassword(password);
        LiveData<User> loginLive = viewModel.login(username, passwordHash);
        loginLive.removeObservers(this);
        loginLive.observe(this, user -> {
            setLoading(false, null);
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
    // إنشاء / ربط جلسة المالك المحلية ثم إطلاق شيت عملة البلد ومعالج التهيئة
    // =========================================================================
    private void completeOwnerLocalSession(String fullName, String emailOrUsername, String authType, boolean showSetupWizard) {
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
                setLoading(false, null);
                if (showSetupWizard) {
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

    private void detectCurrencyFromLocationAndProceed() {
        setLoading(true, getString(R.string.detecting_location_currency));
        Toast.makeText(this, getString(R.string.detecting_location_currency), Toast.LENGTH_SHORT).show();

        CountryCurrencyResolver.detectCountryCurrencyAsync(this, spec -> executor.execute(() -> {
            CountryCurrencyResolver.applyBaseCurrencySync(this, spec);
            runOnUiThread(() -> {
                setLoading(false, null);
                Toast.makeText(this, getString(R.string.msg_currency_detected, spec.getDisplayName(this), spec.symbol), Toast.LENGTH_LONG).show();
                proceedAfterCurrencySetup();
            });
        }));
    }

    private void applyLocalCurrencyAndProceed() {
        setLoading(true, null);
        executor.execute(() -> {
            CountryCurrencyResolver.CurrencySpec localSpec = CountryCurrencyResolver.getLocalFallbackSpec(this);
            CountryCurrencyResolver.applyBaseCurrencySync(this, localSpec);
            runOnUiThread(() -> {
                setLoading(false, null);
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

    private void setLoading(boolean loading, @Nullable String statusMessage) {
        binding.layoutLoadingStatus.setVisibility(loading ? View.VISIBLE : View.GONE);
        if (statusMessage != null && !statusMessage.isEmpty()) {
            binding.tvLoginStatus.setText(statusMessage);
        } else {
            binding.tvLoginStatus.setText(R.string.login_syncing_cloud);
        }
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
