package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.BroadcastBlue
import com.example.ui.theme.NavyBackground
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NewsCastTheme
import com.example.ui.viewmodel.NewsCastViewModel
import kotlinx.serialization.Serializable

@Serializable object DashboardRoute
@Serializable object SettingsRoute
@Serializable object HistoryRoute

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN_SHARE_LOG_ID = "extra_open_share_log_id"
    }

    private val viewModel: NewsCastViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(NavyBackground.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(NavySurface.toArgb())
        )
        viewModel.handleIncomingIntent(intent)

        setContent {
            NewsCastTheme {
                NewsCastApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        viewModel.handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshSystemCapabilities()
    }
}

@Composable
fun NewsCastApp(viewModel: NewsCastViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    var prefillContactName by remember { mutableStateOf("") }
    var prefillContactPhone by remember { mutableStateOf("") }

    // Snackbar events
    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Runtime notification permission (Android 13+)
    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            viewModel.updateSettings { it.copy(notificationsEnabled = false) }
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Contact Picker + Runtime READ_CONTACTS Permission
    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickContact()
    ) { uri ->
        if (uri != null) {
            val (name, phone) = queryContactNameAndPhone(context, uri)
            prefillContactName = name.orEmpty()
            prefillContactPhone = phone.orEmpty()
        }
    }

    val readContactsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            contactPickerLauncher.launch(null)
        }
    }

    val launchContactPicker = {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            contactPickerLauncher.launch(null)
        } else {
            readContactsPermLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    // SAF Folder Picker for optional external audio copy
    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            viewModel.updateSettings { it.copy(customStorageTreeUri = uri.toString()) }
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = navBackStackEntry?.destination

    val navigateTab: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = NavyBackground,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = NavySurface) {
                        NavigationBarItem(
                            selected = currentDest?.hasRoute<DashboardRoute>() == true,
                            onClick = { navigateTab(DashboardRoute) },
                            icon = {
                                Icon(
                                    if (currentDest?.hasRoute<DashboardRoute>() == true) Icons.Filled.Dashboard else Icons.Outlined.Dashboard,
                                    contentDescription = "Dashboard"
                                )
                            },
                            label = { Text("Dashboard") },
                            modifier = Modifier.testTag("nav_dashboard")
                        )
                        NavigationBarItem(
                            selected = currentDest?.hasRoute<HistoryRoute>() == true,
                            onClick = { navigateTab(HistoryRoute) },
                            icon = {
                                Icon(
                                    if (currentDest?.hasRoute<HistoryRoute>() == true) Icons.Filled.History else Icons.Outlined.History,
                                    contentDescription = "History"
                                )
                            },
                            label = { Text("History") },
                            modifier = Modifier.testTag("nav_history")
                        )
                        NavigationBarItem(
                            selected = currentDest?.hasRoute<SettingsRoute>() == true,
                            onClick = { navigateTab(SettingsRoute) },
                            icon = {
                                Icon(
                                    if (currentDest?.hasRoute<SettingsRoute>() == true) Icons.Filled.Settings else Icons.Outlined.Settings,
                                    contentDescription = "Settings"
                                )
                            },
                            label = { Text("Settings") },
                            modifier = Modifier.testTag("nav_settings")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = NavySurface) {
                        NavigationRailItem(
                            selected = currentDest?.hasRoute<DashboardRoute>() == true,
                            onClick = { navigateTab(DashboardRoute) },
                            icon = { Icon(Icons.Filled.Dashboard, contentDescription = "Dashboard") },
                            label = { Text("Dashboard") }
                        )
                        NavigationRailItem(
                            selected = currentDest?.hasRoute<HistoryRoute>() == true,
                            onClick = { navigateTab(HistoryRoute) },
                            icon = { Icon(Icons.Filled.History, contentDescription = "History") },
                            label = { Text("History") }
                        )
                        NavigationRailItem(
                            selected = currentDest?.hasRoute<SettingsRoute>() == true,
                            onClick = { navigateTab(SettingsRoute) },
                            icon = { Icon(Icons.Filled.Settings, contentDescription = "Settings") },
                            label = { Text("Settings") }
                        )
                    }
                }

            Box(modifier = Modifier.weight(1f)) {
                NavHost(
                    navController = navController,
                    startDestination = DashboardRoute
                ) {
                    composable<DashboardRoute> {
                        DashboardScreen(
                            uiState = uiState,
                            onOpenSettings = { navigateTab(SettingsRoute) },
                            onOpenHistory = { navigateTab(HistoryRoute) },
                            onToggleSessionEnabled = viewModel::setSessionEnabled,
                            onUpdateSessionTime = viewModel::updateSessionTime,
                            onToggleSessionDestination = viewModel::toggleSessionDestination,
                            onAddDestination = { name, type, phone, link, pkg, sess ->
                                viewModel.addDestination(name, type, phone, link, pkg, sess)
                            },
                            onPickContact = launchContactPicker,
                            onDownloadNow = viewModel::downloadNow,
                            onShareNow = { viewModel.shareNow(it) },
                            onRunTest = viewModel::runTestWorkflow,
                            onClearTestProgress = viewModel::clearTestProgress,
                            onDispatchTextStep = viewModel::dispatchShareTextStep,
                            onDispatchAudioStep = viewModel::dispatchShareAudioStep,
                            onConfirmShareSent = viewModel::confirmShareSent,
                            onDismissShareBanner = viewModel::dismissShareConfirmation,
                            onTogglePlayAudio = viewModel::togglePlayAudio,
                            prefillContactName = prefillContactName,
                            prefillContactPhone = prefillContactPhone,
                            onClearPrefillContact = {
                                prefillContactName = ""
                                prefillContactPhone = ""
                            }
                        )
                    }

                    composable<HistoryRoute> {
                        HistoryScreen(
                            logs = uiState.logs,
                            playbackState = uiState.playbackState,
                            onTogglePlay = viewModel::togglePlayAudio,
                            onStopAudio = viewModel::stopAudio,
                            onShareManually = { session, path -> viewModel.shareNow(session, filePath = path) },
                            onConfirmSent = viewModel::confirmShareSent,
                            onDeleteAudioFile = viewModel::deleteAudioFile,
                            onDeleteLog = viewModel::deleteLog,
                            onClearHistory = viewModel::clearHistory
                        )
                    }

                    composable<SettingsRoute> {
                        SettingsScreen(
                            uiState = uiState,
                            onSetAutomationEnabled = viewModel::setAutomationEnabled,
                            onSetSessionEnabled = viewModel::setSessionEnabled,
                            onSetSessionAutoShare = viewModel::setSessionAutoShare,
                            onUpdateSessionTime = viewModel::updateSessionTime,
                            onAddDestination = { name, type, phone, link, pkg ->
                                viewModel.addDestination(name, type, phone, link, pkg, null)
                            },
                            onDeleteDestination = viewModel::deleteDestination,
                            onTestDestination = viewModel::testDestination,
                            onToggleSessionDestination = viewModel::toggleSessionDestination,
                            onPickContact = launchContactPicker,
                            onUpdateSessionMessage = viewModel::updateSessionMessage,
                            onRestoreDefaultMessages = viewModel::restoreDefaultMessages,
                            onUpdateSettings = viewModel::updateSettings,
                            onSetMissedBehavior = viewModel::setMissedSessionBehavior,
                            onPickCustomStorageFolder = { folderPickerLauncher.launch(null) },
                            onResetStorageToAppDefault = {
                                viewModel.updateSettings { it.copy(customStorageTreeUri = null) }
                            },
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onOpenExactAlarmSettings = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                                data = Uri.parse("package:${context.packageName}")
                                            }
                                        )
                                    }
                                }
                            },
                            onOpenBatteryOptimizationSettings = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                    )
                                }
                            },
                            onOpenAccessibilitySettings = {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                }
                            },
                            prefillContactName = prefillContactName,
                            prefillContactPhone = prefillContactPhone,
                            onClearPrefillContact = {
                                prefillContactName = ""
                                prefillContactPhone = ""
                            }
                        )
                    }
                }
            }
        }
    }
    }
}

private fun queryContactNameAndPhone(
    context: android.content.Context,
    contactUri: Uri
): Pair<String?, String?> {
    var name: String? = null
    var phone: String? = null
    runCatching {
        context.contentResolver.query(
            contactUri,
            arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getString(0)
                name = cursor.getString(1)
                context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                    "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                    arrayOf(id),
                    null
                )?.use { pCursor ->
                    if (pCursor.moveToFirst()) {
                        phone = pCursor.getString(0)
                    }
                }
            }
        }
    }
    return name to phone
}
