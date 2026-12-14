package com.vayro.browser.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.vayro.browser.R
import com.vayro.browser.ui.MainActivity
import org.mozilla.geckoview.WebNotification
import org.mozilla.geckoview.WebNotificationDelegate

/**
 * إشعارات المواقع (التي سمح بها المستخدم لموقع بعينه): تُعرض كإشعارات أندرويد عادية.
 * المحرك يطلب منا إبلاغه بالعرض (show) وبالنقر (click) وبالإغلاق (dismiss)، لذلك نحتفظ بكائن كل إشعار حي.
 */
class SiteNotifications(private val context: Context) : WebNotificationDelegate {

    private val live = LinkedHashMap<String, WebNotification>()

    init {
        val channel = NotificationChannel(
            CHANNEL, context.getString(R.string.site_notif_channel), NotificationManager.IMPORTANCE_DEFAULT
        ).apply { description = context.getString(R.string.site_notif_channel_desc) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    override fun onShowNotification(notification: WebNotification) {
        val manager = NotificationManagerCompat.from(context)
        // إن كان إذن إشعارات التطبيق نفسه مرفوضاً في النظام فلا نعرض شيئاً ونبلغ المحرك بالفشل
        if (!manager.areNotificationsEnabled()) {
            notification.dismiss()
            return
        }
        val id = notification.tag.hashCode()
        val tap = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java)
                .setAction(ACTION_TAP)
                .putExtra(EXTRA_TAG, notification.tag)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val built = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_site_notification)
            .setContentTitle(notification.title.orEmpty().take(MAX_CHARS))
            .setContentText(notification.text.orEmpty().take(MAX_CHARS))
            .setStyle(NotificationCompat.BigTextStyle().bigText(notification.text.orEmpty().take(MAX_CHARS)))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .build()
        try {
            manager.notify(id, built)
        } catch (e: SecurityException) {
            notification.dismiss()
            return
        }
        live[notification.tag] = notification
        while (live.size > MAX_LIVE) live.remove(live.keys.first()) // لا نحتفظ بعدد غير محدود
        notification.show()
    }

    override fun onCloseNotification(notification: WebNotification) {
        NotificationManagerCompat.from(context).cancel(notification.tag.hashCode())
        live.remove(notification.tag)
        notification.dismiss()
    }

    /** نقر المستخدم على الإشعار: نبلغ المحرك ليوصل الحدث للصفحة. */
    fun onTapped(tag: String) {
        live[tag]?.click()
    }

    companion object {
        const val CHANNEL = "vayro_site_notifications"
        const val ACTION_TAP = "com.vayro.browser.action.SITE_NOTIFICATION"
        const val EXTRA_TAG = "tag"
        private const val MAX_CHARS = 300
        private const val MAX_LIVE = 50
    }
}
