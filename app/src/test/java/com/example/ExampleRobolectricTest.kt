package com.example

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.notifications.HiduNotificationManager
import com.example.util.PasswordSecurity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    @Test
    fun appNameIsHidu() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("HIDU", appName)
    }

    @Test
    fun notificationManagerCreatesMessagesCallsAndActivityChannels() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        HiduNotificationManager.ensureChannels(context)

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assertNotNull(nm.getNotificationChannel(HiduNotificationManager.CHANNEL_MESSAGES))
        assertNotNull(nm.getNotificationChannel(HiduNotificationManager.CHANNEL_CALLS))
        assertNotNull(nm.getNotificationChannel(HiduNotificationManager.CHANNEL_ACTIVITY))
    }

    @Test
    fun passwordSecurity_hashesAndVerifiesPasswordsSecurely() {
        val (hash, salt) = PasswordSecurity.hashPassword("HiduSecure#2026")
        assertTrue(hash.isNotBlank())
        assertTrue(salt.isNotBlank())
        assertTrue(PasswordSecurity.verifyPassword("HiduSecure#2026", hash, salt))
        assertFalse(PasswordSecurity.verifyPassword("WrongPassword", hash, salt))
        assertFalse(PasswordSecurity.verifyPassword("HiduSecure#2026", "", salt))
    }
}
