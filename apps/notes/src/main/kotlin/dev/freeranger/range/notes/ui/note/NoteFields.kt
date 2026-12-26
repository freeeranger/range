package dev.freeranger.range.notes.ui.note

import android.view.inputmethod.InputConnectionWrapper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import dev.freeranger.range.notes.R

/** The note's title being written. Given a [cursor], it takes the keyboard there and says so with [onPlaced]. */
@Composable
internal fun TitleField(title: String, onChange: (String) -> Unit, cursor: Int?, onPlaced: () -> Unit, modifier: Modifier = Modifier) {
    CursorField(
        text = title,
        onChange = { onChange(it.replace("\n", " ")) },
        cursor = cursor,
        onPlaced = onPlaced,
        placeholder = stringResource(R.string.note_title),
        style = MaterialTheme.typography.headlineMedium,
        modifier = modifier,
    )
}

/** A field over plain [text] which, given a [cursor], takes the keyboard with its cursor there, then says so with [onPlaced]. */
@Composable
internal fun CursorField(
    text: String,
    onChange: (String) -> Unit,
    cursor: Int?,
    onPlaced: () -> Unit,
    style: TextStyle,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
) {
    var field by remember { mutableStateOf(TextFieldValue(text)) }
    // Text changed from outside, or turned down by [onChange], wins over what was typed.
    val shown = if (field.text == text) field else TextFieldValue(text, TextRange(text.length))
    val focus = remember { FocusRequester() }
    LaunchedEffect(cursor) {
        if (cursor == null) return@LaunchedEffect
        field = shown.copy(selection = TextRange(cursor.coerceIn(0, text.length)))
        focus.requestFocus()
        onPlaced()
    }
    PlainField(
        value = shown,
        onValueChange = {
            field = it
            if (it.text != text) onChange(it.text)
        },
        style = style,
        modifier = modifier.focusRequester(focus),
        placeholder = placeholder,
    )
}

/** A borderless text field, as notes are written straight on the page. */
@Composable
internal fun PlainField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    style: TextStyle,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    placeholderColor: Color = MaterialTheme.colorScheme.outline,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    onTextLayout: (TextLayoutResult) -> Unit = {},
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        textStyle = style.copy(color = if (style.color.isSpecified) style.color else MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        visualTransformation = visualTransformation,
        onTextLayout = onTextLayout,
        decorationBox = { inner ->
            Box {
                if (value.text.isEmpty() && placeholder != null) Text(placeholder, style = style, color = placeholderColor)
                inner()
            }
        },
    )
}

/**
 * Hears Backspace in the field inside while it's [empty], where there's nothing to delete and so no
 * change to hear. Some keyboards send it as a key, others as a deletion of nothing.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun BackspaceWhenEmpty(empty: Boolean, onBackspace: () -> Unit, content: @Composable (Modifier) -> Unit) {
    val isEmpty by rememberUpdatedState(empty)
    val heard by rememberUpdatedState(onBackspace)
    val interceptor = remember {
        PlatformTextInputInterceptor { request, next ->
            next.startInputMethod(
                PlatformTextInputMethodRequest { attributes ->
                    object : InputConnectionWrapper(request.createInputConnection(attributes), false) {
                        override fun deleteSurroundingText(before: Int, after: Int): Boolean {
                            if (before > 0 && isEmpty) heard()
                            return super.deleteSurroundingText(before, after)
                        }

                        override fun deleteSurroundingTextInCodePoints(before: Int, after: Int): Boolean {
                            if (before > 0 && isEmpty) heard()
                            return super.deleteSurroundingTextInCodePoints(before, after)
                        }
                    }
                },
            )
        }
    }
    InterceptPlatformTextInput(interceptor) {
        content(
            Modifier.onPreviewKeyEvent {
                val backspace = isEmpty && it.key == Key.Backspace
                if (backspace && it.type == KeyEventType.KeyDown) heard()
                backspace
            },
        )
    }
}

/** Lets go of the focused field once its keyboard is put away, so what was being typed settles into the page. */
@Composable
internal fun LeaveWithKeyboard(focused: Boolean) {
    val focus = LocalFocusManager.current
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    LaunchedEffect(focused) {
        if (!focused) return@LaunchedEffect
        var shown = false
        snapshotFlow { ime.getBottom(density) > 0 }.collect { visible ->
            if (visible) shown = true else if (shown) focus.clearFocus()
        }
    }
}
