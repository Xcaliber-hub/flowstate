package com.flowstate.focus.ui.groups

import android.content.Context
import android.net.Uri
import android.util.AttributeSet
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.EditText
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat

/**
 * 1.9.4: the group chat's message field. It is a plain EditText (hosted in the Compose message
 * bar) because that is what lets keyboards commit rich content: Gboard, SwiftKey and Fleksy hand
 * over GIFs and stickers as content URIs through commitContent instead of typing text. The
 * advertised MIME types are images only; anything else the keyboard sends stays text as before.
 */
class GifEditText @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : EditText(context, attrs) {

    /**
     * Called on the UI thread when the keyboard commits a GIF/sticker: its content URI, its MIME
     * type, and its link URI (some keyboards — KLIPY-based ones like Clink — commit a plain https
     * URL as one or the other instead of a local file).
     */
    var onContentReceived: ((Uri, String?, Uri?) -> Unit)? = null

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
        val base = super.onCreateInputConnection(outAttrs) ?: return null
        val mimeTypes = arrayOf("image/gif", "image/png", "image/jpeg", "image/webp")
        EditorInfoCompat.setContentMimeTypes(outAttrs, mimeTypes)
        return InputConnectionCompat.createWrapper(base, outAttrs) { info, flags, _ ->
            if (flags and InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION != 0) {
                runCatching { info.requestPermission() }
            }
            val description = info.description
            val mime = if (description != null && description.mimeTypeCount > 0) description.getMimeType(0) else null
            onContentReceived?.invoke(info.contentUri, mime, info.linkUri)
            true
        }
    }
}
