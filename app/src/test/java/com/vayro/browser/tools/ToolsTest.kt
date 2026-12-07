package com.vayro.browser.tools

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalcTest {

    private fun eval(s: String) = Calc.evaluate(s)

    @Test fun basicArithmeticAndPrecedence() {
        assertEquals(14.0, eval("2+3*4")!!, 0.0)
        assertEquals(20.0, eval("(2+3)*4")!!, 0.0)
        assertEquals(2.5, eval("10/4")!!, 0.0)
        assertEquals(512.0, eval("2^3^2")!!, 0.0) // يمين الترابط: القوة العليا أولاً
        assertEquals(-5.0, eval("-5")!!, 0.0)
        assertEquals(7.0, eval("10--(-3)")!!, 0.0)
    }

    @Test fun percentMeansDivideByHundred() {
        assertEquals(0.5, eval("50%")!!, 1e-12)
        assertEquals(20.0, eval("200*10%")!!, 1e-9)
    }

    @Test fun acceptsArabicDigitsAndSymbols() {
        assertEquals(14.0, eval("٢+٣×٤")!!, 0.0)
        assertEquals(2.5, eval("١٠÷٤")!!, 0.0)
        assertEquals(1.5, eval("١٫٥")!!, 0.0)
        assertEquals(3.0, eval("1,5*2")!!, 0.0) // الفاصلة تُعدّ فاصلاً عشرياً
    }

    @Test fun invalidExpressionsReturnNull() {
        assertNull(eval(""))
        assertNull(eval("2+"))
        assertNull(eval("(2+3"))
        assertNull(eval("2+3)"))
        assertNull(eval("abc"))
        assertNull(eval("1/0"))
        assertNull(eval("0/0"))
    }

    @Test fun formatsResultsCleanly() {
        assertEquals("14", Calc.format(14.0))
        assertEquals("0.5", Calc.format(0.5))
        assertEquals("0.333333333333", Calc.format(1.0 / 3.0))
        assertEquals("-2", Calc.format(-2.0))
    }
}

class ImagePlanTest {

    @Test fun targetSizeScalesAndClamps() {
        assertEquals(500 to 250, ImagePlan.targetSize(1000, 500, 50))
        assertEquals(1000 to 500, ImagePlan.targetSize(1000, 500, 100))
        assertEquals(1000 to 500, ImagePlan.targetSize(1000, 500, 500)) // لا تكبير
        assertEquals(1 to 1, ImagePlan.targetSize(10, 10, 5)) // الناتج صفر فيُرفع إلى بكسل واحد
    }

    @Test fun sampleSizeNeverGoesBelowTarget() {
        assertEquals(1, ImagePlan.sampleSize(1000, 1000, 1000, 1000))
        assertEquals(2, ImagePlan.sampleSize(4000, 3000, 1500, 1000))
        assertEquals(4, ImagePlan.sampleSize(4000, 3000, 900, 700))
        assertEquals(1, ImagePlan.sampleSize(100, 100, 100, 100))
    }

    @Test fun exifOrientationMapsToRotation() {
        assertEquals(90, ImagePlan.rotationDegrees(6))
        assertEquals(180, ImagePlan.rotationDegrees(3))
        assertEquals(270, ImagePlan.rotationDegrees(8))
        assertEquals(0, ImagePlan.rotationDegrees(1))
    }

    @Test fun outputNameIsCleanedAndMarked() {
        assertEquals("photo_vayro.webp", ImagePlan.outputName("photo.jpg", "webp"))
        assertEquals("a_b_vayro.png", ImagePlan.outputName("a/b.jpeg", "png"))
        assertEquals("image_vayro.jpg", ImagePlan.outputName(null, "jpg"))
        assertEquals("image_vayro.jpg", ImagePlan.outputName(".hidden", "jpg"))
    }
}

class QrLibraryTest {
    @Test fun encodesTextToRequestedSize() {
        val matrix = QRCodeWriter().encode("https://example.com", BarcodeFormat.QR_CODE, 120, 120)
        assertEquals(120, matrix.width)
        assertEquals(120, matrix.height)
        var dark = 0
        for (x in 0 until 120) for (y in 0 until 120) if (matrix.get(x, y)) dark++
        assertTrue(dark > 0)
    }
}
