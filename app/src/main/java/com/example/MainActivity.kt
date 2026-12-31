package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Schedule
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOut
import com.example.data.AttendanceRepository
import com.example.data.UserRole
import com.example.ui.admin.AdminDashboardScreen
import com.example.ui.admin.AdminEmployeesAndAccountsScreen
import com.example.ui.admin.AdminLeavesReportsAuditScreen
import com.example.ui.admin.AdminSchedulesAndHolidaysScreen
import com.example.ui.admin.AdminViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.employee.EmployeeHistoryScreen
import com.example.ui.employee.EmployeeHomeScreen
import com.example.ui.employee.EmployeeLeaveScreen
import com.example.ui.employee.EmployeeNotificationsProfileScreen
import com.example.ui.employee.EmployeeViewModel
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.HdTaniTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HdTaniTheme {
                AppContent()
            }
        }
    }
}

@Composable
private fun AppContent() {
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
            AuthenticatedShell(user = user)
        }
    }
}

private data class NavTabItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@Composable
private fun AuthenticatedShell(user: FirebaseUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val repository = remember(user.uid) {
        val dbId = context.applicationContext.getString(R.string.firestore_database_id)
        AttendanceRepository(FirebaseFirestore.getInstance(dbId))
    }

    var resolvingRole by remember(user.uid) { mutableStateOf(true) }
    var isAdminUser by remember(user.uid) { mutableStateOf(false) }
    var showAdminMode by remember(user.uid) { mutableStateOf(false) }
    var profileName by remember(user.uid) {
        mutableStateOf(user.displayName?.takeIf { it.isNotBlank() } ?: user.email?.substringBefore("@") ?: "Pengguna")
    }

    LaunchedEffect(user.uid) {
        resolvingRole = true
        val profRes = repository.ensureUserProfile(user)
        val prof = profRes.getOrNull()
        val adminByDoc = repository.checkIsAdminDoc(user.uid)
        val admin = adminByDoc || prof?.role == UserRole.ADMIN.name
        isAdminUser = admin
        showAdminMode = admin
        if (!prof?.displayName.isNullOrBlank()) {
            profileName = prof!!.displayName
        }
        resolvingRole = false
    }

    if (resolvingRole) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = ForestGreen)
        }
        return
    }

    val doSignOut: () -> Unit = {
        signOut(credentialManager = credentialManager, scope = scope)
    }

    if (showAdminMode && isAdminUser) {
        val adminVm: AdminViewModel = viewModel(
            key = "admin_${user.uid}",
            factory = viewModelFactory {
                initializer {
                    val app = checkNotNull(this[APPLICATION_KEY])
                    val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                    AdminViewModel(AttendanceRepository(db), profileName)
                }
            }
        )
        AdminShell(
            viewModel = adminVm,
            onSwitchToEmployee = { showAdminMode = false },
            onSignOut = doSignOut
        )
    } else {
        val empVm: EmployeeViewModel = viewModel(
            key = "emp_${user.uid}",
            factory = viewModelFactory {
                initializer {
                    val app = checkNotNull(this[APPLICATION_KEY])
                    val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                    EmployeeViewModel(AttendanceRepository(db), user.uid, profileName)
                }
            }
        )
        EmployeeShell(
            viewModel = empVm,
            userEmail = user.email.orEmpty(),
            isAdminUser = isAdminUser,
            onSwitchToAdmin = { showAdminMode = true },
            onSignOut = doSignOut
        )
    }
}

