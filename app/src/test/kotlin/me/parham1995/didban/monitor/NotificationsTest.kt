package me.parham1995.didban.monitor

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import me.parham1995.didban.core.Alert
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class NotificationsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val now = Instant.parse("2026-12-02T17:52:07Z")

    @Test
    fun `the application makes a quiet channel and a loud one`() {
        assertThat(manager.getNotificationChannel(Notifications.ONGOING_CHANNEL).importance)
            .isEqualTo(NotificationManager.IMPORTANCE_LOW)
        assertThat(manager.getNotificationChannel(Notifications.ALERT_CHANNEL).importance)
            .isEqualTo(NotificationManager.IMPORTANCE_HIGH)
    }

    @Test
    fun `the ongoing notification carries the line and cannot be swiped away`() {
        val notification = Notifications.ongoing(context, "chopper · tunnel up · hy2-home 265 ms · 3 devices")

        assertThat(notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            .isEqualTo("chopper · tunnel up · hy2-home 265 ms · 3 devices")
        assertThat(notification.flags and Notification.FLAG_ONGOING_EVENT).isNotEqualTo(0)
        assertThat(notification.channelId).isEqualTo(Notifications.ONGOING_CHANNEL)
    }

    @Test
    fun `alerts say what happened`() {
        assertThat(Notifications.alertText(Alert.TunnelDown("chopper", "connection refused"), now))
            .isEqualTo("chopper: tunnel down" to "connection refused")
        assertThat(Notifications.alertText(Alert.PortalOpened("chopper", now.plusSeconds(300)), now))
            .isEqualTo("chopper: portal window open" to "The LAN goes straight out for 5:00")
    }

    @Test
    fun `an alert is posted on the alert channel`() {
        Notifications.alert(context, Alert.Lost("192.168.43.212"), now)

        val posted = shadowOf(manager).allNotifications.single()
        assertThat(posted.channelId).isEqualTo(Notifications.ALERT_CHANNEL)
        assertThat(
            posted.extras.getCharSequence(Notification.EXTRA_TEXT).toString(),
        ).isEqualTo("Last seen at 192.168.43.212")
    }
}
