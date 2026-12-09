@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.johang.audiocinemateca

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.google.firebase.auth.FirebaseAuth
import com.johang.audiocinemateca.data.AuthCatalogRepository
import com.johang.audiocinemateca.data.local.CatalogRepository
import com.johang.audiocinemateca.data.local.SharedPreferencesManager
import com.johang.audiocinemateca.data.local.dao.FavoritesDao
import com.johang.audiocinemateca.data.local.dao.NotificationDao
import com.johang.audiocinemateca.data.local.dao.PlaybackProgressDao
import com.johang.audiocinemateca.data.repository.CloudRepository
import com.johang.audiocinemateca.data.repository.DownloadRepository
import com.johang.audiocinemateca.data.repository.GeminiRepository
import com.johang.audiocinemateca.data.repository.GlobalChatRepository
import com.johang.audiocinemateca.data.repository.PlaybackProgressRepository
import com.johang.audiocinemateca.data.repository.SearchRepository
import com.johang.audiocinemateca.data.repository.ServerMigrationManager
import com.johang.audiocinemateca.domain.DownloadManager
import com.johang.audiocinemateca.domain.model.UpdateChannels
import com.johang.audiocinemateca.domain.usecase.UpdateCheckResult
import com.johang.audiocinemateca.presentation.DonationDialog
import com.johang.audiocinemateca.presentation.WhatsNewDialog
import com.johang.audiocinemateca.presentation.account.AccountViewModel
import com.johang.audiocinemateca.presentation.account.UpdateProgressDialog
import com.johang.audiocinemateca.presentation.cast.CastSessionListener
import com.johang.audiocinemateca.presentation.components.MigrationNoticeDialog
import com.johang.audiocinemateca.presentation.components.MiniPlayerBar
import com.johang.audiocinemateca.presentation.components.NavigationDrawerHeader
import com.johang.audiocinemateca.presentation.navigation.AudiocinematecaBottomNavigation
import com.johang.audiocinemateca.presentation.navigation.AudiocinematecaNavHost
import com.johang.audiocinemateca.presentation.navigation.NavRoutes
import com.johang.audiocinemateca.presentation.player.PlayerService
import com.johang.audiocinemateca.presentation.theme.AudiocinematecaTheme
import com.johang.audiocinemateca.util.SoundEffectsManager
import com.johang.audiocinemateca.util.TtsManager
import com.johang.audiocinemateca.util.accessibleHeading
import com.johang.audiocinemateca.util.findCurrentlyAccessibilityFocusedNodeId
import com.johang.audiocinemateca.util.initialAccessibilityFocus
import com.johang.audiocinemateca.util.requestComposeAccessibilityFocusById
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(UnstableApi::class)
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject lateinit var catalogRepository: CatalogRepository
    @Inject lateinit var searchRepository: SearchRepository
    @Inject lateinit var authCatalogRepository: AuthCatalogRepository
    @Inject lateinit var sharedPreferencesManager: SharedPreferencesManager
    @Inject lateinit var cloudRepository: CloudRepository
    @Inject lateinit var favoritesDao: FavoritesDao
    @Inject lateinit var playbackProgressDao: PlaybackProgressDao
    @Inject lateinit var playbackProgressRepository: PlaybackProgressRepository
    @Inject lateinit var downloadManager: DownloadManager
    @Inject lateinit var downloadRepository: DownloadRepository
    @Inject lateinit var globalChatRepository: GlobalChatRepository
    @Inject lateinit var soundEffectsManager: SoundEffectsManager
    @Inject lateinit var notificationDao: NotificationDao
    @Inject lateinit var ttsManager: TtsManager
    @Inject lateinit var geminiRepository: GeminiRepository
    @Inject lateinit var castSessionListener: CastSessionListener
    @Inject lateinit var serverMigrationManager: com.johang.audiocinemateca.data.repository.ServerMigrationManager

    private val accountViewModel: AccountViewModel by viewModels()
    private val requestMultiplePermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ -> }

    private var activeNavController: NavHostController? = null
    private var activeDrawerState: DrawerState? = null
    private var activeComposeView: android.view.View? = null
    private var dualSenseControllerManager: com.johang.audiocinemateca.media.DualSenseControllerManager? = null

    private val miniPlayerTitleState = MutableStateFlow("")
    private val miniPlayerSubtitleState = MutableStateFlow("")
    private val miniPlayerIsPlayingState = MutableStateFlow(false)

    private val headerUsernameState = MutableStateFlow("")
    private val appVersionState = MutableStateFlow("3.3.2")
    private val isCommunityVisibleState = MutableStateFlow(false)
    private val isHomeVisibleState = MutableStateFlow(true)
    private val whatsNewChangelogState = MutableStateFlow<String?>(null)
    private val availableStartupUpdateState = MutableStateFlow<com.johang.audiocinemateca.domain.model.UpdateInfo?>(null)
    private val showGlobalDonationDialogState = MutableStateFlow(false)
    private val pendingNavigationRouteState = MutableStateFlow<String?>(null)
    private var hasCheckedStartupUpdate = false

    private var currentPlayingItemId: String? = null
    private var currentPlayingItemType: String? = null
    private var currentPlayingPartIndex: Int = -1
    private var currentPlayingEpisodeIndex: Int = -1

    private var isPlayerActive = false
    var openDrawerCallback: (() -> Unit)? = null

    fun openNavigationDrawer() {
        openDrawerCallback?.invoke()
    }

    private fun redirectToLogin(reasonMessage: String? = null) {
        if (isFinishing || isDestroyed) return
        if (!reasonMessage.isNullOrBlank()) {
            android.widget.Toast.makeText(this, reasonMessage, android.widget.Toast.LENGTH_LONG).show()
        }
        val intent = Intent(this, LoginActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
        finish()
    }

    private fun verifyStartupSession() {
        lifecycleScope.launch {
            val hasCredentials = authCatalogRepository.isUserLoggedIn()
            val hasCatalog = authCatalogRepository.hasLocalCatalog()
            if (!hasCredentials || !hasCatalog) {
                authCatalogRepository.logout()
                redirectToLogin(
                    if (hasCredentials && !hasCatalog) "No se encontró el catálogo local. Por favor, inicia sesión nuevamente." else null
                )
                return@launch
            }

            when (val verification = authCatalogRepository.verifyAccountSession()) {
                is AuthCatalogRepository.SessionVerificationResult.Invalid -> {
                    authCatalogRepository.logout()
                    redirectToLogin("Tu sesión ya no es válida (Error ${verification.statusCode}). Por favor, inicia sesión de nuevo.")
                }
                else -> Unit
            }
        }
    }

    private val miniPlayerUpdateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                ACTION_SHOW_MINI_PLAYER, ACTION_UPDATE_MINI_PLAYER_METADATA -> {
                    val currentRoute = activeNavController?.currentDestination?.route
                    if (currentRoute?.startsWith("player") == true) {
                        miniPlayerTitleState.value = ""
                        return
                    }
                    val isPlaying = intent.getBooleanExtra(EXTRA_IS_PLAYING, false)
                    currentPlayingItemId = intent.getStringExtra(EXTRA_ITEM_ID)
                    currentPlayingItemType = intent.getStringExtra(EXTRA_ITEM_TYPE)
                    currentPlayingPartIndex = intent.getIntExtra(EXTRA_PART_INDEX, -1)
                    currentPlayingEpisodeIndex = intent.getIntExtra(EXTRA_EPISODE_INDEX, -1)
                    miniPlayerTitleState.value = intent.getStringExtra(EXTRA_TITLE) ?: ""
                    miniPlayerSubtitleState.value = intent.getStringExtra(EXTRA_SUBTITLE) ?: ""
                    miniPlayerIsPlayingState.value = isPlaying
                    isPlayerActive = isPlaying
                }
                ACTION_HIDE_MINI_PLAYER -> {
                    miniPlayerTitleState.value = ""
                    isPlayerActive = false
                }
                ACTION_UPDATE_PLAY_PAUSE_BUTTON -> {
                    isPlayerActive = intent.getBooleanExtra(EXTRA_IS_PLAYING, false)
                    miniPlayerIsPlayingState.value = isPlayerActive
                }
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_Audiocinemateca)
        super.onCreate(null)
        supportActionBar?.hide()

        verifyStartupSession()

        val hideHomeFeed = sharedPreferencesManager.getBoolean("hide_home_feed", false)
        isHomeVisibleState.value = !hideHomeFeed

        if (!sharedPreferencesManager.getBoolean("migrated_startup_tab_to_home_v3", false)) {
            sharedPreferencesManager.saveString("startup_tab", "home")
            sharedPreferencesManager.saveBoolean("migrated_startup_tab_to_home_v3", true)
        }

        var startupTab = sharedPreferencesManager.getString("startup_tab", if (hideHomeFeed) "catalog" else "home")
        if (hideHomeFeed && startupTab == "home") {
            startupTab = "catalog"
            sharedPreferencesManager.saveString("startup_tab", "catalog")
        }

        val initialStartDestination = when (startupTab) {
            "catalog" -> NavRoutes.CATALOG
            "mylists" -> NavRoutes.MY_LISTS
            "account" -> NavRoutes.ACCOUNT
            else -> if (hideHomeFeed) NavRoutes.CATALOG else NavRoutes.HOME
        }

        // Diferir servicios pesados (Cast, Firestore watchers, WorkManager y comprobación remota)
        // hasta después de pintar el primer frame para que el arranque se sienta ligero e instantáneo.
        window.decorView.post {
            castSessionListener.startListening(applicationContext)
            serverMigrationManager.startMonitoringConfig()
        }

        FirebaseAuth.getInstance().addAuthStateListener { firebaseAuth ->
            val user = firebaseAuth.currentUser
            isCommunityVisibleState.value = (user != null)
            headerUsernameState.value = user?.displayName?.takeIf { it.isNotBlank() }
                ?: sharedPreferencesManager.getString(SharedPreferencesManager.STORED_USERNAME_KEY, null)?.takeIf { it.isNotBlank() }
                ?: user?.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                ?: ""

            lifecycleScope.launch {
                // Ceder al primer render y escalonar trabajo de red / I/O fuera del hilo crítico
                kotlinx.coroutines.delay(350L)
                try {
                    val pInfo = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        packageManager.getPackageInfo(packageName, 0)
                    }
                    val currentVersionName = pInfo.versionName ?: "3.3.2"
                    appVersionState.value = currentVersionName

                    val lastSeenVersionName = sharedPreferencesManager.getString("last_seen_version_name", "") ?: ""
                    if (currentVersionName != lastSeenVersionName && lastSeenVersionName.isNotEmpty()) {
                        val isBetaInstalled = com.johang.audiocinemateca.domain.model.SemVer.parseOrNull(currentVersionName)?.isPrerelease == true
                        val channelForWhatsNew = if (isBetaInstalled) UpdateChannels.BETA else null
                        val result = accountViewModel.manualCheckForUpdates(currentVersionName, channelForWhatsNew)
                        if (result is UpdateCheckResult.NoUpdateAvailable) {
                            val normalizedCurrent = currentVersionName.removePrefix("v").removePrefix("V")
                            val normalizedRemote = result.updateInfo.version.removePrefix("v").removePrefix("V")
                            if (normalizedCurrent.equals(normalizedRemote, ignoreCase = true) || !isBetaInstalled) {
                                whatsNewChangelogState.value = result.updateInfo.changelog
                                sharedPreferencesManager.saveString("last_seen_version_name", currentVersionName)
                            }
                        }
                    } else {
                        if (lastSeenVersionName.isEmpty()) {
                            sharedPreferencesManager.saveString("last_seen_version_name", currentVersionName)
                        }
                        kotlinx.coroutines.delay(900L)
                        checkAppUpdateAutomatically(currentVersionName)
                    }
                } catch (e: Exception) {
                    appVersionState.value = "3.3.2"
                }
            }

            if (user != null) {
                lifecycleScope.launch {
                    kotlinx.coroutines.delay(250L)
                    startRealtimeSync()
                    startAnnouncementsWatcher()
                    kotlinx.coroutines.delay(900L)
                    checkCatalogUpdateAutomatically()
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching { androidx.work.WorkManager.getInstance(applicationContext).cancelUniqueWork("CatalogUpdateWorker") }
                    }
                }
            } else {
                stopRealtimeSync()
                stopAnnouncementsWatcher()
            }
        }

        LocalBroadcastManager.getInstance(this).registerReceiver(
            miniPlayerUpdateReceiver,
            IntentFilter().apply {
                addAction(ACTION_SHOW_MINI_PLAYER)
                addAction(ACTION_HIDE_MINI_PLAYER)
                addAction(ACTION_UPDATE_PLAY_PAUSE_BUTTON)
                addAction(ACTION_UPDATE_MINI_PLAYER_METADATA)
            }
        )

        setContent {
            AudiocinematecaTheme {
                val navController = rememberNavController()
                val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
                val composeView = androidx.compose.ui.platform.LocalView.current
                val coroutineScope = rememberCoroutineScope()

                SideEffect {
                    activeNavController = navController
                    activeDrawerState = drawerState
                    activeComposeView = composeView
                }

                val username by headerUsernameState.collectAsState()
                val appVersion by appVersionState.collectAsState()
                val isCommunityVisible by isCommunityVisibleState.collectAsState()
                val isHomeVisible by isHomeVisibleState.collectAsState()
                var updateChannel by remember {
                    mutableStateOf(
                        UpdateChannels.normalize(
                            sharedPreferencesManager.getString("update_channel", UpdateChannels.STABLE)
                        )
                    )
                }
                var isAuraConfigured by remember {
                    mutableStateOf(
                        !sharedPreferencesManager.getString("groq_api_key", "").isNullOrBlank() ||
                            !sharedPreferencesManager.getString("gemini_api_key", "").isNullOrBlank()
                    )
                }
                DisposableEffect(sharedPreferencesManager) {
                    val prefs = sharedPreferencesManager.getPrefs()
                    val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                        when (key) {
                            "update_channel" -> {
                                updateChannel = UpdateChannels.normalize(
                                    sharedPreferencesManager.getString("update_channel", UpdateChannels.STABLE)
                                )
                            }
                            "groq_api_key", "gemini_api_key" -> {
                                isAuraConfigured =
                                    !sharedPreferencesManager.getString("groq_api_key", "").isNullOrBlank() ||
                                        !sharedPreferencesManager.getString("gemini_api_key", "").isNullOrBlank()
                            }
                        }
                    }
                    prefs.registerOnSharedPreferenceChangeListener(listener)
                    onDispose {
                        prefs.unregisterOnSharedPreferenceChangeListener(listener)
                    }
                }
                val whatsNewChangelog by whatsNewChangelogState.collectAsState()
                val availableStartupUpdate by availableStartupUpdateState.collectAsState()
                val showGlobalDonation by showGlobalDonationDialogState.collectAsState()
                val pendingRoute by pendingNavigationRouteState.collectAsState()
                val migrationStatus by serverMigrationManager.status.collectAsState()

                var showMigrationDialog by remember { mutableStateOf(false) }
                var isCheckingMigrationUpdate by remember { mutableStateOf(false) }
                var showGlobalUpdateProgress by remember { mutableStateOf(false) }
                var updateFeedbackMessage by remember { mutableStateOf<String?>(null) }

                LaunchedEffect(
                    migrationStatus.isMigrationRequired,
                    migrationStatus.isWarningActive,
                    whatsNewChangelog
                ) {
                    if (whatsNewChangelog == null && serverMigrationManager.shouldAutoPresentDialog()) {
                        showMigrationDialog = true
                    }
                }

                val handleRequestAppUpdate: () -> Unit = {
                    val knownUpdate = migrationStatus.latestUpdateInfo
                    if (knownUpdate != null && serverMigrationManager.isVersionBelowRequired(
                            minVersion = knownUpdate.version,
                            installedVersion = appVersion
                        )
                    ) {
                        showMigrationDialog = false
                        showGlobalUpdateProgress = true
                        accountViewModel.downloadUpdate(knownUpdate)
                    } else if (!isCheckingMigrationUpdate) {
                        isCheckingMigrationUpdate = true
                        coroutineScope.launch {
                            try {
                                when (val res = accountViewModel.manualCheckForUpdates(appVersion)) {
                                    is UpdateCheckResult.UpdateAvailable -> {
                                        showMigrationDialog = false
                                        showGlobalUpdateProgress = true
                                        accountViewModel.downloadUpdate(res.updateInfo)
                                    }
                                    is UpdateCheckResult.NoUpdateAvailable -> {
                                        updateFeedbackMessage = if (migrationStatus.isMigrationRequired) {
                                            "Todavía no aparece una compilación ${migrationStatus.minOnlineVersion}+ en el canal de actualizaciones actual. Intenta nuevamente más tarde o cambia de canal en Cuenta."
                                        } else {
                                            "Ya tienes la versión más reciente disponible ($appVersion). En cuanto la versión ${migrationStatus.minOnlineVersion} esté publicada te notificaremos."
                                        }
                                    }
                                    is UpdateCheckResult.Error -> {
                                        updateFeedbackMessage = "No se pudo comprobar actualizaciones: ${res.message}"
                                    }
                                    else -> Unit
                                }
                            } finally {
                                isCheckingMigrationUpdate = false
                            }
                        }
                    }
                }

                LaunchedEffect(pendingRoute, navController) {
                    val route = pendingRoute ?: return@LaunchedEffect
                    try {
                        navController.navigate(route) {
                            launchSingleTop = true
                        }
                    } catch (e: Exception) {
                        Log.e("MainActivity", "Error navegando a ruta $route: ${e.message}")
                    } finally {
                        pendingNavigationRouteState.value = null
                    }
                }

                MainAppScreen(
                    navController = navController,
                    startDestination = initialStartDestination,
                    drawerState = drawerState,
                    username = username,
                    appVersion = appVersion,
                    updateChannel = updateChannel,
                    isAuraConfigured = isAuraConfigured,
                    isCommunityVisible = isCommunityVisible,
                    isHomeVisible = isHomeVisible,
                    accountViewModel = accountViewModel,
                    catalogRepository = catalogRepository,
                    searchRepository = searchRepository,
                    playbackProgressRepository = playbackProgressRepository,
                    sharedPreferencesManager = sharedPreferencesManager,
                    geminiRepository = geminiRepository,
                    authCatalogRepository = authCatalogRepository,
                    cloudRepository = cloudRepository,
                    favoritesDao = favoritesDao,
                    playbackProgressDao = playbackProgressDao,
                    downloadManager = downloadManager,
                    downloadRepository = downloadRepository,
                    ttsManager = ttsManager,
                    miniPlayerTitleState = miniPlayerTitleState,
                    miniPlayerSubtitleState = miniPlayerSubtitleState,
                    miniPlayerIsPlayingState = miniPlayerIsPlayingState,
                    onMiniPlayerBarClick = {
                        val id = currentPlayingItemId
                        val type = currentPlayingItemType
                        if (!id.isNullOrBlank() && !type.isNullOrBlank()) {
                            navController.navigate(
                                NavRoutes.player(
                                    itemId = id,
                                    itemType = type,
                                    partIndex = currentPlayingPartIndex.coerceAtLeast(0),
                                    episodeIndex = currentPlayingEpisodeIndex
                                )
                            ) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onRegisterOpenDrawer = { callback ->
                        openDrawerCallback = callback
                    },
                    onRequestAppUpdate = handleRequestAppUpdate
                )

                if (showMigrationDialog && migrationStatus.shouldShowBanner) {
                    MigrationNoticeDialog(
                        status = migrationStatus,
                        isCheckingUpdate = isCheckingMigrationUpdate,
                        onUpdateClick = handleRequestAppUpdate,
                        onDismiss = {
                            serverMigrationManager.markDialogDismissed(
                                isWarningOnly = !migrationStatus.isMigrationRequired
                            )
                            showMigrationDialog = false
                        }
                    )
                }

                if (showGlobalUpdateProgress) {
                    UpdateProgressDialog(
                        viewModel = accountViewModel,
                        onDismiss = { showGlobalUpdateProgress = false }
                    )
                }

                availableStartupUpdate?.takeIf {
                    whatsNewChangelog == null && !(showMigrationDialog && migrationStatus.shouldShowBanner)
                }?.let { startupUpdate ->
                    val dialogTitle = if (startupUpdate.isPrerelease) {
                        "Actualización Beta disponible (${startupUpdate.version})"
                    } else {
                        "Nueva versión disponible (${startupUpdate.version})"
                    }
                    AlertDialog(
                        onDismissRequest = { availableStartupUpdateState.value = null },
                        title = {
                            Text(
                                text = dialogTitle,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.accessibleHeading(dialogTitle)
                            )
                        },
                        text = {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 320.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Hay una nueva versión de Audiocinemateca lista para descargar e instalar.",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                if (startupUpdate.changelog.isNotBlank()) {
                                    val formattedNotes = remember(startupUpdate.changelog) {
                                        com.johang.audiocinemateca.util.parseMarkdownToAnnotatedString(
                                            startupUpdate.changelog.replace(Regex("(?m)^>\\s*"), "")
                                        )
                                    }
                                    Text(
                                        text = formattedNotes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    availableStartupUpdateState.value = null
                                    showGlobalUpdateProgress = true
                                    accountViewModel.downloadUpdate(startupUpdate)
                                }
                            ) {
                                Text("Actualizar ahora")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { availableStartupUpdateState.value = null }) {
                                Text("Más tarde")
                            }
                        }
                    )
                }

                updateFeedbackMessage?.let { feedback ->
                    AlertDialog(
                        onDismissRequest = { updateFeedbackMessage = null },
                        title = { Text("Estado de actualización") },
                        text = { Text(feedback) },
                        confirmButton = {
                            TextButton(onClick = { updateFeedbackMessage = null }) {
                                Text("Entendido")
                            }
                        }
                    )
                }

                whatsNewChangelog?.let { changelog ->
                    WhatsNewDialog(
                        changelog = changelog,
                        onDismiss = { whatsNewChangelogState.value = null }
                    )
                }

                if (showGlobalDonation) {
                    DonationDialog(
                        onDismiss = { showGlobalDonationDialogState.value = false }
                    )
                }
            }
        }

        dualSenseControllerManager = com.johang.audiocinemateca.media.DualSenseControllerManager(
            context = this,
            ttsManager = ttsManager,
            onBackAction = {
                val drawer = activeDrawerState
                if (drawer?.isOpen == true) {
                    lifecycleScope.launch { drawer.close() }
                } else {
                    onBackPressedDispatcher.onBackPressed()
                }
            },
            onToggleDrawerAction = {
                val drawer = activeDrawerState
                if (drawer?.isOpen == true) {
                    lifecycleScope.launch { drawer.close() }
                } else {
                    openNavigationDrawer()
                }
            },
            isDrawerOpenProvider = {
                activeDrawerState?.isOpen == true
            },
            isOnPlayerScreenProvider = {
                activeNavController?.currentDestination?.route?.startsWith("player") == true
            },
            fallbackPlayPauseAction = {
                if (miniPlayerTitleState.value.isNotBlank() || isPlayerActive) {
                    LocalBroadcastManager.getInstance(this).sendBroadcast(Intent(PlayerService.ACTION_PLAY_PAUSE))
                } else {
                    openNavigationDrawer()
                }
            },
            fallbackPreviousAction = {
                if (miniPlayerTitleState.value.isNotBlank() || isPlayerActive) {
                    LocalBroadcastManager.getInstance(this).sendBroadcast(Intent(ACTION_SEEK_TO_PREVIOUS))
                }
            },
            fallbackNextAction = {
                if (miniPlayerTitleState.value.isNotBlank() || isPlayerActive) {
                    LocalBroadcastManager.getInstance(this).sendBroadcast(Intent(ACTION_SEEK_TO_NEXT))
                }
            },
            fallbackAnnounceMiniPlayerAction = {
                val title = miniPlayerTitleState.value
                val subtitle = miniPlayerSubtitleState.value
                if (title.isNotBlank()) {
                    val stateStr = if (miniPlayerIsPlayingState.value) "Reproduciendo" else "En pausa"
                    val fullInfo = if (subtitle.isNotBlank() && subtitle != title) "$title, $subtitle" else title
                    ttsManager.speak("$stateStr: $fullInfo", interrupt = true)
                    true
                } else {
                    false
                }
            }
        )

        handleIntent(intent)
        checkAndRequestPermissions()
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        val manager = dualSenseControllerManager
        val rootView = activeComposeView
        if (manager != null && rootView != null && manager.handleKeyEvent(rootView, event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(ev: android.view.MotionEvent): Boolean {
        val manager = dualSenseControllerManager
        val rootView = activeComposeView
        if (manager != null && rootView != null && manager.handleGenericMotionEvent(rootView, ev)) {
            return true
        }
        return super.dispatchGenericMotionEvent(ev)
    }

    override fun onDestroy() {
        super.onDestroy()
        dualSenseControllerManager?.release()
        dualSenseControllerManager = null
        LocalBroadcastManager.getInstance(this).unregisterReceiver(miniPlayerUpdateReceiver)
        stopAnnouncementsWatcher()
    }

    private fun checkAndRequestPermissions() {
        val permissionsToRequest = mutableListOf<String>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(Manifest.permission.BLUETOOTH_CONNECT)
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(Manifest.permission.BLUETOOTH_SCAN)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.NEARBY_WIFI_DEVICES) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(Manifest.permission.NEARBY_WIFI_DEVICES)
            }
        }

        if (Build.VERSION.SDK_INT >= 37 || Build.VERSION.CODENAME.equals("Baklava", true)) {
            val accessLocalNetwork = "android.permission.ACCESS_LOCAL_NETWORK"
            if (ContextCompat.checkSelfPermission(this, accessLocalNetwork) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(accessLocalNetwork)
            }
        }

        if (permissionsToRequest.isNotEmpty()) {
            requestMultiplePermissionsLauncher.launch(permissionsToRequest.toTypedArray())
        }
    }

    private fun startAnnouncementsWatcher() {
        stopAnnouncementsWatcher()
        var isFirstLoad = true
        announcementsListener = com.google.firebase.firestore.FirebaseFirestore.getInstance().collection("anuncios")
            .orderBy("timestamp", com.google.firebase.firestore.Query.Direction.DESCENDING).limit(1)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e("MainActivity", "Error en anuncios: ${error.message}")
                    serverMigrationManager.reportFirestoreError(error)
                    return@addSnapshotListener
                }
                if (isFirstLoad) {
                    isFirstLoad = false
                    return@addSnapshotListener
                }
                val doc = snapshot?.documents?.firstOrNull() ?: return@addSnapshotListener
                val ann = doc.toObject(com.johang.audiocinemateca.data.model.Announcement::class.java)
                if (ann != null) {
                    lifecycleScope.launch {
                        if (!notificationDao.existsByRemoteId(doc.id)) {
                            notificationDao.insert(
                                com.johang.audiocinemateca.data.local.entities.NotificationEntity(
                                    remoteId = doc.id,
                                    title = "Anuncio de ${ann.adminName}",
                                    body = ann.text,
                                    timestamp = ann.timestamp?.toDate()?.time ?: System.currentTimeMillis()
                                )
                            )
                        }
                    }
                }
            }
    }

    private var announcementsListener: com.google.firebase.firestore.ListenerRegistration? = null
    private fun stopAnnouncementsWatcher() {
        announcementsListener?.remove()
        announcementsListener = null
    }

    private fun startRealtimeSync() {
        FirebaseAuth.getInstance().currentUser ?: return
        lifecycleScope.launch {
            try {
                cloudRepository.syncUserProfile()
            } catch (e: Exception) {
                Log.e("MainActivity", "Error en sync inicial: ${e.message}")
                serverMigrationManager.reportFirestoreError(e)
            }
        }
    }

    private fun stopRealtimeSync() {}

    private fun checkCatalogUpdateAutomatically() {
        lifecycleScope.launch {
            try {
                authCatalogRepository.loadCatalog().collect { res ->
                    when (res) {
                        is AuthCatalogRepository.LoadCatalogResultWithProgress.Success -> {
                            Log.d("MainActivity", "Catálogo auto-actualizado en segundo plano.")
                        }
                        else -> {}
                    }
                }
            } catch (e: Exception) {
                Log.e("MainActivity", "Error en comprobación de catálogo: ${e.message}")
            }
        }
    }

    private fun checkAppUpdateAutomatically(currentVersionName: String) {
        if (hasCheckedStartupUpdate) return
        if (!sharedPreferencesManager.getBoolean("auto_check_app", true)) return
        hasCheckedStartupUpdate = true
        lifecycleScope.launch {
            try {
                val result = accountViewModel.manualCheckForUpdates(currentVersionName)
                if (result is UpdateCheckResult.UpdateAvailable) {
                    availableStartupUpdateState.value = result.updateInfo
                    val intent = Intent(ACTION_SHOW_UPDATE_INDICATOR)
                    LocalBroadcastManager.getInstance(this@MainActivity).sendBroadcast(intent)
                }
            } catch (e: Exception) {
                Log.e("MainActivity", "Error comprobando actualización: ${e.message}")
            }
        }
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return

        if (intent.action == ACTION_OPEN_PLAYER) {
            val itemId = intent.getStringExtra(EXTRA_ITEM_ID) ?: currentPlayingItemId
            val itemType = intent.getStringExtra(EXTRA_ITEM_TYPE) ?: currentPlayingItemType
            val partIndex = intent.getIntExtra(EXTRA_PART_INDEX, currentPlayingPartIndex.coerceAtLeast(0))
            val epIndex = intent.getIntExtra(EXTRA_EPISODE_INDEX, currentPlayingEpisodeIndex)
            if (!itemId.isNullOrBlank() && !itemType.isNullOrBlank()) {
                pendingNavigationRouteState.value = NavRoutes.player(itemId, itemType, partIndex, epIndex)
            }
            return
        }

        val navigateTo = intent.getStringExtra("navigate_to")
        val linkUrl = intent.getStringExtra("url")
        val contentId = intent.getStringExtra("contentId")
        val contentType = intent.getStringExtra("contentType")

        if (!navigateTo.isNullOrBlank() || !linkUrl.isNullOrBlank()) {
            intent.removeExtra("navigate_to")
            intent.removeExtra("url")
            when (navigateTo) {
                "donation" -> showGlobalDonationDialogState.value = true
                "announcements" -> pendingNavigationRouteState.value = NavRoutes.community("announcements")
                "global_chat" -> pendingNavigationRouteState.value = NavRoutes.community("chat")
                "comments" -> pendingNavigationRouteState.value = NavRoutes.community("comments")
                "catalog" -> pendingNavigationRouteState.value = NavRoutes.CATALOG
                "content_detail" -> {
                    if (!contentId.isNullOrBlank() && !contentType.isNullOrBlank()) {
                        pendingNavigationRouteState.value = NavRoutes.contentDetail(contentId, contentType)
                    } else if (!linkUrl.isNullOrBlank()) {
                        handleDeepLink(Uri.parse(linkUrl))
                    }
                }
                else -> {
                    if (!linkUrl.isNullOrBlank()) {
                        if (linkUrl.contains("audiocinemateca.com")) {
                            handleDeepLink(Uri.parse(linkUrl))
                        } else {
                            try {
                                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(linkUrl)))
                            } catch (_: Exception) {}
                        }
                    }
                }
            }
            return
        }

        val appLinkAction = intent.action
        val appLinkData = intent.data
        if (Intent.ACTION_VIEW == appLinkAction && appLinkData != null) {
            handleDeepLink(appLinkData)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleDeepLink(data: Uri) {
        val segments = data.pathSegments
        val rawType: String?
        val id: String?

        when {
            segments.size >= 2 -> {
                rawType = segments[0]
                id = segments[1]
            }
            segments.size == 1 && !data.getQueryParameter("id").isNullOrBlank() -> {
                rawType = segments[0]
                id = data.getQueryParameter("id")
            }
            else -> {
                rawType = null
                id = null
            }
        }

        if (!rawType.isNullOrBlank() && !id.isNullOrBlank()) {
            val normalizedType = when (rawType.lowercase()) {
                "pelicula", "peliculas", "movie", "movies" -> "peliculas"
                "serie", "series" -> "series"
                "documental", "documentales", "documentary", "documentaries" -> "documentales"
                "cortometraje", "cortometrajes", "corto", "cortos", "shortfilm", "shortfilms" -> "cortometrajes"
                else -> rawType.lowercase()
            }
            lifecycleScope.launch {
                val item = searchRepository.getCatalogItemByIdAndType(id, normalizedType)
                    ?: searchRepository.findCatalogItemById(id, isSeriesHint = normalizedType == "series")
                if (item != null) {
                    pendingNavigationRouteState.value = NavRoutes.contentDetail(item.id, NavRoutes.itemTypeOf(item))
                } else {
                    Toast.makeText(this@MainActivity, "No se encontró el contenido solicitado.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    companion object {
        const val ACTION_SHOW_UPDATE_INDICATOR = "com.johang.audiocinemateca.SHOW_UPDATE_INDICATOR"
        const val ACTION_HIDE_UPDATE_INDICATOR = "com.johang.audiocinemateca.HIDE_UPDATE_INDICATOR"
        const val ACTION_SHOW_MINI_PLAYER = "com.johang.audiocinemateca.SHOW_MINI_PLAYER"
        const val ACTION_HIDE_MINI_PLAYER = "com.johang.audiocinemateca.HIDE_MINI_PLAYER"
        const val ACTION_UPDATE_PLAY_PAUSE_BUTTON = "com.johang.audiocinemateca.UPDATE_PLAY_PAUSE_BUTTON"
        const val ACTION_UPDATE_MINI_PLAYER_METADATA = "com.johang.audiocinemateca.UPDATE_MINI_PLAYER_METADATA"
        const val ACTION_REQUEST_PLAYBACK_STATE = "com.johang.audiocinemateca.REQUEST_PLAYBACK_STATE"
        const val ACTION_REQUEST_MINI_PLAYER_STATE = "com.johang.audiocinemateca.REQUEST_MINI_PLAYER_STATE"
        const val ACTION_SAVE_PLAYBACK_PROGRESS = "com.johang.audiocinemateca.SAVE_PLAYBACK_PROGRESS"
        const val ACTION_SEEK_TO_PREVIOUS = "com.johang.audiocinemateca.SEEK_TO_PREVIOUS"
        const val ACTION_SEEK_TO_NEXT = "com.johang.audiocinemateca.SEEK_TO_NEXT"
        const val ACTION_OPEN_PLAYER = "com.johang.audiocinemateca.OPEN_PLAYER"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_SUBTITLE = "extra_subtitle"
        const val EXTRA_IS_PLAYING = "extra_is_playing"
        const val EXTRA_ITEM_ID = "extra_item_id"
        const val EXTRA_ITEM_TYPE = "extra_item_type"
        const val EXTRA_PART_INDEX = "extra_part_index"
        const val EXTRA_EPISODE_INDEX = "extra_episode_index"
        const val EXTRA_CURRENT_POSITION = "extra_current_position"
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.media3.common.util.UnstableApi::class)
@Composable
private fun MainAppScreen(
    navController: NavHostController,
    startDestination: String,
    drawerState: DrawerState,
    username: String,
    appVersion: String,
    updateChannel: String,
    isAuraConfigured: Boolean,
    isCommunityVisible: Boolean,
    isHomeVisible: Boolean,
    accountViewModel: AccountViewModel,
    catalogRepository: CatalogRepository,
    searchRepository: SearchRepository,
    playbackProgressRepository: PlaybackProgressRepository,
    sharedPreferencesManager: SharedPreferencesManager,
    geminiRepository: GeminiRepository,
    authCatalogRepository: AuthCatalogRepository,
    cloudRepository: CloudRepository,
    favoritesDao: FavoritesDao,
    playbackProgressDao: PlaybackProgressDao,
    downloadManager: DownloadManager,
    downloadRepository: DownloadRepository,
    ttsManager: TtsManager,
    miniPlayerTitleState: StateFlow<String>,
    miniPlayerSubtitleState: StateFlow<String>,
    miniPlayerIsPlayingState: StateFlow<Boolean>,
    onMiniPlayerBarClick: () -> Unit,
    onRegisterOpenDrawer: ((() -> Unit)?) -> Unit,
    onRequestAppUpdate: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val scope = rememberCoroutineScope()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val baseRoute = remember(currentRoute) {
        currentRoute?.substringBefore("?")?.substringBefore("/")
    }

    // Guarda el virtualViewId del elemento que tenía el foco de accesibilidad justo antes de abrir la hoja lateral
    var nodeIdBeforeDrawerOpened by remember { mutableStateOf<Int?>(null) }
    var routeWhenDrawerOpened by remember { mutableStateOf<String?>(null) }
    var wasDrawerOpen by remember { mutableStateOf(false) }

    val openDrawerSavingFocus: () -> Unit = {
        val focusedId = view.findCurrentlyAccessibilityFocusedNodeId(excludeTagPrefix = "drawer_item_")
        if (focusedId != null) {
            nodeIdBeforeDrawerOpened = focusedId
        }
        routeWhenDrawerOpened = currentRoute
        scope.launch {
            drawerState.open()
        }
    }

    // Si el usuario abre la hoja deslizando el dedo en lugar de tocar el botón,
    // capturamos el nodo enfocado en cuanto inicia el gesto de apertura.
    LaunchedEffect(drawerState.targetValue) {
        if (drawerState.targetValue == DrawerValue.Open && !wasDrawerOpen) {
            val focusedId = view.findCurrentlyAccessibilityFocusedNodeId(excludeTagPrefix = "drawer_item_")
            if (focusedId != null) {
                nodeIdBeforeDrawerOpened = focusedId
            }
            if (routeWhenDrawerOpened == null) {
                routeWhenDrawerOpened = currentRoute
            }
        }
    }

    // Al cerrarse la hoja de navegación en la misma pantalla, restauramos el último foco que hubo.
    LaunchedEffect(drawerState.isOpen, drawerState.isClosed) {
        if (drawerState.isOpen) {
            wasDrawerOpen = true
        } else if (drawerState.isClosed && wasDrawerOpen) {
            wasDrawerOpen = false
            val savedId = nodeIdBeforeDrawerOpened
            val sameRoute = routeWhenDrawerOpened == currentRoute
            nodeIdBeforeDrawerOpened = null
            routeWhenDrawerOpened = null
            if (sameRoute && savedId != null) {
                withFrameNanos { }
                view.requestComposeAccessibilityFocusById(savedId)
                kotlinx.coroutines.delay(90L)
                view.requestComposeAccessibilityFocusById(savedId)
            }
        }
    }

    DisposableEffect(drawerState, currentRoute) {
        onRegisterOpenDrawer {
            openDrawerSavingFocus()
        }
        onDispose {
            onRegisterOpenDrawer(null)
        }
    }

    val navigateFromDrawer: (String) -> Unit = { targetRoute ->
        scope.launch {
            if (currentRoute != targetRoute) {
                // Si cambia de pantalla, la nueva pantalla gestionará su propio foco inicial
                nodeIdBeforeDrawerOpened = null
                routeWhenDrawerOpened = null
            }
            drawerState.close()
            if (currentRoute != targetRoute) {
                navController.navigate(targetRoute) {
                    launchSingleTop = true
                }
            }
        }
    }

    // Determina qué ítem del cajón de navegación debe recibir el foco al abrirse
    // (priorizando el ítem seleccionado actualmente).
    val targetDrawerTag = remember(baseRoute, isHomeVisible, isCommunityVisible) {
        when {
            isHomeVisible && baseRoute == NavRoutes.HOME -> "drawer_item_home"
            isCommunityVisible && baseRoute == "community" -> "drawer_item_community"
            baseRoute == NavRoutes.AI_CHAT -> "drawer_item_ai_chat"
            baseRoute == NavRoutes.NOTIFICATIONS -> "drawer_item_notifications"
            isHomeVisible -> "drawer_item_home"
            isCommunityVisible -> "drawer_item_community"
            else -> "drawer_item_ai_chat"
        }
    }

    // Mantiene el gesto de deslizar para abrir la hoja en pantallas principales,
    // y lo desactiva en pantallas como el reproductor para no interferir con sus gestos.
    val isDrawerGestureEnabled = drawerState.isOpen ||
        (baseRoute != "player" && baseRoute != "content_detail" && baseRoute != "settings" && baseRoute != "category_settings")

    val isDrawerBlockingBackground = drawerState.isOpen || drawerState.targetValue == DrawerValue.Open

    CompositionLocalProvider(
        com.johang.audiocinemateca.presentation.cast.LocalDrawerOpenForAccessibility provides isDrawerBlockingBackground
    ) {
        ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = isDrawerGestureEnabled,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.semantics { isTraversalGroup = true }
            ) {
                NavigationDrawerHeader(
                    username = username,
                    appVersion = appVersion,
                    updateChannel = updateChannel,
                    isAuraConfigured = isAuraConfigured,
                    isDrawerOpen = drawerState.isOpen
                )

                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            isTraversalGroup = true
                            traversalIndex = -1f
                        }
                ) {
                    if (isHomeVisible) {
                        val isHomeSelected = baseRoute == NavRoutes.HOME
                        val isTarget = targetDrawerTag == "drawer_item_home"
                        NavigationDrawerItem(
                            label = { Text("Inicio") },
                            icon = { Icon(Icons.Default.Home, contentDescription = null) },
                            selected = isHomeSelected,
                            onClick = { navigateFromDrawer(NavRoutes.HOME) },
                            modifier = Modifier
                                .padding(NavigationDrawerItemDefaults.ItemPadding)
                                .clearAndSetSemantics {
                                    testTag = "drawer_item_home"
                                    traversalIndex = if (isTarget) -1f else 0f
                                    contentDescription = "Inicio"
                                    role = Role.Tab
                                    selected = isHomeSelected
                                    onClick(label = "Inicio") {
                                        navigateFromDrawer(NavRoutes.HOME)
                                        true
                                    }
                                }
                                .then(
                                    if (drawerState.isOpen && isTarget) {
                                        Modifier.initialAccessibilityFocus(
                                            tag = "drawer_item_home",
                                            reassertAfterTransition = true
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                        )
                    }

                    if (isCommunityVisible) {
                        val isCommunitySelected = baseRoute == "community"
                        val isTarget = targetDrawerTag == "drawer_item_community"
                        NavigationDrawerItem(
                            label = { Text("Comunidad") },
                            icon = { Icon(Icons.Default.People, contentDescription = null) },
                            selected = isCommunitySelected,
                            onClick = { navigateFromDrawer(NavRoutes.community("chat")) },
                            modifier = Modifier
                                .padding(NavigationDrawerItemDefaults.ItemPadding)
                                .clearAndSetSemantics {
                                    testTag = "drawer_item_community"
                                    traversalIndex = if (isTarget) -1f else 0f
                                    contentDescription = "Comunidad"
                                    role = Role.Tab
                                    selected = isCommunitySelected
                                    onClick(label = "Comunidad") {
                                        navigateFromDrawer(NavRoutes.community("chat"))
                                        true
                                    }
                                }
                                .then(
                                    if (drawerState.isOpen && isTarget) {
                                        Modifier.initialAccessibilityFocus(
                                            tag = "drawer_item_community",
                                            reassertAfterTransition = true
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                        )
                    }

                    val isAiSelected = baseRoute == NavRoutes.AI_CHAT
                    val isAiTarget = targetDrawerTag == "drawer_item_ai_chat"
                    NavigationDrawerItem(
                        label = { Text("Asistente IA") },
                        icon = {
                            androidx.compose.foundation.Image(
                                painter = androidx.compose.ui.res.painterResource(id = R.drawable.aura_avatar),
                                contentDescription = null,
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                            )
                        },
                        selected = isAiSelected,
                        onClick = { navigateFromDrawer(NavRoutes.AI_CHAT) },
                        modifier = Modifier
                            .padding(NavigationDrawerItemDefaults.ItemPadding)
                            .clearAndSetSemantics {
                                testTag = "drawer_item_ai_chat"
                                traversalIndex = if (isAiTarget) -1f else 0f
                                contentDescription = "Asistente IA"
                                role = Role.Tab
                                selected = isAiSelected
                                onClick(label = "Asistente IA") {
                                    navigateFromDrawer(NavRoutes.AI_CHAT)
                                    true
                                }
                            }
                            .then(
                                if (drawerState.isOpen && isAiTarget) {
                                    Modifier.initialAccessibilityFocus(
                                        tag = "drawer_item_ai_chat",
                                        reassertAfterTransition = true
                                    )
                                } else {
                                    Modifier
                                }
                            )
                    )

                    val isNotificationsSelected = baseRoute == NavRoutes.NOTIFICATIONS
                    val isNotificationsTarget = targetDrawerTag == "drawer_item_notifications"
                    NavigationDrawerItem(
                        label = { Text("Notificaciones") },
                        icon = { Icon(Icons.Default.Notifications, contentDescription = null) },
                        selected = isNotificationsSelected,
                        onClick = { navigateFromDrawer(NavRoutes.NOTIFICATIONS) },
                        modifier = Modifier
                            .padding(NavigationDrawerItemDefaults.ItemPadding)
                            .clearAndSetSemantics {
                                testTag = "drawer_item_notifications"
                                traversalIndex = if (isNotificationsTarget) -1f else 0f
                                contentDescription = "Notificaciones"
                                role = Role.Tab
                                selected = isNotificationsSelected
                                onClick(label = "Notificaciones") {
                                    navigateFromDrawer(NavRoutes.NOTIFICATIONS)
                                    true
                                }
                            }
                            .then(
                                if (drawerState.isOpen && isNotificationsTarget) {
                                    Modifier.initialAccessibilityFocus(
                                        tag = "drawer_item_notifications",
                                        reassertAfterTransition = true
                                    )
                                } else {
                                    Modifier
                                }
                            )
                    )
                }
            }
        }
    ) {
        Scaffold(
            bottomBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    val title by miniPlayerTitleState.collectAsState()
                    val subtitle by miniPlayerSubtitleState.collectAsState()
                    val isPlaying by miniPlayerIsPlayingState.collectAsState()

                    if (title.isNotBlank() && baseRoute != "player") {
                        MiniPlayerBar(
                            title = title,
                            subtitle = subtitle,
                            isPlaying = isPlaying,
                            onBarClick = onMiniPlayerBarClick,
                            onPlayPauseClick = {
                                LocalBroadcastManager.getInstance(context).sendBroadcast(Intent(PlayerService.ACTION_PLAY_PAUSE))
                            },
                            onCloseClick = {
                                LocalBroadcastManager.getInstance(context).sendBroadcast(Intent(PlayerService.ACTION_STOP))
                            }
                        )
                    }

                    AudiocinematecaBottomNavigation(navController, sharedPreferencesManager)
                }
            }
        ) { paddingValues ->
            AudiocinematecaNavHost(
                navController = navController,
                startDestination = startDestination,
                accountViewModel = accountViewModel,
                catalogRepository = catalogRepository,
                searchRepository = searchRepository,
                playbackProgressRepository = playbackProgressRepository,
                sharedPreferencesManager = sharedPreferencesManager,
                geminiRepository = geminiRepository,
                authCatalogRepository = authCatalogRepository,
                cloudRepository = cloudRepository,
                favoritesDao = favoritesDao,
                playbackProgressDao = playbackProgressDao,
                downloadManager = downloadManager,
                downloadRepository = downloadRepository,
                ttsManager = ttsManager,
                onOpenDrawer = {
                    openDrawerSavingFocus()
                },
                onRequestAppUpdate = onRequestAppUpdate,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            )
        }
        }
    }
}
