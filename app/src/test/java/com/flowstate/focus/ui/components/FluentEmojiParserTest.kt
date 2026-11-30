package com.flowstate.focus.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FluentEmojiParserTest {

    /** A stand-in for the asset folder: keys as build_assets.py names the files. */
    private val assets = setOf(
        "1f44d", "1f44d_1f3fd", "2764", "31_20e3", "23_20e3", "1f525", "1f600",
        "1f468_200d_1f469_200d_1f467", "1f1ee_1f1f3", "1f3f3_200d_1f308", "1f926_1f3fb_200d_2642",
        "2615", "a9", "1f9d1_200d_1f4bb",
    )
    private val has: (String) -> Boolean = { it in assets }

    private fun tokens(s: String) = FluentEmojiParser.tokenize(s).map { it.text to it.isEmoji }

    @Test fun zwjFamilyIsOneCluster() {
        val family = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67" // 👨‍👩‍👧
        assertEquals(listOf(family to true), tokens(family))
        assertEquals("1f468_200d_1f469_200d_1f467", FluentEmojiParser.resolve(family, has))
    }

    @Test fun flagIsOneCluster() {
        val india = "\uD83C\uDDEE\uD83C\uDDF3" // 🇮🇳
        assertEquals(listOf(india to true), tokens(india))
        assertEquals("1f1ee_1f1f3", FluentEmojiParser.resolve(india, has))
        // Two flags in a row split into two pairs.
        assertEquals(2, FluentEmojiParser.emojiOnlyCount(india + india))
    }

    @Test fun keycapWithAndWithoutFe0f() {
        assertEquals(listOf("1\uFE0F\u20E3" to true), tokens("1\uFE0F\u20E3"))
        assertEquals("31_20e3", FluentEmojiParser.resolve("1\uFE0F\u20E3", has))
        assertEquals("23_20e3", FluentEmojiParser.resolve("#\u20E3", has))
        // A plain digit is text.
        assertEquals(listOf("1 2" to false), tokens("1 2"))
    }

    @Test fun skinToneAndFallback() {
        val medium = "\uD83D\uDC4D\uD83C\uDFFD" // 👍🏽
        assertEquals(listOf(medium to true), tokens(medium))
        assertEquals("1f44d_1f3fd", FluentEmojiParser.resolve(medium, has))
        // No dark-tone asset: falls back to the default yellow thumb.
        assertEquals("1f44d", FluentEmojiParser.resolve("\uD83D\uDC4D\uD83C\uDFFF", has))
        // ZWJ with a skin tone: 🤦🏻‍♂️
        val facepalm = "\uD83E\uDD26\uD83C\uDFFB\u200D\u2642\uFE0F"
        assertEquals(listOf(facepalm to true), tokens(facepalm))
        assertEquals("1f926_1f3fb_200d_2642", FluentEmojiParser.resolve(facepalm, has))
    }

    @Test fun heartWithFe0f() {
        assertEquals(listOf("\u2764\uFE0F" to true), tokens("\u2764\uFE0F"))
        assertEquals("2764", FluentEmojiParser.assetKey("\u2764\uFE0F"))
        assertEquals("2764", FluentEmojiParser.resolve("\u2764\uFE0F", has))
        // A bare ❤ (no FE0F) is an emoji-presentation-capable symbol above U+2300 and still maps.
        assertEquals("2764", FluentEmojiParser.resolve("\u2764", has))
        // FE0E asks for text presentation: left alone.
        assertEquals(listOf("\u2764\uFE0E" to false), tokens("\u2764\uFE0E"))
    }

    @Test fun textWithoutEmoji() {
        val s = "Starting a 50 min block (c) - done!"
        assertEquals(listOf(FluentEmojiParser.Segment(s, null)), FluentEmojiParser.segments(s, has))
        assertFalse(FluentEmojiParser.containsEmoji(s))
        assertEquals(0, FluentEmojiParser.emojiOnlyCount(s))
        // © without FE0F is ordinary text; with FE0F it is the emoji.
        assertFalse(FluentEmojiParser.containsEmoji("\u00A9 2026"))
        assertEquals("a9", FluentEmojiParser.resolve("\u00A9\uFE0F", has))
        // ZWJ inside Devanagari (क्‍ष) is not touched.
        val hindi = "\u0915\u094D\u200D\u0937"
        assertEquals(listOf(hindi to false), tokens(hindi))
        assertEquals("", FluentEmojiParser.segments("", has).joinToString { it.text })
    }

    @Test fun mixedText() {
        val s = "Good luck \uD83D\uDD25\uD83D\uDD25 see you at 5\u2615!"
        val seg = FluentEmojiParser.segments(s, has)
        assertEquals(
            listOf(
                FluentEmojiParser.Segment("Good luck ", null),
                FluentEmojiParser.Segment("\uD83D\uDD25", "1f525"),
                FluentEmojiParser.Segment("\uD83D\uDD25", "1f525"),
                FluentEmojiParser.Segment(" see you at 5", null),
                FluentEmojiParser.Segment("\u2615", "2615"),
                FluentEmojiParser.Segment("!", null),
            ),
            seg,
        )
        assertEquals(s, seg.joinToString("") { it.text })
        assertEquals(0, FluentEmojiParser.emojiOnlyCount(s))
    }

    @Test fun emojiWithoutAssetStaysText() {
        // 🦄 is not in the fake set: merged into the plain run around it.
        val s = "a \uD83E\uDD84 b"
        assertEquals(listOf(FluentEmojiParser.Segment(s, null)), FluentEmojiParser.segments(s, has))
        assertEquals(0, FluentEmojiParser.emojiOnlyCount("\uD83E\uDD84", has))
        assertEquals(1, FluentEmojiParser.emojiOnlyCount("\uD83E\uDD84"))
    }

    @Test fun emojiOnlyCounts() {
        assertEquals(1, FluentEmojiParser.emojiOnlyCount("\uD83D\uDE00"))
        assertEquals(3, FluentEmojiParser.emojiOnlyCount(" \uD83D\uDE00 \u2764\uFE0F\uD83D\uDC4D\uD83C\uDFFD\n", has))
        assertEquals(0, FluentEmojiParser.emojiOnlyCount("   "))
        assertEquals(0, FluentEmojiParser.emojiOnlyCount("ok\uD83D\uDE00"))
        assertTrue(FluentEmojiParser.containsEmoji("hi \uD83E\uDDD1\u200D\uD83D\uDCBB"))
        assertEquals("1f9d1_200d_1f4bb", FluentEmojiParser.resolve("\uD83E\uDDD1\u200D\uD83D\uDCBB", has))
    }

    @Test fun withoutSkinToneOnlyStripsModifiers() {
        assertEquals("1f926_200d_2642", FluentEmojiParser.withoutSkinTone("1f926_1f3fb_200d_2642"))
        assertNull(FluentEmojiParser.resolve("\uD83E\uDD84", has))
    }
}
