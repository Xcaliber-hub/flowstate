package com.flowstate.focus.ui.groups

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter

/**
 * 1.9.4: a GIF or sticker inside a chat bubble. Coil animates it (the app's ImageLoader carries
 * the GIF decoders); a spinner rides on top while it loads. Tapping opens the full-screen viewer;
 * long-pressing reaches the bubble's usual message options.
 */
@Composable
fun MediaMessage(
    url: String,
    type: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var loading by remember(url) { mutableStateOf(true) }
    Box(
        modifier.size(220.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClickLabel = if (type == "gif") "View GIF full screen" else "View sticker full screen", onClick = onClick),
    ) {
        AsyncImage(
            model = url,
            contentDescription = type ?: "media",
            modifier = Modifier.size(220.dp),
            onState = { loading = it is AsyncImagePainter.State.Loading },
        )
        if (loading) CircularProgressIndicator(Modifier.size(32.dp).align(Alignment.Center))
    }
}
