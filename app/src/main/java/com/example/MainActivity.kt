package com.example

import android.graphics.Color
import android.os.Bundle
import android.util.Log
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.biovault.ui.components.ReadOnlySeniorBadge
import com.example.biovault.ui.screens.*
import com.example.biovault.ui.theme.BioVaultTheme
import com.example.biovault.viewmodel.BioVaultViewModel

class MainActivity : FragmentActivity() {
    private val viewModel: BioVaultViewModel by viewModels()
    private var uncaughtCrashError by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            Log.e("BioVault", "Uncaught exception on thread ${thread.name}", throwable)
            val msg = "${throwable::class.java.simpleName}: ${throwable.localizedMessage ?: "Unknown startup error"}"
            runOnUiThread {
                uncaughtCrashError = msg
                viewModel.reportStartupError(msg)
            }
            if (thread.name != "main") {
                return@setDefaultUncaughtExceptionHandler
            }
            previousHandler?.uncaughtException(thread, throwable)
        }

        try {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
            )
        } catch (t: Throwable) {
            Log.w("BioVault", "enableEdgeToEdge fallback", t)
        }

        setContent {
            BioVaultTheme(
                themeMode = viewModel.themeMode,
                fontSize = viewModel.fontSize,
                fontStyle = viewModel.fontStyle
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground
                ) {
                    val activeError = uncaughtCrashError ?: viewModel.startupError
                    val user = viewModel.currentUser

                    when {
                        activeError != null -> {
                            StartupErrorCard(
                                errorMessage = activeError,
                                onRetry = {
                                    uncaughtCrashError = null
                                    viewModel.clearErrorAndResetSession()
                                }
                            )
                        }
                        !viewModel.isInitialized -> {
                            StartupLoadingView()
                        }
                        user == null -> {
                            LoginScreen(onLogin = { profile -> viewModel.login(profile) })
                        }
                        viewModel.needsPinSetup -> {
                            PinSetupScreen(
                                onPinConfigured = { pin, bio -> viewModel.configurePin(pin, bio) }
                            )
                        }
                        viewModel.isLocked -> {
                            LockScreen(
                                user = user,
                                correctPin = viewModel.savedPin ?: "123456",
                                biometricEnabled = viewModel.biometricEnabled,
                                onUnlockSuccess = { viewModel.unlockApp() },
                                onSwitchAccount = { viewModel.logout() }
                            )
                        }
                        else -> {
                            BioVaultMainApp(viewModel = viewModel)
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.clearExternalPickerLockSuppression()
    }

    override fun onStop() {
        super.onStop()
        viewModel.lockApp()
    }
}

@Composable
private fun StartupLoadingView() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_biovault_logo),
                contentDescription = "BioVault Logo",
                modifier = Modifier
                    .size(96.dp)
                    .clip(RoundedCornerShape(16.dp)),
                contentScale = ContentScale.Fit
            )
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            Text(
                text = "Starting BioVault...",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StartupErrorCard(
    errorMessage: String,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = "Startup Error",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(40.dp)
                )
                Text(
                    text = "BioVault Startup Issue",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onRetry,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("startup_error_retry_button")
                ) {
                    Text("Reset Session & Continue")
                }
            }
        }
    }
}

sealed class NavTab(val route: String, val title: String, val icon: ImageVector) {
    object Dashboard : NavTab("dashboard", "Dashboard", Icons.Default.Dashboard)
    object Equipment : NavTab("equipment", "Equipment", Icons.Default.Devices)
    object Stock : NavTab("stock", "Stock", Icons.Default.Inventory)
    object Status : NavTab("status", "Status", Icons.Default.Build)
    object Shipping : NavTab("shipping", "Shipping", Icons.Default.LocalShipping)
    object Log : NavTab("log", "Daily Log", Icons.Default.ReceiptLong)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BioVaultMainApp(viewModel: BioVaultViewModel) {
    var currentRoute by rememberSaveable { mutableStateOf("dashboard") }
    var previousRoute by rememberSaveable { mutableStateOf("dashboard") }

    BackHandler(enabled = currentRoute != "dashboard") {
        currentRoute = if (currentRoute == "chat" || currentRoute == "settings") previousRoute else "dashboard"
    }

    if (currentRoute == "chat") {
        TeamCommandChatScreen(
            viewModel = viewModel,
            onBack = { currentRoute = previousRoute }
        )
        return
    }

    if (currentRoute == "settings") {
        SettingsScreen(
            viewModel = viewModel,
            onBack = { currentRoute = previousRoute }
        )
        return
    }

    val pendingCommands = viewModel.chatMessages.count {
        (it.tag == "COMMAND" || it.tag == "URGENT") && it.ackedBy.isBlank()
    }

    val tabs = listOf(
        NavTab.Dashboard,
        NavTab.Equipment,
        NavTab.Stock,
        NavTab.Status,
        NavTab.Shipping,
        NavTab.Log
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("BioVault", fontWeight = FontWeight.Bold, maxLines = 1)
                        val user = viewModel.currentUser
                        if (user != null) {
                            Text(
                                "${user.hospitalLocation} • ${viewModel.syncStatus}",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            previousRoute = currentRoute
                            currentRoute = "chat"
                        },
                        modifier = Modifier.testTag("topbar_chat_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (pendingCommands > 0) {
                                    Badge { Text(pendingCommands.toString()) }
                                }
                            }
                        ) {
                            Icon(Icons.Default.Forum, contentDescription = "Team Command Chat")
                        }
                    }

                    IconButton(
                        onClick = {
                            previousRoute = currentRoute
                            currentRoute = "settings"
                        },
                        modifier = Modifier.testTag("topbar_settings_button")
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 8.dp
            ) {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = currentRoute == tab.route,
                        onClick = { currentRoute = tab.route },
                        icon = { Icon(tab.icon, contentDescription = tab.title) },
                        label = { Text(tab.title, maxLines = 1) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (viewModel.isSeniorEngineer) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        ReadOnlySeniorBadge()
                        Text(
                            text = "View-Only Modules • Command & Calls Active",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                color = MaterialTheme.colorScheme.background
            ) {
                when (currentRoute) {
                    "dashboard" -> DashboardScreen(
                        viewModel = viewModel,
                        onNavigate = { target ->
                            if (target == "chat" || target == "settings") previousRoute = currentRoute
                            currentRoute = target
                        }
                    )
                    "equipment" -> EquipmentScreen(viewModel = viewModel)
                    "stock" -> StockScreen(viewModel = viewModel)
                    "status" -> StatusScreen(viewModel = viewModel)
                    "shipping" -> ShippingScreen(viewModel = viewModel)
                    "log" -> LogScreen(viewModel = viewModel)
                }
            }
        }
    }
}
