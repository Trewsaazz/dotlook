package com.trew.dotlook.core

import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Small calculator: + - × ÷ ^ % √, brackets, π, sin cos tan ln log.
 * "200+10%" means 200 plus 10 percent of 200, as on a pocket calculator.
 */
object Calc {
    /** Result, or null when [text] is not a complete calculation. */
    fun eval(text: String, degrees: Boolean = true): Double? = try {
        Parser(text.replace(" ", "").replace(',', '.').replace('×', '*').replace('·', '*').replace('÷', '/').replace('−', '-'), degrees).all()
            .takeIf { it.isFinite() }
    } catch (_: IllegalArgumentException) { null }

    /** True for text worth answering in search: at least one operator and a result. */
    fun looksLikeSum(text: String) = text.any { it.isDigit() } && text.trim().drop(1).any { it in "+-*/×÷^%√(" } && text.none { it.isLetter() }

    fun format(v: Double): String {
        if (v == 0.0) return "0"
        val rounded = BigDecimal(v).round(MathContext(12)).stripTrailingZeros()
        return if (rounded.precision() - rounded.scale() in -8..15) rounded.toPlainString() else rounded.toString()
    }

    private class Parser(private val s: String, private val degrees: Boolean) {
        private var i = 0
        private var percent = false // the last factor ended in %

        fun all(): Double = sum().also { require(i == s.length && s.isNotEmpty()) }

        private fun eat(c: Char) = (i < s.length && s[i] == c).also { if (it) i++ }

        private fun sum(): Double {
            var a = product()
            while (true) {
                val sign = if (eat('+')) 1 else if (eat('-')) -1 else return a
                val start = i
                val b = product()
                // Only a lone "10%" is relative; "2*10%" is not.
                val alone = percent && s.substring(start, i).none { it in "*/" }
                a += sign * if (alone) a * b else b
                percent = false
            }
        }

        private fun product(): Double {
            var a = signed()
            while (true) a = when {
                eat('*') -> a * signed()
                eat('/') -> a / signed()
                i < s.length && (s[i] == '(' || s[i] == '√' || s[i] == 'π' || s[i].isLetter()) -> a * signed() // 2π, 3(4)
                else -> return a
            }
        }

        private fun signed(): Double = if (eat('-')) -signed() else if (eat('+')) signed() else power()

        private fun power(): Double {
            val a = atom()
            return if (eat('^')) a.pow(signed()) else a
        }

        private fun atom(): Double {
            percent = false
            var v = when {
                eat('(') -> sum().also { if (i < s.length) require(eat(')')) } // a missing bracket at the end is fine
                eat('√') -> sqrt(signedAtom())
                eat('π') -> Math.PI
                i < s.length && s[i].isLetter() -> function()
                else -> number()
            }
            percent = false
            while (eat('%')) { v /= 100; percent = true }
            return v
        }

        private fun signedAtom() = if (eat('-')) -atom() else atom()

        private fun function(): Double {
            val name = s.substring(i).takeWhile { it.isLetter() }
            i += name.length
            if (name == "e") return Math.E
            val x = signedAtom()
            val angle = if (degrees) Math.toRadians(x) else x
            return when (name) {
                "sin" -> sin(angle); "cos" -> cos(angle); "tan" -> tan(angle); "ln" -> ln(x); "log" -> log10(x)
                else -> throw IllegalArgumentException(name)
            }.let { if (kotlin.math.abs(it) < 1e-15) 0.0 else it }
        }

        private fun number(): Double {
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            return requireNotNull(s.substring(start, i).toDoubleOrNull())
        }
    }
}
