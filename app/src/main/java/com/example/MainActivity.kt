package com.example

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.call.CallViewModel
import com.example.data.model.UiState
import com.example.data.repository.ActiveProfileStore
import com.example.data.repository.VibeAiRepository
import com.example.data.repository.VibeRepository
import com.example.notifications.HiduNotificationManager
import com.example.ui.components.ProfileSwitcherSheet
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatRoomScreen
import com.example.ui.screens.ChatsListScreen
import com.example.ui.screens.CreatePostScreen
import com.example.ui.screens.CreateProfileDialog
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.GoogleEmailPasswordRecoveryDialog
import com.example.ui.screens.GoogleEmailVerificationRequiredScreen
import com.example.ui.screens.GoogleProfileSetupScreen
import com.example.ui.screens.HomeFeedScreen
import com.example.ui.screens.ProfileAccountsLoginScreen
import com.example.ui.screens.ProfileManagementScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ReelsPlayerScreen
import com.example.ui.screens.UsernamePasswordLoginSheet
import com.example.ui.screens.WebRtcCallOverlay
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.VibeTheme
import com.example.ui.viewmodel.VibeMainViewModel
import com.example.util.configureAppCheck
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

object VibeRoutes {
    const val HOME = "home"
    const val EXPLORE = "explore"
    const val CREATE = "create"
    const val CHATS = "chats"
    const val PROFILE = "profile"
    const val REELS = "reels"
    const val MANAGEMENT = "profile_management"
    const val CHAT_ROOM = "chat_room/{conversationId}"
    fun chatRoom(conversationId: String) = "chat_room/$conversationId"
}

class MainActivity : ComponentActivity() {

    private val _pendingConversationId = MutableStateFlow<String?>(null)
    val pendingConversationId: StateFlow<String?> = _pendingConversationId.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Mandatory App Check configuration with launch intent before UI/ViewModels
        configureAppCheck(this, intent)

        // Ensure Android notification channels exist before any message/call arrives
        HiduNotificationManager.ensureChannels(this)
        handleNotificationIntent(intent)

