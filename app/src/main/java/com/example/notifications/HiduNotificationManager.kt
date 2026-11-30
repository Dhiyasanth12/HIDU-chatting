package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import java.util.Collections

object HiduNotificationManager {
    const val CHANNEL_MESSAGES = "hidu_messages_v1"
    const val CHANNEL_CALLS = "hidu_calls_v1"
    const val CHANNEL_ACTIVITY = "hidu_activity_v1"

    const val EXTRA_CONVERSATION_ID = "extra_hidu_conversation_id"
    const val EXTRA_CALL_ID = "extra_hidu_call_id"
    const val EXTRA_NOTIFICATION_TYPE = "extra_hidu_notification_type"

    private val shownKeys: MutableSet<String> = Collections.synchronizedSet(LinkedHashSet())

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val msgChannel = NotificationChannel(
            CHANNEL_MESSAGES,
            "Messages & Replies",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Real-time HIDU chat messages and replies"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 180, 90, 180)
        }

        val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val callChannel = NotificationChannel(
            CHANNEL_CALLS,
            "Incoming & Missed Calls",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Real-time HIDU voice and video calls"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 500, 300, 500)
            setSound(ringtoneUri, audioAttrs)
        }

        val activityChannel = NotificationChannel(
            CHANNEL_ACTIVITY,
            "Social Activity",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Likes, comments, follows, and audio room invites"
        }

        manager.createNotificationChannels(listOf(msgChannel, callChannel, activityChannel))
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun markDeduplicated(key: String): Boolean {
        synchronized(shownKeys) {
            if (key in shownKeys) return false
            if (shownKeys.size > 200) {
                val iter = shownKeys.iterator()
                if (iter.hasNext()) {
                    iter.next()
                    iter.remove()
                }
            }
            shownKeys.add(key)
            return true
        }
    }

    fun showMessageNotification(
        context: Context,
        dedupId: String,
        title: String,
        body: String,
        conversationId: String,
        soundEnabled: Boolean = true,
        vibrationEnabled: Boolean = true
    ) {
        if (!hasNotificationPermission(context)) return
        if (!markDeduplicated("msg_$dedupId")) return
        ensureChannels(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_CONVERSATION_ID, conversationId)
            putExtra(EXTRA_NOTIFICATION_TYPE, "message")
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            conversationId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (!soundEnabled) builder.setSilent(true)
        if (!vibrationEnabled) builder.setVibrate(longArrayOf(0L))

        runCatching {
            NotificationManagerCompat.from(context).notify(conversationId.hashCode(), builder.build())
        }
    }

    fun showIncomingCallNotification(
        context: Context,
        callId: String,
        callerName: String,
        isVideo: Boolean,
        soundEnabled: Boolean = true,
        vibrationEnabled: Boolean = true
    ) {
        if (!hasNotificationPermission(context)) return
        if (!markDeduplicated("call_$callId")) return
        ensureChannels(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_CALL_ID, callId)
            putExtra(EXTRA_NOTIFICATION_TYPE, "incoming_call")
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            callId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val label = if (isVideo) "Incoming HIDU Video Call" else "Incoming HIDU Voice Call"
        val builder = NotificationCompat.Builder(context, CHANNEL_CALLS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(callerName)
            .setContentText(label)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setOngoing(true)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setFullScreenIntent(pendingIntent, true)

        if (!soundEnabled) builder.setSilent(true)
        if (!vibrationEnabled) builder.setVibrate(longArrayOf(0L))

        runCatching {
            NotificationManagerCompat.from(context).notify(callId.hashCode(), builder.build())
        }
    }

    fun cancelCallNotification(context: Context, callId: String) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(callId.hashCode())
        }
    }

    fun showMissedCallNotification(
        context: Context,
        callId: String,
        callerName: String,
        isVideo: Boolean,
        conversationId: String,
        soundEnabled: Boolean = true
    ) {
        cancelCallNotification(context, callId)
        if (!hasNotificationPermission(context)) return
        if (!markDeduplicated("missed_$callId")) return
        ensureChannels(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (conversationId.isNotBlank()) putExtra(EXTRA_CONVERSATION_ID, conversationId)
            putExtra(EXTRA_NOTIFICATION_TYPE, "missed_call")
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            ("missed_$callId").hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val label = if (isVideo) "Missed video call from $callerName" else "Missed voice call from $callerName"
        val builder = NotificationCompat.Builder(context, CHANNEL_CALLS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Missed Call")
            .setContentText(label)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (!soundEnabled) builder.setSilent(true)

        runCatching {
            NotificationManagerCompat.from(context).notify(("missed_$callId").hashCode(), builder.build())
        }
    }

    fun showActivityNotification(
        context: Context,
        dedupId: String,
        title: String,
        body: String,
        conversationId: String = "",
        soundEnabled: Boolean = true,
        vibrationEnabled: Boolean = true
    ) {
        if (!hasNotificationPermission(context)) return
        if (!markDeduplicated("act_$dedupId")) return
        ensureChannels(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (conversationId.isNotBlank()) putExtra(EXTRA_CONVERSATION_ID, conversationId)
            putExtra(EXTRA_NOTIFICATION_TYPE, "activity")
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            dedupId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ACTIVITY)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (!soundEnabled) builder.setSilent(true)
        if (!vibrationEnabled) builder.setVibrate(longArrayOf(0L))

        runCatching {
            NotificationManagerCompat.from(context).notify(dedupId.hashCode(), builder.build())
        }
    }
}
