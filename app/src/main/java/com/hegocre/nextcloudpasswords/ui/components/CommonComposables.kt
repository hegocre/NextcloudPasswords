package com.hegocre.nextcloudpasswords.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldLabelPosition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.hegocre.nextcloudpasswords.api.Server
import com.hegocre.nextcloudpasswords.ui.theme.NextcloudPasswordsTheme
import kotlinx.coroutines.awaitCancellation
import okhttp3.Credentials

@Composable
fun OutlinedTextFieldWithCaption(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    label: String = "",
    captionText: String = "",
    errorText: String = "",
    keyboardType: KeyboardType = KeyboardType.Text,
    trailingIcon: @Composable (() -> Unit)? = null,
    onDone: () -> Unit = {}
) {
    val isError = errorText.isNotBlank()

    val keyboardController = LocalSoftwareKeyboardController.current

    Column(modifier = modifier) {
        OutlinedTextField(
            modifier = Modifier.align(Alignment.CenterHorizontally),
            state = state,
            lineLimits = TextFieldLineLimits.SingleLine,
            label = { Text(text = label) },
            keyboardOptions = KeyboardOptions.Default.copy(
                imeAction = ImeAction.Done,
                keyboardType = keyboardType
            ),
            onKeyboardAction = {
                onDone()
                keyboardController?.hide()
                it()
            },
            isError = isError,
            trailingIcon = trailingIcon,
            colors = OutlinedTextFieldDefaults.tonalColors().copy(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent
            ),
            shape = OutlinedTextFieldDefaults.roundedShape,
            labelPosition = TextFieldLabelPosition.Inside()
        )

        if (captionText.isNotBlank() || isError) {
            Text(
                text = if (!isError)
                    captionText
                else
                    errorText,
                style = if (!isError)
                    MaterialTheme.typography.labelSmall
                else
                    MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.error
                    ),
                modifier = Modifier.padding(start = 4.dp, top = 4.dp)
            )
        }
    }
}

@Composable
fun OutlinedSecureTextFieldWithCaption(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    label: String = "",
    captionText: String = "",
    errorText: String = "",
    textObfuscationMode: TextObfuscationMode = TextObfuscationMode.System,
    keyboardType: KeyboardType = KeyboardType.Text,
    trailingIcon: @Composable (() -> Unit)? = null,
) {
    val isError = errorText.isNotBlank()

    Column(modifier = modifier) {
        OutlinedSecureTextField(
            modifier = Modifier.align(Alignment.CenterHorizontally),
            state = state,
            label = { Text(text = label) },
            keyboardOptions = KeyboardOptions.Default.copy(
                imeAction = ImeAction.Done,
                keyboardType = keyboardType
            ),
            isError = isError,
            textObfuscationMode = textObfuscationMode,
            trailingIcon = trailingIcon,
            colors = OutlinedTextFieldDefaults.tonalColors().copy(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent
            ),
            shape = OutlinedTextFieldDefaults.roundedShape,
            labelPosition = TextFieldLabelPosition.Inside()
        )

        if (captionText.isNotBlank() || isError) {
            Text(
                text = if (!isError)
                    captionText
                else
                    errorText,
                style = if (!isError)
                    MaterialTheme.typography.labelSmall
                else
                    MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.error
                    ),
                modifier = Modifier.padding(start = 4.dp, top = 4.dp)
            )
        }
    }
}

@Composable
fun OutlinedClickableTextField(
    state: TextFieldState,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    outputTransformation: OutputTransformation? = null,
    textStyle: TextStyle = LocalTextStyle.current
) {
    val interactionSource = remember { MutableInteractionSource() }

    Box {
        InterceptPlatformTextInput(interceptor = { _, _ ->
            awaitCancellation()
        }) {
            OutlinedTextField(
                state = state,
                label = { Text(text = label) },
                modifier = modifier,
                inputTransformation = InputTransformation {
                    revertAllChanges()
                },
                outputTransformation = outputTransformation,
                lineLimits = TextFieldLineLimits.SingleLine,
                readOnly = true,
                textStyle = textStyle,
                colors = OutlinedTextFieldDefaults.tonalColors().copy(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    cursorColor = Color.Transparent
                ),
                shape = OutlinedTextFieldDefaults.roundedShape,
                labelPosition = TextFieldLabelPosition.Inside()
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable(
                    onClick = onClick,
                    interactionSource = interactionSource,
                    indication = null
                ),

            )
    }
}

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
    val state by painter.state.collectAsState()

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

@Preview
@Composable
fun OutlinedTextFieldPreview() {
    NextcloudPasswordsTheme {
        OutlinedTextFieldWithCaption(
            state = rememberTextFieldState("Hello World"),
            captionText = "Caption here"
        )
    }
}

// Text fields stretched across an unfolded foldable or tablet are hard to read and scan
fun Modifier.readableFormWidth(): Modifier = this
    .fillMaxWidth()
    .wrapContentWidth(Alignment.CenterHorizontally)
    .widthIn(max = 600.dp)
    .fillMaxWidth()

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FullScreenLoadingIndicator(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        LoadingIndicator()
    }
}
