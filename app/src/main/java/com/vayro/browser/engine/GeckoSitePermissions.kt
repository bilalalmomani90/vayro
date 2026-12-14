package com.vayro.browser.engine

import com.vayro.browser.core.HostUtil
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession

enum class SitePermissionKind {
    LOCATION, NOTIFICATIONS, PERSISTENT_STORAGE, XR, AUTOPLAY_AUDIBLE, AUTOPLAY_INAUDIBLE, DRM, STORAGE_ACCESS
}

enum class PermissionState { ASK, ALLOW, DENY }

/** إذن محفوظ لموقع. raw هو كائن المحرك الذي نحتاجه لتعديل القيمة. */
class SavedSitePermission(
    val host: String,
    val kind: SitePermissionKind,
    val state: PermissionState,
    internal val raw: GeckoSession.PermissionDelegate.ContentPermission
)

/** عرض أذونات المواقع المحفوظة في المحرك وتعديلها أو إعادتها إلى «اسألني». */
class GeckoSitePermissions(private val runtime: GeckoRuntime) {

    private fun kindOf(type: Int): SitePermissionKind? = when (type) {
        GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION -> SitePermissionKind.LOCATION
        GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION -> SitePermissionKind.NOTIFICATIONS
        GeckoSession.PermissionDelegate.PERMISSION_PERSISTENT_STORAGE -> SitePermissionKind.PERSISTENT_STORAGE
        GeckoSession.PermissionDelegate.PERMISSION_XR -> SitePermissionKind.XR
        GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE -> SitePermissionKind.AUTOPLAY_AUDIBLE
        GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE -> SitePermissionKind.AUTOPLAY_INAUDIBLE
        GeckoSession.PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS -> SitePermissionKind.DRM
        GeckoSession.PermissionDelegate.PERMISSION_STORAGE_ACCESS -> SitePermissionKind.STORAGE_ACCESS
        else -> null // استثناءات التتبع وغيرها لها شاشاتها ولا تُعرض هنا
    }

    private fun stateOf(value: Int): PermissionState = when (value) {
        GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW -> PermissionState.ALLOW
        GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY -> PermissionState.DENY
        else -> PermissionState.ASK
    }

    private fun valueOf(state: PermissionState): Int = when (state) {
        PermissionState.ALLOW -> GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
        PermissionState.DENY -> GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
        PermissionState.ASK -> GeckoSession.PermissionDelegate.ContentPermission.VALUE_PROMPT
    }

    /** الأذونات المحفوظة فعلاً (المسموح والمرفوض) مرتبة بالموقع ثم النوع. */
    fun list(done: (List<SavedSitePermission>) -> Unit, onError: () -> Unit) {
        runtime.storageController.getAllPermissions().accept(
            { perms ->
                val items = perms.orEmpty().mapNotNull { p ->
                    val kind = kindOf(p.permission) ?: return@mapNotNull null
                    val state = stateOf(p.value)
                    if (state == PermissionState.ASK || p.privateMode) return@mapNotNull null
                    SavedSitePermission(HostUtil.hostOf(p.uri) ?: p.uri, kind, state, p)
                }
                done(items.sortedWith(compareBy({ it.host }, { it.kind.ordinal })))
            },
            { onError() }
        )
    }

    fun set(permission: SavedSitePermission, state: PermissionState) {
        runtime.storageController.setPermission(permission.raw, valueOf(state))
    }
}
