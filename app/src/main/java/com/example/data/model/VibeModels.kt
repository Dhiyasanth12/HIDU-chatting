package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

val VibeMoodOptions = listOf(
    "Vibing" to "🎧",
    "Creating" to "✨",
    "Late Night" to "🌙",
    "On Air" to "🎙️",
    "Coffee Run" to "☕",
    "Focus Mode" to "⚡",
    "Lowkey" to "🫧"
)

object PresenceHelper {
    const val ONLINE_STALENESS_MS = 90_000L

    fun isEffectivelyOnline(
        isOnline: Boolean,
        lastSeenAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (!isOnline) return false
        if (lastSeenAtMillis <= 0L) return false
        return (nowMillis - lastSeenAtMillis) in 0L..ONLINE_STALENESS_MS
    }

    fun formatPresenceStatus(
        isOnline: Boolean,
        lastSeenAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        if (isEffectivelyOnline(isOnline, lastSeenAtMillis, nowMillis)) {
            return "Online"
        }
        if (lastSeenAtMillis <= 0L) return "Offline"
        val diffMs = (nowMillis - lastSeenAtMillis).coerceAtLeast(0L)
        val minutes = diffMs / 60_000L
        val hours = diffMs / 3_600_000L
        val days = diffMs / 86_400_000L
        return when {
            minutes < 1L -> "Last seen just now"
            minutes < 60L -> "Last seen ${minutes}m ago"
            hours < 24L -> "Last seen ${hours}h ago"
            days < 7L -> "Last seen ${days}d ago"
            else -> {
                val fmt = SimpleDateFormat("MMM d", Locale.getDefault())
                "Last seen ${fmt.format(Date(lastSeenAtMillis))}"
            }
        }
    }

    fun formatMessageTime(timestamp: Timestamp?): String {
        val date = timestamp?.toDate() ?: return ""
        return SimpleDateFormat("HH:mm", Locale.getDefault()).format(date)
    }
}

@Keep
@IgnoreExtraProperties
data class UserAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val emailVerified: Boolean = false,
    val displayName: String = "",
    val photoUrl: String = "",
    val activeProfileId: String = "",
    val profileCount: Long = 0L,
    @get:PropertyName("isDarkMode") @field:PropertyName("isDarkMode") val isDarkMode: Boolean = true,
    @get:PropertyName("isOnline") @field:PropertyName("isOnline") val isOnline: Boolean = false,
    val lastSeenAtMillis: Long = 0L,
    val activeSessionIds: List<String> = emptyList(),
    val notificationSoundEnabled: Boolean = true,
    val notificationVibrationEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VibeProfile(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val username: String = "",
    val displayName: String = "",
    val bio: String = "",
    val avatarImage: String = "",
    val avatarEmoji: String = "⚡",
    val cardTheme: String = "electric_purple",
    val moodStatus: String = "Vibing",
    val moodEmoji: String = "🎧",
    val activityStatus: String = "Online on HIDU",
    val anonymousDiscovery: Boolean = false,
    @get:PropertyName("isDeactivated") @field:PropertyName("isDeactivated") val isDeactivated: Boolean = false,
    @get:PropertyName("isOnline") @field:PropertyName("isOnline") val isOnline: Boolean = false,
    val lastSeenAtMillis: Long = 0L,
    val followersCount: Long = 0L,
    val followingCount: Long = 0L,
    val postsCount: Long = 0L,
    val streakDays: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isCurrentlyOnline(nowMillis: Long = System.currentTimeMillis()): Boolean =
        !isDeactivated && PresenceHelper.isEffectivelyOnline(isOnline, lastSeenAtMillis, nowMillis)

    fun formattedPresence(nowMillis: Long = System.currentTimeMillis()): String =
        if (isDeactivated) "Offline"
        else PresenceHelper.formatPresenceStatus(isOnline, lastSeenAtMillis, nowMillis)
}

