package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.BiometricAvailability
import com.example.auth.BiometricLockHelper
import com.example.auth.authStateFlow
import com.example.auth.configureAppCheck
import com.example.auth.onEmailPasswordAuthClicked
import com.example.auth.onPasswordResetClicked
import com.example.auth.performSignOut
import com.example.data.local.RupeeLedgerDatabase
import com.example.data.model.LedgerTransaction
import com.example.data.model.ThemeMode
import com.example.data.repository.AppPreferences
import com.example.data.repository.AppPreferencesRepository
import com.example.data.repository.LedgerRepository
import com.example.data.repository.LocalLedgerRepository
import com.example.data.repository.PinVerifyOutcome
import com.example.data.util.AccountStatementPdfManager
import com.example.data.util.AccountStatementReportData
import com.example.data.util.AppIconManager
import com.example.data.util.BudgetAlertLevel
import com.example.data.util.BudgetAlertNotifier
import com.example.data.util.BudgetEnforcementEngine
import com.example.data.util.CurrencyFormatter
import com.example.data.util.DriveAuthOutcome
import com.example.data.util.GoogleDriveBackupManager
import com.example.data.util.KhataStatementPdfManager
import com.example.data.util.KhataStatementReportData
import com.example.data.util.ReceiptStorage
import com.example.data.util.YearMonthKey
import com.example.security.CloudVaultCipher
import com.example.security.DeviceKeystoreCipher
import com.example.ui.components.BottomBannerAdBar
import com.example.ui.components.TapFeedbackContainer
import com.example.ui.screens.AccountsScreen
import com.example.ui.screens.BitgurukulWelcomeAuthScreen
import com.example.ui.screens.E2eePassphraseUnlockScreen
import com.example.ui.screens.KhataBookScreen
import com.example.ui.screens.MoreScreen
import com.example.ui.screens.PinLockScreen
import com.example.ui.screens.PinMode
import com.example.ui.screens.RecurringScheduleScreen
import com.example.ui.screens.SearchFilterScreen
import com.example.ui.screens.SecurityLockoutScreen
import com.example.ui.screens.StatsScreen
import com.example.ui.screens.TransactionEntryScreen
import com.example.ui.screens.TransactionsScreen
import com.example.ui.theme.AppFontCatalog
import com.example.ui.theme.AppThemeCatalog
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.RupeeLedgerTheme
import com.example.viewmodel.LedgerDataState
import com.example.viewmodel.LedgerViewModel
import com.example.viewmodel.MainTab
import com.example.viewmodel.StatsPeriod
import com.example.viewmodel.TransactionSubTab
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : FragmentActivity() {
    private var openBudgetsTrigger by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureAppCheck(this, intent)
        if (intent?.getBooleanExtra(BudgetAlertNotifier.EXTRA_OPEN_BUDGET_ALERTS, false) == true) {
            intent?.removeExtra(BudgetAlertNotifier.EXTRA_OPEN_BUDGET_ALERTS)
            openBudgetsTrigger++
        }
        setContent {
            RupeeLedgerApp(openBudgetsTrigger = openBudgetsTrigger)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(BudgetAlertNotifier.EXTRA_OPEN_BUDGET_ALERTS, false)) {
            intent.removeExtra(BudgetAlertNotifier.EXTRA_OPEN_BUDGET_ALERTS)
            openBudgetsTrigger++
        }
    }
}

