package com.vayro.browser.ui

import com.vayro.browser.core.HostUtil

/** قرارات نافذة «الموقع كتطبيق» (منطق خالص). */
object WebAppLogic {
    /** الرابط الجديد يبقى داخل التطبيق إن كان من الموقع نفسه (أو نطاقه الفرعي)، وإلا يُفتح في فايرو. */
    fun stayInApp(appUrl: String, target: String): Boolean =
        HostUtil.sameSite(HostUtil.hostOf(appUrl), HostUtil.hostOf(target))
}
