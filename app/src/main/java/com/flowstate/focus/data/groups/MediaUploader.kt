package com.flowstate.focus.data.groups

import android.content.Context
import android.net.Uri
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** A chat media file after upload: where it lives, and how big it was. */
data class UploadedMedia(val url: String, val size: Long)

/**
 * 1.9.5: uploads a GIF or sticker the keyboard handed the chat to the push Worker's KV store
 * (POST <worker>/media/upload, raw bytes, the sender's Firebase ID token as the bearer — the same
 * relay and the same check as chat pushes). Firebase Storage would need the Blaze plan; this stays
 * on free tiers. Returns the public URL a chat message points at. Files over
 * [CHAT_MEDIA_MAX_BYTES] are refused before anything is sent.
 */
class MediaUploader(
    private val context: Context,
    private val auth: FirebaseAuth?,
    private val baseUrl: String,
) {

    suspend fun uploadMedia(uri: Uri, type: String, mimeType: String?, linkUri: Uri? = null): UploadedMedia {
        if (baseUrl.isBlank()) throw IllegalStateException("GIFs aren't set up on this build (no relay URL).")
        val resolver = context.contentResolver
        // statSize is -1 when the keyboard's provider does not report a size (and some providers
        // throw instead of answering); the byte count after reading is checked too, and the
        // Worker enforces the same cap server-side.
        val size = runCatching { resolver.openFileDescriptor(uri, "r")?.use { it.statSize } }.getOrNull() ?: -1L
        if (size > CHAT_MEDIA_MAX_BYTES) throw IllegalArgumentException("That file is too large — the limit is 10 MB.")
        val fetched = readMedia(uri, linkUri)
        val bytes = fetched.bytes
        if (bytes.size > CHAT_MEDIA_MAX_BYTES) throw IllegalArgumentException("That file is too large — the limit is 10 MB.")
        val contentType = mimeType?.takeIf { it.startsWith("image/") }
            ?: fetched.contentType?.takeIf { it.startsWith("image/") }
            ?: resolver.getType(uri)?.takeIf { it.startsWith("image/") }
            ?: if (type == "gif") "image/gif" else "image/webp"

        var forceRefresh = false
        while (true) {
            val token = auth?.currentUser?.getIdToken(forceRefresh)?.await()?.token
                ?: throw IllegalStateException("Sign in again to send GIFs.")
            val conn = (URL(baseUrl.trimEnd('/') + "/media/upload").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15_000
                readTimeout = 60_000
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", contentType)
                setFixedLengthStreamingMode(bytes.size)
            }
            try {
                conn.outputStream.use { it.write(bytes) }
                val code = conn.responseCode
                if (code in 200..299) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val url = JSONObject(body).getString("url")
                    return UploadedMedia(url, bytes.size.toLong())
                }
                if (code == 401 && !forceRefresh) { forceRefresh = true; continue }
                val message = runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull()
                throw IllegalStateException(
                    when {
                        code == 503 -> "GIFs aren't set up on the server yet."
                        !message.isNullOrBlank() && message.length <= 120 -> message
                        else -> "Upload failed ($code)."
                    }
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    /** The bytes behind a committed GIF/sticker, plus the content type if the source named one. */
    private class Fetched(val bytes: ByteArray, val contentType: String?)

    /**
     * Reads what the keyboard committed. Most keyboards hand over a local content:// file, but
     * KLIPY-based ones (Clink and friends) commit a plain https URL instead — as the content URI
     * or as the link URI — so every shape is tried before giving up.
     */
    private fun readMedia(uri: Uri, linkUri: Uri?): Fetched {
        val scheme = uri.scheme?.lowercase()
        if (scheme == "content" || scheme == "file" || scheme == "android.resource") {
            try {
                context.contentResolver.openInputStream(uri)?.use { return Fetched(it.readBytes(), null) }
            } catch (e: Exception) {
                if (e is IllegalArgumentException) throw e
                // fall through to the URL routes below
            }
        }
        for (candidate in listOfNotNull(uri, linkUri)) {
            val s = candidate.scheme?.lowercase()
            if (s == "http" || s == "https") return download(candidate)
        }
        try {
            context.contentResolver.openInputStream(uri)?.use { return Fetched(it.readBytes(), null) }
        } catch (e: Exception) {
            if (e is IllegalArgumentException) throw e
        }
        throw IllegalStateException("Couldn't read that GIF from the keyboard.")
    }

    /** Downloads a keyboard-committed URL, refusing anything over the chat's size cap. */
    private fun download(url: Uri): Fetched {
        val conn = (URL(url.toString()).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "Flowstate Android")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("Couldn't download that GIF (error $code).")
            val out = java.io.ByteArrayOutputStream()
            conn.inputStream.use { stream ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = stream.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    if (out.size() > CHAT_MEDIA_MAX_BYTES) throw IllegalArgumentException("That file is too large — the limit is 10 MB.")
                }
            }
            return Fetched(out.toByteArray(), conn.contentType?.substringBefore(';')?.trim())
        } finally {
            conn.disconnect()
        }
    }
}
