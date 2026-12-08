package com.flowstate.focus.data.groups

import android.content.Context
import android.net.Uri
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.tasks.await
import java.util.UUID

/** A chat media file after upload: where it lives, and how big it was. */
data class UploadedMedia(val url: String, val size: Long)

/**
 * 1.9.4: uploads a GIF or sticker the keyboard handed the chat to Firebase Storage, under the
 * sender's own folder (chat_media/<uid>/...), and returns the download URL a chat message points
 * at. Files over [CHAT_MEDIA_MAX_BYTES] are refused before anything is sent.
 */
class MediaUploader(private val context: Context) {

    suspend fun uploadMedia(uri: Uri, type: String, userId: String): UploadedMedia {
        // statSize is -1 when the keyboard's provider does not report a size; only a known
        // oversize is refused here (the Storage rules enforce the same cap server-side).
        val size = context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
        if (size > CHAT_MEDIA_MAX_BYTES) throw IllegalArgumentException("That file is too large — the limit is 10 MB.")

        val extension = when (type) {
            "gif" -> "gif"
            else -> "webp"
        }
        val reference = FirebaseStorage.getInstance().reference
            .child("chat_media/$userId/${UUID.randomUUID()}.$extension")

        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Couldn't read that file from the keyboard.")
        stream.use { reference.putStream(it).await() }

        return UploadedMedia(reference.downloadUrl.await().toString(), if (size > 0) size else 0L)
    }
}
