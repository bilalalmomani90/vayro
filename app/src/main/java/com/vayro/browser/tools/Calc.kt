package com.vayro.browser.tools

import java.math.BigDecimal
import java.math.MathContext

/** آلة حاسبة: الجمع والطرح والضرب والقسمة والأس والأقواس والسالب والنسبة المئوية، وتقبل الأرقام العربية. منطق خالص. */
object Calc {

    /** يوحّد الرموز: أرقام عربية وفارسية، فاصلة عشرية عربية أو فاصلة عادية، وعلامتا الضرب والقسمة. */
    fun normalize(input: String): String {
        val sb = StringBuilder()
        for (c in input) {
            when (c) {
                in '\u0660'..'\u0669' -> sb.append('0' + (c - '\u0660'))
                in '\u06F0'..'\u06F9' -> sb.append('0' + (c - '\u06F0'))
                '\u066B', ',' -> sb.append('.')
                '\u00D7' -> sb.append('*')
                '\u00F7' -> sb.append('/')
                ' ' -> Unit
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    /** يعيد null إن كان التعبير غير صالح أو ناتجه غير محدد (قسمة على صفر ونحوها). */
    fun evaluate(input: String): Double? {
        val text = normalize(input)
        if (text.isEmpty()) return null
        return try {
            val parser = Parser(text)
            val value = parser.expression()
            if (!parser.atEnd() || value.isNaN() || value.isInfinite()) null else value
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    /** نص النتيجة: صحيح بلا كسر، وغيره باثني عشر رقماً معنوياً بلا أصفار زائدة. */
    fun format(value: Double): String {
        if (value == Math.rint(value) && Math.abs(value) < 1e15) return value.toLong().toString()
        return BigDecimal(value).round(MathContext(12)).stripTrailingZeros().toPlainString()
    }

    private class Parser(private val s: String) {
        private var pos = 0

        fun atEnd() = pos >= s.length

        private fun peek(): Char? = s.getOrNull(pos)

        private fun eat(c: Char): Boolean {
            if (peek() == c) { pos++; return true }
            return false
        }

        // العبارة: حدود يفصل بينها الجمع أو الطرح
        fun expression(): Double {
            var v = term()
            while (true) {
                v = when {
                    eat('+') -> v + term()
                    eat('-') -> v - term()
                    else -> return v
                }
            }
        }

        // الحد: قوى يفصل بينها الضرب أو القسمة
        private fun term(): Double {
            var v = power()
            while (true) {
                v = when {
                    eat('*') -> v * power()
                    eat('/') -> v / power()
                    else -> return v
                }
            }
        }

        // القوة: يمين الترابط
        private fun power(): Double {
            val base = unary()
            return if (eat('^')) Math.pow(base, power()) else base
        }

        private fun unary(): Double = when {
            eat('-') -> -unary()
            eat('+') -> unary()
            else -> postfix()
        }

        // النسبة المئوية بعد الرقم: 50% تساوي 0.5
        private fun postfix(): Double {
            var v = primary()
            while (eat('%')) v /= 100.0
            return v
        }

        private fun primary(): Double {
            if (eat('(')) {
                val v = expression()
                if (!eat(')')) throw IllegalArgumentException("missing )")
                return v
            }
            val start = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
            if (start == pos) throw IllegalArgumentException("number expected")
            return s.substring(start, pos).toDoubleOrNull() ?: throw IllegalArgumentException("bad number")
        }
    }
}
