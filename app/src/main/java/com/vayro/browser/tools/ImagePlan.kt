package com.vayro.browser.tools

/** حسابات أدوات الصور (منطق خالص). */
object ImagePlan {

    /** الحجم المستهدف بنسبة مئوية من الأصل (بين 5 و100 بالمئة) ولا يقل عن بكسل واحد. */
    fun targetSize(width: Int, height: Int, percent: Int): Pair<Int, Int> {
        val p = percent.coerceIn(5, 100)
        return maxOf(1, width * p / 100) to maxOf(1, height * p / 100)
    }

    /** أكبر معامل عيّنة (قوة 2) لا ينزل بالصورة المفكوكة تحت الحجم المستهدف: يوفّر الذاكرة. */
    fun sampleSize(width: Int, height: Int, targetW: Int, targetH: Int): Int {
        var s = 1
        while (width / (s * 2) >= targetW && height / (s * 2) >= targetH) s *= 2
        return s
    }

    /** درجات التدوير من قيمة EXIF (6 تعني 90، و3 تعني 180، و8 تعني 270). الانعكاسات غير مدعومة. */
    fun rotationDegrees(exifOrientation: Int): Int = when (exifOrientation) {
        6 -> 90
        3 -> 180
        8 -> 270
        else -> 0
    }

    /** اسم الملف الناتج: الاسم الأصلي منظَّفاً ثم vayro ثم الامتداد الجديد. */
    fun outputName(inputName: String?, extension: String): String {
        val base = (inputName ?: "image").substringBeforeLast('.').ifBlank { "image" }
            .replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60)
        return "${base}_vayro.$extension"
    }
}
