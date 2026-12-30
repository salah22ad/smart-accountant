package com.hpp.accountantpro.ui.auth;

import android.Manifest;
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
import com.hpp.accountantpro.utils.LocalSessionReset;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.cloud.CloudAuthRepository;
import com.hpp.accountantpro.data.cloud.CloudEmployeeRepository;
import com.hpp.accountantpro.utils.EmployeeAuthHelper;
import com.hpp.accountantpro.data.dao.UserDao;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.databinding.ActivityLoginBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.ui.main.MainActivity;
import com.hpp.accountantpro.utils.CountryCurrencyResolver;
import com.hpp.accountantpro.utils.DeviceInfoHelper;
import com.hpp.accountantpro.utils.GmsHelper;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.UsageLimitGuard;
import com.hpp.accountantpro.utils.RoleManager;
import com.hpp.accountantpro.utils.SecurityHelper;
import com.hpp.accountantpro.utils.SessionManager;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.hpp.accountantpro.utils.EmployeeCodeHelper;
/**
 * شاشة تسجيل الدخول — المقترح 1 المعتمد (الهيبة المصرفية العائمة).
 * - Google Sign-In بمرجع مباشر `R.string.default_web_client_id` (محمي من R8 shrinkResources).
 * - إخفاء صارم لزر جوجل على الأجهزة الخالية من GMS (`GmsHelper.isGmsAvailable`).
 * - وسم دائم للمستخدم الجديد (`KEY_PENDING_NEW_USER`) يصمد حتى بعد الذهاب لتفعيل رابط البريد والعودة.
 * - المستخدم القديم: يستورد بيانات شركته من Firestore ويتخطى الموقع ومعالج التهيئة والجولة مباشرة للرئيسية.
 * - الضيف: معرّف فريد محلي `guestUid` ومستند وحيد فقط في `guests/{guestUid}`.
 */
public class LoginActivity extends BasicActivity {

    public static final String EXTRA_UPGRADE_FROM_GUEST = "extra_upgrade_from_guest";


    private ActivityLoginBinding binding;
    private AuthViewModel viewModel;
    private PrefsManager prefs;
    private FirebaseAuth firebaseAuth;
    private GoogleSignInClient googleSignInClient;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private boolean isGmsAvailable = false;
    private boolean pendingShowLocationCurrencySheet = false;
    private boolean pendingShowEmailVerifySheet = false;
    @Nullable private String pendingVerifyEmail = null;
    @Nullable private String pendingVerifyName = null;
    private boolean pendingVerifyIsNew = false;
    private boolean upgradeFromGuest = false;
    private String pendingFullName = "";
    private String pendingEmail = "";
    private String pendingProvider = "EMAIL";
    @Nullable private PendingDeviceLimit pendingDeviceLimit = null;

    private static class PendingDeviceLimit {
        final int maxDevices;
        final java.util.List<com.hpp.accountantpro.data.models.ActiveDeviceInfo> activeDevices;
        final String targetDocPath;
        final boolean isMemberDoc;
        final Runnable onSlotFreed;
        final Runnable onCancelled;

        PendingDeviceLimit(int maxDevices,
                           java.util.List<com.hpp.accountantpro.data.models.ActiveDeviceInfo> activeDevices,
                           String targetDocPath,
                           boolean isMemberDoc,
                           Runnable onSlotFreed,
                           Runnable onCancelled) {
            this.maxDevices = maxDevices;
            this.activeDevices = activeDevices;
            this.targetDocPath = targetDocPath;
            this.isMemberDoc = isMemberDoc;
            this.onSlotFreed = onSlotFreed;
            this.onCancelled = onCancelled;
        }
    }

    private boolean canShowFragmentSafely() {
        return !isFinishing() && !isDestroyed() && !getSupportFragmentManager().isStateSaved();
    }

    @Override
    protected void onPostResume() {
        super.onPostResume();
        flushPendingSheets();
    }

    private void flushPendingSheets() {
        if (!canShowFragmentSafely()) return;
        if (pendingShowLocationCurrencySheet) {
            pendingShowLocationCurrencySheet = false;
            handleFirstTimeCurrencyDetection();
            return;
        }
        if (pendingShowEmailVerifySheet && pendingVerifyEmail != null && pendingVerifyName != null) {
            String email = pendingVerifyEmail;
            String name = pendingVerifyName;
            boolean isNew = pendingVerifyIsNew;
            pendingShowEmailVerifySheet = false;
            showEmailVerificationSheet(email, name, isNew);
            return;
        }
        if (pendingDeviceLimit != null) {
            PendingDeviceLimit req = pendingDeviceLimit;
            pendingDeviceLimit = null;
            showDeviceLimitSheet(req.maxDevices, req.activeDevices, req.targetDocPath,
                    req.isMemberDoc, req.onSlotFreed, req.onCancelled);
        }
    }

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
                    detectCurrencyFromLocationAndProceed();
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

