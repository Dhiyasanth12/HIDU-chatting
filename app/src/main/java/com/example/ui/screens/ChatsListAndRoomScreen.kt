package com.example.ui.screens

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.call.CallViewModel
import com.example.data.model.ChatMessage
import com.example.data.model.PresenceHelper
import com.example.data.model.UiState
import com.example.data.model.VibeProfile
import com.example.data.repository.VibeAiRepository
import com.example.data.repository.VibeRepository
import com.example.ui.components.MediaContentView
import com.example.ui.components.ProfileAvatar
import com.example.ui.components.VibeEmptyState
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.EmeraldCloseFriend
import com.example.ui.theme.HotMagenta
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.SolarGold
import com.example.ui.theme.VibeChatThemes
import com.example.ui.theme.chatThemeForId
import com.example.ui.viewmodel.ChatViewModel
import com.example.ui.viewmodel.VibeMainViewModel
import com.example.util.ImageUtils
import com.example.util.VoiceRecorderPlayer
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay

@Composable
fun ChatsListScreen(
    viewModel: VibeMainViewModel,
    callViewModel: CallViewModel,
    activeProfile: VibeProfile,
    onOpenConversation: (String) -> Unit
) {
    val context = LocalContext.current
    val conversationsState by viewModel.conversations.collectAsStateWithLifecycle()
    val discoverState by viewModel.discoverProfiles.collectAsStateWithLifecycle()
    val myProfilesState by viewModel.myProfiles.collectAsStateWithLifecycle()
    val callHistory by callViewModel.callHistory.collectAsStateWithLifecycle()

    var showNewChatSheet by remember { mutableStateOf(false) }
    var showNewGroupDialog by remember { mutableStateOf(false) }
    var showVibeAiSheet by remember { mutableStateOf(false) }
    var showCallHistorySheet by remember { mutableStateOf(false) }
    var pendingCallBack by remember { mutableStateOf<Pair<VibeProfile, Pair<String, Boolean>>?>(null) }

    val callBackPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val pending = pendingCallBack ?: return@rememberLauncherForActivityResult
        pendingCallBack = null
        val isVideo = pending.second.second
        val micOk = results[Manifest.permission.RECORD_AUDIO] == true
        val camOk = !isVideo || results[Manifest.permission.CAMERA] == true
        if (micOk && camOk) {
            callViewModel.startOutgoingCall(
                callerProfile = activeProfile,
                calleeProfile = pending.first,
                conversationId = pending.second.first,
                isVideo = isVideo
            )
        } else {
            Toast.makeText(
                context,
                if (isVideo) "Microphone & camera permissions are required for video calls"
                else "Microphone permission is required for voice calls",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val allProfiles = remember(discoverState, myProfilesState, activeProfile.id) {
        ((discoverState as? UiState.Success)?.data.orEmpty() +
            (myProfilesState as? UiState.Success)?.data.orEmpty())
            .distinctBy { it.id }
            .filter { it.id != activeProfile.id && !it.isDeactivated }
    }
    val profilesById = remember(allProfiles) { allProfiles.associateBy { it.id } }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("HIDU Chats", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Text("@${activeProfile.username} inbox", style = MaterialTheme.typography.labelSmall, color = NeonViolet)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = ElectricPurple.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .testTag("open_vibe_ai_chat_button")
                        .clickable { showVibeAiSheet = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = "HiduAI Assistant", tint = CyberCyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("HiduAI", style = MaterialTheme.typography.labelLarge, color = CyberCyan)
                    }
                }
                IconButton(
                    onClick = { showCallHistorySheet = true },
                    modifier = Modifier.testTag("open_call_history_button")
                ) {
                    Icon(Icons.Default.History, contentDescription = "Call history", tint = CyberCyan)
                }
                IconButton(onClick = { showNewGroupDialog = true }) {
                    Icon(Icons.Default.GroupAdd, contentDescription = "New group chat")
                }
                IconButton(
                    onClick = { showNewChatSheet = true },
                    modifier = Modifier.testTag("new_chat_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "New chat")
                }
            }
        }

        when (val state = conversationsState) {
            is UiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                VibeEmptyState(Icons.AutoMirrored.Filled.Chat, "Chat Error", state.message)
            }
            is UiState.Success -> {
                if (state.data.isEmpty()) {
                    VibeEmptyState(
                        icon = Icons.AutoMirrored.Filled.Chat,
                        title = "No Conversations Yet",
                        subtitle = "Start a real-time 1:1 or group chat with voice/video calls, disappearing timers, voice notes, and HiduAI.",
                        actionLabel = "Start Chat",
                        onAction = { showNewChatSheet = true }
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(state.data, key = { it.id }) { conv ->
                            val peerProfileId = if (!conv.isGroup) {
                                conv.participantProfileIds.firstOrNull { it != activeProfile.id }
                            } else null
                            val peerProfile = peerProfileId?.let { profilesById[it] }
                            val otherName = if (conv.isGroup) {
                                conv.groupName.ifBlank { "HIDU Group" }
                            } else {
                                peerProfile?.displayName
                                    ?: conv.participantNames.entries.firstOrNull { it.key != activeProfile.id }?.value
                                    ?: activeProfile.displayName
                            }
                            val peerOnline = peerProfile?.isCurrentlyOnline() == true
                            val othersTyping = conv.typingProfileIds.any { it != activeProfile.id }
                            val lastTime = PresenceHelper.formatMessageTime(conv.updatedAt)

                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                                    .clickable { onOpenConversation(conv.id) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ProfileAvatar(
                                        avatarImage = peerProfile?.avatarImage.orEmpty(),
                                        avatarEmoji = if (conv.isGroup) "👥" else peerProfile?.avatarEmoji ?: "💬",
                                        cardTheme = peerProfile?.cardTheme ?: if (conv.chatTheme == "neon_cyan") "cyber_cyan" else "electric_purple",
                                        size = 50.dp,
                                        isOnline = peerOnline
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = otherName,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (conv.disappearingSeconds > 0) {
                                                Spacer(Modifier.width(6.dp))
                                                Icon(Icons.Default.Timer, contentDescription = "Disappearing", tint = CyberCyan, modifier = Modifier.size(14.dp))
                                            }
                                        }
                                        Text(
                                            text = when {
                                                othersTyping -> "typing..."
                                                conv.lastMessage.isNotBlank() -> conv.lastMessage
                                                peerProfile != null -> peerProfile.formattedPresence()
                                                else -> "Tap to chat"
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (othersTyping) CyberCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (peerProfile != null) {
                                            Text(
                                                text = peerProfile.formattedPresence(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (peerOnline) EmeraldCloseFriend else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                            )
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        if (lastTime.isNotBlank()) {
                                            Text(
                                                text = lastTime,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(Modifier.height(4.dp))
                                        }
                                        Surface(
                                            color = SolarGold.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(50)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(Icons.Default.LocalFireDepartment, contentDescription = "Streak", tint = SolarGold, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(3.dp))
                                                Text("${conv.streakCount}", style = MaterialTheme.typography.labelSmall, color = SolarGold)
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
    }

    if (showNewChatSheet) {
        NewDirectChatSheet(
            profiles = allProfiles,
            selfProfile = activeProfile,
            onSelectProfile = { target ->
                showNewChatSheet = false
                viewModel.startDirectChat(target, onOpenConversation)
            },
            onDismiss = { showNewChatSheet = false }
        )
    }

    if (showNewGroupDialog) {
        CreateGroupDialog(
            profiles = allProfiles,
            onCreate = { name, members ->
                showNewGroupDialog = false
                viewModel.createGroupChat(members, name, onOpenConversation)
            },
            onDismiss = { showNewGroupDialog = false }
        )
    }

    if (showVibeAiSheet) {
        StandaloneVibeAiDialog(onDismiss = { showVibeAiSheet = false })
    }

    if (showCallHistorySheet) {
        CallHistoryBottomSheet(
            currentUserId = viewModel.currentUserId,
            callHistory = callHistory,
            onCallBack = { session, isVideo ->
                showCallHistorySheet = false
                val targetProfileId = if (session.callerUid == viewModel.currentUserId) session.calleeProfileId else session.callerProfileId
                val targetUid = if (session.callerUid == viewModel.currentUserId) session.calleeUid else session.callerUid
                val targetName = if (session.callerUid == viewModel.currentUserId) session.calleeName else session.callerName
                val targetAvatar = if (session.callerUid == viewModel.currentUserId) session.calleeAvatar else session.callerAvatar
                val resolvedPeer = profilesById[targetProfileId] ?: VibeProfile(
                    id = targetProfileId,
                    ownerUid = targetUid,
                    displayName = targetName,
                    avatarImage = targetAvatar
                )
                val needed = buildList {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                        add(Manifest.permission.RECORD_AUDIO)
                    }
                    if (isVideo && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                        add(Manifest.permission.CAMERA)
                    }
                }
                if (needed.isEmpty()) {
                    callViewModel.startOutgoingCall(activeProfile, resolvedPeer, session.conversationId, isVideo)
                } else {
                    pendingCallBack = resolvedPeer to (session.conversationId to isVideo)
                    callBackPermissionLauncher.launch(needed.toTypedArray())
                }
            },
            onDismiss = { showCallHistorySheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatRoomScreen(
    mainViewModel: VibeMainViewModel,
    callViewModel: CallViewModel,
    activeProfile: VibeProfile,
    conversationId: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val chatViewModel: ChatViewModel = viewModel(
        key = "${mainViewModel.currentUserId}_$conversationId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) as Application
                val dbId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                ChatViewModel(VibeRepository(db), VibeAiRepository(), mainViewModel.currentUserId, conversationId)
            }
        }
    )

    val conversationsState by mainViewModel.conversations.collectAsStateWithLifecycle()
    val discoverState by mainViewModel.discoverProfiles.collectAsStateWithLifecycle()
    val myProfilesState by mainViewModel.myProfiles.collectAsStateWithLifecycle()
    val conversation = ((conversationsState as? UiState.Success)?.data.orEmpty())
        .firstOrNull { it.id == conversationId }
    val messagesState by chatViewModel.messages.collectAsStateWithLifecycle()
    val smartRepliesState by chatViewModel.smartRepliesState.collectAsStateWithLifecycle()
    val rewriteState by chatViewModel.rewriteState.collectAsStateWithLifecycle()
    val aiAssistantState by chatViewModel.aiAssistantState.collectAsStateWithLifecycle()

    val knownProfiles = remember(discoverState, myProfilesState) {
        ((discoverState as? UiState.Success)?.data.orEmpty() +
            (myProfilesState as? UiState.Success)?.data.orEmpty())
            .associateBy { it.id }
    }
    val recipientProfiles = remember(conversation, knownProfiles, activeProfile.id) {
        conversation?.participantProfileIds
            ?.filter { it != activeProfile.id }
            ?.mapNotNull { knownProfiles[it] }
            .orEmpty()
    }
    val peerProfile = remember(conversation, recipientProfiles) {
        if (conversation != null && !conversation.isGroup) recipientProfiles.firstOrNull() else null
    }

    var inputText by remember { mutableStateOf("") }
    var replyingTo by remember { mutableStateOf<ChatMessage?>(null) }
    var selectedMessageForActions by remember { mutableStateOf<ChatMessage?>(null) }
    var forwardingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showTimerMenu by remember { mutableStateOf(false) }
    var showAiAssistantSheet by remember { mutableStateOf(false) }
    var pendingCallIsVideo by remember { mutableStateOf<Boolean?>(null) }

    // Voice recorder & player
    val voiceHelper = remember(context) { VoiceRecorderPlayer(context) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var playingMsgId by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            voiceHelper.stopRecording()
            voiceHelper.stopPlayback()
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            isRecordingVoice = voiceHelper.startRecording()
        }
    }

    val callPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val isVideo = pendingCallIsVideo ?: return@rememberLauncherForActivityResult
        pendingCallIsVideo = null
        val peer = peerProfile ?: return@rememberLauncherForActivityResult
        val conv = conversation ?: return@rememberLauncherForActivityResult
        val micOk = results[Manifest.permission.RECORD_AUDIO] == true
        val camOk = !isVideo || results[Manifest.permission.CAMERA] == true
        if (micOk && camOk) {
            callViewModel.startOutgoingCall(activeProfile, peer, conv.id, isVideo)
        } else {
            Toast.makeText(
                context,
                if (isVideo) "Camera & microphone permissions are required for video calls"
                else "Microphone permission is required for voice calls",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val launchRealWebRtcCall: (Boolean) -> Unit = { isVideo ->
        val conv = conversation
        val peer = peerProfile
        when {
            conv == null || conv.isGroup -> {
                Toast.makeText(context, "Voice & video calls are supported in 1:1 chats", Toast.LENGTH_SHORT).show()
            }
            peer == null || peer.ownerUid == mainViewModel.currentUserId -> {
                Toast.makeText(context, "Sign in with another Google account on a second device to place a live call", Toast.LENGTH_SHORT).show()
            }
            else -> {
                val needed = buildList {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                        add(Manifest.permission.RECORD_AUDIO)
                    }
                    if (isVideo && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                        add(Manifest.permission.CAMERA)
                    }
                }
                if (needed.isEmpty()) {
                    callViewModel.startOutgoingCall(activeProfile, peer, conv.id, isVideo)
                } else {
                    pendingCallIsVideo = isVideo
                    callPermissionLauncher.launch(needed.toTypedArray())
                }
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && conversation != null) {
            val encoded = ImageUtils.uriToCompressedDataUri(context, uri, 680, 68)
            if (!encoded.isNullOrBlank()) {
                chatViewModel.sendMessage(
                    conversation = conversation,
                    senderProfile = activeProfile,
                    text = inputText,
                    mediaType = "image",
                    mediaData = encoded,
                    recipientProfiles = recipientProfiles
                )
                inputText = ""
            }
        }
    }

    // Apply AI rewrite if ready
    LaunchedEffect(rewriteState) {
        val s = rewriteState as? UiState.Success
        if (s != null && s.data.isNotBlank()) {
            inputText = s.data
        }
    }

    // Mark incoming messages delivered & read automatically
    val msgList = (messagesState as? UiState.Success)?.data.orEmpty()
    LaunchedEffect(msgList.size, activeProfile.id) {
        if (msgList.isNotEmpty()) {
            chatViewModel.markDelivered(msgList, activeProfile.id)
            chatViewModel.markRead(msgList, activeProfile.id)
        }
    }

    // Typing indicator debounce
    LaunchedEffect(inputText, conversation?.id) {
        val conv = conversation ?: return@LaunchedEffect
        if (inputText.isNotBlank()) {
            chatViewModel.updateTyping(conv, activeProfile.id, true)
            delay(2500)
            chatViewModel.updateTyping(conv, activeProfile.id, false)
        } else {
            chatViewModel.updateTyping(conv, activeProfile.id, false)
        }
    }

    val chatTheme = chatThemeForId(conversation?.chatTheme ?: "midnight_purple")
    val listState = rememberLazyListState()
    LaunchedEffect(msgList.size) {
        if (msgList.isNotEmpty()) listState.animateScrollToItem(msgList.lastIndex)
    }

    val title = when {
        conversation == null -> "Chat"
        conversation.isGroup -> conversation.groupName.ifBlank { "Group Chat" }
        peerProfile != null -> peerProfile.displayName
        else -> conversation.participantNames.entries.firstOrNull { it.key != activeProfile.id }?.value
            ?: activeProfile.displayName
    }
    val othersTyping = conversation?.typingProfileIds?.any { it != activeProfile.id } == true
    val peerIsOnline = peerProfile?.isCurrentlyOnline() == true
    val presenceSubtitle = when {
        othersTyping -> "typing..."
        peerProfile != null -> buildString {
            append(peerProfile.formattedPresence())
            if ((conversation?.disappearingSeconds ?: 0L) > 0L) {
                append(" • Timer ${conversation?.disappearingSeconds}s")
            }
        }
        conversation?.isGroup == true -> "${conversation.participantProfileIds.size} members"
        (conversation?.disappearingSeconds ?: 0L) > 0L -> "Disappearing ${conversation?.disappearingSeconds}s"
        else -> "Saved Notes"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(chatTheme.backdropTint)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Header with real online/last-seen status & real WebRTC call actions
        Surface(color = Color.Black.copy(alpha = 0.35f)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                if (peerProfile != null) {
                    ProfileAvatar(
                        avatarImage = peerProfile.avatarImage,
                        avatarEmoji = peerProfile.avatarEmoji,
                        cardTheme = peerProfile.cardTheme,
                        size = 38.dp,
                        isOnline = peerIsOnline
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if ((conversation?.streakCount ?: 0L) > 0L) {
                            Spacer(Modifier.width(6.dp))
                            Text("🔥${conversation?.streakCount}", style = MaterialTheme.typography.labelLarge, color = SolarGold)
                        }
                    }
                    Text(
                        text = presenceSubtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            othersTyping -> CyberCyan
                            peerIsOnline -> EmeraldCloseFriend
                            else -> Color.White.copy(alpha = 0.72f)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { launchRealWebRtcCall(false) },
                    modifier = Modifier.testTag("start_voice_call_button")
                ) {
                    Icon(Icons.Default.Call, contentDescription = "Start WebRTC Voice Call", tint = Color.White)
                }
                IconButton(
                    onClick = { launchRealWebRtcCall(true) },
                    modifier = Modifier.testTag("start_video_call_button")
                ) {
                    Icon(Icons.Default.Videocam, contentDescription = "Start WebRTC Video Call", tint = Color.White)
                }
                IconButton(onClick = { showThemeDialog = true }) {
                    Icon(Icons.Default.ColorLens, contentDescription = "Chat Theme", tint = NeonViolet)
                }
                Box {
                    IconButton(onClick = { showTimerMenu = true }) {
                        Icon(Icons.Default.Timer, contentDescription = "Disappearing Timer", tint = CyberCyan)
                    }
                    DropdownMenu(expanded = showTimerMenu, onDismissRequest = { showTimerMenu = false }) {
                        listOf(0L to "Off", 30L to "30 seconds", 3600L to "1 hour", 86400L to "24 hours").forEach { (sec, label) ->
                            DropdownMenuItem(
                                text = { Text("Disappearing: $label") },
                                onClick = {
                                    chatViewModel.updateDisappearingTimer(sec)
                                    showTimerMenu = false
                                }
                            )
                        }
                    }
                }
            }
        }

        // Messages
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(msgList, key = { it.id }) { msg ->
                val isMine = msg.senderProfileId == activeProfile.id
                val readByOther = msg.readByProfileIds.any { it != activeProfile.id }
                val deliveredToOther = readByOther || msg.deliveredToProfileIds.any { it != activeProfile.id }
                val timestampLabel = PresenceHelper.formatMessageTime(msg.createdAt)

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 290.dp)
                            .clip(
                                RoundedCornerShape(
                                    topStart = 20.dp,
                                    topEnd = 20.dp,
                                    bottomStart = if (isMine) 20.dp else 6.dp,
                                    bottomEnd = if (isMine) 6.dp else 20.dp
                                )
                            )
                            .background(
                                if (isMine) Brush.linearGradient(listOf(chatTheme.bubbleOwnStart, chatTheme.bubbleOwnEnd))
                                else Brush.linearGradient(listOf(Color(0xFF1F1A30), Color(0xFF28213D)))
                            )
                            .combinedClickable(
                                onClick = { selectedMessageForActions = msg },
                                onLongClick = { selectedMessageForActions = msg }
                            )
                            .padding(12.dp)
                    ) {
                        Column {
                            if (msg.forwardedFrom.isNotBlank()) {
                                Text(
                                    text = "Forwarded from ${msg.forwardedFrom}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyberCyan
                                )
                                Spacer(Modifier.height(4.dp))
                            }
                            if (msg.replyToPreview.isNotBlank()) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.25f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = msg.replyToPreview,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.padding(8.dp),
                                        maxLines = 2
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                            }
                            if (msg.mediaData.isNotBlank() && (msg.mediaType == "image" || msg.mediaType == "post_share")) {
                                MediaContentView(
                                    mediaData = msg.mediaData,
                                    contentDescription = "Chat image",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(170.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                                Spacer(Modifier.height(6.dp))
                            }
                            if (msg.mediaType == "voice") {
                                val isPlaying = playingMsgId == msg.id
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable {
                                        if (isPlaying) {
                                            voiceHelper.stopPlayback()
                                            playingMsgId = null
                                        } else {
                                            playingMsgId = msg.id
                                            voiceHelper.playEncodedAudio(msg.mediaData) {
                                                playingMsgId = null
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                        contentDescription = "Play voice note",
                                        tint = CyberCyan
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "Voice Note • ${msg.voiceDurationSec}s",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White
                                    )
                                }
                            } else if (msg.text.isNotBlank()) {
                                Text(
                                    text = msg.text,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Color.White
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .padding(top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (msg.reactions.isNotEmpty()) {
                                    Text(
                                        text = msg.reactions.values.distinct().joinToString(" "),
                                        fontSize = 13.sp
                                    )
                                    Spacer(Modifier.width(6.dp))
                                }
                                if (timestampLabel.isNotBlank()) {
                                    Text(
                                        text = timestampLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.62f)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                }
                                if (isMine) {
                                    Icon(
                                        imageVector = if (deliveredToOther) Icons.Default.DoneAll else Icons.Default.Done,
                                        contentDescription = when {
                                            readByOther -> "Read"
                                            deliveredToOther -> "Delivered"
                                            else -> "Sent"
                                        },
                                        tint = if (readByOther) CyberCyan else Color.White.copy(alpha = 0.6f),
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // HiduAI Smart Replies & Tone Rewrite Strip
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Surface(
                        color = ElectricPurple.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .testTag("ai_smart_replies_chip")
                            .clickable { chatViewModel.requestSmartReplies(activeProfile.moodStatus) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Smart Replies", style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                        }
                    }
                }
                item {
                    Surface(
                        color = HotMagenta.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.clickable { showAiAssistantSheet = true }
                    ) {
                        Text(
                            "Ask HiduAI",
                            style = MaterialTheme.typography.labelSmall,
                            color = HotMagenta,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                if (inputText.isNotBlank()) {
                    listOf("Witty", "Poetic", "Bold").forEach { tone ->
                        item {
                            Surface(
                                color = Color.White.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.clickable { chatViewModel.rewriteDraft(inputText, tone) }
                            ) {
                                Text(
                                    "✨ $tone",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
                val suggestions = (smartRepliesState as? UiState.Success)?.data.orEmpty()
                items(suggestions) { suggestion ->
                    Surface(
                        color = CyberCyan.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.clickable {
                            conversation?.let {
                                chatViewModel.sendMessage(
                                    conversation = it,
                                    senderProfile = activeProfile,
                                    text = suggestion,
                                    replyTo = replyingTo,
                                    recipientProfiles = recipientProfiles
                                )
                                replyingTo = null
                            }
                        }
                    ) {
                        Text(
                            suggestion,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            if (smartRepliesState is UiState.Loading || rewriteState is UiState.Loading) {
                Text("HiduAI thinking...", style = MaterialTheme.typography.labelSmall, color = CyberCyan, modifier = Modifier.padding(top = 4.dp))
            }
            if (smartRepliesState is UiState.Error) {
                Text(
                    (smartRepliesState as UiState.Error).message,
                    style = MaterialTheme.typography.labelSmall,
                    color = HotMagenta,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        // Reply Banner
        AnimatedVisibility(visible = replyingTo != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ElectricPurple.copy(alpha = 0.25f))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Replying to ${replyingTo?.senderName}: ${replyingTo?.text?.take(45)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { replyingTo = null }, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Cancel reply", tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        }

        // Composer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            ) {
                Icon(Icons.Default.Image, contentDescription = "Send image", tint = NeonViolet)
            }
            IconButton(
                onClick = {
                    if (isRecordingVoice) {
                        val recorded = voiceHelper.stopRecordingAndEncode()
                        isRecordingVoice = false
                        if (recorded != null && conversation != null) {
                            chatViewModel.sendMessage(
                                conversation = conversation,
                                senderProfile = activeProfile,
                                text = "Voice note",
                                mediaType = "voice",
                                mediaData = recorded.first,
                                voiceDurationSec = recorded.second,
                                recipientProfiles = recipientProfiles
                            )
                        }
                    } else {
                        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED
                        if (hasPerm) {
                            isRecordingVoice = voiceHelper.startRecording()
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                }
            ) {
                Icon(
                    if (isRecordingVoice) Icons.Default.Stop else Icons.Default.Mic,
                    contentDescription = if (isRecordingVoice) "Stop & send voice note" else "Record voice note",
                    tint = if (isRecordingVoice) HotMagenta else CyberCyan
                )
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it.take(2000) },
                placeholder = { Text(if (isRecordingVoice) "Recording audio..." else "Message on HIDU...") },
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_message_input"),
                shape = RoundedCornerShape(24.dp),
                maxLines = 3
            )
            Spacer(Modifier.width(6.dp))
            IconButton(
                onClick = {
                    val conv = conversation ?: return@IconButton
                    if (inputText.isNotBlank()) {
                        chatViewModel.sendMessage(
                            conversation = conv,
                            senderProfile = activeProfile,
                            text = inputText,
                            replyTo = replyingTo,
                            recipientProfiles = recipientProfiles
                        )
                        inputText = ""
                        replyingTo = null
                    }
                },
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(ElectricPurple)
                    .testTag("send_message_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.White)
            }
        }
    }

    // Message Actions Sheet (React, Reply, Forward, Delete)
    selectedMessageForActions?.let { msg ->
        ModalBottomSheet(
            onDismissRequest = { selectedMessageForActions = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf("❤️", "🔥", "😂", "😮", "💜").forEach { emoji ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = CircleShape,
                            modifier = Modifier
                                .size(48.dp)
                                .clickable {
                                    chatViewModel.toggleReaction(msg, activeProfile.id, emoji)
                                    selectedMessageForActions = null
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) { Text(emoji, fontSize = 22.sp) }
                        }
                    }
                }
                OutlinedButton(
                    onClick = {
                        replyingTo = msg
                        selectedMessageForActions = null
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Reply")
                }
                OutlinedButton(
                    onClick = {
                        forwardingMessage = msg
                        selectedMessageForActions = null
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Forward, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Forward to Chat")
                }
                if (msg.senderProfileId == activeProfile.id) {
                    OutlinedButton(
                        onClick = {
                            chatViewModel.deleteMessage(msg.id)
                            selectedMessageForActions = null
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = HotMagenta)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Unsend Message")
                    }
                }
            }
        }
    }

    // Forward Message Dialog
    forwardingMessage?.let { msg ->
        val convs = (conversationsState as? UiState.Success)?.data.orEmpty()
        AlertDialog(
            onDismissRequest = { forwardingMessage = null },
            title = { Text("Forward Message") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    convs.forEach { targetConv ->
                        val label = if (targetConv.isGroup) targetConv.groupName else targetConv.participantNames.values.joinToString(", ")
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val targetRecipients = targetConv.participantProfileIds
                                        .filter { it != activeProfile.id }
                                        .mapNotNull { knownProfiles[it] }
                                    chatViewModel.sendMessage(
                                        conversation = targetConv,
                                        senderProfile = activeProfile,
                                        text = msg.text,
                                        mediaType = msg.mediaType,
                                        mediaData = msg.mediaData,
                                        forwardedFrom = msg.senderName,
                                        recipientProfiles = targetRecipients
                                    )
                                    forwardingMessage = null
                                }
                        ) {
                            Text(label, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { forwardingMessage = null }) { Text("Cancel") }
            }
        )
    }

    // Chat Theme Picker Dialog
    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text("Chat Theme") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    VibeChatThemes.forEach { theme ->
                        Surface(
                            color = theme.backdropTint,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, theme.bubbleOwnStart, RoundedCornerShape(14.dp))
                                .clickable {
                                    chatViewModel.updateChatTheme(theme.id)
                                    showThemeDialog = false
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(theme.label, color = Color.White, style = MaterialTheme.typography.titleMedium)
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(listOf(theme.bubbleOwnStart, theme.bubbleOwnEnd)))
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) { Text("Done") }
            }
        )
    }

    // HiduAI Conversation Assistant Sheet
    if (showAiAssistantSheet) {
        var aiPrompt by remember { mutableStateOf("") }
        ModalBottomSheet(
            onDismissRequest = { showAiAssistantSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = CyberCyan)
                    Spacer(Modifier.width(8.dp))
                    Text("HiduAI Conversation Assistant", style = MaterialTheme.typography.headlineMedium)
                }
                OutlinedTextField(
                    value = aiPrompt,
                    onValueChange = { aiPrompt = it },
                    label = { Text("Ask for an icebreaker, summary, or reply...") },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (aiPrompt.isNotBlank()) chatViewModel.askVibeAi(aiPrompt)
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Ask HiduAI")
                }
                when (val s = aiAssistantState) {
                    is UiState.Loading -> CircularProgressIndicator()
                    is UiState.Error -> Text(s.message, color = MaterialTheme.colorScheme.error)
                    is UiState.Success -> if (s.data.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(s.data, style = MaterialTheme.typography.bodyLarge)
                                Spacer(Modifier.height(8.dp))
                                TextButton(onClick = {
                                    inputText = s.data
                                    showAiAssistantSheet = false
                                }) {
                                    Text("Insert into Chat")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewDirectChatSheet(
    profiles: List<VibeProfile>,
    selfProfile: VibeProfile,
    onSelectProfile: (VibeProfile) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text("Start Real-Time Chat", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(10.dp))
            LazyColumn(
                modifier = Modifier.height(300.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectProfile(selfProfile) }
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            ProfileAvatar(selfProfile.avatarImage, selfProfile.avatarEmoji, selfProfile.cardTheme, size = 40.dp, isOnline = true)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("${selfProfile.displayName} (Saved Notes)", style = MaterialTheme.typography.titleMedium)
                                Text("@${selfProfile.username}", style = MaterialTheme.typography.labelSmall, color = NeonViolet)
                            }
                        }
                    }
                }
                items(profiles, key = { it.id }) { p ->
                    val online = p.isCurrentlyOnline()
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectProfile(p) }
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            ProfileAvatar(p.avatarImage, p.avatarEmoji, p.cardTheme, size = 40.dp, isOnline = online)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(p.displayName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "@${p.username} • ${p.formattedPresence()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (online) EmeraldCloseFriend else NeonViolet
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateGroupDialog(
    profiles: List<VibeProfile>,
    onCreate: (String, List<VibeProfile>) -> Unit,
    onDismiss: () -> Unit
) {
    var groupName by remember { mutableStateOf("") }
    val selected = remember { mutableStateListOf<VibeProfile>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Group Chat") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it.take(60) },
                    label = { Text("Group Name") },
                    singleLine = true
                )
                LazyColumn(modifier = Modifier.height(180.dp)) {
                    items(profiles, key = { it.id }) { p ->
                        val checked = selected.any { it.id == p.id }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (checked) selected.removeAll { it.id == p.id }
                                    else selected.add(p)
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    if (checked) selected.removeAll { it.id == p.id }
                                    else selected.add(p)
                                }
                            )
                            Text("${p.displayName} (@${p.username})")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (groupName.isNotBlank()) {
                        onCreate(groupName, selected.toList())
                    }
                }
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StandaloneVibeAiDialog(onDismiss: () -> Unit) {
    val aiRepo = remember { VibeAiRepository() }
    var prompt by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var triggerCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(triggerCount) {
        if (triggerCount > 0 && prompt.isNotBlank()) {
            isLoading = true
            errorMsg = null
            try {
                aiRepo.streamAssistant(prompt).collect { partial ->
                    answer = partial
                }
            } catch (e: Exception) {
                errorMsg = e.message ?: "HiduAI error"
            } finally {
                isLoading = false
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = CyberCyan)
                Spacer(Modifier.width(8.dp))
                Text("HiduAI Studio Assistant", style = MaterialTheme.typography.headlineMedium)
            }
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = { Text("Ask HiduAI anything...") },
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = { if (prompt.isNotBlank()) triggerCount++ },
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                if (isLoading) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                else Text("Generate")
            }
            if (!errorMsg.isNullOrBlank()) {
                Text(errorMsg.orEmpty(), color = MaterialTheme.colorScheme.error)
            }
            if (answer.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(answer, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(14.dp))
                }
            }
        }
    }
}
