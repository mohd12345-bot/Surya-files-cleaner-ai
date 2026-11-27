package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.model.CleanupCategoryType
import com.example.ui.components.BeforeAfterReportDialog
import com.example.ui.i18n.ProvideAppLocale
import com.example.ui.i18n.lString
import com.example.ui.navigation.NavRoutes
import com.example.ui.screens.CategoryDetailScreen
import com.example.ui.screens.CleanScreen
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.FilesScreen
import com.example.ui.screens.GmailScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PhotosScreen
import com.example.ui.screens.PremiumScreen
import com.example.ui.screens.PrivacyDashboardScreen
import com.example.ui.screens.RecycleBinScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SmsScreen
import com.example.ui.theme.SmartAiCleanerTheme
import com.example.ui.viewmodel.CleanerViewModel
import com.example.ui.viewmodel.ContactsViewModel
import com.example.ui.viewmodel.FileManagerViewModel
import com.example.ui.viewmodel.GmailViewModel

class MainActivity : ComponentActivity() {

    private val cleanerViewModel: CleanerViewModel by viewModels()
    private val contactsViewModel: ContactsViewModel by viewModels()
    private val gmailViewModel: GmailViewModel by viewModels()
    private val fileManagerViewModel: FileManagerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleOAuthIntent(intent)
        setContent {
            val prefs by cleanerViewModel.userPreferences.collectAsStateWithLifecycle()
            ProvideAppLocale(languageCode = prefs.languageCode) {
                SmartAiCleanerTheme(
                    themeMode = prefs.themeMode,
                    dynamicColor = prefs.dynamicColor
                ) {
                    SmartAiCleanerApp(
                        cleanerViewModel = cleanerViewModel,
                        contactsViewModel = contactsViewModel,
                        gmailViewModel = gmailViewModel,
                        fileManagerViewModel = fileManagerViewModel
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleOAuthIntent(intent)
    }

    private fun handleOAuthIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "com.aistudio.smartaicleaner.vktmrx" && data.host == "oauth2redirect") {
            gmailViewModel.handleOAuthCallback(data)
        }
    }
}

private data class BottomNavItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
private fun SmartAiCleanerApp(
    cleanerViewModel: CleanerViewModel,
    contactsViewModel: ContactsViewModel,
    gmailViewModel: GmailViewModel,
    fileManagerViewModel: FileManagerViewModel
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val cleanerState by cleanerViewModel.uiState.collectAsStateWithLifecycle()
    val prefs by cleanerViewModel.userPreferences.collectAsStateWithLifecycle()
    val protectedFolders by cleanerViewModel.protectedFolders.collectAsStateWithLifecycle()
    val recentReports by cleanerViewModel.recentReports.collectAsStateWithLifecycle()
    val contactsState by contactsViewModel.uiState.collectAsStateWithLifecycle()
    val contactBackups by contactsViewModel.backups.collectAsStateWithLifecycle()
    val gmailState by gmailViewModel.uiState.collectAsStateWithLifecycle()
    val filesState by fileManagerViewModel.uiState.collectAsStateWithLifecycle()
    val trashRecords by fileManagerViewModel.trashRecords.collectAsStateWithLifecycle()

    var photosInitialTab by remember { mutableIntStateOf(0) }

    // SAF Directory Picker (zero dangerous permissions!)
    val safFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            cleanerViewModel.onSafFolderAuthorized(uri)
        }
    }

    // Android Photo Picker (zero permissions!)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris ->
        if (uris.isNotEmpty()) {
            cleanerViewModel.onPhotosPicked(uris)
        }
    }

    // Surface status messages cleanly via Snackbar
    LaunchedEffect(cleanerState.statusMessage) {
        cleanerState.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            cleanerViewModel.clearStatusMessage()
        }
    }
    LaunchedEffect(contactsState.statusMessage) {
        contactsState.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            contactsViewModel.clearMessage()
        }
    }
    LaunchedEffect(gmailState.statusMessage) {
        gmailState.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            gmailViewModel.clearMessage()
        }
    }
    LaunchedEffect(filesState.statusMessage) {
        filesState.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            fileManagerViewModel.clearMessage()
        }
    }

    // Before/After Report Popup after real cleanup
    cleanerState.latestReport?.let { report ->
        BeforeAfterReportDialog(
            report = report,
            onDismiss = { cleanerViewModel.dismissLatestReport() }
        )
    }

    val navItems = remember {
        listOf(
            BottomNavItem(NavRoutes.HOME, R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
            BottomNavItem(NavRoutes.CLEAN, R.string.nav_clean, Icons.Rounded.CleaningServices, Icons.Outlined.CleaningServices, "nav_clean"),
            BottomNavItem(NavRoutes.PHOTOS, R.string.nav_photos, Icons.Rounded.PhotoLibrary, Icons.Outlined.PhotoLibrary, "nav_photos"),
            BottomNavItem(NavRoutes.FILES, R.string.nav_files, Icons.Rounded.Folder, Icons.Outlined.Folder, "nav_files"),
            BottomNavItem(NavRoutes.SETTINGS, R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showBottomBar = currentRoute in navItems.map { it.route }

    fun navigateTopTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = if (showBottomBar) WindowInsets.statusBars else WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    navItems.forEach { item ->
                        val selected = currentRoute == item.route
                        val label = lString(item.labelRes)
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateTopTab(item.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = label
                                )
                            },
                            label = { Text(label) },
                            modifier = Modifier.testTag(item.testTag)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = NavRoutes.HOME,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            composable(NavRoutes.HOME) {
                HomeScreen(
                    uiState = cleanerState,
                    authorizedFoldersCount = prefs.authorizedFolderUris.size,
                    onScanPhone = { cleanerViewModel.startFullScan() },
                    onCancelScan = { cleanerViewModel.cancelScan() },
                    onQuickClean = { navigateTopTab(NavRoutes.CLEAN) },
                    onRequestFolderAccess = { safFolderLauncher.launch(null) },
                    onOpenCategory = { cat ->
                        when (cat) {
                            CleanupCategoryType.JUNK_FILES -> navigateTopTab(NavRoutes.CLEAN)
                            CleanupCategoryType.DUPLICATE_PHOTOS -> {
                                photosInitialTab = 0
                                navigateTopTab(NavRoutes.PHOTOS)
                            }
                            CleanupCategoryType.SIMILAR_PHOTOS -> {
                                photosInitialTab = 1
                                navigateTopTab(NavRoutes.PHOTOS)
                            }
                            CleanupCategoryType.CONTACTS -> navController.navigate(NavRoutes.CONTACTS)
                            CleanupCategoryType.EMAIL -> navController.navigate(NavRoutes.GMAIL)
                            else -> {
                                cleanerViewModel.clearCategorySelection()
                                navController.navigate(NavRoutes.categoryDetail(cat.name))
                            }
                        }
                    },
                    onOpenSms = { navController.navigate(NavRoutes.SMS) },
                    onOpenRecycleBin = { navController.navigate(NavRoutes.RECYCLE_BIN) },
                    onOpenPrivacy = { navController.navigate(NavRoutes.PRIVACY) }
                )
            }

            composable(NavRoutes.CLEAN) {
                CleanScreen(
                    uiState = cleanerState,
                    recentReports = recentReports,
                    onScanNow = { cleanerViewModel.startFullScan() },
                    onCancelScan = { cleanerViewModel.cancelScan() },
                    onToggleJunk = { cleanerViewModel.toggleJunkSelection(it) },
                    onSelectAllJunk = { cleanerViewModel.selectAllJunk(it) },
                    onConfirmCleanJunk = { moveToTrash ->
                        val items = cleanerState.junkFiles.filter { it.uriString in cleanerState.selectedJunkUris }
                        cleanerViewModel.confirmCleanItems(items, moveToTrash, "Junk & Cache Cleanup")
                    },
                    onOpenContacts = { navController.navigate(NavRoutes.CONTACTS) },
                    onOpenGmail = { navController.navigate(NavRoutes.GMAIL) },
                    onOpenSms = { navController.navigate(NavRoutes.SMS) },
                    onOpenRecycleBin = { navController.navigate(NavRoutes.RECYCLE_BIN) }
                )
            }

            composable(NavRoutes.PHOTOS) {
                PhotosScreen(
                    uiState = cleanerState,
                    initialTab = photosInitialTab,
                    onPickPhotos = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onGrantFolderAccess = { safFolderLauncher.launch(null) },
                    onCancelScan = { cleanerViewModel.cancelScan() },
                    onToggleDuplicate = { cleanerViewModel.toggleDuplicateSelection(it) },
                    onKeepBestDuplicates = { cleanerViewModel.selectAllDuplicatesKeepBest() },
                    onDeselectAllDuplicates = { cleanerViewModel.deselectAllDuplicates() },
                    onToggleSimilar = { cleanerViewModel.toggleSimilarSelection(it) },
                    onKeepBestSimilar = { cleanerViewModel.selectAllSimilarKeepBest() },
                    onDeselectAllSimilar = { cleanerViewModel.deselectAllSimilar() },
                    onToggleFavorite = { cleanerViewModel.toggleFavorite(it) },
                    onConfirmClean = { items, moveToTrash, label ->
                        cleanerViewModel.confirmCleanItems(items, moveToTrash, label)
                    }
                )
            }

            composable(NavRoutes.FILES) {
                FilesScreen(
                    uiState = filesState,
                    authorizedFolders = prefs.authorizedFolderUris,
                    trashCount = trashRecords.size,
                    canNavigateUp = fileManagerViewModel.canNavigateUp(),
                    onNavigateUp = { fileManagerViewModel.navigateUp() },
                    onOpenWorkspace = { fileManagerViewModel.openLocalWorkspaceRoot() },
                    onOpenSafTree = { fileManagerViewModel.openSafTree(it) },
                    onMountSafFolder = { safFolderLauncher.launch(null) },
                    onOpenDirectory = { fileManagerViewModel.openNodeDirectory(it) },
                    onSearchChange = { fileManagerViewModel.updateSearch(it) },
                    onCategorySelect = { fileManagerViewModel.selectCategory(it) },
                    onSortSelect = { fileManagerViewModel.selectSort(it) },
                    onCreateFolder = { fileManagerViewModel.createNewFolder(it) },
                    onRename = { node, name -> fileManagerViewModel.renameNode(node, name) },
                    onCopy = { fileManagerViewModel.stageClipboard(it, isMove = false) },
                    onMove = { fileManagerViewModel.stageClipboard(it, isMove = true) },
                    onPasteHere = { fileManagerViewModel.pasteClipboardHere() },
                    onShare = { node ->
                        fileManagerViewModel.buildShareIntent(node)?.let { intent ->
                            runCatching { context.startActivity(Intent.createChooser(intent, "Share File")) }
                        }
                    },
                    onCompress = { fileManagerViewModel.compressNode(it) },
                    onExtract = { fileManagerViewModel.extractZipNode(it) },
                    onDeleteToTrash = { fileManagerViewModel.moveToRecycleBin(it) },
                    onOpenRecycleBin = { navController.navigate(NavRoutes.RECYCLE_BIN) }
                )
            }

            composable(NavRoutes.SETTINGS) {
                SettingsScreen(
                    prefs = prefs,
                    protectedFoldersCount = protectedFolders.size,
                    onThemeChange = { cleanerViewModel.setThemeMode(it) },
                    onDynamicColorToggle = { cleanerViewModel.setDynamicColor(it) },
                    onLanguageChange = { cleanerViewModel.setLanguage(it) },
                    onNotificationsToggle = { cleanerViewModel.setNotificationsEnabled(it) },
                    onOpenPrivacyDashboard = { navController.navigate(NavRoutes.PRIVACY) },
                    onOpenPremium = { navController.navigate(NavRoutes.PREMIUM) }
                )
            }

            composable(NavRoutes.CONTACTS) {
                ContactsScreen(
                    uiState = contactsState,
                    backups = contactBackups,
                    onScanContacts = { contactsViewModel.scanContacts() },
                    onToggleGroup = { contactsViewModel.toggleGroupSelection(it) },
                    onSelectPrimary = { gid, cid -> contactsViewModel.setPrimaryContact(gid, cid) },
                    onConfirmMerge = { contactsViewModel.confirmMergeSelected() },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(NavRoutes.GMAIL) {
                GmailScreen(
                    uiState = gmailState,
                    senderGroups = gmailViewModel.getSenderGroups(),
                    onConnectGmail = {
                        gmailViewModel.buildOAuthUri()?.let { authUri ->
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, authUri)) }
                        }
                    },
                    onDisconnect = { gmailViewModel.disconnect() },
                    onRefresh = { gmailViewModel.refreshEmails() },
                    onSelectCategory = { gmailViewModel.selectCategory(it) },
                    onToggleGroupBySender = { gmailViewModel.toggleGroupBySender() },
                    onToggleSelectEmail = { gmailViewModel.toggleEmailSelection(it) },
                    onSelectAll = { gmailViewModel.selectAllFiltered() },
                    onKeepSelected = { gmailViewModel.keepSelected() },
                    onArchiveSelected = { gmailViewModel.archiveSelected() },
                    onTrashSelected = { gmailViewModel.trashSelected() },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(NavRoutes.SMS) {
                SmsScreen(
                    messages = filesState.smsBackupMessages,
                    selectedCategory = filesState.selectedSmsCategory,
                    onSelectCategory = { fileManagerViewModel.selectSmsCategory(it) },
                    onImportSmsXml = { fileManagerViewModel.importSmsBackupXml(it) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(NavRoutes.RECYCLE_BIN) {
                RecycleBinScreen(
                    records = trashRecords,
                    onRestore = { fileManagerViewModel.restoreTrashItem(it) },
                    onDeletePermanently = { fileManagerViewModel.permanentlyDeleteTrashItem(it) },
                    onEmptyAll = { fileManagerViewModel.emptyRecycleBin() },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(NavRoutes.PRIVACY) {
                PrivacyDashboardScreen(
                    authorizedFoldersCount = prefs.authorizedFolderUris.size,
                    gmailConnected = gmailState.accountState.isConnected,
                    protectedFolders = protectedFolders,
                    onAddProtectedFolder = { name -> cleanerViewModel.addProtectedFolder(name.lowercase(), name) },
                    onRemoveProtectedFolder = { cleanerViewModel.removeProtectedFolder(it) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(NavRoutes.PREMIUM) {
                PremiumScreen(
                    prefs = prefs,
                    onActivatePlan = { label, trial -> cleanerViewModel.activateSubscription(label, trial) },
                    onRestorePurchases = { cleanerViewModel.restorePurchases() },
                    onCancelSubscription = { cleanerViewModel.cancelSubscriptionLocally() },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = NavRoutes.CATEGORY_DETAIL,
                arguments = listOf(navArgument("category") { type = NavType.StringType })
            ) { backStackEntry ->
                val catName = backStackEntry.arguments?.getString("category") ?: CleanupCategoryType.DOWNLOADS.name
                val cat = runCatching { CleanupCategoryType.valueOf(catName) }.getOrDefault(CleanupCategoryType.DOWNLOADS)
                CategoryDetailScreen(
                    category = cat,
                    items = cleanerState.itemsForCategory(cat),
                    selectedUris = cleanerState.selectedCategoryUris,
                    onToggleSelect = { cleanerViewModel.toggleCategoryItemSelection(it) },
                    onGrantFolderAccess = { safFolderLauncher.launch(null) },
                    onConfirmClean = { items, moveToTrash, label ->
                        cleanerViewModel.confirmCleanItems(items, moveToTrash, label)
                    },
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
