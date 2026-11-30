package com.flowstate.focus.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.flowstate.focus.domain.ChatEmojiStyle
import com.flowstate.focus.util.AppScopes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * 1.9.3: Microsoft Fluent 3D emoji (MIT, see NOTICE.md) in group chat.
 *
 * Settings › Appearance › Chat emoji, provided app-wide in FlowstateAppUi. With [ChatEmojiStyle.SYSTEM]
 * every renderer here falls back to plain system text.
 */
val LocalChatEmojiStyle = staticCompositionLocalOf { ChatEmojiStyle.FLUENT_3D }

/**
 * The emoji images in `assets/fluent3d/` (96 px WebP, one per emoji and skin tone) and the 256 px copies
 * of the emoji pings in `assets/fluent3d_large/`. Decoded off the main thread into one process-wide
 * cache sized in bytes, so an emoji seen before is drawn on the first frame (no flicker on recomposition
 * or when a message scrolls back into view).
 */
object FluentEmojiAssets {
    private const val DIR = "fluent3d"
    private const val LARGE_DIR = "fluent3d_large"

    @Volatile private var keys: Set<String>? = null
    private val keysLock = Mutex()
    /** Keys whose image could not be decoded, so they are not retried on every frame. */
    private val broken: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** About 1/32 of the app's heap, between 4 and 16 MB (a 96 px emoji is 36 KB decoded). */
    private val cache = object : LruCache<String, ImageBitmap>(
        (Runtime.getRuntime().maxMemory() / 32).coerceIn(4L shl 20, 16L shl 20).toInt(),
    ) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    private val scope = AppScopes.background(Dispatchers.IO, "FluentEmojiAssets")

    /** The asset names, once [loadKeys] has run; null before that. */
    fun keysOrNull(): Set<String>? = keys

    /** Reads the list of emoji assets once per process (a few milliseconds, on the IO dispatcher). */
    suspend fun loadKeys(context: Context): Set<String> = keys ?: withContext(Dispatchers.IO) {
        keysLock.withLock {
            keys ?: runCatching {
                context.assets.list(DIR).orEmpty().mapNotNullTo(HashSet<String>()) { name ->
                    name.takeIf { it.endsWith(".webp") }?.removeSuffix(".webp")
                }
            }.getOrDefault(emptySet<String>()).also { keys = it }
        }
    }

    /** Called from Application.onCreate so the list is ready before the chat first draws. */
    fun warmUp(context: Context) {
        val app = context.applicationContext
        scope.launch { loadKeys(app) }
    }

    private fun cacheKey(key: String, large: Boolean) = if (large) "L:$key" else key

    fun cached(key: String, large: Boolean = false): ImageBitmap? = cache.get(cacheKey(key, large))

    fun isBroken(key: String, large: Boolean = false): Boolean = cacheKey(key, large) in broken

    /** Decodes one emoji (from the large folder when asked and present, else the 96 px one). */
    suspend fun load(context: Context, key: String, large: Boolean = false): ImageBitmap? {
        val ck = cacheKey(key, large)
        cache.get(ck)?.let { return it }
        if (ck in broken) return null
        return withContext(Dispatchers.IO) {
            fun decode(dir: String): ImageBitmap? = runCatching {
                context.assets.open("$dir/$key.webp").use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
            }.getOrNull()
            val bitmap = (if (large) decode(LARGE_DIR) else null) ?: decode(DIR)
            if (bitmap == null) broken += ck
            else { bitmap.prepareToDraw(); cache.put(ck, bitmap) }
            bitmap
        }
    }
}

/** The Fluent asset names when Fluent 3D is on and the list is loaded; null means "draw system text". */
@Composable
fun rememberFluentEmojiKeys(): Set<String>? {
    if (LocalChatEmojiStyle.current == ChatEmojiStyle.SYSTEM) return null
    val context = LocalContext.current
    val keys by produceState(FluentEmojiAssets.keysOrNull(), context) {
        if (value == null) value = FluentEmojiAssets.loadKeys(context.applicationContext)
    }
    return keys
}

/** Text with its emoji swapped for inline images, and the images to draw. */
@Immutable
class FluentText(val text: AnnotatedString, val inlineContent: Map<String, InlineTextContent>)

