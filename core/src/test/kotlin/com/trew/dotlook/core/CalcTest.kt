package com.trew.dotlook.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalcTest {
    private fun check(text: String, expected: String) = assertEquals(text, expected, Calc.eval(text)?.let(Calc::format))

    @Test fun precedenceAndBrackets() {
        check("2+3×4", "14"); check("(2+3)*4", "20"); check("2^3^2", "512"); check("-2^2", "-4"); check("10-4-3", "3"); check("8÷4÷2", "1"); check("2(3+4", "14")
    }
    @Test fun percent() { check("200+10%", "220"); check("200-10%", "180"); check("200*10%", "20"); check("50%", "0.5"); check("200+2*10%", "200.2") }
    @Test fun functions() { check("√9", "3"); check("sin(30)", "0.5"); check("2π", Calc.format(2 * Math.PI)); check("log1000", "3"); check("sin180", "0") }
    @Test fun noFloatingPointNoise() { check("0,1+0,2", "0.3"); check("1/3*3", "1") }
    @Test fun incompleteOrWrongInput() { for (t in listOf("", "2+", "1/0", "abc", "1..2", ")", "√-1")) assertNull(t, Calc.eval(t)) }
    @Test fun searchOnlyAnswersSums() { assertTrue(Calc.looksLikeSum("12*3")); assertFalse(Calc.looksLikeSum("2048")); assertFalse(Calc.looksLikeSum("wi-fi 5")) }
}