@Composable
fun RupeeLedgerApp(openBudgetsTrigger: Int = 0) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefsRepo = remember(context) { AppPreferencesRepository(context.applicationContext) }
    val loadedPreferences by prefsRepo.preferencesFlow.collectAsStateWithLifecycle(initialValue = null)
    val preferences = loadedPreferences ?: AppPreferences()

    // Keep global CurrencyFormatter synced with user's selected Main & Sub Currency (defaults to India ₹ INR)
    CurrencyFormatter.applyCurrencySettings(
        mainCurrencyPref = preferences.mainCurrency,
        subCurrencyPref = preferences.subCurrency
    )

    var isAppUnlocked by remember { mutableStateOf(false) }
    var suppressNextRelock by remember { mutableStateOf(false) }
    var isConnectingAuth by remember { mutableStateOf(false) }
    var welcomeAuthError by remember { mutableStateOf<String?>(null) }
    var welcomeAuthInfo by remember { mutableStateOf<String?>(null) }
    var isVerifyingLockout by remember { mutableStateOf(false) }
    var lockoutError by remember { mutableStateOf<String?>(null) }

    val appScope = rememberCoroutineScope()
    val credentialManagerLazy = remember(context) { lazy { CredentialManager.create(context) } }

    val authStateFlow = remember { Firebase.auth.authStateFlow() }
    val currentUser by authStateFlow
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    val pinLockActive = preferences.pinEnabled && preferences.hasPinConfigured
    val anyLockEnabled = pinLockActive || preferences.fingerprintEnabled
    val latestAnyLockEnabled by rememberUpdatedState(anyLockEnabled)
    val latestIsUnlocked by rememberUpdatedState(isAppUnlocked)
    val latestSuppressRelock by rememberUpdatedState(suppressNextRelock)

    // Dynamically keep FLAG_SECURE aligned with user's Screenshot & Screen-Record Shield setting
    LaunchedEffect(preferences.screenshotProtectionEnabled) {
        val window = BiometricLockHelper.findFragmentActivity(context)?.window ?: return@LaunchedEffect
        if (preferences.screenshotProtectionEnabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    // Automatically re-lock when app moves to background (Home / App Switcher),
    // skipping configuration changes and temporary in-app system dialogs (Camera, Picker, Sign-In, SAF).
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    val activity = BiometricLockHelper.findFragmentActivity(context)
                    val isConfigChange = activity?.isChangingConfigurations == true
                    if (!isConfigChange && !latestSuppressRelock && latestAnyLockEnabled && latestIsUnlocked) {
                        DeviceKeystoreCipher.clearMemoryCache()
                        isAppUnlocked = false
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    suppressNextRelock = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val activeAccountEmail = currentUser?.email?.takeIf { it.isNotBlank() }
        ?: preferences.registeredBackupEmail

    RupeeLedgerTheme(
        themeId = preferences.appThemeId,
        themeMode = preferences.themeMode,
        fontId = preferences.appFontId
    ) {
        TapFeedbackContainer(
            soundEnabled = preferences.clickSoundEnabled,
            animationEnabled = preferences.clickAnimationEnabled,
            soundStyleId = preferences.clickSoundStyleId,
            animationStyleId = preferences.clickAnimationStyleId
        ) {
            if (loadedPreferences == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                )
            } else if (preferences.securityLockedOut) {
                val expectedEmail = preferences.lockedAccountEmail
                    .ifBlank { activeAccountEmail }
                SecurityLockoutScreen(
                    expectedEmail = expectedEmail,
                    isVerifying = isVerifyingLockout,
                    errorMessage = lockoutError,
                    onReauthenticateWithEmail = { email, password ->
                        if (expectedEmail.isNotBlank() && !email.trim().equals(expectedEmail, ignoreCase = true)) {
                            lockoutError = "Please sign in with $expectedEmail to unlock your account."
                            return@SecurityLockoutScreen
                        }
                        suppressNextRelock = true
                        isVerifyingLockout = true
                        lockoutError = null
                        onEmailPasswordAuthClicked(
                            emailRaw = email,
                            passwordRaw = password,
                            isCreateAccount = false,
                            scope = appScope,
                            onAuthSuccess = {
                                val signedInEmail = Firebase.auth.currentUser?.email.orEmpty()
                                val matches = expectedEmail.isBlank() ||
                                    signedInEmail.equals(expectedEmail, ignoreCase = true)
                                if (matches) {
                                    appScope.launch {
                                        prefsRepo.unlockAfterEmailReauth(clearPin = false)
                                        isAppUnlocked = true
                                        isVerifyingLockout = false
                                        lockoutError = null
                                    }
                                } else {
                                    isVerifyingLockout = false
                                    lockoutError = "Please sign in with $expectedEmail to unlock your account."
                                }
                            },
                            onAuthError = { err ->
                                isVerifyingLockout = false
                                lockoutError = err
                            }
                        )
                    }
                )
            } else if (currentUser == null) {
                // First-open unified screen: Bitgurukul + Website & YouTube (top),
                // RupeeLedger Logo & Name (middle), and direct Email & Password login/signup (bottom).
                BitgurukulWelcomeAuthScreen(
                    appLogoId = preferences.appLogoId,
                    isConnecting = isConnectingAuth,
                    errorMessage = welcomeAuthError,
                    infoMessage = welcomeAuthInfo,
                    onContinueWithEmail = { email, password, isCreateAccount ->
                        suppressNextRelock = true
                        isConnectingAuth = true
                        welcomeAuthError = null
                        welcomeAuthInfo = null
                        onEmailPasswordAuthClicked(
                            emailRaw = email,
                            passwordRaw = password,
                            isCreateAccount = isCreateAccount,
                            scope = appScope,
                            onAuthSuccess = {
                                isConnectingAuth = false
                                val signedEmail = Firebase.auth.currentUser?.email.orEmpty().ifBlank { email.trim() }
                                appScope.launch {
                                    prefsRepo.updatePreferences {
                                        it.copy(
                                            registeredBackupEmail = signedEmail.ifBlank { it.registeredBackupEmail },
                                            googleAutoBackupEnabled = true,
                                            hasSeenBrandSplash = true
                                        )
                                    }
                                }
                            },
                            onAuthError = { err ->
                                isConnectingAuth = false
                                welcomeAuthError = err
                            }
                        )
                    },
                    onForgotPassword = { email ->
                        welcomeAuthError = null
                        welcomeAuthInfo = null
                        onPasswordResetClicked(
                            emailRaw = email,
                            scope = appScope,
                            onResetSent = { msg -> welcomeAuthInfo = msg },
                            onResetError = { err -> welcomeAuthError = err }
                        )
                    }
                )
            } else if (anyLockEnabled && !isAppUnlocked) {
                PinLockScreen(
                    mode = PinMode.UNLOCK,
                    pinEnabled = pinLockActive,
                    fingerprintEnabled = preferences.fingerprintEnabled,
                    onVerifyPin = { pin ->
                        prefsRepo.verifyPinAndTrackAttempt(
                            pin = pin,
                            accountEmail = activeAccountEmail
                        )
                    },
                    onBiometricFailedAttempt = {
                        prefsRepo.recordFailedBiometricAttempt(
                            accountEmail = activeAccountEmail,
                            forceLockout = false
                        )
                    },
                    onBiometricHardwareLockout = {
                        prefsRepo.recordFailedBiometricAttempt(
                            accountEmail = activeAccountEmail,
                            forceLockout = true
                        )
                    },
                    onBiometricSucceeded = {
                        prefsRepo.resetSecurityAttempts()
                    },
                    onSetupComplete = {},
                    onUnlocked = { isAppUnlocked = true }
                )
            } else {
                // Key shell by signed-in user UID so each email session gets clean isolated state
                key(currentUser?.uid) {
                    LedgerAppShell(
                        preferences = preferences,
                        prefsRepo = prefsRepo,
                        openBudgetsTrigger = openBudgetsTrigger,
                        onPinConfigured = { isAppUnlocked = true },
                        onLockAppNow = { isAppUnlocked = false },
                        onSuppressNextRelock = { suppressNextRelock = true }
                    )
                }
            }
        }
    }
}

@Composable
private fun LedgerAppShell(
    preferences: AppPreferences,
    prefsRepo: AppPreferencesRepository,
    openBudgetsTrigger: Int = 0,
    onPinConfigured: () -> Unit,
    onLockAppNow: () -> Unit,
    onSuppressNextRelock: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val credentialManagerLazy = remember(context) { lazy { CredentialManager.create(context) } }

    // Firebase Auth state (remembered flow so recompositions never churn AuthStateListeners)
    val authStateFlow = remember { Firebase.auth.authStateFlow() }
    val currentUser by authStateFlow
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    val viewModel: LedgerViewModel = viewModel(
        key = "ledger_vm_${currentUser?.uid ?: "anon"}",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val localDb = RupeeLedgerDatabase.getInstance(app)
                val cloudRepo = runCatching {
                    val databaseId = app.getString(R.string.firestore_database_id).trim()
                    val firestore = if (databaseId.isEmpty() || databaseId == "(default)") {
                        FirebaseFirestore.getInstance()
                    } else {
                        FirebaseFirestore.getInstance(databaseId)
                    }
                    LedgerRepository(firestore)
                }.getOrNull()
                LedgerViewModel(
                    localRepository = LocalLedgerRepository(localDb),
                    cloudRepository = cloudRepo,
                    prefsRepository = prefsRepo,
                    appContext = app.applicationContext
                )
            }
        }
    )

    val dataState by viewModel.dataState.collectAsStateWithLifecycle()
    val selectedMonth by viewModel.selectedMonth.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val selectedSubTab by viewModel.selectedSubTab.collectAsStateWithLifecycle()
    val selectedCalendarDay by viewModel.selectedCalendarDay.collectAsStateWithLifecycle()
    val statsType by viewModel.statsType.collectAsStateWithLifecycle()
    val statsPeriod by viewModel.statsPeriod.collectAsStateWithLifecycle()
    val searchFilter by viewModel.searchFilter.collectAsStateWithLifecycle()
    val vaultPassphraseRequired by viewModel.vaultPassphraseRequired.collectAsStateWithLifecycle()
    val vaultPassphraseError by viewModel.vaultPassphraseError.collectAsStateWithLifecycle()
    val isUnlockingVault by viewModel.isUnlockingVault.collectAsStateWithLifecycle()
    val isInitialCloudSyncing by viewModel.isInitialCloudSyncing.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    var appliedStartScreen by remember { mutableStateOf(false) }
    LaunchedEffect(preferences.startScreen) {
        if (!appliedStartScreen) {
            val sub = when (preferences.startScreen) {
                "Calendar" -> TransactionSubTab.CALENDAR
                "Monthly" -> TransactionSubTab.MONTHLY
                "Summary" -> TransactionSubTab.SUMMARY
                else -> TransactionSubTab.DAILY
            }
            viewModel.selectSubTab(sub)
            appliedStartScreen = true
        }
    }

    // Modal overlay states
    var showEntrySheet by remember { mutableStateOf(false) }
    var editingTransaction by remember { mutableStateOf<LedgerTransaction?>(null) }
    var entryInitialDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var entryInitialAccountId by remember { mutableStateOf<String?>(null) }
    var inspectingAccountStatement by remember { mutableStateOf(false) }
    var showSearchScreen by remember { mutableStateOf(false) }
    var showRecurringScreen by remember { mutableStateOf(false) }
    var showKhataScreen by remember { mutableStateOf(false) }
    var showPinSetup by remember { mutableStateOf(false) }
    var accountsInitialSection by remember { mutableIntStateOf(0) }
    var showBookmarksQuickDialog by remember { mutableStateOf(false) }
    var photoCountTrigger by remember { mutableIntStateOf(0) }

    var notificationsGranted by remember {
        mutableStateOf(BudgetAlertNotifier.hasNotificationPermission(context))
    }
    var hasPromptedNotificationPermission by remember { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsGranted = granted || BudgetAlertNotifier.hasNotificationPermission(context)
        if (granted) {
            BudgetAlertNotifier.ensureChannel(context)
            viewModel.postNotice("Budget 80%+ system notifications enabled")
        } else {
            viewModel.postNotice("In-app 80%+ budget warnings remain active")
        }
    }
    val requestBudgetNotificationPermissionIfNeeded: (Boolean) -> Unit = { explicitUserClick ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !BudgetAlertNotifier.hasNotificationPermission(context) &&
            (explicitUserClick || !hasPromptedNotificationPermission)
        ) {
            hasPromptedNotificationPermission = true
            onSuppressNextRelock()
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            notificationsGranted = BudgetAlertNotifier.hasNotificationPermission(context)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.budgetAlertPermissionSignal.collect {
            requestBudgetNotificationPermissionIfNeeded(false)
        }
    }

    LaunchedEffect(openBudgetsTrigger) {
        if (openBudgetsTrigger > 0) {
            accountsInitialSection = 1
            viewModel.selectTab(MainTab.ACCOUNTS)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationsGranted = BudgetAlertNotifier.hasNotificationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val effectiveRegisteredEmail = currentUser?.email?.takeIf { it.isNotBlank() }
        ?: preferences.registeredBackupEmail.takeIf { it.isNotBlank() }

    // Keep displayed E2EE key fingerprint in sync with current account & passphrase mode
    var activeKeyFingerprint by remember { mutableStateOf(preferences.e2eeKeyFingerprint) }
    LaunchedEffect(currentUser?.uid, effectiveRegisteredEmail, preferences.e2eeCustomPassphraseEnabled) {
        val uid = currentUser?.uid
        val email = effectiveRegisteredEmail.orEmpty()
        if (!uid.isNullOrBlank()) {
            val customPass = prefsRepo.getDecryptedVaultPassphrase()
            val fp = withContext(Dispatchers.Default) {
                CloudVaultCipher.computeKeyFingerprint(uid, email, customPass)
            }
            activeKeyFingerprint = fp
            if (fp != preferences.e2eeKeyFingerprint) {
                prefsRepo.updateKeyFingerprint(fp)
            }
        }
    }

    // Authoritative login & startup cloud restore for the signed-in email account
    LaunchedEffect(currentUser?.uid) {
        val uid = currentUser?.uid ?: return@LaunchedEffect
        val email = currentUser?.email?.takeIf { it.isNotBlank() }
            ?: preferences.registeredBackupEmail
        val customPass = prefsRepo.getDecryptedVaultPassphrase()
        viewModel.performInitialEmailLoginSync(
            userId = uid,
            email = email,
            customPassphrase = customPass
        )
    }

    // Flush any pending cloud changes immediately when the app goes to background
    DisposableEffect(lifecycleOwner, currentUser?.uid) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && currentUser?.uid != null) {
                scope.launch {
                    viewModel.flushBackupNow(forceEvenIfNotPending = false)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // SAF Launchers (Zero Storage Permissions!)
    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val csv = viewModel.generateCsvString()
                if (csv != null) {
                    val ok = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(csv.toByteArray(Charsets.UTF_8))
                            }
                        }.isSuccess
                    }
                    viewModel.postNotice(if (ok) "Exported Excel / CSV spreadsheet successfully" else "Failed to write CSV file")
                }
            }
        }
    }

    val importCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    }.getOrNull()
                }
                if (raw != null) {
                    viewModel.importExcelCsv(raw)
                } else {
                    viewModel.postNotice("Could not read selected CSV / Excel file")
                }
            }
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val customPass = prefsRepo.getDecryptedVaultPassphrase()
                val encryptedJson = viewModel.generateEncryptedJsonBackupString(
                    userId = currentUser?.uid,
                    email = effectiveRegisteredEmail,
                    customPassphrase = customPass
                )
                if (encryptedJson != null) {
                    val ok = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(encryptedJson.toByteArray(Charsets.UTF_8))
                            }
                        }.isSuccess
                    }
                    viewModel.postNotice(if (ok) "AES-256 encrypted backup file saved on device" else "Failed to save backup file")
                }
            }
        }
    }

    val exportFormattedJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val formattedJson = viewModel.generateFormattedJsonLedgerString()
                if (formattedJson != null) {
                    val ok = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(formattedJson.toByteArray(Charsets.UTF_8))
                            }
                        }.isSuccess
                    }
                    viewModel.postNotice(if (ok) "Formatted JSON ledger saved on device" else "Failed to write JSON file")
                }
            }
        }
    }

    val restoreJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    }.getOrNull()
                }
                if (raw != null) {
                    val customPass = prefsRepo.getDecryptedVaultPassphrase()
                    viewModel.importJsonBackup(
                        rawJson = raw,
                        userId = currentUser?.uid,
                        email = effectiveRegisteredEmail,
                        customPassphrase = customPass
                    )
                } else {
                    viewModel.postNotice("Could not read selected backup file")
                }
            }
        }
    }

    val exportPhotosZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                ReceiptStorage.exportReceiptPhotosZip(context, uri)
                    .onSuccess { count ->
                        viewModel.postNotice(
                            if (count > 0) "Exported $count receipt photo(s) as ZIP"
                            else "Created empty ZIP (no receipt photos attached yet)"
                        )
                    }
                    .onFailure { err ->
                        viewModel.postNotice(err.message ?: "Failed to export photo archive")
                    }
            }
        }
    }

    val importPhotosZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                ReceiptStorage.importReceiptPhotosZip(context, uri)
                    .onSuccess { count ->
                        photoCountTrigger++
                        viewModel.postNotice(
                            if (count > 0) "Imported $count receipt photo(s)"
                            else "No valid photo files found in selected ZIP"
                        )
                    }
                    .onFailure { err ->
                        viewModel.postNotice(err.message ?: "Failed to import photo archive")
                    }
            }
        }
    }

    var pendingStatementPdfData by remember { mutableStateOf<AccountStatementReportData?>(null) }
    val exportStatementPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val reportData = pendingStatementPdfData
        pendingStatementPdfData = null
        if (uri != null && reportData != null) {
            scope.launch {
                AccountStatementPdfManager.writeStatementPdfToUri(context, uri, reportData)
                    .onSuccess { entryCount ->
                        viewModel.postNotice("Statement PDF downloaded (${reportData.account.name}, $entryCount entries)")
                    }
                    .onFailure { err ->
                        viewModel.postNotice(err.message ?: "Failed to save statement PDF")
                    }
            }
        }
    }

    var pendingKhataPdfData by remember { mutableStateOf<KhataStatementReportData?>(null) }
    val exportKhataPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val reportData = pendingKhataPdfData
        pendingKhataPdfData = null
        if (uri != null && reportData != null) {
            scope.launch {
                KhataStatementPdfManager.writePartyStatementPdfToUri(context, uri, reportData)
                    .onSuccess { entryCount ->
                        viewModel.postNotice("Khata PDF downloaded (${reportData.party.name}, $entryCount entries)")
                    }
                    .onFailure { err ->
                        viewModel.postNotice(err.message ?: "Failed to save Khata PDF")
                    }
            }
        }
    }

    val exportKhataCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val csv = viewModel.generateKhataCsvString()
                if (csv != null) {
                    val ok = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(csv.toByteArray(Charsets.UTF_8))
                            }
                        }.isSuccess
                    }
                    viewModel.postNotice(if (ok) "Exported Khata Book CSV successfully" else "Failed to write Khata CSV")
                }
            }
        }
    }

    var pendingDriveOperation by remember { mutableStateOf<String?>(null) }
    val executeDriveBackup: (String) -> Unit = { accessToken ->
        scope.launch {
            viewModel.postNotice("Uploading backup to Google Drive...")
            val json = viewModel.generateFormattedJsonLedgerString()
            if (json.isNullOrBlank()) {
                viewModel.postNotice("Nothing to back up yet")
                return@launch
            }
            GoogleDriveBackupManager.uploadBackupJson(accessToken, json)
                .onSuccess { res ->
                    val verb = if (res.updatedExisting) "Updated" else "Saved"
                    viewModel.postNotice("$verb ${res.fileName} in your Google Drive")
                }
                .onFailure { err ->
                    viewModel.postNotice(err.message ?: "Google Drive backup failed")
                }
        }
    }
    val executeDriveRestore: (String) -> Unit = { accessToken ->
        scope.launch {
            viewModel.postNotice("Downloading backup from Google Drive...")
            GoogleDriveBackupManager.downloadLatestBackupJson(accessToken)
                .onSuccess { res ->
                    viewModel.importJsonBackup(res.jsonContent)
                }
                .onFailure { err ->
                    viewModel.postNotice(err.message ?: "Google Drive restore failed")
                }
        }
    }
    val driveAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val op = pendingDriveOperation
        pendingDriveOperation = null
        if (op == null) return@rememberLauncherForActivityResult
        GoogleDriveBackupManager.extractAccessTokenFromIntent(context, activityResult.data)
            .onSuccess { token ->
                if (op == "BACKUP") executeDriveBackup(token) else executeDriveRestore(token)
            }
            .onFailure {
                viewModel.postNotice("Google Drive permission was cancelled or unavailable")
            }
    }
    val startGoogleDriveAction: (String) -> Unit = { op ->
        val activity = BiometricLockHelper.findFragmentActivity(context)
        if (activity == null) {
            viewModel.postNotice("Unable to open Google Drive authorization")
        } else {
            scope.launch {
                when (val outcome = GoogleDriveBackupManager.authorizeDrive(activity)) {
                    is DriveAuthOutcome.Token -> {
                        if (op == "BACKUP") executeDriveBackup(outcome.accessToken)
                        else executeDriveRestore(outcome.accessToken)
                    }
                    is DriveAuthOutcome.NeedsResolution -> {
                        pendingDriveOperation = op
                        onSuppressNextRelock()
                        driveAuthLauncher.launch(
                            IntentSenderRequest.Builder(outcome.pendingIntent.intentSender).build()
                        )
                    }
                    is DriveAuthOutcome.Error -> {
                        viewModel.postNotice(outcome.message)
                    }
                }
            }
        }
    }

    val ready = dataState as? LedgerDataState.Ready
    val activeBudgetAlerts = remember(ready?.budgets, ready?.transactions, selectedMonth) {
        if (ready == null) emptyList()
        else BudgetEnforcementEngine.evaluateMonthlyBudgetAlerts(
            month = selectedMonth,
            budgets = ready.budgets,
            transactions = ready.transactions
        )
    }

    // Zero-Knowledge Cloud Vault Passphrase Unlock prompt (new device restoring passphrase-protected vault)
    if (vaultPassphraseRequired && currentUser != null) {
        E2eePassphraseUnlockScreen(
            accountEmail = effectiveRegisteredEmail ?: currentUser?.email.orEmpty(),
            isUnlocking = isUnlockingVault,
            errorMessage = vaultPassphraseError,
            onSubmitPassphrase = { entered ->
                val uid = currentUser?.uid ?: return@E2eePassphraseUnlockScreen
                val email = effectiveRegisteredEmail ?: currentUser?.email.orEmpty()
                viewModel.unlockCloudVaultWithPassphrase(
                    userId = uid,
                    email = email,
                    passphrase = entered,
                    onUnlocked = { verifiedPassphrase ->
                        scope.launch {
                            val fp = withContext(Dispatchers.Default) {
                                CloudVaultCipher.computeKeyFingerprint(uid, email, verifiedPassphrase)
                            }
                            prefsRepo.saveCustomVaultPassphrase(verifiedPassphrase, fp)
                            activeKeyFingerprint = fp
                        }
                    }
                )
            },
            onContinueFreshWithoutRestore = {
                viewModel.dismissVaultPassphrasePrompt()
            }
        )
        return
    }

    // Full-screen modals
    if (showPinSetup) {
        PinLockScreen(
            mode = PinMode.SETUP,
            pinEnabled = true,
            fingerprintEnabled = false,
            onVerifyPin = { PinVerifyOutcome.WRONG_PIN },
            onSetupComplete = { pin ->
                // Mark session unlocked BEFORE saving PIN so DataStore emission never kicks back to lock screen
                onPinConfigured()
                prefsRepo.setPin(pin)
                showPinSetup = false
                viewModel.postNotice("4-digit passcode lock enabled")
            },
            onUnlocked = {},
            onCancelSetup = { showPinSetup = false }
        )
        return
    }

    if (showEntrySheet && ready != null) {
        TransactionEntryScreen(
            existing = editingTransaction,
            initialDateMillis = entryInitialDateMillis,
            initialAccountId = entryInitialAccountId,
            accounts = ready.accounts,
            categories = ready.categories,
            bookmarkedTransactions = ready.transactions.filter { it.bookmarked },
            onDismiss = {
                showEntrySheet = false
                editingTransaction = null
                entryInitialAccountId = null
            },
            onSave = { draft, createRecurring ->
                viewModel.saveTransaction(
                    original = editingTransaction,
                    draft = draft,
                    createRecurringSchedule = createRecurring,
                    onDone = {
                        photoCountTrigger++
                        showEntrySheet = false
                        editingTransaction = null
                        entryInitialAccountId = null
                    }
                )
            },
            onDelete = editingTransaction?.let { tx ->
                {
                    viewModel.deleteTransaction(tx) {
                        showEntrySheet = false
                        editingTransaction = null
                        entryInitialAccountId = null
                    }
                }
            },
            onSaveCategory = { cat -> viewModel.saveCategory(cat) },
            onDeleteCategory = { id -> viewModel.deleteCategory(id) },
            subcategoryEnabled = preferences.subcategoryEnabled,
            initialInputOrder = preferences.inputOrder,
            calcBarDefaultOn = preferences.calcBarDefaultOn,
            savedTags = preferences.savedTags,
            budgets = ready.budgets,
            allTransactions = ready.transactions
        )
        return
    }

    if (showSearchScreen && ready != null) {
        SearchFilterScreen(
            initialFilter = searchFilter,
            accounts = ready.accounts,
            categories = ready.categories,
            transactions = ready.transactions,
            onUpdateFilter = viewModel::updateSearchFilter,
            onDismiss = { showSearchScreen = false },
            onTransactionClick = { tx ->
                showSearchScreen = false
                editingTransaction = tx
                entryInitialDateMillis = tx.occurredAtMillis
                showEntrySheet = true
            }
        )
        return
    }

    if (showRecurringScreen && ready != null) {
        RecurringScheduleScreen(
            recurring = ready.recurring,
            accounts = ready.accounts,
            categories = ready.categories,
            onBack = { showRecurringScreen = false },
            onSaveRecurring = { rule -> viewModel.saveRecurring(rule) },
            onToggleActive = viewModel::toggleRecurringActive,
            onPostNow = viewModel::postRecurringNow,
            onDelete = viewModel::deleteRecurring
        )
        return
    }

    if (showKhataScreen && ready != null) {
        KhataBookScreen(
            parties = ready.khataParties,
            entries = ready.khataEntries,
            accounts = ready.accounts,
            onBack = { showKhataScreen = false },
            onSaveParty = { party, openingPaise, openingType, onDone ->
                viewModel.saveKhataParty(party, openingPaise, openingType, onDone)
            },
            onDeleteParty = { party, onDone ->
                viewModel.deleteKhataParty(party, onDone)
            },
            onSaveEntry = { entry, syncAccountId, partyName, onDone ->
                viewModel.saveKhataEntry(entry, syncAccountId, partyName, onDone)
            },
            onDeleteEntry = { entry, onDone ->
                viewModel.deleteKhataEntry(entry, onDone)
            },
            onMarkReminded = viewModel::markKhataPartyReminded,
            onExportPartyPdf = { reportData ->
                onSuppressNextRelock()
                pendingKhataPdfData = reportData
                exportKhataPdfLauncher.launch(KhataStatementPdfManager.suggestedPartyFileName(reportData.party))
            },
            onPrintPartyPdf = { reportData ->
                onSuppressNextRelock()
                KhataStatementPdfManager.printPartyStatement(context, reportData)
                    .onFailure { err ->
                        viewModel.postNotice(err.message ?: "Unable to open Khata print preview")
                    }
            },
            onExportAllKhataCsv = {
                onSuppressNextRelock()
                val stamp = YearMonthKey.current().keyString()
                exportKhataCsvLauncher.launch("RupeeLedger_Khata_$stamp.csv")
            },
            onSuppressNextRelock = onSuppressNextRelock
        )
        return
    }

    val navItems = listOf(
        Triple(MainTab.TRANSACTIONS, stringResource(R.string.tab_transactions), Icons.Rounded.ReceiptLong to Icons.Outlined.ReceiptLong),
        Triple(MainTab.STATS, stringResource(R.string.tab_stats), Icons.Rounded.PieChart to Icons.Outlined.PieChart),
        Triple(MainTab.ACCOUNTS, stringResource(R.string.tab_accounts), Icons.Rounded.AccountBalanceWallet to Icons.Outlined.AccountBalanceWallet),
        Triple(MainTab.MORE, stringResource(R.string.tab_more), Icons.Rounded.MoreHoriz to Icons.Outlined.MoreHoriz)
    )

    val ledgerColors = LocalLedgerColors.current

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    Column {
                        if (ready != null) {
                            BottomBannerAdBar()
                        }
                        HorizontalDivider(thickness = 0.75.dp, color = ledgerColors.cardBorder)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
                            navItems.forEach { (tab, label, icons) ->
                                val selected = selectedTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        if (tab == MainTab.ACCOUNTS) accountsInitialSection = 0
                                        viewModel.selectTab(tab)
                                    },
                                    icon = {
                                        if (tab == MainTab.ACCOUNTS && activeBudgetAlerts.isNotEmpty()) {
                                            val dotColor = if (activeBudgetAlerts.any { it.level != BudgetAlertLevel.WARNING_80 }) {
                                                ledgerColors.expense
                                            } else {
                                                ledgerColors.warning
                                            }
                                            BadgedBox(
                                                badge = {
                                                    Badge(containerColor = dotColor)
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = if (selected) icons.first else icons.second,
                                                    contentDescription = label
                                                )
                                            }
                                        } else {
                                            Icon(
                                                imageVector = if (selected) icons.first else icons.second,
                                                contentDescription = label
                                            )
                                        }
                                    },
                                    label = { Text(label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            },
            floatingActionButton = {
                if (ready != null && (selectedTab == MainTab.TRANSACTIONS || (selectedTab == MainTab.ACCOUNTS && !inspectingAccountStatement))) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ExtendedFloatingActionButton(
                            onClick = { showKhataScreen = true },
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.MenuBook,
                                    contentDescription = stringResource(R.string.action_open_khata)
                                )
                            },
                            text = {
                                Text(
                                    text = "Khata",
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.testTag("fab_open_khatabook")
                        )
                        FloatingActionButton(
                            onClick = {
                                editingTransaction = null
                                entryInitialAccountId = null
                                entryInitialDateMillis = System.currentTimeMillis()
                                showEntrySheet = true
                            },
                            shape = CircleShape,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_add_transaction")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.action_add_transaction)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        navItems.forEach { (tab, label, icons) ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (tab == MainTab.ACCOUNTS) accountsInitialSection = 0
                                    viewModel.selectTab(tab)
                                },
                                icon = {
                                    if (tab == MainTab.ACCOUNTS && activeBudgetAlerts.isNotEmpty()) {
                                        val dotColor = if (activeBudgetAlerts.any { it.level != BudgetAlertLevel.WARNING_80 }) {
                                            ledgerColors.expense
                                        } else {
                                            ledgerColors.warning
                                        }
                                        BadgedBox(
                                            badge = {
                                                Badge(containerColor = dotColor)
                                            }
                                        ) {
                                            Icon(
                                                imageVector = if (selected) icons.first else icons.second,
                                                contentDescription = label
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selected) icons.first else icons.second,
                                            contentDescription = label
                                        )
                                    }
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when {
                        isInitialCloudSyncing -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.padding(24.dp)
                                ) {
                                    CircularProgressIndicator()
                                    Text(
                                        text = "Loading saved entries for ${effectiveRegisteredEmail ?: "your account"}...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        dataState is LedgerDataState.Loading -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                        dataState is LedgerDataState.Error -> {
                            val errState = dataState as LedgerDataState.Error
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = errState.message,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                        dataState is LedgerDataState.Ready -> {
                            val state = dataState as LedgerDataState.Ready
                            when (selectedTab) {
                                MainTab.TRANSACTIONS -> TransactionsScreen(
                                    selectedMonth = selectedMonth,
                                    selectedSubTab = selectedSubTab,
                                    selectedCalendarDay = selectedCalendarDay,
                                    accounts = state.accounts,
                                    categories = state.categories,
                                    transactions = state.transactions,
                                    budgets = state.budgets,
                                    recurring = state.recurring,
                                    hasActiveFilter = searchFilter.isActive,
                                    onPreviousMonth = viewModel::previousMonth,
                                    onNextMonth = viewModel::nextMonth,
                                    onSelectMonth = viewModel::selectMonth,
                                    onSelectSubTab = viewModel::selectSubTab,
                                    onSelectCalendarDay = viewModel::selectCalendarDay,
                                    onOpenSearch = { showSearchScreen = true },
                                    onOpenBookmarks = { showBookmarksQuickDialog = true },
                                    onOpenRecurring = { showRecurringScreen = true },
                                    onTransactionClick = { tx ->
                                        editingTransaction = tx
                                        entryInitialDateMillis = tx.occurredAtMillis
                                        showEntrySheet = true
                                    },
                                    onAddForDate = { millis ->
                                        editingTransaction = null
                                        entryInitialDateMillis = millis
                                        showEntrySheet = true
                                    },
                                    onPostRecurringNow = viewModel::postRecurringNow,
                                    onDeleteTransaction = { tx -> viewModel.deleteTransaction(tx) },
                                    onOpenAccountsTab = {
                                        accountsInitialSection = 0
                                        viewModel.selectTab(MainTab.ACCOUNTS)
                                    },
                                    onOpenBudgets = {
                                        accountsInitialSection = 1
                                        viewModel.selectTab(MainTab.ACCOUNTS)
                                    },
                                    notificationsPermissionGranted = notificationsGranted || !preferences.budgetWarningNotificationsEnabled,
                                    onRequestNotificationPermission = {
                                        requestBudgetNotificationPermissionIfNeeded(true)
                                    }
                                )

                                MainTab.STATS -> StatsScreen(
                                    selectedMonth = selectedMonth,
                                    statsType = statsType,
                                    statsPeriod = statsPeriod,
                                    accounts = state.accounts,
                                    categories = state.categories,
                                    transactions = state.transactions,
                                    budgets = state.budgets,
                                    onPreviousPeriod = {
                                        if (statsPeriod == StatsPeriod.ANNUAL) {
                                            viewModel.selectMonth(selectedMonth.year - 1, selectedMonth.month)
                                        } else {
                                            viewModel.previousMonth()
                                        }
                                    },
                                    onNextPeriod = {
                                        if (statsPeriod == StatsPeriod.ANNUAL) {
                                            viewModel.selectMonth(selectedMonth.year + 1, selectedMonth.month)
                                        } else {
                                            viewModel.nextMonth()
                                        }
                                    },
                                    onSelectStatsType = viewModel::setStatsType,
                                    onSelectStatsPeriod = viewModel::setStatsPeriod,
                                    onTransactionClick = { tx ->
                                        editingTransaction = tx
                                        entryInitialAccountId = null
                                        entryInitialDateMillis = tx.occurredAtMillis
                                        showEntrySheet = true
                                    }
                                )

                                MainTab.ACCOUNTS -> AccountsScreen(
                                    selectedMonth = selectedMonth,
                                    accounts = state.accounts,
                                    categories = state.categories,
                                    transactions = state.transactions,
                                    budgets = state.budgets,
                                    initialSubSection = accountsInitialSection,
                                    onSaveAccount = { acc -> viewModel.saveAccount(acc) },
                                    onDeleteAccount = { id ->
                                        state.accounts.firstOrNull { it.id == id }?.let { acc ->
                                            scope.launch { prefsRepo.archiveDeletedAccount(acc) }
                                        }
                                        viewModel.deleteAccount(id)
                                    },
                                    onToggleAccountHidden = viewModel::toggleAccountHidden,
                                    onReorderAccounts = viewModel::reorderAccounts,
                                    onSaveBudget = { b -> viewModel.saveBudget(b) },
                                    onDeleteBudget = { id -> viewModel.deleteBudget(id) },
                                    onAddTransactionForAccount = { accId ->
                                        editingTransaction = null
                                        entryInitialAccountId = accId
                                        entryInitialDateMillis = System.currentTimeMillis()
                                        showEntrySheet = true
                                    },
                                    onInspectingAccountChanged = { inspecting ->
                                        inspectingAccountStatement = inspecting
                                    },
                                    onTransactionClick = { tx ->
                                        editingTransaction = tx
                                        entryInitialAccountId = null
                                        entryInitialDateMillis = tx.occurredAtMillis
                                        showEntrySheet = true
                                    },
                                    onDownloadStatementPdf = { reportData ->
                                        onSuppressNextRelock()
                                        pendingStatementPdfData = reportData
                                        val fileName = AccountStatementPdfManager.suggestedFileName(
                                            account = reportData.account,
                                            fromDateMillis = reportData.fromDateMillis,
                                            toDateMillis = reportData.toDateMillis
                                        )
                                        exportStatementPdfLauncher.launch(fileName)
                                    },
                                    onPrintStatement = { reportData ->
                                        onSuppressNextRelock()
                                        AccountStatementPdfManager.printStatement(context, reportData)
                                            .onFailure { err ->
                                                viewModel.postNotice(err.message ?: "Unable to open print preview")
                                            }
                                    },
                                    onRecalculateBalances = viewModel::recalculateAccountBalances,
                                    onSaveCategory = { cat -> viewModel.saveCategory(cat) },
                                    onExportCsv = {
                                        onSuppressNextRelock()
                                        val stamp = YearMonthKey.current().keyString()
                                        exportCsvLauncher.launch("RupeeLedger_$stamp.csv")
                                    },
                                    onImportCsv = {
                                        onSuppressNextRelock()
                                        importCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
                                    },
                                    onExportJson = {
                                        onSuppressNextRelock()
                                        val stamp = YearMonthKey.current().keyString()
                                        exportFormattedJsonLauncher.launch("RupeeLedger_Ledger_$stamp.json")
                                    },
                                    onImportJson = {
                                        onSuppressNextRelock()
                                        restoreJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                    }
                                )

                                MainTab.MORE -> {
                                    val receiptCount = remember(photoCountTrigger, state.transactions.size) {
                                        ReceiptStorage.countReceiptPhotos(context)
                                    }
                                    MoreScreen(
                                        connectedGoogleEmail = currentUser?.email,
                                        receiptPhotoCount = receiptCount,
                                        preferences = preferences,
                                        accounts = state.accounts,
                                        categories = state.categories,
                                        recurring = state.recurring,
                                        bookmarks = state.transactions.filter { it.bookmarked },
                                        onUpdatePreferences = { transform ->
                                            scope.launch {
                                                prefsRepo.updatePreferences(transform)
                                                viewModel.scheduleAutoCloudBackup()
                                            }
                                        },
                                        onOpenBudgets = {
                                            accountsInitialSection = 1
                                            viewModel.selectTab(MainTab.ACCOUNTS)
                                        },
                                        onSaveAccount = { acc -> viewModel.saveAccount(acc) },
                                        onDeleteAccount = { acc ->
                                            scope.launch { prefsRepo.archiveDeletedAccount(acc) }
                                            viewModel.deleteAccount(acc.id)
                                        },
                                        onToggleAccountHidden = viewModel::toggleAccountHidden,
                                        onRestoreDeletedAccount = { record ->
                                            viewModel.saveAccount(record.toAccount())
                                            scope.launch { prefsRepo.removeDeletedAccountRecord(record.id) }
                                            viewModel.postNotice("Restored account \"${record.name}\"")
                                        },
                                        onClearDeletedAccount = { recordId ->
                                            scope.launch { prefsRepo.removeDeletedAccountRecord(recordId) }
                                        },
                                        onSaveCategory = { cat -> viewModel.saveCategory(cat) },
                                        onDeleteCategory = { id -> viewModel.deleteCategory(id) },
                                        onSaveRecurring = { rule -> viewModel.saveRecurring(rule) },
                                        onToggleRecurringActive = viewModel::toggleRecurringActive,
                                        onPostRecurringNow = viewModel::postRecurringNow,
                                        onDeleteRecurring = viewModel::deleteRecurring,
                                        onUseBookmark = { bm ->
                                            editingTransaction = null
                                            entryInitialDateMillis = System.currentTimeMillis()
                                            viewModel.saveTransaction(
                                                original = null,
                                                draft = bm.copy(
                                                    id = "",
                                                    occurredAtMillis = System.currentTimeMillis(),
                                                    bookmarked = false
                                                ),
                                                createRecurringSchedule = false
                                            )
                                        },
                                        onRemoveBookmark = viewModel::toggleBookmark,
                                        onConnectGoogleForBackup = {
                                            val uid = currentUser?.uid
                                            if (uid != null) {
                                                scope.launch {
                                                    val customPass = prefsRepo.getDecryptedVaultPassphrase()
                                                    viewModel.performInitialEmailLoginSync(
                                                        userId = uid,
                                                        email = effectiveRegisteredEmail.orEmpty(),
                                                        customPassphrase = customPass
                                                    )
                                                }
                                            }
                                        },
                                        onRegisterBackupEmail = { email ->
                                            scope.launch {
                                                prefsRepo.updatePreferences {
                                                    it.copy(
                                                        registeredBackupEmail = email,
                                                        googleAutoBackupEnabled = true,
                                                        lastCloudBackupMillis = System.currentTimeMillis()
                                                    )
                                                }
                                                viewModel.generateJsonBackupString()?.let { json ->
                                                    ReceiptStorage.saveLocalAutoBackupSnapshot(context, json)
                                                }
                                                viewModel.postNotice("Auto backup registered for $email")
                                            }
                                        },
                                        onClearRegisteredEmail = {
                                            scope.launch {
                                                prefsRepo.updatePreferences {
                                                    it.copy(
                                                        registeredBackupEmail = "",
                                                        googleAutoBackupEnabled = false
                                                    )
                                                }
                                                viewModel.postNotice("Registered backup email removed")
                                            }
                                        },
                                        onToggleGoogleAutoBackup = { enabled ->
                                            scope.launch {
                                                prefsRepo.updatePreferences { it.copy(googleAutoBackupEnabled = enabled) }
                                                if (enabled) viewModel.scheduleAutoCloudBackup()
                                            }
                                        },
                                        onBackupToCloudNow = {
                                            val uid = currentUser?.uid
                                            if (uid != null) {
                                                scope.launch {
                                                    val customPass = prefsRepo.getDecryptedVaultPassphrase()
                                                    viewModel.backupToGoogleCloud(
                                                        userId = uid,
                                                        email = effectiveRegisteredEmail.orEmpty(),
                                                        customPassphrase = customPass,
                                                        silent = false
                                                    )
                                                }
                                            }
                                        },
                                        onRestoreFromCloudNow = {
                                            val uid = currentUser?.uid
                                            if (uid != null) {
                                                scope.launch {
                                                    val customPass = prefsRepo.getDecryptedVaultPassphrase()
                                                    viewModel.restoreFromGoogleCloud(
                                                        userId = uid,
                                                        email = effectiveRegisteredEmail.orEmpty(),
                                                        customPassphrase = customPass
                                                    )
                                                }
                                            }
                                        },
                                        onBackupToGoogleDrive = { startGoogleDriveAction("BACKUP") },
                                        onRestoreFromGoogleDrive = { startGoogleDriveAction("RESTORE") },
                                        onDisconnectGoogleAccount = {
                                            viewModel.prepareForSignOut {
                                                performSignOut(credentialManagerLazy.value, scope) {
                                                    viewModel.postNotice("Signed out cleanly. Your email backup stays safe in cloud.")
                                                }
                                            }
                                        },
                                        onExportBackupToEmail = {
                                            scope.launch {
                                                val customPass = prefsRepo.getDecryptedVaultPassphrase()
                                                val encryptedJson = viewModel.generateEncryptedJsonBackupString(
                                                    userId = currentUser?.uid,
                                                    email = effectiveRegisteredEmail,
                                                    customPassphrase = customPass
                                                )
                                                if (encryptedJson != null) {
                                                    val stamp = YearMonthKey.current().keyString()
                                                    val fileUri = ReceiptStorage.createTempEmailBackupUri(
                                                        context = context,
                                                        jsonContent = encryptedJson,
                                                        fileName = "RupeeLedger_E2EE_Backup_$stamp.json"
                                                    )
                                                    if (fileUri != null) {
                                                        val emailIntent = Intent(Intent.ACTION_SEND).apply {
                                                            type = "application/json"
                                                            if (!effectiveRegisteredEmail.isNullOrBlank()) {
                                                                putExtra(Intent.EXTRA_EMAIL, arrayOf(effectiveRegisteredEmail))
                                                            }
                                                            putExtra(Intent.EXTRA_SUBJECT, "RupeeLedger Encrypted Backup ($stamp)")
                                                            putExtra(Intent.EXTRA_TEXT, "Attached is your AES-256-GCM end-to-end encrypted RupeeLedger backup file. Only your account can decrypt it.")
                                                            putExtra(Intent.EXTRA_STREAM, fileUri)
                                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                        }
                                                        onSuppressNextRelock()
                                                        context.startActivity(Intent.createChooser(emailIntent, "Export encrypted backup to e-mail"))
                                                    } else {
                                                        viewModel.postNotice("Unable to prepare encrypted backup attachment")
                                                    }
                                                }
                                            }
                                        },
                                        onExportCsv = {
                                            onSuppressNextRelock()
                                            val stamp = YearMonthKey.current().keyString()
                                            exportCsvLauncher.launch("RupeeLedger_$stamp.csv")
                                        },
                                        onImportCsv = {
                                            onSuppressNextRelock()
                                            importCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
                                        },
                                        onExportJsonBackup = {
                                            onSuppressNextRelock()
                                            val stamp = YearMonthKey.current().keyString()
                                            exportJsonLauncher.launch("RupeeLedger_Backup_$stamp.json")
                                        },
                                        onExportFormattedJson = {
                                            onSuppressNextRelock()
                                            val stamp = YearMonthKey.current().keyString()
                                            exportFormattedJsonLauncher.launch("RupeeLedger_Ledger_$stamp.json")
                                        },
                                        onRestoreJsonBackup = {
                                            onSuppressNextRelock()
                                            restoreJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                        },
                                        onExportPhotoFiles = {
                                            onSuppressNextRelock()
                                            val stamp = YearMonthKey.current().keyString()
                                            exportPhotosZipLauncher.launch("RupeeLedger_Photos_$stamp.zip")
                                        },
                                        onImportPhotoFiles = {
                                            onSuppressNextRelock()
                                            importPhotosZipLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                                        },
                                        onCompleteReset = {
                                            viewModel.completeReset {
                                                scope.launch {
                                                    ReceiptStorage.clearAllReceipts(context)
                                                    prefsRepo.updatePreferences { it.copy(deletedAccounts = emptyList()) }
                                                    photoCountTrigger++
                                                }
                                            }
                                        },
                                        onResetContentsOnly = {
                                            viewModel.resetContentsOnly()
                                        },
                                        onSetThemeMode = { mode ->
                                            scope.launch {
                                                val mappedThemeId = when (mode) {
                                                    ThemeMode.DARK -> AppThemeCatalog.resolveThemeForMode(
                                                        themeId = preferences.appThemeId,
                                                        wantDark = true
                                                    ).id
                                                    ThemeMode.LIGHT -> AppThemeCatalog.resolveThemeForMode(
                                                        themeId = preferences.appThemeId,
                                                        wantDark = false
                                                    ).id
                                                    ThemeMode.SYSTEM -> preferences.appThemeId
                                                }
                                                prefsRepo.updatePreferences {
                                                    it.copy(
                                                        themeMode = mode,
                                                        appThemeId = mappedThemeId
                                                    )
                                                }
                                            }
                                        },
                                        onSelectFont = { fontId ->
                                            val chosen = AppFontCatalog.resolveOption(fontId)
                                            scope.launch {
                                                prefsRepo.updatePreferences { it.copy(appFontId = chosen.id) }
                                            }
                                            viewModel.postNotice("Font applied: ${chosen.displayName}")
                                        },
                                        onSelectTheme = { themeId ->
                                            val preset = AppThemeCatalog.resolveTheme(themeId)
                                            scope.launch {
                                                prefsRepo.updatePreferences {
                                                    it.copy(
                                                        appThemeId = preset.id,
                                                        themeMode = if (preset.isDark) ThemeMode.DARK else ThemeMode.LIGHT
                                                    )
                                                }
                                            }
                                            viewModel.postNotice("Theme applied: ${preset.name}")
                                        },
                                        onSelectLogo = { logoId ->
                                            val chosen = AppIconManager.resolveLogo(logoId)
                                            scope.launch {
                                                prefsRepo.updatePreferences { it.copy(appLogoId = chosen.id) }
                                            }
                                            AppIconManager.applyLauncherLogo(context, chosen.id)
                                                .onSuccess {
                                                    viewModel.postNotice("App logo changed to ${chosen.name}. Home screen icon will refresh shortly.")
                                                }
                                                .onFailure {
                                                    viewModel.postNotice("App logo updated to ${chosen.name}")
                                                }
                                        },
                                        onRequestSetupPin = { showPinSetup = true },
                                        onDisablePin = {
                                            scope.launch {
                                                prefsRepo.disablePin()
                                                viewModel.postNotice("Passcode lock disabled")
                                            }
                                        },
                                        onToggleFingerprint = { enable ->
                                            if (!enable) {
                                                scope.launch {
                                                    prefsRepo.setFingerprintEnabled(false)
                                                    viewModel.postNotice("Fingerprint lock disabled")
                                                }
                                            } else {
                                                when (BiometricLockHelper.checkAvailability(context)) {
                                                    BiometricAvailability.NONE_ENROLLED -> {
                                                        viewModel.postNotice("Please add a fingerprint in your phone Settings first")
                                                    }
                                                    BiometricAvailability.UNAVAILABLE -> {
                                                        viewModel.postNotice("Fingerprint sensor is not available on this device")
                                                    }
                                                    BiometricAvailability.AVAILABLE -> {
                                                        val activity = BiometricLockHelper.findFragmentActivity(context)
                                                        if (activity == null) {
                                                            viewModel.postNotice("Unable to open fingerprint prompt right now")
                                                        } else {
                                                            onSuppressNextRelock()
                                                            BiometricLockHelper.showFingerprintPrompt(
                                                                activity = activity,
                                                                title = "Enable Fingerprint Lock",
                                                                subtitle = "Verify your fingerprint to turn on Fingerprint Lock",
                                                                negativeButtonText = "Cancel",
                                                                onSucceeded = {
                                                                    onPinConfigured()
                                                                    scope.launch {
                                                                        prefsRepo.setFingerprintEnabled(true)
                                                                        viewModel.postNotice("Fingerprint lock enabled")
                                                                    }
                                                                },
                                                                onFailedAttempt = {
                                                                    // BiometricPrompt automatically allows retry during enrollment verification
                                                                },
                                                                onHardwareLockout = {
                                                                    viewModel.postNotice("Fingerprint sensor temporarily locked. Try again shortly.")
                                                                },
                                                                onCancelledOrError = { msg ->
                                                                    if (!msg.isNullOrBlank()) {
                                                                        viewModel.postNotice(msg)
                                                                    }
                                                                }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        },
                                        onLockAppNow = onLockAppNow,
                                        e2eeKeyFingerprint = activeKeyFingerprint,
                                        onSetCustomVaultPassphrase = { newPassphrase ->
                                            scope.launch {
                                                val uid = currentUser?.uid.orEmpty()
                                                val email = effectiveRegisteredEmail.orEmpty()
                                                val fp = withContext(Dispatchers.Default) {
                                                    CloudVaultCipher.computeKeyFingerprint(uid, email, newPassphrase)
                                                }
                                                prefsRepo.saveCustomVaultPassphrase(newPassphrase, fp)
                                                activeKeyFingerprint = fp
                                                if (uid.isNotBlank()) {
                                                    viewModel.backupToGoogleCloud(
                                                        userId = uid,
                                                        email = email,
                                                        customPassphrase = newPassphrase,
                                                        silent = false
                                                    ) { ts ->
                                                        scope.launch {
                                                            prefsRepo.updatePreferences { it.copy(lastCloudBackupMillis = ts) }
                                                        }
                                                    }
                                                } else {
                                                    viewModel.postNotice("Zero-Knowledge Secret Passphrase activated")
                                                }
                                            }
                                        },
                                        onClearCustomVaultPassphrase = {
                                            scope.launch {
                                                val uid = currentUser?.uid.orEmpty()
                                                val email = effectiveRegisteredEmail.orEmpty()
                                                val fp = withContext(Dispatchers.Default) {
                                                    CloudVaultCipher.computeKeyFingerprint(uid, email, null)
                                                }
                                                prefsRepo.clearCustomVaultPassphrase(fp)
                                                activeKeyFingerprint = fp
                                                if (uid.isNotBlank()) {
                                                    viewModel.backupToGoogleCloud(
                                                        userId = uid,
                                                        email = email,
                                                        customPassphrase = null,
                                                        silent = false
                                                    ) { ts ->
                                                        scope.launch {
                                                            prefsRepo.updatePreferences { it.copy(lastCloudBackupMillis = ts) }
                                                        }
                                                    }
                                                } else {
                                                    viewModel.postNotice("Switched to Automatic Account AES-256 E2EE")
                                                }
                                            }
                                        },
                                        onToggleScreenshotProtection = { enabled ->
                                            scope.launch {
                                                prefsRepo.setScreenshotProtectionEnabled(enabled)
                                                viewModel.postNotice(
                                                    if (enabled) "Screenshot & screen-recording shield enabled"
                                                    else "Screenshot shield temporarily turned off"
                                                )
                                            }
                                        },
                                        onReEncryptVaultNow = {
                                            val uid = currentUser?.uid
                                            if (uid != null) {
                                                scope.launch {
                                                    val customPass = prefsRepo.getDecryptedVaultPassphrase()
                                                    viewModel.backupToGoogleCloud(
                                                        userId = uid,
                                                        email = effectiveRegisteredEmail.orEmpty(),
                                                        customPassphrase = customPass,
                                                        silent = false
                                                    ) { ts ->
                                                        scope.launch {
                                                            prefsRepo.updatePreferences { it.copy(lastCloudBackupMillis = ts) }
                                                        }
                                                    }
                                                }
                                            } else {
                                                viewModel.postNotice("Sign in with your account to sync your encrypted cloud vault")
                                            }
                                        },
                                        onToggleBudgetWarningAlerts = { enabled ->
                                            if (enabled) {
                                                requestBudgetNotificationPermissionIfNeeded(true)
                                            }
                                            viewModel.postNotice(
                                                if (enabled) "80%+ budget warning alerts enabled"
                                                else "Budget warning alerts turned off"
                                            )
                                        },
                                        onShowMessage = viewModel::postNotice
                                    )
                                }
                            }
                        }
                    }
                    }
                    if (useNavRail && ready != null) {
                        BottomBannerAdBar()
                    }
                }
            }
        }
    }

    // Quick Bookmarks Dialog from Transactions top bar
    if (showBookmarksQuickDialog && ready != null) {
        val bookmarks = ready.transactions.filter { it.bookmarked }
        AlertDialog(
            onDismissRequest = { showBookmarksQuickDialog = false },
            title = { Text("Quick Bookmarks") },
            text = {
                if (bookmarks.isEmpty()) {
                    Text("No bookmarked entries yet. Tap the star icon while adding a transaction to save frequent entries.")
                } else {
                    Column {
                        bookmarks.take(8).forEach { bm ->
                            TextButton(
                                onClick = {
                                    showBookmarksQuickDialog = false
                                    viewModel.saveTransaction(
                                        original = null,
                                        draft = bm.copy(
                                            id = "",
                                            occurredAtMillis = System.currentTimeMillis(),
                                            bookmarked = false
                                        ),
                                        createRecurringSchedule = false
                                    )
                                }
                            ) {
                                Text(
                                    text = "${bm.bookmarkTitle ?: bm.categoryName} • ${com.example.data.util.CurrencyFormatter.formatInr(bm.amountPaise)}"
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBookmarksQuickDialog = false }) { Text("Close") }
            }
        )
    }
}
