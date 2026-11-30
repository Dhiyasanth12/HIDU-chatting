package com.example.notifications

import android.os.Build
import android.util.Log
import com.example.data.repository.VibeRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class HiduMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val user = Firebase.auth.currentUser ?: return
        if (!user.isEmailVerified) return
        serviceScope.launch {
            runCatching {
                val repo = VibeRepository(applicationContext)
                repo.registerDeviceToken(
                    token = token,
                    deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL}".take(80)
                )
            }.onFailure { e ->
                Log.w("HiduFCM", "Failed to sync refreshed FCM token: ${e.message}")
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val type = data["type"].orEmpty()
        val title = data["title"] ?: message.notification?.title ?: "HIDU"
        val body = data["body"] ?: message.notification?.body ?: "New notification"
        val dedupId = data["id"] ?: message.messageId ?: System.currentTimeMillis().toString()
        val conversationId = data["conversationId"].orEmpty()
        val callId = data["callId"].orEmpty()

        when (type) {
            "incoming_call" -> {
                HiduNotificationManager.showIncomingCallNotification(
                    context = applicationContext,
                    callId = callId.ifBlank { dedupId },
                    callerName = title,
                    isVideo = data["callType"] == "video"
                )
            }
            "missed_call" -> {
                HiduNotificationManager.showMissedCallNotification(
                    context = applicationContext,
                    callId = callId.ifBlank { dedupId },
                    callerName = title,
                    isVideo = data["callType"] == "video",
                    conversationId = conversationId
                )
            }
            "message", "reply" -> {
                HiduNotificationManager.showMessageNotification(
                    context = applicationContext,
                    dedupId = dedupId,
                    title = title,
                    body = body,
                    conversationId = conversationId
                )
            }
            else -> {
                HiduNotificationManager.showActivityNotification(
                    context = applicationContext,
                    dedupId = dedupId,
                    title = title,
                    body = body,
                    conversationId = conversationId
                )
            }
        }
    }
}