        enableEdgeToEdge()
        setContent {
            VibeRootApp(
                pendingConversationId = pendingConversationId,
                onConsumePendingConversation = { _pendingConversationId.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        val convId = intent?.getStringExtra(HiduNotificationManager.EXTRA_CONVERSATION_ID)
        if (!convId.isNullOrBlank()) {
            _pendingConversationId.value = convId
        }
    }
}

private fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
fun VibeRootApp(
    auth: FirebaseAuth = Firebase.auth,
    pendingConversationId: StateFlow<String?> = MutableStateFlow(null),
    onConsumePendingConversation: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        VibeTheme(darkTheme = true) {
            AuthScreen(onAuthSuccess = {})
        }
        return
    }

    // Strict verified Google email enforcement
    var isEmailVerified by remember(user.uid) { mutableStateOf(user.isEmailVerified) }
    var checkingVerification by remember(user.uid) { mutableStateOf(false) }
    var verificationStatusMsg by remember(user.uid) { mutableStateOf<String?>(null) }

    if (!isEmailVerified) {
        VibeTheme(darkTheme = true) {
            GoogleEmailVerificationRequiredScreen(
                email = user.email.orEmpty(),
                isChecking = checkingVerification,
                statusMessage = verificationStatusMsg,
                onSendVerificationEmail = {
                    scope.launch {
                        checkingVerification = true
                        verificationStatusMsg = null
                        try {
                            user.sendEmailVerification().await()
                            verificationStatusMsg = "Verification link sent to ${user.email}."
                        } catch (e: Exception) {
                            verificationStatusMsg = e.localizedMessage ?: "Unable to send verification email."
                        } finally {
                            checkingVerification = false
                        }
                    }
                },
                onRefreshVerification = {
                    scope.launch {
                        checkingVerification = true
                        verificationStatusMsg = null
                        try {
                            user.reload().await()
                            val verifiedNow = auth.currentUser?.isEmailVerified == true
                            isEmailVerified = verifiedNow
                            if (!verifiedNow) {
                                verificationStatusMsg = "Email is still unverified. Please complete verification and try again."
                            }
                        } catch (e: Exception) {
                            verificationStatusMsg = e.localizedMessage ?: "Failed to refresh account status."
                        } finally {
                            checkingVerification = false
                        }
                    }
                },
                onSignOut = {
                    scope.launch {
                        withContext(NonCancellable) {
                            runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
                            auth.signOut()
                        }
                    }
                }
            )
        }
        return
    }

    key(user.uid) {
        VibeAuthenticatedShell(
            firebaseUser = user,
            pendingConversationId = pendingConversationId,
            onConsumePendingConversation = onConsumePendingConversation
        )
    }
}

@Composable
fun VibeAuthenticatedShell(
    firebaseUser: FirebaseUser,
    pendingConversationId: StateFlow<String?>,
    onConsumePendingConversation: () -> Unit
) {
    val currentUserId = firebaseUser.uid
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val viewModel: VibeMainViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) as Application
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                VibeMainViewModel(
                    repository = VibeRepository(db),
                    profileStore = ActiveProfileStore(app),
                    aiRepository = VibeAiRepository(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val callViewModel: CallViewModel = viewModel(
        key = "call_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) as Application
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                CallViewModel(
                    application = app,
                    repository = VibeRepository(db),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val isDarkTheme by viewModel.isDarkTheme.collectAsStateWithLifecycle()
    val notifSoundEnabled by viewModel.notificationSoundEnabled.collectAsStateWithLifecycle()
    val notifVibrationEnabled by viewModel.notificationVibrationEnabled.collectAsStateWithLifecycle()
    val accountState by viewModel.userAccount.collectAsStateWithLifecycle()
    val myProfilesState by viewModel.myProfiles.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val loggedOutProfileIds by viewModel.loggedOutProfileIds.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notifications.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val callUiState by callViewModel.uiState.collectAsStateWithLifecycle()
    val pendingConvId by pendingConversationId.collectAsStateWithLifecycle()

    var showCreateProfileDialog by remember { mutableStateOf(false) }
    var loginSheetUsername by remember { mutableStateOf<String?>(null) }
    var recoveryUsername by remember { mutableStateOf<String?>(null) }
    var isAppInForeground by remember { mutableStateOf(true) }
    var activeViewingConversationId by remember { mutableStateOf<String?>(null) }

    // Sync Google Account metadata to Firestore upon login
    LaunchedEffect(currentUserId) {
        viewModel.syncGoogleUserAccount(firebaseUser)
    }

    // Request POST_NOTIFICATIONS on Android 13+ and register FCM device token
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(currentUserId) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        try {
            val token = FirebaseMessaging.getInstance().token.await()
            if (!token.isNullOrBlank()) {
                val deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
                viewModel.registerFcmToken(token, deviceLabel)
            }
        } catch (e: Exception) {
            Log.w("HiduFCM", "Could not fetch FCM token: ${e.message}")
        }
    }

    // Real-time presence observer: foreground/background transitions
    DisposableEffect(currentUserId) {
        val processLifecycle = ProcessLifecycleOwner.get().lifecycle
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    isAppInForeground = true
                    viewModel.updatePresence(true)
                }
                Lifecycle.Event.ON_STOP -> {
                    isAppInForeground = false
                    viewModel.updatePresence(false)
                }
                else -> Unit
            }
        }
        processLifecycle.addObserver(observer)
        onDispose {
            processLifecycle.removeObserver(observer)
        }
    }

    // Periodic 30-second presence heartbeat while app is in foreground
    LaunchedEffect(currentUserId, isAppInForeground, activeProfile?.id) {
        if (isAppInForeground) {
            while (true) {
                viewModel.updatePresence(true)
                delay(30_000L)
            }
        }
    }

