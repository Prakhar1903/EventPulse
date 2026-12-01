package com.eventpulse.app.ui

import android.Manifest
import android.animation.Animator
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.animation.doOnCancel
import androidx.core.animation.doOnEnd
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import com.eventpulse.app.alarm.AlarmScheduler
import java.io.File
import com.eventpulse.app.ui.capture.CaptureQuickAction
import com.eventpulse.app.ui.capture.CaptureScreen
import com.eventpulse.app.ui.capture.CaptureViewModel
import com.eventpulse.app.ui.discover.DiscoverScreen
import com.eventpulse.app.ui.discover.DiscoverViewModel
import com.eventpulse.app.ui.onboarding.OnboardingScreen
import com.eventpulse.app.ui.schedule.ScheduleScreen
import com.eventpulse.app.ui.schedule.ScheduleViewModel
import com.eventpulse.app.ui.settings.SettingsScreen
import com.eventpulse.app.ui.settings.SettingsViewModel
import com.eventpulse.app.ui.settings.ThemeMode
import com.eventpulse.app.ui.theme.EventPulseTheme
import dagger.hilt.android.AndroidEntryPoint

enum class NavigationTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    SCHEDULE("Schedule", Icons.Filled.CalendarToday, Icons.Outlined.CalendarToday),
    CAPTURE("Capture", Icons.Filled.DocumentScanner, Icons.Outlined.DocumentScanner),
    DISCOVER("Discover", Icons.Filled.Explore, Icons.Outlined.Explore),
    SETTINGS("Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
}

