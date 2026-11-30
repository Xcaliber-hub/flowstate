package com.flowstate.focus.ui.components

/**
 * 1.9.3: splits chat text into plain runs and emoji clusters, and maps each emoji cluster to the name of
 * its Fluent 3D asset (`assets/fluent3d/<key>.webp`). Plain Kotlin with no Android types, so it is
 * covered by JVM tests (FluentEmojiParserTest).
 *
 * An emoji cluster follows UTS #51: a base emoji, optionally followed by U+FE0F, a skin tone
 * (U+1F3FB..U+1F3FF), tag characters (subdivision flags such as England) or U+20E3, and any number of
 * further emoji joined by U+200D (ZWJ). Two regional indicators make a flag, and 0-9, # and * followed
 * by U+20E3 (with or without U+FE0F) make a keycap. A ZWJ only joins inside a cluster that started as an
 * emoji, so ZWJ in Devanagari and other scripts is left alone.
 *
 * This is used instead of BreakIterator because the JVM's BreakIterator (used by unit tests) does not
 * know emoji ZWJ sequences, and only emoji clusters matter here: everything else stays plain text.
 *
 * Asset key: the cluster's codepoints as lowercase hex without leading zeros, joined by '_', with every
 * U+FE0F removed (`1f44d_1f3fd`, `31_20e3`, `2764`). Must match tools/fluent_emoji/build_assets.py.
 */
object FluentEmojiParser {

    /** A piece of text: plain, or one emoji cluster. */
    data class Token(val text: String, val isEmoji: Boolean)

    /** Like [Token], with the asset to draw for an emoji (null when there is none: it stays system text). */
    data class Segment(val text: String, val assetKey: String?)

    private const val VS15 = 0xFE0E
    private const val VS16 = 0xFE0F
    private const val ZWJ = 0x200D
    private const val KEYCAP = 0x20E3

    private fun isSkinTone(cp: Int) = cp in 0x1F3FB..0x1F3FF
    private fun isRegionalIndicator(cp: Int) = cp in 0x1F1E6..0x1F1FF
    private fun isTag(cp: Int) = cp in 0xE0020..0xE007F
    private fun isKeycapBase(cp: Int) = cp in '0'.code..'9'.code || cp == '#'.code || cp == '*'.code

    /**
     * Codepoints that can start (or follow a ZWJ in) an emoji. Generous on purpose: a cluster only
     * becomes an image when an asset exists for it, and anything else is shown as typed.
     */
    private fun isEmojiBase(cp: Int): Boolean =
        cp == 0xA9 || cp == 0xAE || cp == 0x203C || cp == 0x2049 || cp == 0x2122 || cp == 0x2139 ||
            cp in 0x2194..0x21FF || cp in 0x2300..0x27BF || cp in 0x2900..0x297F || cp in 0x2B00..0x2BFF ||
            cp == 0x3030 || cp == 0x303D || cp == 0x3297 || cp == 0x3299 ||
            cp in 0x1F000..0x1FAFF

    /**
     * Symbols below U+2300 (©, ®, ‼, ⁉, ™, ℹ, arrows) look like ordinary text unless U+FE0F asks for
     * emoji presentation, so a lone one is left as text.
     */
    private fun needsVs16(cp: Int) = cp < 0x2300

    /** Splits [text] into plain runs and emoji clusters. Adjacent plain characters are merged. */
    fun tokenize(text: String): List<Token> {
        val out = ArrayList<Token>()
        val plain = StringBuilder()
        fun flushPlain() { if (plain.isNotEmpty()) { out += Token(plain.toString(), false); plain.setLength(0) } }

        var i = 0
        val n = text.length
        while (i < n) {
            val cp = text.codePointAt(i)
            val end = clusterEnd(text, i, cp)
            if (end > i) {
                flushPlain()
                out += Token(text.substring(i, end), true)
                i = end
            } else {
                plain.appendCodePoint(cp)
                i += Character.charCount(cp)
            }
        }
        flushPlain()
        return out
    }

