package com.escapemaster.autoclicker

import com.escapemaster.autoclicker.core.*
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal

class NumberTest {
    private fun assertParses(expected: String, input: String) {
        val actual = NumberParser.parse(input)
        assertNotNull("'$input' harus terbaca", actual)
        assertEquals("'$input'", 0, BigDecimal(expected).compareTo(actual))
    }

    @Test fun parsesNumbers() {
        assertParses("7", "7")
        assertParses("-12", "-12")
        assertParses("1000", "1.000")
        assertParses("1000", "1,000")
        assertParses("1.5", "1,5")
        assertParses("0.125", "0.125")
        assertParses("1234.5", "1.234,5")
        assertParses("1234.5", "1,234.5")
        assertParses("25000", "Rp25.000")
        assertParses("40", "(40%)")
        assertParses("3", "x3")
    }

    @Test fun parsesThousandSuffixes() {
        assertParses("1000", "1k")
        assertParses("1000", "1K")
        assertParses("1500", "1,5k")
        assertParses("1500", "1.5K")
        assertParses("1500", "1,5 k")
        assertParses("1000", "lk")
        assertParses("2000", "2rb")
        assertParses("2500000", "2,5jt")
        assertParses("1200000", "1.2M")
    }

    @Test fun comparesSuffixedWithPlainAndJoinsSplitSuffix() {
        fun at(text: String, left: Int, width: Int, top: Int) = TextElement(text, Box(left, top, left + width, top + 40))
        val numbers = NumberSelector.extract(
            listOf(at("1,5k", 0, 80, 100), at("1k", 0, 40, 200), at("900", 0, 60, 300), at("1,2", 0, 50, 400), at("k", 58, 20, 400))
        )
        assertEquals(listOf("1,5k", "1k", "900", "1,2k"), numbers.map { it.text })
        assertEquals("900", NumberSelector.smallest(numbers)!!.text)
    }

    @Test fun rejectsAmbiguousText() {
        listOf("", "abc", "12:30", "1/2", "5G", "Ok", "k", "A5", "1..2", "1.2.3", "-", "3-4").forEach {
            assertNull("'$it' harus diabaikan", NumberParser.parse(it))
        }
    }

    private fun el(text: String, x: Int, y: Int) = TextElement(text, Box(x, y, x + 40, y + 20))

    @Test fun picksSmallestAndItsCenter() {
        val numbers = NumberSelector.extract(listOf(el("90", 0, 100), el("12", 200, 300), el("1.000", 0, 500), el("Level", 0, 600)))
        assertEquals(3, numbers.size)
        assertEquals(ScreenPoint(220, 310), NumberSelector.smallest(numbers)!!.center)
    }

    @Test fun ignoresStatusBarAndOwnOverlay() {
        val numbers = NumberSelector.extract(
            listOf(el("1", 0, 10), el("2", 500, 500), el("8", 100, 200)),
            excluded = listOf(Box(480, 480, 600, 600)), ignoreTop = 80,
        )
        assertEquals("8", NumberSelector.smallest(numbers)!!.text)
    }

    @Test fun tieGoesToTopmostAndEmptyIsNull() {
        val numbers = NumberSelector.extract(listOf(el("5", 0, 400), el("5", 0, 100)))
        assertEquals(100, NumberSelector.smallest(numbers)!!.box.top)
        assertNull(NumberSelector.smallest(emptyList()))
    }
}
