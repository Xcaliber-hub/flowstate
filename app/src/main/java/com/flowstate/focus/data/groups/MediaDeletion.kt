package com.flowstate.focus.data.groups

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.tasks.await
import java.net.HttpURLConnection
import java.net.URL

/**
 * 1.9.5: deletes a chat media file from the push Worker's R2 bucket (DELETE on the file's own
 * URL, with the sender's ID token; the Worker only lets the owner delete), so deleting a
 * GIF/sticker message does not leave the file behind. Best effort: a failure here never blocks
 * deleting the message itself.
 */
suspend fun deleteMedia(baseUrl: String, auth: FirebaseAuth?, mediaUrl: String) {
    if (baseUrl.isBlank() || !mediaUrl.startsWith(baseUrl.trimEnd('/'))) return
    val token = auth?.currentUser?.getIdToken(false)?.await()?.token ?: return
    val conn = (URL(mediaUrl).openConnection() as HttpURLConnection).apply {
        requestMethod = "DELETE"
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("Authorization", "Bearer $token")
    }
    try { conn.responseCode } finally { conn.disconnect() }
}
