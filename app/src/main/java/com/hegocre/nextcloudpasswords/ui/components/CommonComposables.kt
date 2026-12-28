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
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.insert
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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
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
import com.hegocre.nextcloudpasswords.R
import com.hegocre.nextcloudpasswords.api.Server
import com.hegocre.nextcloudpasswords.ui.theme.NextcloudPasswordsTheme
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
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

@Stable
class DateTextFieldState(
    val textFieldState: TextFieldState,
    val minDateMillis: Long?,
    locale: Locale = Locale.getDefault(),
) {
    val patternWithDelimiters: String
    val patternWithoutDelimiters: String
    val displayPattern: String

    private val dateFormat: SimpleDateFormat
    internal val outputTransformation: OutputTransformation

    init {
        val (withDelimiters, withoutDelimiters) = buildDateInputPattern(locale)
        patternWithDelimiters = withDelimiters
        patternWithoutDelimiters = withoutDelimiters
        displayPattern = withDelimiters.uppercase(locale)
        dateFormat = createUtcDateFormat(withoutDelimiters, locale)
        outputTransformation = DateOutputTransformation(withDelimiters)
    }

    val rawText: String
        get() = textFieldState.text.toString()

    val isComplete: Boolean
        get() = rawText.length == patternWithoutDelimiters.length

    val parsedMillis: Long? by derivedStateOf {
        if (isComplete) {
            runCatching { dateFormat.parse(rawText)?.time }.getOrNull()
        } else {
            null
        }
    }

    val isInvalidFormat: Boolean
        get() = isComplete && (parsedMillis == null)

    val isBeforeMinDate: Boolean
        get() {
            val millis = parsedMillis ?: return false
            return minDateMillis != null && millis <= minDateMillis
        }

    val isValid: Boolean
        get() = rawText.isEmpty() || (parsedMillis != null && !isBeforeMinDate)

    val selectedDateMillis: Long?
        get() = if (isValid) parsedMillis else null
}

@Composable
fun rememberDateTextFieldState(
    initialDateMillis: Long? = null,
    minDateMillis: Long? = null,
): DateTextFieldState {
    val locale = remember { Locale.getDefault() }
    val initialText = remember(initialDateMillis, locale) {
        initialDateMillis?.let { millis ->
            val (_, patternWithoutDelimiters) = buildDateInputPattern(locale)
            createUtcDateFormat(patternWithoutDelimiters, locale).format(Date(millis))
        }.orEmpty()
    }
    val textFieldState = rememberTextFieldState(initialText = initialText)
    return remember(textFieldState, minDateMillis, locale) {
        DateTextFieldState(
            textFieldState = textFieldState,
            minDateMillis = minDateMillis,
            locale = locale,
        )
    }
}

private fun createUtcDateFormat(patternWithoutDelimiters: String, locale: Locale): SimpleDateFormat =
    SimpleDateFormat(patternWithoutDelimiters, locale).apply {
        isLenient = false
        timeZone = TimeZone.getTimeZone("UTC")
    }

@Composable
fun OutlinedDateTextField(
    state: DateTextFieldState,
    label: String,
    modifier: Modifier = Modifier,
) {
    var hasBeenFocused by remember { mutableStateOf(false) }
    var showIncompleteError by remember { mutableStateOf(false) }

    val errorText = when {
        state.isInvalidFormat || (showIncompleteError && state.rawText.isNotEmpty() && !state.isComplete) -> {
            stringResource(R.string.error_invalid_date_format, state.displayPattern)
        }
        state.isBeforeMinDate -> {
            stringResource(R.string.error_date_must_be_in_future)
        }
        else -> null
    }

    OutlinedTextField(
        state = state.textFieldState,
        label = { Text(label) },
        placeholder = { Text(state.displayPattern) },
        supportingText = errorText?.let { error -> { Text(error) } },
        isError = errorText != null,
        inputTransformation = InputTransformation {
            if (
                length > state.patternWithoutDelimiters.length ||
                !asCharSequence().all { it.isDigit() }
            ) {
                revertAllChanges()
            }
        },
        outputTransformation = state.outputTransformation,
        keyboardOptions = KeyboardOptions(
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done,
        ),
        lineLimits = TextFieldLineLimits.SingleLine,
        colors = OutlinedTextFieldDefaults.tonalColors().copy(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent
        ),
        shape = OutlinedTextFieldDefaults.roundedShape,
        labelPosition = TextFieldLabelPosition.Inside(),
        modifier = modifier.onFocusChanged { focusState ->
            if (focusState.isFocused) {
                hasBeenFocused = true
                showIncompleteError = false
            } else if (hasBeenFocused) {
                showIncompleteError = true
            }
        }
    )
}

private fun buildDateInputPattern(locale: Locale): Pair<String, String> {
    val raw = (DateFormat.getDateInstance(DateFormat.SHORT, locale) as? SimpleDateFormat)
        ?.toPattern()
        ?: "MM/dd/yyyy"
    val trimmed = raw
        .replace(Regex("'[^']*'"), "")
        .replace(Regex("[^dMy/\\-.]"), "")
        .trim('/', '-', '.')
        .replace(Regex("d+"), "dd")
        .replace(Regex("M+"), "MM")
        .replace(Regex("y+"), "yyyy")
    val patternWithDelimiters = if (
        trimmed.contains("dd") &&
        trimmed.contains("MM") &&
        trimmed.contains("yyyy") &&
        trimmed.count { it.isLetter() } == 8
    ) {
        trimmed
    } else {
        "MM/dd/yyyy"
    }
    return patternWithDelimiters to patternWithDelimiters.filter { it.isLetter() }
}

private class DateOutputTransformation(patternWithDelimiters: String) : OutputTransformation {
    private val delimiters: List<Pair<Int, String>> = buildList {
        var digitIndex = 0
        patternWithDelimiters.forEach { ch ->
            if (ch.isLetter()) {
                digitIndex++
            } else {
                add(digitIndex to ch.toString())
            }
        }
    }

    override fun TextFieldBuffer.transformOutput() {
        val originalLength = length
        var insertedCount = 0
        delimiters.forEach { (offset, delimiter) ->
            if (offset < originalLength) {
                insert(offset + insertedCount, delimiter)
                insertedCount += delimiter.length
            }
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