@Composable
private fun EmployeeShell(
    viewModel: EmployeeViewModel,
    userEmail: String,
    isAdminUser: Boolean,
    onSwitchToAdmin: () -> Unit,
    onSignOut: () -> Unit
) {
    val tabs = listOf(
        NavTabItem("Beranda", Icons.Filled.Home, Icons.Outlined.Home),
        NavTabItem("Riwayat", Icons.Filled.History, Icons.Outlined.History),
        NavTabItem("Izin", Icons.Filled.EventNote, Icons.Outlined.EventNote),
        NavTabItem("Profil", Icons.Filled.Notifications, Icons.Outlined.Notifications)
    )
    var selectedTab by remember { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }
    val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()

    LaunchedEffect(feedback) {
        feedback?.let { (_, msg) ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    if (selectedTab != 0) {
        BackHandler { selectedTab = 0 }
    }

    AdaptiveNavScaffold(
        tabs = tabs,
        selectedTab = selectedTab,
        onSelectTab = { selectedTab = it },
        snackbarHostState = snackbarHostState
    ) { contentModifier ->
        when (selectedTab) {
            0 -> EmployeeHomeScreen(
                viewModel = viewModel,
                isAdminUser = isAdminUser,
                onSwitchToAdmin = onSwitchToAdmin,
                onOpenLeaveTab = { selectedTab = 2 },
                modifier = contentModifier
            )
            1 -> EmployeeHistoryScreen(viewModel = viewModel, modifier = contentModifier)
            2 -> EmployeeLeaveScreen(viewModel = viewModel, modifier = contentModifier)
            else -> EmployeeNotificationsProfileScreen(
                viewModel = viewModel,
                userEmail = userEmail,
                onSignOut = onSignOut,
                modifier = contentModifier
            )
        }
    }
}

@Composable
private fun AdminShell(
    viewModel: AdminViewModel,
    onSwitchToEmployee: () -> Unit,
    onSignOut: () -> Unit
) {
    val tabs = listOf(
        NavTabItem("Dashboard", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
        NavTabItem("Karyawan", Icons.Filled.Groups, Icons.Outlined.Groups),
        NavTabItem("Jadwal", Icons.Filled.Schedule, Icons.Outlined.Schedule),
        NavTabItem("Laporan", Icons.Filled.Assessment, Icons.Outlined.Assessment)
    )
    var selectedTab by remember { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()

    LaunchedEffect(feedback) {
        feedback?.let { (_, msg) ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    if (selectedTab != 0) {
        BackHandler { selectedTab = 0 }
    }

    AdaptiveNavScaffold(
        tabs = tabs,
        selectedTab = selectedTab,
        onSelectTab = { selectedTab = it },
        snackbarHostState = snackbarHostState
    ) { contentModifier ->
        when (selectedTab) {
            0 -> AdminDashboardScreen(
                viewModel = viewModel,
                onSwitchToEmployee = onSwitchToEmployee,
                onSignOut = onSignOut,
                modifier = contentModifier
            )
            1 -> AdminEmployeesAndAccountsScreen(viewModel = viewModel, modifier = contentModifier)
            2 -> AdminSchedulesAndHolidaysScreen(viewModel = viewModel, modifier = contentModifier)
            else -> AdminLeavesReportsAuditScreen(viewModel = viewModel, modifier = contentModifier)
        }
    }
}

@Composable
private fun AdaptiveNavScaffold(
    tabs: List<NavTabItem>,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    snackbarHostState: SnackbarHostState,
    content: @Composable (Modifier) -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp
        if (useRail) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = {
                    SnackbarHost(snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                },
                contentWindowInsets = WindowInsets.safeDrawing
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        tabs.forEachIndexed { idx, tab ->
                            NavigationRailItem(
                                selected = selectedTab == idx,
                                onClick = { onSelectTab(idx) },
                                icon = {
                                    Icon(
                                        imageVector = if (selectedTab == idx) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Box(
                        modifier = Modifier.weight(1f).fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        content(Modifier.widthIn(max = 920.dp))
                    }
                }
            }
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = {
                    SnackbarHost(snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                },
                bottomBar = {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        tabs.forEachIndexed { idx, tab ->
                            NavigationBarItem(
                                selected = selectedTab == idx,
                                onClick = { onSelectTab(idx) },
                                icon = {
                                    Icon(
                                        imageVector = if (selectedTab == idx) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                },
                contentWindowInsets = WindowInsets.safeDrawing
            ) { innerPadding ->
                content(Modifier.padding(innerPadding))
            }
        }
    }
}