    /** End index of the emoji cluster starting at [start] with [cp], or [start] when it is not an emoji. */
    private fun clusterEnd(text: String, start: Int, cp: Int): Int {
        val n = text.length
        var i = start + Character.charCount(cp)
        fun peek(at: Int): Int = if (at < n) text.codePointAt(at) else -1

        // Keycap: base, optional FE0F, then U+20E3.
        if (isKeycapBase(cp)) {
            var j = i
            if (peek(j) == VS16) j += 1
            return if (peek(j) == KEYCAP) j + 1 else start
        }
        // Flag: two regional indicators (a lone one is still an emoji symbol).
        if (isRegionalIndicator(cp)) {
            val next = peek(i)
            return if (next != -1 && isRegionalIndicator(next)) i + Character.charCount(next) else i
        }
        if (!isEmojiBase(cp)) return start

        var sawVs16 = false
        var sawVs15 = false
        var parts = 1
        while (i < n) {
            val c = text.codePointAt(i)
            when {
                c == VS16 -> { sawVs16 = true; i += 1 }
                c == VS15 -> { sawVs15 = true; i += 1 }
                isSkinTone(c) || isTag(c) || c == KEYCAP -> { parts++; i += Character.charCount(c) }
                c == ZWJ -> {
                    val next = peek(i + 1)
                    if (next != -1 && (isEmojiBase(next) || isRegionalIndicator(next))) {
                        parts++
                        i += 1 + Character.charCount(next)
                    } else break
                }
                else -> break
            }
        }
        // A lone text-style symbol without FE0F, or anything with FE0E (text presentation), stays text.
        if (sawVs15) return start
        if (parts == 1 && needsVs16(cp) && !sawVs16) return start
        return i
    }

    /** The asset key of a cluster: hex codepoints joined by '_', FE0F removed. */
    fun assetKey(cluster: String): String = buildList {
        var i = 0
        while (i < cluster.length) {
            val cp = cluster.codePointAt(i)
            if (cp != VS16) add(Integer.toHexString(cp))
            i += Character.charCount(cp)
        }
    }.joinToString("_")

    /** The same key without skin tones, for emoji that Fluent only has in the default yellow. */
    fun withoutSkinTone(key: String): String =
        key.split('_').filterNot { it.toIntOrNull(16)?.let(::isSkinTone) == true }.joinToString("_")

    /** The asset to draw for [cluster]: its own, else the one without skin tone, else null (system text). */
    fun resolve(cluster: String, hasAsset: (String) -> Boolean): String? {
        val key = assetKey(cluster)
        if (hasAsset(key)) return key
        val base = withoutSkinTone(key)
        return if (base != key && base.isNotEmpty() && hasAsset(base)) base else null
    }

    /** [tokenize] with assets resolved; emoji without an asset become plain text, merged with neighbours. */
    fun segments(text: String, hasAsset: (String) -> Boolean): List<Segment> {
        val out = ArrayList<Segment>()
        for (t in tokenize(text)) {
            val key = if (t.isEmoji) resolve(t.text, hasAsset) else null
            val last = out.lastOrNull()
            if (key == null && last != null && last.assetKey == null) out[out.size - 1] = Segment(last.text + t.text, null)
            else out += Segment(t.text, key)
        }
        return out
    }

    /** The asset key when [text] is exactly one emoji cluster that has an asset, else null. */
    fun singleEmojiKey(text: String, hasAsset: (String) -> Boolean): String? =
        tokenize(text).singleOrNull()?.takeIf { it.isEmoji }?.let { resolve(it.text, hasAsset) }

    /** True when [text] has at least one emoji cluster (cheap check before building inline content). */
    fun containsEmoji(text: String): Boolean = tokenize(text).any { it.isEmoji }

    /**
     * How many emoji [text] holds when it is nothing but emoji (and whitespace); 0 when it has any other
     * character or no emoji at all. Chat shows 1 to 3 of them big. With [hasAsset], only emoji that have
     * a Fluent asset count (an emoji drawn as system text then makes the message ordinary text).
     */
    fun emojiOnlyCount(text: String, hasAsset: ((String) -> Boolean)? = null): Int {
        var count = 0
        for (t in tokenize(text)) {
            val emoji = t.isEmoji && (hasAsset == null || resolve(t.text, hasAsset) != null)
            if (emoji) count++ else if (t.text.isNotBlank()) return 0
        }
        return count
    }
}
