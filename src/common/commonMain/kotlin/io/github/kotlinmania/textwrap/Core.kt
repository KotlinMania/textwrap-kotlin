// port-lint: source core.rs
package io.github.kotlinmania.textwrap

import io.github.kotlinmania.rustlang.core.char.RustChar
import io.github.kotlinmania.rustlang.core.ops.range.RangeInclusive
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.unicodewidth.width

private val CSI: Pair<Char, Char> = Pair('\u001b', '[')
private val ANSI_FINAL_BYTE: RangeInclusive<Char> = RangeInclusive('@', '~', false)

/**
 * Skip ANSI escape sequences.
 *
 * [ch] is the current character, and [chars] provides following characters.
 * [chars] will be consumed if [ch] is the start of an ANSI escape sequence.
 *
 * Returns `true` if one or more characters were skipped.
 */
internal fun skipAnsiEscapeSequence(
    ch: Char,
    chars: Iterator<Char>,
): Boolean {
    if (ch != CSI.first) {
        return false
    }

    if (!chars.hasNext()) {
        return false
    }

    val next = chars.next()
    if (next == CSI.second) {
        while (chars.hasNext()) {
            val c = chars.next()
            if (ANSI_FINAL_BYTE.contains(c)) {
                break
            }
        }
    } else if (next == ']') {
        var last = ']'
        while (chars.hasNext()) {
            val newChar = chars.next()
            if (newChar == '\u0007' || (newChar == '\\' && last == CSI.first)) {
                break
            }
            last = newChar
        }
    }

    return true
}

/**
 * Returns the column display width of a single character.
 */
internal fun chWidth(ch: Char): Int = RustChar.fromU32(ch.code.toUInt())?.width() ?: 0

/**
 * Returns the column display width of a Unicode scalar code point.
 */
internal fun chWidth(codePoint: Int): Int = RustChar.fromU32(codePoint.toUInt())?.width() ?: 0

/**
 * Compute the display width of [text] while skipping over ANSI escape sequences.
 */
fun displayWidth(text: String): Int {
    val chars = text.iterator()
    var pending: Char? = null
    var width = 0
    while (pending != null || chars.hasNext()) {
        val ch = pending ?: chars.next()
        pending = null
        if (skipAnsiEscapeSequence(ch, chars)) {
            continue
        }
        if (ch.isHighSurrogate() && chars.hasNext()) {
            val next = chars.next()
            if (next.isLowSurrogate()) {
                val codePoint = 0x10000 + ((ch.code - 0xD800) shl 10) + (next.code - 0xDC00)
                width += chWidth(codePoint)
                continue
            }
            pending = next
        }
        width += chWidth(ch)
    }
    return width
}

/**
 * A (text) fragment denotes the unit which we wrap into lines.
 *
 * Fragments represent an abstract word plus the whitespace following the word.
 * In case the word falls at the end of the line, the whitespace is dropped and
 * a so-called penalty is inserted instead (typically `"-"` if the word was hyphenated).
 */
interface Fragment {
    /** Displayed width of word represented by this fragment. */
    fun width(): Double

    /**
     * Displayed width of the whitespace that must follow the word when the word is
     * not at the end of a line.
     */
    fun whitespaceWidth(): Double

    /**
     * Displayed width of the penalty that must be inserted if the word falls at the
     * end of a line.
     */
    fun penaltyWidth(): Double
}

/**
 * A piece of wrappable text, including any trailing whitespace.
 *
 * A [Word] is an example of a [Fragment], so it has a width, trailing whitespace,
 * and potentially a penalty item.
 */
