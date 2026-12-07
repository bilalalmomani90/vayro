package com.vayro.browser.tools

import androidx.annotation.StringRes
import com.vayro.browser.R

/** مصدر الأداة كما طلبت المواصفات: مدمجة، أو إضافة، أو خدمة خارجية. */
enum class ToolSource { BUILT_IN, EXTENSION, EXTERNAL }

/** أدوات المكتبة. لا أدوات من خدمات خارجية الآن: لن أضيف خدمة لم أتحقق من شروطها وتكلفتها. */
enum class Tool(@StringRes val title: Int, @StringRes val category: Int, val source: ToolSource) {
    NOTES(R.string.tool_notes, R.string.tool_cat_writing, ToolSource.BUILT_IN),
    IMAGE(R.string.tool_image, R.string.tool_cat_images, ToolSource.BUILT_IN),
    QR(R.string.tool_qr, R.string.tool_cat_productivity, ToolSource.BUILT_IN),
    CALC(R.string.tool_calc, R.string.tool_cat_productivity, ToolSource.BUILT_IN),
    PAGE(R.string.tool_page, R.string.tool_cat_page, ToolSource.EXTENSION)
}