internal fun resolveInitialMainTab(hasShareIntent: Boolean): NavigationTab =
    if (hasShareIntent) NavigationTab.CAPTURE else NavigationTab.SCHEDULE

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val scheduleViewModel: ScheduleViewModel by viewModels()
    private val captureViewModel: CaptureViewModel by viewModels()
    private val discoverViewModel: DiscoverViewModel by viewModels()
    private val settingsViewModel: SettingsViewModel by viewModels()

    private val pendingTabOverride = mutableStateOf<NavigationTab?>(null)
    private val pendingTabSignal = mutableIntStateOf(0)
    private val pendingShareIntent = mutableStateOf(false)
    private val pendingQuickAction = mutableStateOf<CaptureQuickAction?>(null)
    private val pendingQuickActionSignal = mutableIntStateOf(0)

    companion object {
        const val ACTION_SCAN_POSTER = "com.eventpulse.app.action.SCAN_POSTER"
        const val ACTION_PASTE_NOTICE = "com.eventpulse.app.action.PASTE_NOTICE"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        splashScreen.setKeepOnScreenCondition {
            !settingsViewModel.isInitialPrefsLoaded.value
        }

        splashScreen.setOnExitAnimationListener { splashScreenView ->
            val animators = mutableListOf<Animator>(
                ObjectAnimator.ofFloat(splashScreenView.view, View.ALPHA, 1f, 0f)
            )
            val iconView = runCatching { splashScreenView.iconView }.getOrNull()
            if (iconView != null) {
                animators += ObjectAnimator.ofFloat(iconView, View.SCALE_X, 1f, 1.12f)
                animators += ObjectAnimator.ofFloat(iconView, View.SCALE_Y, 1f, 1.12f)
            }
            AnimatorSet().apply {
                playTogether(animators)
                duration = 250L
                interpolator = AccelerateDecelerateInterpolator()
                doOnEnd {
                    splashScreenView.remove()
                    val isDarkNow = when (settingsViewModel.themeMode.value) {
                        ThemeMode.SYSTEM -> (resources.configuration.uiMode and
                            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                            android.content.res.Configuration.UI_MODE_NIGHT_YES
                        ThemeMode.LIGHT -> false
                        ThemeMode.DARK -> true
                    }
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !isDarkNow
                        isAppearanceLightNavigationBars = !isDarkNow
                    }
                }
                doOnCancel { splashScreenView.remove() }
                start()
            }
        }

        AlarmScheduler.initNotificationChannels(this)

        handleIncomingIntent(intent, isNewIntent = false)

        setContent {
            val isInitialPrefsLoaded by settingsViewModel.isInitialPrefsLoaded.collectAsState()
            val hasCompletedOnboarding by settingsViewModel.hasCompletedOnboarding.collectAsState()
            val themeMode by settingsViewModel.themeMode.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            val view = LocalView.current

            DisposableEffect(darkTheme, isInitialPrefsLoaded) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    }
                )
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
                onDispose {}
            }

            EventPulseTheme(darkTheme = darkTheme) {
                if (!isInitialPrefsLoaded) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {}
                } else {
                    AnimatedContent(
                        targetState = hasCompletedOnboarding,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "OnboardingRootTransition"
                    ) { onboarded ->
                        if (!onboarded) {
                            OnboardingScreen(
                                settingsViewModel = settingsViewModel,
                                hasPendingShare = pendingShareIntent.value,
                                onFinishOnboarding = {
                                    if (pendingShareIntent.value) {
                                        pendingTabOverride.value = NavigationTab.CAPTURE
                                        pendingTabSignal.intValue += 1
                                    }
                                }
                            )
                        } else {
                            val resolvedInitialTab = remember {
                                resolveInitialMainTab(pendingShareIntent.value).also {
                                    pendingShareIntent.value = false
                                }
                            }
                            MainContent(
                                initialTab = resolvedInitialTab,
                                overrideTab = pendingTabOverride.value,
                                overrideSignal = pendingTabSignal.intValue,
                                captureQuickAction = pendingQuickAction.value,
                                captureQuickActionSignal = pendingQuickActionSignal.intValue,
                                onConsumeCaptureQuickAction = { pendingQuickAction.value = null },
                                scheduleViewModel = scheduleViewModel,
                                captureViewModel = captureViewModel,
                                discoverViewModel = discoverViewModel,
                                settingsViewModel = settingsViewModel
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent, isNewIntent = true)
    }

    private fun handleIncomingIntent(intent: Intent?, isNewIntent: Boolean) {
        val shortcutAction = when (intent?.action) {
            ACTION_SCAN_POSTER -> CaptureQuickAction.SCAN_POSTER
            ACTION_PASTE_NOTICE -> CaptureQuickAction.PASTE_NOTICE
            else -> null
        }

        if (shortcutAction != null) {
            pendingQuickAction.value = shortcutAction
            pendingQuickActionSignal.intValue += 1
            pendingShareIntent.value = true
            if (isNewIntent) {
                pendingTabOverride.value = NavigationTab.CAPTURE
                pendingTabSignal.intValue += 1
            }
            return
        }

        if (handleShareIntent(intent)) {
            pendingShareIntent.value = true
            if (isNewIntent) {
                pendingTabOverride.value = NavigationTab.CAPTURE
                pendingTabSignal.intValue += 1
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun handleShareIntent(intent: Intent?): Boolean {
        if (intent?.action != Intent.ACTION_SEND) return false
        if (intent.type?.startsWith("text/") == true) {
            intent.getStringExtra(Intent.EXTRA_TEXT)?.let { sharedText ->
                captureViewModel.processSharedText(sharedText)
            }
        } else if (intent.type?.startsWith("image/") == true) {
            intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)?.let { imageUri ->
                captureViewModel.processImageUri(this, imageUri)
            }
        }
        return true
    }
}

@Composable
fun MainContent(
    initialTab: NavigationTab,
    overrideTab: NavigationTab?,
    overrideSignal: Int,
    captureQuickAction: CaptureQuickAction?,
    captureQuickActionSignal: Int,
    onConsumeCaptureQuickAction: () -> Unit,
    scheduleViewModel: ScheduleViewModel,
    captureViewModel: CaptureViewModel,
    discoverViewModel: DiscoverViewModel,
    settingsViewModel: SettingsViewModel
) {
    var selectedTab by rememberSaveable { mutableStateOf(initialTab) }
    var pendingDetailEventId by rememberSaveable { mutableStateOf<String?>(null) }
    val saveableStateHolder = rememberSaveableStateHolder()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(overrideSignal) {
        if (overrideSignal > 0 && overrideTab != null) {
            selectedTab = overrideTab
        }
    }

    BackHandler(enabled = selectedTab != NavigationTab.SCHEDULE) {
        selectedTab = NavigationTab.SCHEDULE
    }

    val context = LocalContext.current
    var quickCameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }

    val quickTakePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            quickCameraUri?.let { uri ->
                captureViewModel.processImageUri(context, uri)
                selectedTab = NavigationTab.CAPTURE
            }
        }
    }

    fun launchQuickCamera() {
        try {
            val photoFile = File(context.cacheDir, "quick_capture_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
            quickCameraUri = uri
            quickTakePictureLauncher.launch(uri)
        } catch (e: Exception) {
            Toast.makeText(context, "Unable to open camera", Toast.LENGTH_SHORT).show()
        }
    }

    val quickCameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            launchQuickCamera()
        } else {
            Toast.makeText(context, "Camera permission is required to scan posters", Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopBrandingBar()
        },
        floatingActionButton = {
            if (selectedTab == NavigationTab.SCHEDULE || selectedTab == NavigationTab.DISCOVER) {
                FloatingActionButton(
                    onClick = {
                        val permission = Manifest.permission.CAMERA
                        if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
                            launchQuickCamera()
                        } else {
                            quickCameraPermissionLauncher.launch(permission)
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CameraAlt,
                        contentDescription = "Quick Scan Poster"
                    )
                }
            }
        },
        bottomBar = {
            Column {
                HorizontalDivider(
                    thickness = 0.6.dp,
                    color = MaterialTheme.colorScheme.outline
                )
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    tonalElevation = 0.dp
                ) {
                    NavigationTab.values().forEach { tab ->
                        val isSelected = selectedTab == tab
                        NavigationBarItem(
                            selected = isSelected,
                            onClick = { selectedTab = tab },
                            icon = {
                                Icon(
                                    imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = null,
                                    modifier = Modifier.size(21.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = tab.label,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    fontSize = 11.sp
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            color = MaterialTheme.colorScheme.background
        ) {
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "TabContentTransition"
            ) { targetTab ->
                saveableStateHolder.SaveableStateProvider(targetTab.name) {
                    when (targetTab) {
                        NavigationTab.SCHEDULE -> ScheduleScreen(
                            viewModel = scheduleViewModel,
                            initialDetailEventId = pendingDetailEventId,
                            onConsumeInitialDetailEvent = { pendingDetailEventId = null },
                            onNavigateToCapture = { selectedTab = NavigationTab.CAPTURE },
                            onNavigateToDiscover = { selectedTab = NavigationTab.DISCOVER },
                            onShowActionSnackbar = { msg, actionLabel, onAction ->
                                coroutineScope.launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    val result = snackbarHostState.showSnackbar(
                                        message = msg,
                                        actionLabel = actionLabel,
                                        duration = SnackbarDuration.Long
                                    )
                                    if (result == SnackbarResult.ActionPerformed) {
                                        onAction()
                                    }
                                }
                            }
                        )
                        NavigationTab.CAPTURE -> CaptureScreen(
                            viewModel = captureViewModel,
                            quickAction = captureQuickAction,
                            quickActionSignal = captureQuickActionSignal,
                            onConsumeQuickAction = onConsumeCaptureQuickAction,
                            onClashClick = { clash ->
                                pendingDetailEventId = clash.id
                                selectedTab = NavigationTab.SCHEDULE
                            },
                            onShowSnackbar = { msg ->
                                coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )
                        NavigationTab.DISCOVER -> DiscoverScreen(viewModel = discoverViewModel)
                        NavigationTab.SETTINGS -> SettingsScreen(viewModel = settingsViewModel)
                    }
                }
            }
        }
    }
}

@Composable
fun TopBrandingBar() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding(),
        color = MaterialTheme.colorScheme.background,
        tonalElevation = 0.dp
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Bolt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "EventPulse",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            HorizontalDivider(
                thickness = 0.6.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
            )
        }
    }
}
