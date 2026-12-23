package io.github.domity.cybertheme.molecules

import android.graphics.Typeface
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.text.method.PasswordTransformationMethod
import android.util.TypedValue
import android.view.Gravity
import android.widget.EditText
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.domity.cybertheme.atoms.CyberText
import io.github.domity.cybertheme.atoms.cutRect
import io.github.domity.cybertheme.foundation.CyberTheme
import io.github.domity.cybertheme.foundation.CyberTypography

@Composable
fun CyberInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    obscureText: Boolean = false
) {
    val colors = CyberTheme.colors
    val borderColor = if (value.isNotEmpty()) colors.primary else colors.border
    val currentOnValueChange by rememberUpdatedState(onValueChange)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .drawWithCache {
                val path = Path().apply { cutRect(0f, 0f, size.width, size.height, 8.dp.toPx()) }
                val stroke = Stroke(1.dp.toPx())
                onDrawBehind {
                    drawPath(path, colors.surface)
                    drawPath(path, borderColor, style = stroke)
                }
            }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) CyberText(text = placeholder, color = colors.textDim)
        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { context ->
                EditText(context).apply {
                    background = null
                    setPadding(0, 0, 0, 0)
                    minimumHeight = 0
                    minimumWidth = 0
                    includeFontPadding = false
                    gravity = Gravity.CENTER_VERTICAL or Gravity.START
                    isSingleLine = true
                    inputType = InputType.TYPE_CLASS_TEXT
                    typeface = Typeface.DEFAULT
                    setTextColor(colors.text.toArgb())
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, CyberTypography.body.fontSize.value)
                    highlightColor = colors.primary.copy(alpha = 0.35f).toArgb()
                    textCursorDrawable?.setTint(colors.primary.toArgb())
                    addTextChangedListener(object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {}
                        override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {}
                        override fun afterTextChanged(s: Editable) = currentOnValueChange(s.toString())
                    })
                }
            },
            update = { editText ->
                editText.isEnabled = enabled
                editText.isFocusable = enabled
                editText.isFocusableInTouchMode = enabled
                editText.transformationMethod =
                    if (obscureText) PasswordTransformationMethod.getInstance() else null
                if (editText.text.toString() != value) {
                    editText.setText(value)
                    editText.setSelection(value.length)
                }
            },
        )
    }
}