    // Dispatch real Android notifications when new unread Firestore notifications arrive
    val seenNotifIds = remember(activeProfile?.id) { mutableSetOf<String>() }
    var initialNotifSnapshotLoaded by remember(activeProfile?.id) { mutableStateOf(false) }
    LaunchedEffect(notificationsState, notifSoundEnabled, notifVibrationEnabled, activeViewingConversationId) {
        val list = (notificationsState as? UiState.Success)?.data ?: return@LaunchedEffect
        if (!initialNotifSnapshotLoaded) {
            seenNotifIds.addAll(list.map { it.id })
            initialNotifSnapshotLoaded = true
            return@LaunchedEffect
        }
        list.filter { !it.isRead && seenNotifIds.add(it.id) }.forEach { notif ->
            when (notif.type) {
                "message", "reply" -> {
                    val suppressBecauseOpen = isAppInForeground &&
                        notif.conversationId.isNotBlank() &&
                        notif.conversationId == activeViewingConversationId
                    if (!suppressBecauseOpen) {
                        HiduNotificationManager.showMessageNotification(
                            context = context,
                            dedupId = notif.id,
                            title = "@${notif.actorUsername}",
                            body = notif.message,
                            conversationId = notif.conversationId,
                            soundEnabled = notifSoundEnabled,
                            vibrationEnabled = notifVibrationEnabled
                        )
                    }
                }
                "like", "comment", "follow" -> {
                    HiduNotificationManager.showActivityNotification(
                        context = context,
                        dedupId = notif.id,
                        title = "HIDU Activity",
                        body = notif.message,
                        soundEnabled = notifSoundEnabled,
                        vibrationEnabled = notifVibrationEnabled
                    )
                }
            }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val performSignOut: () -> Unit = {
        scope.launch {
            withContext(NonCancellable) {
                try {
                    viewModel.markOfflineSuspend()
                } catch (e: Exception) {
                    Log.w("HiduAuth", "Failed to mark offline before sign out: ${e.message}")
                }
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w("HiduAuth", "Failed to clear credential state: ${e.message}")
                } finally {
                    Firebase.auth.signOut()
                }
            }
        }
    }

    VibeTheme(darkTheme = isDarkTheme) {
        Box(modifier = Modifier.fillMaxSize()) {
            when (val profilesUi = myProfilesState) {
                is UiState.Loading -> {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        Box(contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is UiState.Error -> {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.padding(24.dp), contentAlignment = Alignment.Center) {
                            Text(profilesUi.message, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                is UiState.Success -> {
                    val profiles = profilesUi.data
                    val account = (accountState as? UiState.Success)?.data
                    val profile = activeProfile
                    val googleEmail = account?.email?.ifBlank { firebaseUser.email.orEmpty() }
                        ?: firebaseUser.email.orEmpty()
                    val googleDisplayName = account?.displayName?.ifBlank { firebaseUser.displayName.orEmpty() }
                        ?: firebaseUser.displayName.orEmpty()
                    val googlePhotoUrl = account?.photoUrl?.ifBlank { firebaseUser.photoUrl?.toString().orEmpty() }
                        ?: firebaseUser.photoUrl?.toString().orEmpty()

                    if (profiles.isEmpty()) {
                        GoogleProfileSetupScreen(
                            googleDisplayName = googleDisplayName,
                            googleEmail = googleEmail,
                            googlePhotoUrl = googlePhotoUrl,
                            isBusy = isBusy,
                            onCheckUsername = { viewModel.checkUsernameAvailability(it) },
                            onCreateFirstProfile = { username, displayName, bio, emoji, avatar, theme, mood, moodEmoji, password ->
                                viewModel.createProfile(
                                    username = username,
                                    displayName = displayName,
                                    bio = bio,
                                    avatarEmoji = emoji,
                                    avatarImage = avatar,
                                    cardTheme = theme,
                                    moodStatus = mood,
                                    moodEmoji = moodEmoji,
                                    password = password
                                )
                            },
                            onSignOut = performSignOut
                        )
                    } else if (profile == null) {
                        ProfileAccountsLoginScreen(
                            profiles = profiles,
                            googleEmail = googleEmail,
                            isBusy = isBusy,
                            onLoginWithPassword = { username, password, onSuccess, onError ->
                                viewModel.loginWithUsernameAndPassword(username, password, onSuccess, onError)
                            },
                            onRecoverPasswordClick = { prefill -> recoveryUsername = prefill },
                            onCreateNewProfileClick = { showCreateProfileDialog = true },
                            onSignOutRoot = performSignOut
                        )
                    } else {
                        val navController = rememberNavController()
                        val backStackEntry by navController.currentBackStackEntryAsState()
                        val currentRoute = backStackEntry?.destination?.route

                        // Track currently open chat conversation for notification suppression
                        LaunchedEffect(backStackEntry) {
                            activeViewingConversationId = if (currentRoute == VibeRoutes.CHAT_ROOM) {
                                backStackEntry?.arguments?.getString("conversationId")
                            } else {
                                null
                            }
                        }

                        // Navigate directly to a tapped message/missed-call notification conversation
                        LaunchedEffect(pendingConvId, profile.id) {
                            val targetConv = pendingConvId
                            if (!targetConv.isNullOrBlank()) {
                                navController.navigate(VibeRoutes.chatRoom(targetConv)) {
                                    launchSingleTop = true
                                }
                                onConsumePendingConversation()
                            }
                        }

                        var showSwitcherSheet by remember { mutableStateOf(false) }
                        var createInitialMode by remember { mutableStateOf("Post") }

                        val showBottomBar = currentRoute in setOf(
                            VibeRoutes.HOME,
                            VibeRoutes.EXPLORE,
                            VibeRoutes.CREATE,
                            VibeRoutes.CHATS,
                            VibeRoutes.PROFILE
                        )

                        Scaffold(
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            bottomBar = {
                                if (showBottomBar) {
                                    NavigationBar(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        windowInsets = WindowInsets.navigationBars
                                    ) {
                                        NavigationBarItem(
                                            selected = currentRoute == VibeRoutes.HOME,
                                            onClick = {
                                                navController.navigate(VibeRoutes.HOME) {
                                                    popUpTo(VibeRoutes.HOME) { saveState = true }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            },
                                            icon = {
                                                Icon(
                                                    if (currentRoute == VibeRoutes.HOME) Icons.Filled.Home else Icons.Outlined.Home,
                                                    contentDescription = "Home"
                                                )
                                            },
                                            label = { Text("Home") },
                                            modifier = Modifier.testTag("nav_home"),
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = CyberCyan,
                                                indicatorColor = ElectricPurple.copy(alpha = 0.25f)
                                            )
                                        )
                                        NavigationBarItem(
                                            selected = currentRoute == VibeRoutes.EXPLORE,
                                            onClick = {
                                                navController.navigate(VibeRoutes.EXPLORE) {
                                                    popUpTo(VibeRoutes.HOME) { saveState = true }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            },
                                            icon = {
                                                Icon(
                                                    if (currentRoute == VibeRoutes.EXPLORE) Icons.Filled.Explore else Icons.Outlined.Explore,
                                                    contentDescription = "Explore"
                                                )
                                            },
                                            label = { Text("Explore") },
                                            modifier = Modifier.testTag("nav_explore"),
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = CyberCyan,
                                                indicatorColor = ElectricPurple.copy(alpha = 0.25f)
                                            )
                                        )
                                        NavigationBarItem(
                                            selected = currentRoute == VibeRoutes.CREATE,
                                            onClick = {
                                                createInitialMode = "Post"
                                                navController.navigate(VibeRoutes.CREATE) {
                                                    popUpTo(VibeRoutes.HOME) { saveState = true }
                                                    launchSingleTop = true
                                                }
                                            },
                                            icon = {
                                                Surface(
                                                    color = ElectricPurple,
                                                    shape = CircleShape,
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(Icons.Filled.Add, contentDescription = "Create", tint = Color.White)
                                                    }
                                                }
                                            },
                                            label = { Text("Create") },
                                            modifier = Modifier.testTag("nav_create")
                                        )
                                        NavigationBarItem(
                                            selected = currentRoute == VibeRoutes.CHATS,
                                            onClick = {
                                                navController.navigate(VibeRoutes.CHATS) {
                                                    popUpTo(VibeRoutes.HOME) { saveState = true }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            },
                                            icon = {
                                                Icon(
                                                    if (currentRoute == VibeRoutes.CHATS) Icons.AutoMirrored.Filled.Chat else Icons.AutoMirrored.Outlined.Chat,
                                                    contentDescription = "Chats"
                                                )
                                            },
                                            label = { Text("Chats") },
                                            modifier = Modifier.testTag("nav_chats"),
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = CyberCyan,
                                                indicatorColor = ElectricPurple.copy(alpha = 0.25f)
                                            )
                                        )
                                        NavigationBarItem(
                                            selected = currentRoute == VibeRoutes.PROFILE,
                                            onClick = {
                                                navController.navigate(VibeRoutes.PROFILE) {
                                                    popUpTo(VibeRoutes.HOME) { saveState = true }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            },
                                            icon = {
                                                Icon(
                                                    if (currentRoute == VibeRoutes.PROFILE) Icons.Filled.Person else Icons.Outlined.Person,
                                                    contentDescription = "Profile"
                                                )
                                            },
                                            label = { Text("Profile") },
                                            modifier = Modifier.testTag("nav_profile"),
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = CyberCyan,
                                                indicatorColor = ElectricPurple.copy(alpha = 0.25f)
                                            )
                                        )
                                    }
                                }
                            }
                        ) { innerPadding ->
                            NavHost(
                                navController = navController,
                                startDestination = VibeRoutes.HOME,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            ) {
                                composable(VibeRoutes.HOME) {
                                    HomeFeedScreen(
                                        viewModel = viewModel,
                                        activeProfile = profile,
                                        onOpenSwitcher = { showSwitcherSheet = true },
                                        onOpenCreateStory = {
                                            createInitialMode = "Story"
                                            navController.navigate(VibeRoutes.CREATE)
                                        },
                                        onOpenCreatePost = {
                                            createInitialMode = "Post"
                                            navController.navigate(VibeRoutes.CREATE)
                                        },
                                        onOpenReels = { navController.navigate(VibeRoutes.REELS) },
                                        onOpenAudioRooms = { navController.navigate(VibeRoutes.EXPLORE) },
                                        onOpenConversation = { convId ->
                                            navController.navigate(VibeRoutes.chatRoom(convId))
                                        }
                                    )
                                }
                                composable(VibeRoutes.EXPLORE) {
                                    ExploreScreen(
                                        viewModel = viewModel,
                                        activeProfile = profile,
                                        onOpenConversation = { convId ->
                                            navController.navigate(VibeRoutes.chatRoom(convId))
                                        }
                                    )
                                }
                                composable(VibeRoutes.CREATE) {
                                    CreatePostScreen(
                                        viewModel = viewModel,
                                        activeProfile = profile,
                                        initialMode = createInitialMode,
                                        onPublished = {
                                            navController.navigate(VibeRoutes.HOME) {
                                                popUpTo(VibeRoutes.HOME) { inclusive = true }
                                            }
                                        }
                                    )
                                }
                                composable(VibeRoutes.CHATS) {
                                    ChatsListScreen(
                                        viewModel = viewModel,
                                        callViewModel = callViewModel,
                                        activeProfile = profile,
                                        onOpenConversation = { convId ->
                                            navController.navigate(VibeRoutes.chatRoom(convId))
                                        }
                                    )
                                }
                                composable(VibeRoutes.PROFILE) {
                                    ProfileScreen(
                                        viewModel = viewModel,
                                        activeProfile = profile,
                                        allMyProfiles = profiles,
                                        loggedOutProfileIds = loggedOutProfileIds,
                                        isDarkTheme = isDarkTheme,
                                        onOpenSwitcher = { showSwitcherSheet = true },
                                        onOpenProfileManagement = { navController.navigate(VibeRoutes.MANAGEMENT) },
                                        onOpenCreateProfile = { showCreateProfileDialog = true },
                                        onOpenLoginForProfile = { uname -> loginSheetUsername = uname }
                                    )
                                }
                                composable(VibeRoutes.REELS) {
                                    ReelsPlayerScreen(
                                        viewModel = viewModel,
                                        activeProfile = profile,
                                        onBack = { navController.popBackStack() },
                                        onCreateReel = {
                                            createInitialMode = "Reel"
                                            navController.navigate(VibeRoutes.CREATE)
                                        }
                                    )
                                }
                                composable(VibeRoutes.MANAGEMENT) {
                                    ProfileManagementScreen(
                                        viewModel = viewModel,
                                        googleEmail = googleEmail,
                                        googleDisplayName = googleDisplayName,
                                        googlePhotoUrl = googlePhotoUrl,
                                        isEmailVerified = firebaseUser.isEmailVerified,
                                        notificationSoundEnabled = notifSoundEnabled,
                                        notificationVibrationEnabled = notifVibrationEnabled,
                                        profiles = profiles,
                                        loggedOutProfileIds = loggedOutProfileIds,
                                        activeProfileId = profile.id,
                                        onBack = { navController.popBackStack() },
                                        onCreateProfileRequest = { showCreateProfileDialog = true },
                                        onOpenLoginSheet = { uname -> loginSheetUsername = uname },
                                        onRecoverPasswordClick = { uname -> recoveryUsername = uname },
                                        onSignOut = performSignOut
                                    )
                                }
                                composable(
                                    route = VibeRoutes.CHAT_ROOM,
                                    arguments = listOf(navArgument("conversationId") { type = NavType.StringType })
                                ) { entry ->
                                    val convId = entry.arguments?.getString("conversationId").orEmpty()
                                    ChatRoomScreen(
                                        mainViewModel = viewModel,
                                        callViewModel = callViewModel,
                                        activeProfile = profile,
                                        conversationId = convId,
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                            }
                        }

                        if (showSwitcherSheet) {
                            ProfileSwitcherSheet(
                                profiles = profiles,
                                loggedOutProfileIds = loggedOutProfileIds,
                                activeProfileId = profile.id,
                                googleEmail = googleEmail,
                                onSelectProfile = { viewModel.switchProfile(it) },
                                onLoginToProfile = { loginSheetUsername = it.username },
                                onLogoutProfile = { viewModel.logoutIndividualProfile(it) },
                                onAddExistingAccount = { loginSheetUsername = "" },
                                onCreateNewProfile = { showCreateProfileDialog = true },
                                onManageProfiles = { navController.navigate(VibeRoutes.MANAGEMENT) },
                                onDismiss = { showSwitcherSheet = false }
                            )
                        }
                    }

                    if (showCreateProfileDialog) {
                        CreateProfileDialog(
                            isBusy = isBusy,
                            onCheckUsername = { viewModel.checkUsernameAvailability(it) },
                            onCreate = { username, displayName, bio, emoji, theme, password ->
                                viewModel.createProfile(
                                    username = username,
                                    displayName = displayName,
                                    bio = bio,
                                    avatarEmoji = emoji,
                                    avatarImage = "",
                                    cardTheme = theme,
                                    moodStatus = "Vibing",
                                    moodEmoji = "🎧",
                                    password = password
                                ) {
                                    showCreateProfileDialog = false
                                }
                            },
                            onDismiss = { showCreateProfileDialog = false }
                        )
                    }

                    loginSheetUsername?.let { targetUsername ->
                        UsernamePasswordLoginSheet(
                            initialUsername = targetUsername,
                            isBusy = isBusy,
                            onLogin = { username, password, onSuccess, onError ->
                                viewModel.loginWithUsernameAndPassword(username, password, onSuccess, onError)
                            },
                            onForgotPassword = { prefill -> recoveryUsername = prefill },
                            onDismiss = { loginSheetUsername = null }
                        )
                    }

                    recoveryUsername?.let { targetUsername ->
                        GoogleEmailPasswordRecoveryDialog(
                            initialUsername = targetUsername,
                            googleEmailHint = googleEmail,
                            isBusy = isBusy,
                            onRecover = { username, newPassword, confirmedEmail, onSuccess, onError ->
                                viewModel.recoverPasswordWithGoogleEmail(
                                    username = username,
                                    newPassword = newPassword,
                                    confirmedEmail = confirmedEmail,
                                    onSuccess = onSuccess,
                                    onError = onError
                                )
                            },
                            onDismiss = { recoveryUsername = null }
                        )
                    }
                }
            }

            if (activeProfile == null) {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }

            // Full-screen WebRTC Voice & Video Call Overlay (active across all screens)
            WebRtcCallOverlay(
                callState = callUiState,
                onAcceptCall = { callViewModel.acceptIncomingCall() },
                onRejectCall = { callViewModel.rejectIncomingCall() },
                onEndCall = { callViewModel.endActiveCall() },
                onToggleMute = { callViewModel.toggleMute() },
                onToggleSpeaker = { callViewModel.toggleSpeaker() },
                onToggleCamera = { callViewModel.toggleCamera() },
                onSwitchCamera = { callViewModel.switchCamera() }
            )
        }
    }
}