class Word(
    val word: String,
    internal val width: Int = displayWidth(word),
    val whitespace: String = "",
    val penalty: String = "",
) : Fragment,
    CharSequence by word {
    override fun width(): Double = width.toDouble()

    override fun whitespaceWidth(): Double = whitespace.length.toDouble()

    override fun penaltyWidth(): Double = penalty.length.toDouble()

    /**
     * Break this word into smaller words with a width of at most [lineWidth].
     * The whitespace and penalty from this [Word] is added to the last piece.
     */
    fun breakApart(lineWidth: Int): Sequence<Word> =
        sequence {
            val charList = word.toList()
            var charIdx = 0
            var offset = 0
            var currentWidth = 0

            while (charIdx < charList.len()) {
                val startCharIdx = charIdx
                val ch = charList[charIdx++]

                if (ch == CSI.first) {
                    val subIterator = charList.subList(charIdx, charList.len()).iterator()
                    if (skipAnsiEscapeSequence(ch, subIterator)) {
                        val consumed = (charList.len() - charIdx) - subIterator.asSequence().count()
                        charIdx += consumed
                        continue
                    }
                }

                val cw =
                    if (ch.isHighSurrogate() && charIdx < charList.len() && charList[charIdx].isLowSurrogate()) {
                        val low = charList[charIdx++]
                        val codePoint = 0x10000 + ((ch.code - 0xD800) shl 10) + (low.code - 0xDC00)
                        chWidth(codePoint)
                    } else {
                        chWidth(ch)
                    }
                if (currentWidth > 0 && currentWidth + cw > lineWidth) {
                    val pieceWord = word.substring(offset, startCharIdx)
                    yield(
                        Word(
                            word = pieceWord,
                            width = currentWidth,
                            whitespace = "",
                            penalty = "",
                        ),
                    )
                    offset = startCharIdx
                    currentWidth = cw
                } else {
                    currentWidth += cw
                }
            }

            if (offset < word.length) {
                val pieceWord = word.substring(offset)
                yield(
                    Word(
                        word = pieceWord,
                        width = currentWidth,
                        whitespace = whitespace,
                        penalty = penalty,
                    ),
                )
            }
        }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Word) return false
        return word == other.word &&
            width == other.width &&
            whitespace == other.whitespace &&
            penalty == other.penalty
    }

    override fun hashCode(): Int {
        var result = word.hashCode()
        result = 31 * result + width
        result = 31 * result + whitespace.hashCode()
        result = 31 * result + penalty.hashCode()
        return result
    }

    /**
     * Target type for Word dereferencing.
     */
    interface Target : CharSequence

    /**
     * Dereference to the underlying word string slice.
     */
    fun deref(): String = word

    /**
     * Clone this Word.
     */
    fun clone(): Word = Word(word, width, whitespace, penalty)

    override fun toString(): String =
        "Word(word='$word', width=$width, whitespace='$whitespace', penalty='$penalty')"

    companion object {
        /**
         * Construct a [Word] from a string.
         *
         * A trailing stretch of `' '` is automatically taken to be the whitespace part
         * of the word.
         */
        fun from(word: String): Word {
            var whitespaceIdx = word.length
            while (whitespaceIdx > 0 && word[whitespaceIdx - 1] == ' ') {
                whitespaceIdx--
            }
            val trimmed = word.substring(0, whitespaceIdx)
            val whitespace = word.substring(whitespaceIdx)
            return Word(
                word = trimmed,
                width = displayWidth(trimmed),
                whitespace = whitespace,
                penalty = "",
            )
        }
    }
}

/**
 * Forcibly break words wider than [lineWidth] into smaller words.
 */
fun breakWords(
    words: List<Word>,
    lineWidth: Int,
): List<Word> = breakWords(words as Iterable<Word>, lineWidth)

/**
 * Forcibly break words wider than [lineWidth] into smaller words.
 */
fun breakWords(
    words: Iterable<Word>,
    lineWidth: Int,
): List<Word> {
    val shortenedWords = mutableListOf<Word>()
    for (word in words) {
        if (word.width > lineWidth) {
            shortenedWords.addAll(word.breakApart(lineWidth))
        } else {
            shortenedWords.add(word)
        }
    }
    return shortenedWords
}
