package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.performSignOut
import com.example.data.AquaRepository
import com.example.data.DutyStatus
import com.example.data.NotificationHelper
import com.example.data.UiState
import com.example.ui.AppRoute
import com.example.ui.AquaViewModel
import com.example.ui.components.AquaEmptyState
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AdminSettingsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ExcelReportsScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.RoomSetupScreen
import com.example.ui.screens.RoommatesAndLeaderboardScreen
import com.example.ui.screens.VerificationsScreen
import com.example.ui.theme.AquaDutyTheme
import com.example.ui.theme.StatusRejected
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationHelper.ensureChannel(this)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        setContent {
            AquaDutyTheme {
                AquaDutyRoot()
            }
        }
    }
}

@Composable
private fun AquaDutyRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            val viewModel: AquaViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                        val repo = AquaRepository(db)
                        AquaViewModel(
                            repository = repo,
                            currentUserId = user.uid,
                            userDisplayName = user.displayName.orEmpty(),
                            userEmail = user.email.orEmpty(),
                            userPhotoUrl = user.photoUrl?.toString().orEmpty(),
                            appContext = app.applicationContext
                        )
                    }
                }
            )
            AuthenticatedAquaApp(
                viewModel = viewModel,
                userEmail = user.email.orEmpty(),
                userPhotoUrl = user.photoUrl?.toString().orEmpty()
            )
        }
    }
}

