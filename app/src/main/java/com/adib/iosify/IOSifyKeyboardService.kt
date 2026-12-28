
package com.adib.iosify

import android.inputmethodservice.InputMethodService
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.TextView

class IOSifyKeyboardService : InputMethodService() {

    private enum class KeyboardMode {
        LETTERS, NUMBERS, SYMBOLS, EMOJI
    }

    private var mode = KeyboardMode.LETTERS
    private var shifted = false
    private var capsLock = false
    private var keyboardRoot: LinearLayout? = null

    private val letterRows = listOf(
        listOf("Q","W","E","R","T","Y","U","I","O","P"),
        listOf("A","S","D","F","G","H","J","K","L"),
        listOf("⇧","Z","X","C","V","B","N","M","⌫"),
        listOf("🌐","😊","123",",","space",".","↵")
    )

    private val numberRows = listOf(
        listOf("1","2","3","4","5","6","7","8","9","0"),
        listOf("@","#","$","%","&","-","+","(",")"),
        listOf("#+=","*","\"","'",":",";","!","?","⌫"),
        listOf("ABC","🌐","😊",",","space",".","↵")
    )

    private val symbolRows = listOf(
        listOf("~","`","|","•","√","π","÷","×","¶","∆"),
        listOf("£","¢","€","¥","^","°","=","{","}"),
        listOf("123","\\","©","®","™","✓","[","]","⌫"),
        listOf("ABC","🌐","😊",",","space",".","↵")
    )

    private val emojiRows = listOf(
        listOf("😀","😁","😂","🤣","😊","😍","🥰","😘"),
        listOf("🥹","😭","😎","🤔","🙄","😴","🤯","🥳"),
        listOf("👍","👎","👏","🙏","❤️","🔥","✨","💀"),
        listOf("ABC","🌐","⌫","space","↵")
    )

    override fun onCreateInputView(): View {
        keyboardRoot = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(5), dp(4), dp(5))
            setBackgroundColor(Color.rgb(22, 25, 33))
        }

        renderKeyboard()
        return keyboardRoot!!
    }

    private fun renderKeyboard() {
        val root = keyboardRoot ?: return
        root.removeAllViews()

        val rows = when (mode) {
            KeyboardMode.LETTERS -> letterRows
            KeyboardMode.NUMBERS -> numberRows
            KeyboardMode.SYMBOLS -> symbolRows
            KeyboardMode.EMOJI -> emojiRows
        }

        rows.forEach { row ->
            val line = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }

            row.forEach { label ->
                val displayText = when (label) {
                    "space" -> " "
                    "⇧" -> if (capsLock) "⬆" else "⇧"
                    else -> label
                }

                val key = TextView(this).apply {
                    text = if (
                        mode == KeyboardMode.LETTERS &&
                        label.length == 1 &&
                        label[0].isLetter()
                    ) {
                        if (shifted || capsLock) label else label.lowercase()
                    } else displayText

                    textSize = when {
                        label == "space" -> 13f
                        label.length > 2 -> 13f
                        mode == KeyboardMode.EMOJI -> 23f
                        else -> 18f
                    }

                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    isSingleLine = true
                    typeface = Typeface.create(
                        "sans-serif-medium",
                        Typeface.NORMAL
                    )

                    background = GradientDrawable().apply {
                        setColor(
                            if (label in listOf(
                                "⇧", "⌫", "123", "#+=",
                                "ABC", "↵"
                            )) Color.rgb(65, 72, 87)
                            else Color.rgb(48, 54, 66)
                        )
                        cornerRadius = dp(9).toFloat()
                    }

                    val weight = when (label) {
                        "space" -> 4f
                        "🌐", "😊", "123", "ABC",
                        "⇧", "⌫", "#+=" -> 1.25f
                        else -> 1f
                    }

                    val params = LinearLayout.LayoutParams(
                        0, dp(50), weight
                    )

                    params.setMargins(
                        dp(2), dp(3), dp(2), dp(3)
                    )

                    layoutParams = params

                    contentDescription = when (label) {
                        "space" -> "Space"
                        "⌫" -> "Backspace"
                        "↵" -> "Enter"
                        "⇧" -> "Shift"
                        else -> label
                    }

                    setOnClickListener {
                        handleKey(label)
                    }
                }

                line.addView(key)
            }

            root.addView(
                line,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
    }

    private fun handleKey(key: String) {
        val ic = currentInputConnection ?: return

        when (key) {
            "⌫" -> {
                ic.deleteSurroundingTextInCodePoints(1, 0)
            }

            "↵" -> {
                val action = currentInputEditorInfo
                    ?.imeOptions
                    ?.and(EditorInfo.IME_MASK_ACTION)

                if (
                    action != null &&
                    action != EditorInfo.IME_ACTION_NONE &&
                    action != EditorInfo.IME_ACTION_UNSPECIFIED
                ) {
                    ic.performEditorAction(action)
                } else {
                    ic.commitText("\n", 1)
                }
            }

            "space" -> ic.commitText(" ", 1)

            "🌐" -> {
                switchToNextInputMethod(false)
            }

            "😊" -> {
                mode = if (mode == KeyboardMode.EMOJI) {
                    KeyboardMode.LETTERS
                } else {
                    KeyboardMode.EMOJI
                }
                renderKeyboard()
            }

            "⇧" -> {
                if (shifted) {
                    capsLock = !capsLock
                    shifted = false
                } else {
                    shifted = true
                }
                renderKeyboard()
            }

            "123" -> {
                mode = KeyboardMode.NUMBERS
                shifted = false
                renderKeyboard()
            }

            "#+=" -> {
                mode = KeyboardMode.SYMBOLS
                renderKeyboard()
            }

            "ABC" -> {
                mode = KeyboardMode.LETTERS
                shifted = false
                renderKeyboard()
            }

            else -> {
                val output = if (
                    mode == KeyboardMode.LETTERS &&
                    key.length == 1 &&
                    key[0].isLetter()
                ) {
                    if (shifted || capsLock) key.uppercase()
                    else key.lowercase()
                } else {
                    key
                }

                ic.commitText(output, 1)

                if (mode == KeyboardMode.LETTERS && shifted) {
                    shifted = false
                    renderKeyboard()
                }
            }
        }
    }

    private fun dp(value: Int): Int {
        return (
            value * resources.displayMetrics.density + 0.5f
        ).toInt()
    }

    override fun onStartInput(
        attribute: EditorInfo?,
        restarting: Boolean
    ) {
        super.onStartInput(attribute, restarting)
        shifted = false
        capsLock = false
        mode = KeyboardMode.LETTERS
        renderKeyboard()
    }
}