/**
 * Builds the inline-content version of [text], or null when no emoji in it has a Fluent asset (then
 * plain text is cheaper and identical). Each emoji becomes a square placeholder [emojiEm] em wide,
 * centred on the text line; its alternate text is the emoji itself, so TalkBack and copying still see
 * the original characters.
 */
fun buildFluentText(text: String, keys: Set<String>, emojiEm: Float = 1.2f): FluentText? {
    if (keys.isEmpty()) return null
    val segments = FluentEmojiParser.segments(text, keys::contains)
    if (segments.none { it.assetKey != null }) return null
    val used = LinkedHashSet<String>()
    val annotated = buildAnnotatedString {
        for (s in segments) {
            val key = s.assetKey
            if (key == null) append(s.text)
            else { used += key; appendInlineContent("fluent:$key", s.text) }
        }
    }
    val inline = used.associate { key ->
        "fluent:$key" to InlineTextContent(
            Placeholder(width = emojiEm.em, height = emojiEm.em, placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter),
        ) { alternate -> FluentEmojiImage(key, alternate, Modifier.fillMaxSize()) }
    }
    return FluentText(annotated, inline)
}

/**
 * A drop-in for [Text] that draws emoji as Fluent 3D images (Settings › Chat emoji). With System, or for
 * text without emoji, it is exactly the old [Text] call.
 */
@Composable
fun EmojiText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    overflow: TextOverflow = TextOverflow.Clip,
    maxLines: Int = Int.MAX_VALUE,
    style: TextStyle = LocalTextStyle.current,
    /** Emoji size relative to the font size. */
    emojiEm: Float = 1.2f,
) {
    val keys = rememberFluentEmojiKeys()
    val fluent = remember(text, keys, emojiEm) { keys?.let { buildFluentText(text, it, emojiEm) } }
    if (fluent == null) {
        Text(text, modifier, color = color, fontSize = fontSize, fontWeight = fontWeight, textAlign = textAlign,
            overflow = overflow, maxLines = maxLines, style = style)
    } else {
        Text(fluent.text, modifier, color = color, fontSize = fontSize, fontWeight = fontWeight, textAlign = textAlign,
            overflow = overflow, maxLines = maxLines, inlineContent = fluent.inlineContent, style = style)
    }
}

/**
 * One emoji image. A cached image draws at once; otherwise it is decoded in the background (only the
 * first time this emoji is seen in the process). If the file cannot be read, [fallback] is drawn as text.
 */
@Composable
fun FluentEmojiImage(key: String, fallback: String, modifier: Modifier = Modifier, large: Boolean = false, contentDescription: String? = null) {
    val context = LocalContext.current
    var bitmap by remember(key, large) { mutableStateOf(FluentEmojiAssets.cached(key, large)) }
    var failed by remember(key, large) { mutableStateOf(FluentEmojiAssets.isBroken(key, large)) }
    if (bitmap == null && !failed) {
        LaunchedEffect(key, large) {
            val loaded = FluentEmojiAssets.load(context.applicationContext, key, large)
            if (loaded == null) failed = true else bitmap = loaded
        }
    }
    val b = bitmap
    when {
        b != null -> Image(b, contentDescription = contentDescription, modifier = modifier,
            contentScale = ContentScale.Fit, filterQuality = FilterQuality.High)
        failed -> Box(modifier, contentAlignment = Alignment.Center) { Text(fallback, maxLines = 1) }
        else -> Spacer(modifier)
    }
}

/**
 * A single emoji on its own (emoji pings, the emoji tray): a [size] image in Fluent 3D, or the system
 * glyph at [fontSize] exactly as before with System (or when there is no asset for it).
 */
@Composable
fun EmojiGlyph(emoji: String, size: Dp, fontSize: TextUnit, modifier: Modifier = Modifier) {
    val keys = rememberFluentEmojiKeys()
    val key = remember(emoji, keys) { keys?.let { FluentEmojiParser.singleEmojiKey(emoji, it::contains) } }
    if (key == null) Text(emoji, modifier, fontSize = fontSize)
    else FluentEmojiImage(key, emoji, modifier.size(size).semantics { contentDescription = emoji }, large = size > 64.dp)
}
