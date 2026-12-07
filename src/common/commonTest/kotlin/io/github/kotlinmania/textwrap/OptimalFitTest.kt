// port-lint: tests wrap_algorithms/optimal_fit.rs
package io.github.kotlinmania.textwrap

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class OptimalFitTest {
    private data class Word(
        val w: Double,
    ) : Fragment {
        override fun width(): Double = w

        override fun whitespaceWidth(): Double = 1.0

        override fun penaltyWidth(): Double = 0.0
    }

    @Test
    fun wrapFragmentsWithInfiniteWidths() {
        val words = listOf(Word(Double.POSITIVE_INFINITY))
        assertFailsWith<OverflowError> {
            wrapOptimalFit(words, listOf(0.0), Penalties.default())
        }
    }

    @Test
    fun wrapFragmentsWithHugeWidths() {
        val words = listOf(Word(1e200), Word(1e250), Word(1e300))
        assertFailsWith<OverflowError> {
            wrapOptimalFit(words, listOf(1e300), Penalties.default())
        }
    }

    @Test
    fun wrapFragmentsWithLargeWidths() {
        val words = listOf(Word(1e25), Word(1e50), Word(1e75))
        val result = wrapOptimalFit(words, listOf(1e100), Penalties.default())
        assertEquals(listOf(words), result)
    }

    @Test
    fun wrapFragmentsOverflowAt1e155Doctest() {
        val words = listOf(Word(0.0), Word(0.0))
        assertFailsWith<OverflowError> {
            wrapOptimalFit(words, listOf(1e155), Penalties.default())
        }
    }

    @Test
    fun shortLastLinePenaltyAndOverflowDoctests() {
        val short = "foo "
        val longWord = "x".repeat(50)
        val length = (short.length + longWord.length).toDouble()
        val shortFrag =
            io.github.kotlinmania.textwrap.Word
                .from(short)
        val longFrag =
            io.github.kotlinmania.textwrap.Word
                .from(longWord)
        val fragments = listOf(shortFrag, longFrag)
        val penalties = Penalties.new()

        assertEquals(listOf(fragments), wrapOptimalFit(fragments, listOf(length), penalties))
        assertEquals(listOf(fragments), wrapOptimalFit(fragments, listOf(length - 1.0), penalties))
        assertEquals(
            listOf(listOf(fragments[0]), listOf(fragments[1])),
            wrapOptimalFit(fragments, listOf(length - 2.0), penalties),
        )

        val text = "This is a demo of the short last line penalty."
        assertEquals(
            listOf("This is a demo of the short last line", "penalty."),
            wrap(text, Options.new(37).wrapAlgorithm(WrapAlgorithm.FirstFit)),
        )
        assertEquals(
            listOf("This is a demo of the short last", "line penalty."),
            wrap(text, Options.new(37).wrapAlgorithm(WrapAlgorithm.OptimalFit(Penalties.new()))),
        )
        assertEquals(
            listOf("This is a demo of the short last line", "penalty."),
            wrap(text, Options.new(37).wrapAlgorithm(WrapAlgorithm.OptimalFit(Penalties.new().shortLastLineFraction(10)))),
        )
        assertEquals(
            listOf("This is a demo of the short last line", "penalty."),
            wrap(text, Options.new(37).wrapAlgorithm(WrapAlgorithm.OptimalFit(Penalties.new().shortLastLinePenalty(0)))),
        )
    }

    @Test
    fun wrapOptimalFitEmptyFragmentsReturnsSingleEmptyLine() {
        assertEquals(
            listOf(emptyList<Word>()),
            wrapOptimalFit(emptyList<Word>(), listOf(10.0), Penalties.default()),
        )
        assertEquals(
            listOf("foo", ""),
            wrap("foo\n", Options.new(10).subsequentIndent("  ")),
        )
    }
}