@Keep
@IgnoreExtraProperties
data class Post(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val profileId: String = "",
    val authorUsername: String = "",
    val authorDisplayName: String = "",
    val authorAvatar: String = "",
    val authorCardTheme: String = "electric_purple",
    val caption: String = "",
    val hashtags: List<String> = emptyList(),
    val mediaType: String = "photo",
    val mediaData: String = "",
    val visibility: String = "public",
    @get:PropertyName("isReel") @field:PropertyName("isReel") val isReel: Boolean = false,
    val audioTrack: String = "",
    val likesCount: Long = 0L,
    val commentsCount: Long = 0L,
    val sharesCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PostLike(
    @DocumentId val id: String = "",
    val postId: String = "",
    val ownerUid: String = "",
    val profileId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PostComment(
    @DocumentId val id: String = "",
    val postId: String = "",
    val ownerUid: String = "",
    val profileId: String = "",
    val authorUsername: String = "",
    val authorAvatar: String = "",
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ProfileCredential(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val profileId: String = "",
    val username: String = "",
    val passwordHash: String = "",
    val passwordSalt: String = "",
    val recoveryEmail: String = "",
    @get:PropertyName("isLoggedOut") @field:PropertyName("isLoggedOut") val isLoggedOut: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UsernameReservation(
    @DocumentId val id: String = "",
    val username: String = "",
    val profileId: String = "",
    val ownerUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Story(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val profileId: String = "",
    val authorUsername: String = "",
    val authorDisplayName: String = "",
    val authorAvatar: String = "",
    val caption: String = "",
    val mediaData: String = "",
    val mediaRef: String = "",
    val sourcePostId: String = "",
    val bgTheme: String = "electric_purple",
    val audience: String = "all",
    val expiresAtMillis: Long = 0L,
    val viewsCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FollowRelation(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val targetOwnerUid: String = "",
    val followerProfileId: String = "",
    val targetProfileId: String = "",
    val targetUsername: String = "",
    val targetDisplayName: String = "",
    @get:PropertyName("isCloseFriend") @field:PropertyName("isCloseFriend") val isCloseFriend: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val createdByUid: String = "",
    val participantUids: List<String> = emptyList(),
    val participantProfileIds: List<String> = emptyList(),
    val participantNames: Map<String, String> = emptyMap(),
    @get:PropertyName("isGroup") @field:PropertyName("isGroup") val isGroup: Boolean = false,
    val groupName: String = "",
    val chatTheme: String = "midnight_purple",
    val disappearingSeconds: Long = 0L,
    val lastMessage: String = "",
    val lastMessageSenderProfileId: String = "",
    val typingProfileIds: List<String> = emptyList(),
    val streakCount: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val participantUids: List<String> = emptyList(),
    val senderUid: String = "",
    val senderProfileId: String = "",
    val senderName: String = "",
    val text: String = "",
    val mediaType: String = "text",
    val mediaData: String = "",
    val voiceDurationSec: Long = 0L,
    val replyToMessageId: String = "",
    val replyToPreview: String = "",
    val forwardedFrom: String = "",
    val reactions: Map<String, String> = emptyMap(),
    val deliveredToProfileIds: List<String> = emptyList(),
    val readByProfileIds: List<String> = emptyList(),
    val expiresAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AudioRoom(
    @DocumentId val id: String = "",
    val hostUid: String = "",
    val hostProfileId: String = "",
    val hostUsername: String = "",
    val title: String = "",
    val topicTag: String = "",
    val speakerNames: List<String> = emptyList(),
    val raisedHands: List<String> = emptyList(),
    val listenerCount: Long = 1L,
    @get:PropertyName("isActive") @field:PropertyName("isActive") val isActive: Boolean = true,
    val latestReaction: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ProfileNotification(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorProfileId: String = "",
    val actorUsername: String = "",
    val targetOwnerUid: String = "",
    val targetProfileId: String = "",
    val type: String = "like",
    val message: String = "",
    val conversationId: String = "",
    val callId: String = "",
    @get:PropertyName("isRead") @field:PropertyName("isRead") val isRead: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallSession(
    @DocumentId val id: String = "",
    val callerUid: String = "",
    val calleeUid: String = "",
    val participantUids: List<String> = emptyList(),
    val callerProfileId: String = "",
    val calleeProfileId: String = "",
    val callerName: String = "",
    val callerAvatar: String = "",
    val calleeName: String = "",
    val calleeAvatar: String = "",
    val conversationId: String = "",
    val callType: String = "voice", // "voice" | "video"
    val status: String = "ringing", // "ringing" | "accepted" | "rejected" | "busy" | "ended" | "missed"
    val offerSdp: String = "",
    val answerSdp: String = "",
    val startedAtMillis: Long = 0L,
    val endedAtMillis: Long = 0L,
    val durationSeconds: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class IceCandidateRecord(
    @DocumentId val id: String = "",
    val participantUids: List<String> = emptyList(),
    val senderUid: String = "",
    val sdpMid: String = "",
    val sdpMLineIndex: Int = 0,
    val candidate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DeviceToken(
    @DocumentId val id: String = "",
    val userId: String = "",
    val token: String = "",
    val platform: String = "android",
    val deviceLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