private data class NavTab(
    val route: AppRoute,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val primaryTabs = listOf(
    NavTab(AppRoute.DASHBOARD, "Home", Icons.Filled.Home, Icons.Outlined.Home),
    NavTab(AppRoute.ROOMMATES, "Members", Icons.Filled.Groups, Icons.Outlined.Groups),
    NavTab(AppRoute.VERIFICATIONS, "Verify", Icons.Filled.VerifiedUser, Icons.Outlined.VerifiedUser),
    NavTab(AppRoute.HISTORY, "History", Icons.Filled.History, Icons.Outlined.History),
    NavTab(AppRoute.PROFILE, "Profile", Icons.Filled.Person, Icons.Outlined.Person)
)

@Composable
private fun AuthenticatedAquaApp(
    viewModel: AquaViewModel,
    userEmail: String,
    userPhotoUrl: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val roomsState by viewModel.roomsState.collectAsStateWithLifecycle()
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val activeRoom by viewModel.activeRoom.collectAsStateWithLifecycle()
    val members by viewModel.membersState.collectAsStateWithLifecycle()
    val duties by viewModel.dutiesState.collectAsStateWithLifecycle()
    val approvals by viewModel.approvalsState.collectAsStateWithLifecycle()
    val notifications by viewModel.notificationsState.collectAsStateWithLifecycle()
    val activities by viewModel.activityLogsState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var currentRoute by rememberSaveable { mutableStateOf(AppRoute.DASHBOARD) }
    var lastErrorToast by remember { mutableStateOf(false) }

    // Request POST_NOTIFICATIONS once on API 33+ after sign-in
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.toastEvents.collect { event ->
            lastErrorToast = event.isError
            snackbarHostState.showSnackbar(event.message)
        }
    }

    val pendingForMeCount = remember(duties, viewModel.currentUserId) {
        duties.count {
            it.parsedStatus == DutyStatus.PENDING_VERIFICATION &&
                it.assignedUserId != viewModel.currentUserId &&
                viewModel.currentUserId !in it.approvedByUids &&
                viewModel.currentUserId !in it.rejectedByUids
        }
    }
    val unreadNotifCount = remember(notifications, viewModel.currentUserId) {
        notifications.count {
            (it.targetUid == "ALL" || it.targetUid == viewModel.currentUserId) &&
                viewModel.currentUserId !in it.readByUids
        }
    }

    val orderedMembers = remember(activeRoom, members) { viewModel.orderedActiveMembers() }
    val profile = (profileState as? UiState.Success)?.data
    val displayName = viewModel.currentDisplayName()
    val mobile = viewModel.currentMobile()

    val snackbarHost: @Composable () -> Unit = {
        SnackbarHost(snackbarHostState) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = if (lastErrorToast) StatusRejected else MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface
            )
        }
    }

    when (val rState = roomsState) {
        UiState.Loading -> {
            Scaffold(snackbarHost = snackbarHost) { pad ->
                Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            return
        }
        is UiState.Error -> {
            Scaffold(snackbarHost = snackbarHost) { pad ->
                Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                    AquaEmptyState(
                        title = "Unable to load rooms",
                        subtitle = rState.message,
                        actionLabel = "Sign Out",
                        onAction = { performSignOut(credentialManager, scope) }
                    )
                }
            }
            return
        }
        is UiState.Success -> {
            val allRooms = rState.data
            val room = activeRoom
            if (allRooms.isEmpty() || room == null || currentRoute == AppRoute.CREATE_JOIN_ROOM) {
                RoomSetupScreen(
                    defaultDisplayName = profile?.displayName?.ifBlank { displayName } ?: displayName,
                    defaultMobile = mobile,
                    isBusy = isBusy,
                    canNavigateBack = allRooms.isNotEmpty(),
                    onBack = { currentRoute = AppRoute.DASHBOARD },
                    onCreateRoom = { roomName, name, phone ->
                        viewModel.createRoom(roomName, name, phone) {
                            currentRoute = AppRoute.DASHBOARD
                        }
                    },
                    onJoinRoom = { code, name, phone ->
                        viewModel.joinRoom(code, name, phone) {
                            currentRoute = AppRoute.DASHBOARD
                        }
                    }
                )
                return
            }

            val isAdmin = room.adminUid == viewModel.currentUserId
            val isSecondaryScreen = currentRoute in listOf(
                AppRoute.NOTIFICATIONS,
                AppRoute.ADMIN_DASHBOARD,
                AppRoute.ADMIN_SETTINGS,
                AppRoute.EXCEL_REPORTS
            )

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 700.dp && !isSecondaryScreen
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = snackbarHost,
                    bottomBar = {
                        if (!isSecondaryScreen && !useRail) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 2.dp
                            ) {
                                primaryTabs.forEach { tab ->
                                    val selected = currentRoute == tab.route ||
                                        (tab.route == AppRoute.ROOMMATES && currentRoute == AppRoute.LEADERBOARD)
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentRoute = tab.route },
                                        icon = {
                                            if (tab.route == AppRoute.VERIFICATIONS && pendingForMeCount > 0) {
                                                BadgedBox(badge = { Badge { Text("$pendingForMeCount") } }) {
                                                    Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, tab.label)
                                                }
                                            } else {
                                                Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, tab.label)
                                            }
                                        },
                                        label = { Text(tab.label, maxLines = 1) }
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
                        if (useRail) {
                            NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                                primaryTabs.forEach { tab ->
                                    val selected = currentRoute == tab.route ||
                                        (tab.route == AppRoute.ROOMMATES && currentRoute == AppRoute.LEADERBOARD)
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { currentRoute = tab.route },
                                        icon = {
                                            if (tab.route == AppRoute.VERIFICATIONS && pendingForMeCount > 0) {
                                                BadgedBox(badge = { Badge { Text("$pendingForMeCount") } }) {
                                                    Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, tab.label)
                                                }
                                            } else {
                                                Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, tab.label)
                                            }
                                        },
                                        label = { Text(tab.label) }
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Box(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
                                Crossfade(targetState = currentRoute, label = "route") { route ->
                                    when (route) {
                                        AppRoute.DASHBOARD -> DashboardScreen(
                                            currentUserId = viewModel.currentUserId,
                                            currentUserName = displayName,
                                            room = room,
                                            members = members,
                                            orderedMembers = orderedMembers,
                                            duties = duties,
                                            activities = activities,
                                            unreadCount = unreadNotifCount,
                                            isBusy = isBusy,
                                            onSubmitWaterDone = viewModel::submitWaterDone,
                                            onNavigate = { currentRoute = it },
                                            onCopyToast = { msg -> viewModel.showToast(msg) }
                                        )
                                        AppRoute.ROOMMATES -> RoommatesAndLeaderboardScreen(
                                            room = room,
                                            orderedMembers = orderedMembers,
                                            initialTab = 0,
                                            onToast = { msg -> viewModel.showToast(msg) }
                                        )
                                        AppRoute.LEADERBOARD -> RoommatesAndLeaderboardScreen(
                                            room = room,
                                            orderedMembers = orderedMembers,
                                            initialTab = 1,
                                            onToast = { msg -> viewModel.showToast(msg) }
                                        )
                                        AppRoute.VERIFICATIONS -> VerificationsScreen(
                                            currentUserId = viewModel.currentUserId,
                                            room = room,
                                            duties = duties,
                                            members = members,
                                            isBusy = isBusy,
                                            onAccept = viewModel::approveDuty,
                                            onReject = viewModel::rejectDuty,
                                            onAdminResolve = viewModel::adminVerifyDuty
                                        )
                                        AppRoute.HISTORY -> HistoryScreen(
                                            duties = duties,
                                            members = members
                                        )
                                        AppRoute.NOTIFICATIONS -> NotificationsScreen(
                                            currentUserId = viewModel.currentUserId,
                                            notifications = notifications,
                                            onBack = { currentRoute = AppRoute.DASHBOARD },
                                            onMarkRead = viewModel::markNotificationRead
                                        )
                                        AppRoute.ADMIN_DASHBOARD -> AdminDashboardScreen(
                                            room = room,
                                            orderedMembers = orderedMembers,
                                            duties = duties,
                                            isBusy = isBusy,
                                            onBack = { currentRoute = AppRoute.DASHBOARD },
                                            onNavigate = { currentRoute = it },
                                            onMoveRotation = viewModel::adminMoveRotationItem,
                                            onAssignNow = viewModel::adminAssignNext,
                                            onRemoveMember = viewModel::adminRemoveMember,
                                            onResolveDuty = viewModel::adminVerifyDuty
                                        )
                                        AppRoute.ADMIN_SETTINGS -> AdminSettingsScreen(
                                            room = room,
                                            activeMemberCount = orderedMembers.size,
                                            isBusy = isBusy,
                                            onBack = { currentRoute = AppRoute.ADMIN_DASHBOARD },
                                            onSave = { name, rule, min, hour ->
                                                viewModel.adminUpdateSettings(name, rule, min, hour)
                                            }
                                        )
                                        AppRoute.EXCEL_REPORTS -> ExcelReportsScreen(
                                            room = room,
                                            members = members,
                                            duties = duties,
                                            approvals = approvals,
                                            onBack = { currentRoute = AppRoute.ADMIN_DASHBOARD },
                                            onBuildReport = viewModel::buildExcelReport,
                                            onToast = { msg, isErr -> viewModel.showToast(msg, isErr) }
                                        )
                                        AppRoute.PROFILE -> ProfileScreen(
                                            displayName = displayName,
                                            email = userEmail,
                                            mobileNumber = mobile,
                                            photoUrl = userPhotoUrl,
                                            activeRoom = room,
                                            allRooms = allRooms,
                                            myMember = members.firstOrNull { it.uid == viewModel.currentUserId },
                                            isAdmin = isAdmin,
                                            isBusy = isBusy,
                                            onSaveProfile = viewModel::updateProfile,
                                            onSelectRoom = { id ->
                                                viewModel.selectRoom(id)
                                                currentRoute = AppRoute.DASHBOARD
                                            },
                                            onNavigate = { currentRoute = it },
                                            onSignOut = { performSignOut(credentialManager, scope) }
                                        )
                                        AppRoute.CREATE_JOIN_ROOM -> Unit
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
