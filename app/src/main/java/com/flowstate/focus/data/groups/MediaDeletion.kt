package com.flowstate.focus.data.groups

import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.tasks.await

/**
 * 1.9.4: deletes a chat media file from Firebase Storage by its download URL, so deleting a
 * GIF/sticker message does not leave the file behind. Best effort: a failure here never blocks
 * deleting the message itself.
 */
suspend fun deleteMedia(url: String) {
    FirebaseStorage.getInstance().getReferenceFromUrl(url).delete().await()
}