        prefs = PrefsManager.getInstance(this);
        if (LocalSessionReset.pending(this)) {
            LocalSessionReset.begin(this,false);
            return;
        }
        if (!SessionManager.getInstance(this).isLoggedIn()) {
            binding.getRoot().setVisibility(View.INVISIBLE);
            View welcome = getLayoutInflater().inflate(R.layout.activity_welcome, findViewById(android.R.id.content), false);
            addContentView(welcome, welcome.getLayoutParams());
            executor.execute(() -> {
                boolean occupied;
                try {
                    occupied=LocalSessionReset.hasLocalRows(AppDatabase.getDatabase(this))
                            || !prefs.getString(PrefsManager.KEY_LAST_SYNC_MEMBER_ID,"").isEmpty()
                            || !prefs.getString(PrefsManager.KEY_LAST_SYNC_COMPANY_ID,"").isEmpty();
                }
                catch (RuntimeException failure) { occupied=true; }
                boolean blocked=occupied;
                runOnUiThread(()->{
                    if (isFinishing() || isDestroyed()) return;
                    if (blocked) { LocalSessionReset.blockOldData(this); return; }
                    ((android.view.ViewGroup) welcome.getParent()).removeView(welcome);
                    binding.getRoot().setVisibility(View.VISIBLE);
                    initializeLogin();
                });
            });
            return;
        }
        initializeLogin();
    }

    private void initializeLogin() {
        boolean hasCompletedSetup = prefs.getBoolean(PrefsManager.KEY_ONBOARDING_DONE, false) || prefs.getBoolean("has_completed_first_setup", false);
        boolean isGuestSession = "GUEST".equalsIgnoreCase(prefs.getString(PrefsManager.KEY_AUTH_TYPE, "GUEST")) && hasCompletedSetup;
        upgradeFromGuest = getIntent().getBooleanExtra(EXTRA_UPGRADE_FROM_GUEST, false) || isGuestSession;
        if (SessionManager.getInstance(this).isLoggedIn()
                && !isGuestSession
                && !upgradeFromGuest
                && !prefs.getBoolean(PrefsManager.KEY_PENDING_CURRENCY_SETUP, false)) {
            goToMain();
            return;
        }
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

        androidx.fragment.app.Fragment existingLoc = getSupportFragmentManager().findFragmentByTag("sheet_location_currency");
        if (existingLoc instanceof LocationCurrencyBottomSheet) {
            ((LocationCurrencyBottomSheet) existingLoc).setOnCurrencyChoiceListener(createLocationCurrencyListener());
        }
        androidx.fragment.app.Fragment existingVerify = getSupportFragmentManager().findFragmentByTag("sheet_email_verification");
        if (existingVerify instanceof EmailVerificationBottomSheet) {
            String vEmail = prefs.getString(PrefsManager.KEY_PENDING_NEW_USER_EMAIL, "");
            String vName = prefs.getString(PrefsManager.KEY_PENDING_NEW_USER_NAME, "");
            boolean vIsNew = prefs.getBoolean(PrefsManager.KEY_PENDING_NEW_USER, true);
            if (!vEmail.isEmpty()) {
                ((EmailVerificationBottomSheet) existingVerify).setVerificationListener(
                        createEmailVerificationListener(vEmail, vName, vIsNew));
            }
        }

        if (SessionManager.getInstance(this).isLoggedIn()
                && prefs.getBoolean(PrefsManager.KEY_PENDING_CURRENCY_SETUP, false)) {
            handleFirstTimeCurrencyDetection();
        } else {
            resumePendingNewUserVerificationIfNeeded();
        }
    }

    /**
     * إذا كان المستخدم الجديد قد خرج لتفعيل رابط البريد في Gmail ثم عاد إلى التطبيق،
     * يستأنف الوسم `KEY_PENDING_NEW_USER` الفحص تلقائياً ويكمل مسار الموقع والتهيئة والجولة.
     */
    private void resumePendingNewUserVerificationIfNeeded() {
        if (firebaseAuth == null) return;
        if (!prefs.getBoolean(PrefsManager.KEY_PENDING_NEW_USER, false)) return;

        FirebaseUser pendingUser = firebaseAuth.getCurrentUser();
        if (pendingUser == null) return;

        String pendingEmail = prefs.getString(PrefsManager.KEY_PENDING_NEW_USER_EMAIL,
                pendingUser.getEmail() != null ? pendingUser.getEmail() : "");
        String pendingName = prefs.getString(PrefsManager.KEY_PENDING_NEW_USER_NAME,
                pendingUser.getDisplayName() != null ? pendingUser.getDisplayName() : "");
        String pendingProvider = prefs.getString(PrefsManager.KEY_PENDING_NEW_USER_PROVIDER, "EMAIL");

        if ("EMAIL".equals(pendingProvider)) {
            setLoading(true, getString(R.string.login_syncing_cloud));
            pendingUser.reload().addOnCompleteListener(task -> {
                if (isFinishing() || isDestroyed()) return;
                setLoading(false, null);
                FirebaseUser refreshed = firebaseAuth.getCurrentUser();
                if (refreshed != null && refreshed.isEmailVerified()) {
                    setLoading(true, getString(R.string.login_syncing_cloud));
                    syncRegisteredUserAndFinish(refreshed, pendingName, pendingEmail, "EMAIL", true);
                } else if (refreshed != null) {
                    showEmailVerificationSheet(pendingEmail, pendingName, true);
                }
            });
        }
    }

    private void checkGoogleServices() {
        isGmsAvailable = GmsHelper.isGmsAvailable(this);

        // إخفاء زر جوجل تماماً على الأجهزة الخالية من GMS والاكتفاء بالبريد والضيف
        binding.tvGmsBadge.setText(isGmsAvailable ? R.string.gms_cloud_ready_badge : R.string.gms_local_only_badge);
        binding.btnGoogleSignIn.setVisibility(isGmsAvailable ? View.VISIBLE : View.GONE);

        if (isGmsAvailable) {
            try {
                // استدعاء مباشر لـ R.string.default_web_client_id لمنع R8 shrinkResources من حذفه في Release
                String webClientId = getString(R.string.default_web_client_id);
                if (!webClientId.trim().isEmpty()) {
                    GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                            .requestIdToken(webClientId)
                            .requestEmail()
                            .requestProfile()
                            .build();
                    googleSignInClient = GoogleSignIn.getClient(this, gso);
                }
            } catch (Throwable ignored) {
                googleSignInClient = null;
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
        if (!GmsHelper.isGmsAvailable(this) || googleSignInClient == null || firebaseAuth == null) {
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
        applyEmployeeIdentifierHint();
        binding.btnEmployeeLogin.setOnClickListener(v -> attemptEmployeeLogin());
    }

    private void applyEmployeeIdentifierHint() {
        binding.etUsername.setInputType(
                android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        android.view.ViewParent parent = binding.etUsername.getParent();
        for (int i = 0; i < 3 && parent != null; i++) {
            if (parent instanceof com.google.android.material.textfield.TextInputLayout) {
                ((com.google.android.material.textfield.TextInputLayout) parent).setHint(getString(R.string.hint_email_or_phone));
                return;
            }
            parent = parent.getParent();
        }
        binding.etUsername.setHint(R.string.hint_email_or_phone);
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
                    if (isFinishing() || isDestroyed()) return;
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

                    if (isAdditionalNew) {
                        markPendingNewUser(name, email, "GOOGLE");
                    }
                    syncRegisteredUserAndFinish(fUser, name, email, "GOOGLE", isAdditionalNew);
                })
                .addOnFailureListener(e -> {
                    setLoading(false, null);
                    Toast.makeText(this, formatAuthError(e), Toast.LENGTH_LONG).show();
                });
    }

    // =========================================================================
    // 2. البريد الإلكتروني (دخول + تسجيل + وسم حساب جديد + تفعيل تلقائي)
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
        EmailAuthBottomSheet form=(EmailAuthBottomSheet)getSupportFragmentManager().findFragmentByTag("sheet_email_auth");
        if (form!=null) form.lockSignIn(true);
        firebaseAuth.signInWithEmailAndPassword(email, pass)
                .addOnSuccessListener(authResult -> {
                    if (isFinishing() || isDestroyed()) return;
                    FirebaseUser fUser = authResult.getUser();
                    if (fUser == null) {
                        setLoading(false, null);
                        return;
                    }
                    String finalName = (fUser.getDisplayName() != null && !fUser.getDisplayName().isEmpty())
                            ? fUser.getDisplayName() : email.split("@")[0];
                    boolean isPendingForThisEmail = prefs.getBoolean(PrefsManager.KEY_PENDING_NEW_USER, false)
                            && email.equalsIgnoreCase(prefs.getString(PrefsManager.KEY_PENDING_NEW_USER_EMAIL, ""));

                    if (!fUser.isEmailVerified()) {
                        closeEmailForm();
                        fUser.sendEmailVerification();
                        setLoading(false, null);
                        showEmailVerificationSheet(email, finalName, isPendingForThisEmail);
                        return;
                    }

                    boolean isAdditionalNew = isPendingForThisEmail
                            || (authResult.getAdditionalUserInfo() != null && authResult.getAdditionalUserInfo().isNewUser());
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
                    if (isFinishing() || isDestroyed()) return;
                    FirebaseUser fUser = authResult.getUser();
                    if (fUser == null) {
                        setLoading(false, null);
                        return;
                    }
                    String finalName = !ownerName.isEmpty() ? ownerName : email.split("@")[0];
                    // حفظ وسم الحساب الجديد فوراً ليبقى محفوظاً حتى لو خرج المستخدم لفتح Gmail وعاد
                    markPendingNewUser(finalName, email, "EMAIL");

                    fUser.updateProfile(new UserProfileChangeRequest.Builder().setDisplayName(finalName).build());
                    fUser.sendEmailVerification()
                            .addOnCompleteListener(verifyTask -> {
                                if (isFinishing() || isDestroyed()) return;
                                setLoading(false, null);
                                showEmailVerificationSheet(email, finalName, true);
                            });
                })
                .addOnFailureListener(e -> {
                    setLoading(false, null);
                    Toast.makeText(this, formatAuthError(e), Toast.LENGTH_LONG).show();
                });
    }

    private void markPendingNewUser(@NonNull String name, @NonNull String email, @NonNull String provider) {
        prefs.saveBoolean(PrefsManager.KEY_PENDING_NEW_USER, true);
        prefs.saveString(PrefsManager.KEY_PENDING_NEW_USER_NAME, name);
        prefs.saveString(PrefsManager.KEY_PENDING_NEW_USER_EMAIL, email);
        prefs.saveString(PrefsManager.KEY_PENDING_NEW_USER_PROVIDER, provider);
    }

    private void clearPendingNewUser() {
        prefs.saveBoolean(PrefsManager.KEY_PENDING_NEW_USER, false);
    }

    private EmailVerificationBottomSheet.VerificationListener createEmailVerificationListener(
            @NonNull String email, @NonNull String ownerName, boolean isNewAccount) {
        return new EmailVerificationBottomSheet.VerificationListener() {
            @Override
            public void onEmailVerified(@NonNull FirebaseUser verifiedUser) {
                pendingShowEmailVerifySheet = false;
                pendingVerifyEmail = null;
                pendingVerifyName = null;
                setLoading(true, getString(R.string.login_syncing_cloud));
                syncRegisteredUserAndFinish(verifiedUser, ownerName, email, "EMAIL", isNewAccount);
            }

            @Override
            public void onVerificationCancelled() {
                pendingShowEmailVerifySheet = false;
                pendingVerifyEmail = null;
                pendingVerifyName = null;
                clearPendingNewUser();
                if (firebaseAuth != null) {
                    firebaseAuth.signOut();
                }
                setLoading(false, null);
            }
        };
    }

    private void showEmailVerificationSheet(@NonNull String email, @NonNull String ownerName, boolean isNewAccount) {
        if (isFinishing() || isDestroyed()) return;
        if (getSupportFragmentManager().findFragmentByTag("sheet_email_verification") != null) {
            return;
        }
        if (!canShowFragmentSafely()) {
            pendingVerifyEmail = email;
            pendingVerifyName = ownerName;
            pendingVerifyIsNew = isNewAccount;
            pendingShowEmailVerifySheet = true;
            return;
        }
        EmailVerificationBottomSheet sheet = EmailVerificationBottomSheet.newInstance(email);
        sheet.setVerificationListener(createEmailVerificationListener(email, ownerName, isNewAccount));
        sheet.show(getSupportFragmentManager(), "sheet_email_verification");
    }

    private void syncRegisteredUserAndFinish(
            @Nullable FirebaseUser fUser,
            @NonNull String fullName,
            @NonNull String email,
            @NonNull String authProvider,
            boolean hintIsNewUser
    ) {
        pendingFullName = fullName;
        pendingEmail = email;
        pendingProvider = authProvider;
        CloudAuthRepository.syncRegisteredUser(
                this,
                fUser,
                fullName,
                email,
                authProvider,
                hintIsNewUser,
                new CloudAuthRepository.UserSyncCallback() {
                    @Override
                    public void onComplete(boolean isNewAccount, boolean syncedWithCloud) {
                        if (!syncedWithCloud && (fUser == null || upgradeFromGuest || !prefs.getBoolean(PrefsManager.KEY_ONBOARDING_DONE,false)
                                || prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID,"").isEmpty()
                                || !fUser.getUid().equals(prefs.getString(PrefsManager.KEY_ACTIVE_MEMBER_ID,"")))) {
                            runOnUiThread(() -> {
                                setLoading(false, null);
                                Toast.makeText(LoginActivity.this, R.string.company_lookup_failed, Toast.LENGTH_LONG).show();
                            });
                            return;
                        }
                        if (upgradeFromGuest) {
                            final String ownerId = prefs.getString(PrefsManager.KEY_CLOUD_UID, "");
                            final String companyId = isNewAccount ? com.hpp.accountantpro.utils.DeviceInfoHelper.getOrCreateCompanyId(LoginActivity.this)
                                    : prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID, "");
                            runOnUiThread(() -> handleGuestUpgradeDecision(isNewAccount, ownerId, companyId));
                        } else {
                            completeOwnerLocalSession(fullName, email, authProvider, isNewAccount);
                        }
                    }

                    @Override
                    public void onDeviceLimitReached(int maxDevices,
                                                     @NonNull java.util.List<com.hpp.accountantpro.data.models.ActiveDeviceInfo> activeDevices,
                                                     @NonNull String targetDocPath,
                                                     boolean isMemberDoc) {
                        runOnUiThread(() -> {
                            setLoading(false, null);
                            showDeviceLimitSheet(maxDevices, activeDevices, targetDocPath, isMemberDoc,
                                    () -> {
                                        setLoading(true, getString(R.string.login_syncing_cloud));
                                        syncRegisteredUserAndFinish(fUser, fullName, email, authProvider, hintIsNewUser);
                                    },
                                    () -> {
                                        if (firebaseAuth != null) firebaseAuth.signOut();
                                    });
                        });
                    }

                    @Override
                    public void onAccountDisabled() {
                        runOnUiThread(() -> {
                            setLoading(false, null);
                            if (firebaseAuth != null) firebaseAuth.signOut();
                            Toast.makeText(LoginActivity.this, R.string.err_account_disabled, Toast.LENGTH_LONG).show();
                        });
                    }
                }
        );
    }

    private void showDeviceLimitSheet(int maxDevices,
                                      @NonNull java.util.List<com.hpp.accountantpro.data.models.ActiveDeviceInfo> activeDevices,
                                      @NonNull String targetDocPath,
                                      boolean isMemberDoc,
                                      @NonNull Runnable onSlotFreed,
                                      @NonNull Runnable onCancelled) {
        if (isFinishing() || isDestroyed()) return;
        if (getSupportFragmentManager().findFragmentByTag("sheet_device_limit") != null) return;
        if (!canShowFragmentSafely()) {
            pendingDeviceLimit = new PendingDeviceLimit(
                    maxDevices, activeDevices, targetDocPath, isMemberDoc, onSlotFreed, onCancelled);
            return;
        }
        DeviceLimitBottomSheet sheet = DeviceLimitBottomSheet.newInstance(maxDevices, activeDevices, targetDocPath, isMemberDoc);
        sheet.setActionListener(new DeviceLimitBottomSheet.OnDeviceLimitActionListener() {
            @Override
            public void onRequestEmployeeDeviceRemoval(String id) { attemptEmployeeLogin(id); }

            @Override
            public void onDeviceSlotFreed() {
                onSlotFreed.run();
            }

            @Override
            public void onCancelled() {
                onCancelled.run();
            }
        });
        sheet.show(getSupportFragmentManager(), "sheet_device_limit");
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
    // 3. المتابعة كضيف (معرّف فريد محلي guestUid + مستند وحيد في guests/{guestUid})
    // =========================================================================
    private void loginAsGuest() {
        setLoading(true, null);
        CloudAuthRepository.syncGuestDevice(this);
        boolean shouldShowOnboarding = !prefs.getBoolean(PrefsManager.KEY_ONBOARDING_DONE, false);
        completeOwnerLocalSession(getString(R.string.guest_owner_name), "admin", "GUEST", shouldShowOnboarding);
    }

    // =========================================================================
    // 4. دخول الموظف بالبريد الإلكتروني أو رقم الهاتف + كلمة المرور (بدون Firebase Auth)
    // =========================================================================
    private void attemptEmployeeLogin() { attemptEmployeeLogin(null); }

    private void attemptEmployeeLogin(String requestRemoval) {
        if (SessionManager.getInstance(this).isLoggedIn()) {
            LocalSessionReset.confirm(this,()->{});
            return;
        }
        final String identifierRaw = binding.etUsername.getText() != null ? binding.etUsername.getText().toString().trim() : "";
        final String password = binding.etPassword.getText() != null ? binding.etPassword.getText().toString().trim() : "";

        if (identifierRaw.isEmpty()) {
            binding.etUsername.setError(getString(R.string.hint_email_or_phone));
            binding.etUsername.requestFocus();
            return;
        }
        boolean validEmail = EmployeeAuthHelper.isEmailIdentifier(identifierRaw) && EmployeeAuthHelper.isValidEmail(identifierRaw);
        boolean validPhone = !EmployeeAuthHelper.isEmailIdentifier(identifierRaw) && EmployeeAuthHelper.isValidPhone(identifierRaw);
        if (!validEmail && !validPhone) {
            binding.etUsername.setError(getString(
                    EmployeeAuthHelper.isEmailIdentifier(identifierRaw)
                            ? R.string.err_valid_email_required
                            : R.string.err_valid_phone_required));
            binding.etUsername.requestFocus();
            return;
        }
        if (password.isEmpty()) {
            binding.etPassword.setError(getString(R.string.err_required));
            binding.etPassword.requestFocus();
            return;
        }

        if (requestRemoval==null && !isNetworkAvailable()) {
            attemptOfflineEmployeeLogin(identifierRaw, password, true);
            return;
        }

        setLoading(true, getString(R.string.msg_employee_checking_cloud));
        CloudEmployeeRepository.authenticateEmployee(this, identifierRaw, password, requestRemoval, new CloudEmployeeRepository.EmployeeLoginCallback() {
            @Override
            public void onSuccess(@NonNull User employee, @NonNull String companyId, int maxDevices) {
                runOnUiThread(() -> completeEmployeeSession(employee, companyId, maxDevices));
            }

            @Override
            public void onRemovalRequested(){
                runOnUiThread(()->{
                    setLoading(false,null);
                    Toast.makeText(LoginActivity.this,R.string.device87_pending,Toast.LENGTH_LONG).show();
                });
            }

            @Override
            public void onDeviceLimitReached(int maxDevices,
                                             @NonNull java.util.List<com.hpp.accountantpro.data.models.ActiveDeviceInfo> activeDevices,
                                             @NonNull String targetDocPath) {
                runOnUiThread(() -> {
                    setLoading(false, null);
                    showDeviceLimitSheet(maxDevices, activeDevices, targetDocPath, true,
                            () -> attemptEmployeeLogin(),
                            () -> {});
                });
            }

            @Override
            public void onAccountDisabled() {
                runOnUiThread(() -> {
                    setLoading(false, null);
                    Toast.makeText(LoginActivity.this, R.string.err_account_disabled, Toast.LENGTH_LONG).show();
                });
            }

            @Override
            public void onInvalidCredentials() {
                runOnUiThread(() -> {
                    setLoading(false, null);
                    Toast.makeText(LoginActivity.this, R.string.err_invalid_credentials, Toast.LENGTH_LONG).show();
                });
            }

            @Override
            public void onNotFoundInCloud() {
                if(requestRemoval!=null) onInvalidCredentials();
                else attemptOfflineEmployeeLogin(identifierRaw, password, false);
            }

            @Override
            public void onCloudError(@NonNull String stage) {
                runOnUiThread(() -> {
                    setLoading(false, null);
                    Toast.makeText(LoginActivity.this, getString(R.string.err_employee_cloud_auth, stage), Toast.LENGTH_LONG).show();
                });
            }

            @Override
            public void onNetworkError(@Nullable String errorMessage) {
                if(requestRemoval!=null) {
                    runOnUiThread(()->{
                        setLoading(false,null);
                        Toast.makeText(LoginActivity.this,R.string.device87_error,Toast.LENGTH_LONG).show();
                    });
                } else attemptOfflineEmployeeLogin(identifierRaw, password, true);
            }
        });
    }

    private void attemptOfflineEmployeeLogin(@NonNull String identifierRaw,
                                             @NonNull String password,
                                             boolean showOfflineHintOnMiss) {
        executor.execute(() -> {
            String passwordHash = SecurityHelper.hashPassword(password);
            String normalized = EmployeeAuthHelper.isEmailIdentifier(identifierRaw)
                    ? EmployeeAuthHelper.normalizeEmail(identifierRaw)
                    : EmployeeAuthHelper.normalizePhone(identifierRaw);

            UserDao dao = AppDatabase.getDatabase(this).userDao();
            User user = dao.loginByIdentifierSync(normalized, passwordHash);
            if (user == null && !normalized.equals(identifierRaw)) {
                user = dao.loginByIdentifierSync(identifierRaw, passwordHash);
            }

            final User matched = user;
            runOnUiThread(() -> {
                if (matched != null) {
                    if (!matched.isActive) {
                        setLoading(false, null);
                        Toast.makeText(LoginActivity.this, R.string.err_account_disabled, Toast.LENGTH_LONG).show();
                        return;
                    }
                    String existingComp = prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID, "");
                    completeEmployeeSession(matched, existingComp, Math.max(1, matched.maxDevices));
                } else {
                    setLoading(false, null);
                    Toast.makeText(LoginActivity.this,
                            showOfflineHintOnMiss ? R.string.err_employee_login_offline_not_found : R.string.err_invalid_credentials,
                            Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void completeEmployeeSession(@NonNull User employee, @Nullable String companyId, int maxDevices) {
        prefs.saveString(PrefsManager.KEY_AUTH_TYPE, "EMPLOYEE");
        if (companyId != null && !companyId.trim().isEmpty()) {
            prefs.saveString(PrefsManager.KEY_ACTIVE_COMPANY_ID, companyId.trim());
        }
        prefs.saveString(PrefsManager.KEY_ACTIVE_MEMBER_ID, employee.id);
        prefs.saveInt(PrefsManager.KEY_MAX_DEVICES, Math.max(1, maxDevices));
        if (employee.email != null && !employee.email.trim().isEmpty()) {
            prefs.saveString(PrefsManager.KEY_AUTH_EMAIL, employee.email);
        }
        prefs.saveBoolean(PrefsManager.KEY_ONBOARDING_DONE, true);
        prefs.saveBoolean(PrefsManager.KEY_TOUR_DONE, true);
        prefs.saveBoolean(PrefsManager.KEY_PENDING_NEW_USER, false);
        prefs.saveBoolean(PrefsManager.KEY_PENDING_CURRENCY_SETUP, false);

        final String newComp = (companyId != null) ? companyId.trim() : "";
        final String prevComp = prefs.getString(PrefsManager.KEY_LAST_SYNC_COMPANY_ID, "");
        final String prevMem = prefs.getString(PrefsManager.KEY_LAST_SYNC_MEMBER_ID, "");
        executor.execute(() -> {
            boolean compChanged = !prevComp.isEmpty() && !newComp.isEmpty() && !prevComp.equals(newComp);
            boolean memChanged = !prevMem.isEmpty() && !prevMem.equals(employee.id);
            AppDatabase roomDb = AppDatabase.getDatabase(this);
            if (compChanged || memChanged) {
                runOnUiThread(()->LocalSessionReset.blockOldData(this));
                return;
            }
            roomDb.userDao().mergeMember(employee);
            if (roomDb.accountDao().getCount() == 0) {
                com.hpp.accountantpro.sync.SyncScopeHelper.resetAllSyncState(prefs);
            }
            prefs.saveString(PrefsManager.KEY_LAST_SYNC_COMPANY_ID, newComp);
            prefs.saveString(PrefsManager.KEY_LAST_SYNC_MEMBER_ID, employee.id);
            SessionManager.getInstance(this).loginUser(employee);
            com.hpp.accountantpro.utils.UsageLimitGuard.refreshEmployeeCountsFromCloud(this);
            com.hpp.accountantpro.sync.SyncManager.triggerSyncNow(this);
            runOnUiThread(() -> {
                setLoading(false, null);
                goToMain();
            });
        });
    }

    // =========================================================================
    // إنشاء / ربط جلسة المالك المحلية ثم توجيه الجديد للتهيئة والقديم للرئيسية مباشرة
    // =========================================================================

    /**
     * يعالج قرار ترقية الضيف بعد نجاح المصادقة.
     * - حساب جديد + بيانات موجودة: حوار قرار (حذف/احتفاظ)
     * - حساب قديم + بيانات موجودة: تنبيه ثم تفريغ
     */
    private void completeOwnerLocalSessionUpgrade(String newOwnerId, String newCompanyId) {
        if (newCompanyId != null && !newCompanyId.trim().isEmpty()) {
            prefs.saveString(PrefsManager.KEY_ACTIVE_COMPANY_ID, newCompanyId.trim());
        }
        completeOwnerLocalSession(pendingFullName, pendingEmail, pendingProvider, prefs.getBoolean(PrefsManager.KEY_PENDING_NEW_USER, false));
    }
    private void handleGuestUpgradeDecision(boolean isNewAccount, String newOwnerId, String newCompanyId) {
        closeEmailForm();
        // Even a guest without sales may have local drawers and accounts.
        if (isNewAccount) {
            // حساب جديد + بيانات موجودة: عرض حوار القرار
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.guest_upgrade_new_account_title)
                .setMessage(R.string.guest_upgrade_new_account_msg)
                .setCancelable(false)
                .setPositiveButton(R.string.guest_upgrade_keep_data, (d, w) -> {
                    setLoading(true, getString(R.string.msg_migrating_guest_data));
                    com.hpp.accountantpro.data.cloud.CloudAuthRepository.migrateGuestDataToOfficialOwner(
                        this, newOwnerId, newCompanyId);
                    Toast.makeText(this, R.string.msg_guest_data_migrated, Toast.LENGTH_LONG).show();
                    completeOwnerLocalSessionUpgrade(newOwnerId, newCompanyId);
                })
                .setNegativeButton(R.string.guest_upgrade_delete_data, (d, w) -> {
                    setLoading(true, getString(R.string.msg_guest_data_cleared));
                    replaceGuestCompany(true);
                })
                .show();
        } else {
            // حساب قديم + بيانات موجودة: تنبيه ثم تفريغ
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.guest_upgrade_old_account_title)
                .setMessage(R.string.guest_upgrade_old_account_msg)
                .setCancelable(false)
                .setPositiveButton(R.string.continue_label, (d, w) -> {
                    setLoading(true, getString(R.string.msg_guest_data_cleared));
                    replaceGuestCompany(false);
                })
                .show();
        }
    }


    private void replaceGuestCompany(boolean create) {
        executor.execute(() -> {
            CloudAuthRepository.clearGuestDataAndPrepareSync(this);
            completeOwnerLocalSession(pendingFullName, pendingEmail, pendingProvider, create);
        });
    }

    private void completeOwnerLocalSession(String fullName, String emailOrUsername, String authType, boolean showSetupWizard) {
        executor.execute(() -> {
            AppDatabase db = AppDatabase.getDatabase(this);
            UserDao userDao = db.userDao();
            final User[] resolvedOwner = new User[1];
            final String cloudUid = prefs.getString(PrefsManager.KEY_CLOUD_UID, "");
            final boolean isRegistered = !"GUEST".equals(authType);
            final long now = System.currentTimeMillis();

            db.runInTransaction(() -> {
                java.util.List<User> existingAdmins = userDao.getAllSuperAdminsSync();
                User owner = null;
                if (existingAdmins != null && !existingAdmins.isEmpty()) {
                    // تفضيل الحساب المطابق لمعرّف السحابة أو البريد، وإلا أول حساب مدير
                    for (User candidate : existingAdmins) {
                        if (isRegistered && !cloudUid.isEmpty() && cloudUid.equals(candidate.id)) {
                            owner = candidate;
                            break;
                        }
                        if (isRegistered && candidate.email != null && candidate.email.equalsIgnoreCase(emailOrUsername)) {
                            owner = candidate;
                            break;
                        }
                    }
                    if (owner == null) {
                        owner = existingAdmins.get(0);
                    }
                }

                if (owner == null) {
                    owner = new User();
                    if (isRegistered && !cloudUid.isEmpty()) {
                        owner.id = cloudUid;
                    }
                    owner.fullName = fullName;
                    owner.username = emailOrUsername;
                    owner.email = isRegistered ? emailOrUsername : null;
                    owner.passwordHash = SecurityHelper.hashPassword("123456");
                    owner.isSuperAdmin = true;
                    owner.employeeCode = EmployeeCodeHelper.DEFAULT_OWNER_CODE;
                    owner.isActive = true;
                    owner.isDeleted = false;
                    owner.maxDevices = Math.max(1, prefs.getInt(PrefsManager.KEY_MAX_DEVICES, 1));
                    owner.roleTitle = getString(R.string.system_admin);
                    grantFullOwnerPermissions(owner);
                    userDao.upsert(owner);
                } else {
                    owner.fullName = fullName;
                    if (isRegistered) {
                        owner.username = emailOrUsername;
                        owner.email = emailOrUsername;
                    } else if (owner.username == null || owner.username.trim().isEmpty()) {
                        owner.username = emailOrUsername;
                    }
                    owner.isSuperAdmin = true;
                    owner.employeeCode = EmployeeCodeHelper.DEFAULT_OWNER_CODE;
                    owner.isActive = true;
                    owner.isDeleted = false;
                    owner.maxDevices = Math.max(1, prefs.getInt(PrefsManager.KEY_MAX_DEVICES, Math.max(1, owner.maxDevices)));
                    owner.roleTitle = getString(R.string.system_admin);
                    grantFullOwnerPermissions(owner);
                    owner.updatedAt = now;
                    userDao.update(owner);
                }

                // إزالة أي حسابات مدير/admin مكررة سابقة بشكل آمن
                if (existingAdmins != null && existingAdmins.size() > 1) {
                    for (User dup : existingAdmins) {
                        if (dup != null && dup.id != null && !dup.id.equals(owner.id)) {
                            userDao.softDeleteUserSync(dup.id, now);
                        }
                    }
                }

                resolvedOwner[0] = owner;
            });

            prefs.saveString(PrefsManager.KEY_AUTH_TYPE, authType);
            if (isRegistered) {
                prefs.saveString(PrefsManager.KEY_AUTH_EMAIL, emailOrUsername);
            }
            String activeComp = prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID, "");
            String prevComp = prefs.getString(PrefsManager.KEY_LAST_SYNC_COMPANY_ID, "");
            String prevMem = prefs.getString(PrefsManager.KEY_LAST_SYNC_MEMBER_ID, "");
            boolean compChanged = !prevComp.isEmpty() && !activeComp.isEmpty() && !prevComp.equals(activeComp);
            boolean memChanged = !prevMem.isEmpty() && resolvedOwner[0] != null && !prevMem.equals(resolvedOwner[0].id);
            if (isRegistered && (compChanged || memChanged || db.accountDao().getCount() == 0)) {
                com.hpp.accountantpro.sync.SyncScopeHelper.resetAllSyncState(prefs);
            }
            if (isRegistered) {
                prefs.saveString(PrefsManager.KEY_LAST_SYNC_COMPANY_ID, activeComp);
                if (resolvedOwner[0] != null) {
                    prefs.saveString(PrefsManager.KEY_LAST_SYNC_MEMBER_ID, resolvedOwner[0].id);
                }
            }
            prefs.saveBoolean(PrefsManager.KEY_PENDING_CURRENCY_SETUP, showSetupWizard);
            SessionManager.getInstance(this).loginUser(resolvedOwner[0]);
            if (isRegistered && !showSetupWizard) {
                com.hpp.accountantpro.utils.UsageLimitGuard.refreshEmployeeCountsFromCloud(this);
                com.hpp.accountantpro.sync.SyncManager.triggerSyncNow(this);
            }

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                setLoading(false, null);
                closeEmailForm();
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

    private LocationCurrencyBottomSheet.OnCurrencyChoiceListener createLocationCurrencyListener() {
        return new LocationCurrencyBottomSheet.OnCurrencyChoiceListener() {
            @Override
            public void onEnableLocation() {
                requestLocationForCurrency();
            }

            @Override
            public void onUseLocalCurrency() {
                applyLocalCurrencyAndProceed();
            }
        };
    }

    private void handleFirstTimeCurrencyDetection() {
        if (isFinishing() || isDestroyed()) return;
        if (getSupportFragmentManager().findFragmentByTag("sheet_location_currency") != null) return;
        if (!canShowFragmentSafely()) {
            pendingShowLocationCurrencySheet = true;
            return;
        }
        LocationCurrencyBottomSheet sheet = LocationCurrencyBottomSheet.newInstance();
        sheet.setOnCurrencyChoiceListener(createLocationCurrencyListener());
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

        final Context appCtx = getApplicationContext();
        CountryCurrencyResolver.detectCountryCurrencyAsync(appCtx, spec -> executor.execute(() -> {
            CountryCurrencyResolver.saveCurrencyPreferences(appCtx, spec);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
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
            CountryCurrencyResolver.saveCurrencyPreferences(this, localSpec);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                setLoading(false, null);
                Toast.makeText(this, getString(R.string.msg_local_currency_set), Toast.LENGTH_SHORT).show();
                proceedAfterCurrencySetup();
            });
        });
    }

    private void proceedAfterCurrencySetup() {
        if (prefs != null) {
            prefs.saveBoolean(PrefsManager.KEY_PENDING_CURRENCY_SETUP, false);
        }
        if (isFinishing() || isDestroyed()) return;
        Intent intent = new Intent(this, MainActivity.class);
        intent.putExtra(MainActivity.EXTRA_SHOW_ONBOARDING, true);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void closeEmailForm() {
        androidx.fragment.app.Fragment form=getSupportFragmentManager().findFragmentByTag("sheet_email_auth");
        if (form instanceof EmailAuthBottomSheet) ((EmailAuthBottomSheet)form).dismissAllowingStateLoss();
    }

    private void setLoading(boolean loading, @Nullable String statusMessage) {
        if (binding == null || isFinishing() || isDestroyed()) return;
        if (!loading) {
            androidx.fragment.app.Fragment form=getSupportFragmentManager().findFragmentByTag("sheet_email_auth");
            if (form instanceof EmailAuthBottomSheet) ((EmailAuthBottomSheet)form).lockSignIn(false);
        }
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
        if (isFinishing() || isDestroyed()) return;
        Intent intent = new Intent(this, MainActivity.class);
        startActivity(intent);
        finish();
    }

    // [AUTO-FIX P0]: مسح بيانات الجلسة المحلية عند تسجيل الخروج لمنع تسريب بيانات الشركات
    private void clearLocalSessionData(android.content.Context context) {
        try {
            android.content.SharedPreferences prefs = android.preference.PreferenceManager.getDefaultSharedPreferences(context);
            prefs.edit()
                .remove("KEY_ACTIVE_COMPANY_ID")
                .remove("KEY_SYNC_CURSOR_MS")
                .remove("KEY_LAST_BEACON_SIG")
                .remove("user_session")
                .apply();
            android.util.Log.i("SECURITY_FIX", "Local session data cleared on logout");
        } catch (Exception e) {
            android.util.Log.e("SECURITY_FIX", "Error clearing session data", e);
        }
    }
}
