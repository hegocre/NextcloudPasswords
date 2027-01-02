package com.hegocre.nextcloudpasswords.ui.components.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.hegocre.nextcloudpasswords.api.Server
import okhttp3.Credentials

@Composable
fun RemoteIcon(
    url: String,
    server: Server,
    placeholder: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val model = remember(url, server) {
        ImageRequest.Builder(context).apply {
            data(url)
            val headers = NetworkHeaders.Builder()
                .set("OCS-APIRequest", "true")
                .set("Authorization", Credentials.basic(server.username, server.password))
                .build()
            httpHeaders(headers)
            crossfade(true)
        }.build()
    }

    val painter = rememberAsyncImagePainter(model)
    val state by painter.state.collectAsStateWithLifecycle()

    val showPlaceHolder by remember {
        derivedStateOf { state !is AsyncImagePainter.State.Success }
    }

    Box(modifier = modifier) {
        Image(
            painter = painter,
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize(),
        )

        AnimatedVisibility(
            visible = showPlaceHolder,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Icon(
                imageVector = placeholder,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}