package com.vayro.browser.tabs

/**
 * يكشف صفحة تعيد تحميل نفسها بسرعة (مثل تحدٍّ يعتمد على الكوكيز لا يجد كوكيزه فيكرر نفسه).
 * يعيد true حين تبلغ بدايات التحميل [maxLoads] خلال [windowMs] ثم يصفّر العدّاد.
 */
class LoadLoopDetector(private val maxLoads: Int = 10, private val windowMs: Long = 8_000L) {
    private val times = ArrayDeque<Long>()

    fun record(now: Long): Boolean {
        times.addLast(now)
        while (times.isNotEmpty() && now - times.first() > windowMs) times.removeFirst()
        if (times.size >= maxLoads) {
            times.clear()
            return true
        }
        return false
    }
}
