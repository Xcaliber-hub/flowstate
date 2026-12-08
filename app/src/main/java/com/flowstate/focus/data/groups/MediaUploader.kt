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
 * 1.9.5: uploads a GIF or sticker the keyboard handed the chat to the push Worker's R2 bucket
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

    suspend fun uploadMedia(uri: Uri, type: String, mimeType: String?): UploadedMedia {
        if (baseUrl.isBlank()) throw IllegalStateException("GIFs aren't set up on this build (no relay URL).")
        val resolver = context.contentResolver
        // statSize is -1 when the keyboard's provider does not report a size; the byte count after
        // reading is checked too, and the Worker enforces the same cap server-side.
        val size = resolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
        if (size > CHAT_MEDIA_MAX_BYTES) throw IllegalArgumentException("That file is too large — the limit is 10 MB.")
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Couldn't read that file from the keyboard.")
        if (bytes.size > CHAT_MEDIA_MAX_BYTES) throw IllegalArgumentException("That file is too large — the limit is 10 MB.")
        val contentType = mimeType?.takeIf { it.startsWith("image/") }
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
}
