package com.adib.iosify

import android.inputmethodservice.InputMethodService
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.TextView

class IOSifyKeyboardService : InputMethodService() {

    private enum class Mode {
        LETTERS, NUMBERS, SYMBOLS, EMOJI, CLIPBOARD
    }

    private var mode = Mode.LETTERS
    private var shifted = false
    private var capsLock = false
    private var root: LinearLayout? = null

    private var theme = 0
    private var accent = 0
    private var keyHeight = 50
    private var keyRadius = 9
    private var vibration = true

    private val accents = listOf(
        Color.rgb(155, 190, 255),
        Color.rgb(101, 214, 165),
        Color.rgb(255, 159, 173),
        Color.rgb(182, 156, 255),
        Color.rgb(255, 195, 107)
    )

    private val letterRows = listOf(
        listOf("Q","W","E","R","T","Y","U","I","O","P"),
        listOf("A","S","D","F","G","H","J","K","L"),
        listOf("⇧","Z","X","C","V","B","N","M","⌫"),
        listOf("🌐","😊","📋","123",",","space",".","↵")
    )

    private val numberRows = listOf(
        listOf("1","2","3","4","5","6","7","8","9","0"),
        listOf("@","#","$","%","&","-","+","(",")"),
        listOf("#+=","*","\"","'",":",";","!","?","⌫"),
        listOf("ABC","🌐","😊","📋",",","space",".","↵")
    )

    private val symbolRows = listOf(
        listOf("~","`","|","•","√","π","÷","×","¶","∆"),
        listOf("£","¢","€","¥","^","°","=","{","}"),
        listOf("123","\\","©","®","™","✓","[","]","⌫"),
        listOf("ABC","🌐","😊","📋",",","space",".","↵")
    )

    private val emojiRows = listOf(
        listOf("😀","😁","😂","🤣","😊","😍","🥰","😘"),
        listOf("🥹","😭","😎","🤔","🙄","😴","🤯","🥳"),
        listOf("👍","👎","👏","🙏","❤️","🔥","✨","💀"),
        listOf("ABC","🌐","📋","⌫","space","↵")
    )

    private fun loadSettings() {
        val p = getSharedPreferences(
            "iosify_settings",
            Context.MODE_PRIVATE
        )

        theme = p.getInt("theme", 0)
        accent = p.getInt("color", 0).coerceIn(0, 4)
        keyHeight = p.getFloat("height", 50f)
            .toInt().coerceIn(42, 65)
        keyRadius = p.getFloat("radius", 9f)
            .toInt().coerceIn(3, 20)
        vibration = p.getBoolean("vibration", true)
    }

    override fun onCreateInputView(): View {
        loadSettings()

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(5), dp(4), dp(5))
            setBackgroundColor(
                if (theme == 0) Color.rgb(22, 25, 33)
                else Color.rgb(225, 228, 235)
            )
        }

        renderKeyboard()
        return root!!
    }

    private fun renderKeyboard() {
        val container = root ?: return
        container.removeAllViews()

        if (mode == Mode.CLIPBOARD) {
            renderClipboard(container)
            return
        }

        val rows = when (mode) {
            Mode.LETTERS -> letterRows
            Mode.NUMBERS -> numberRows
            Mode.SYMBOLS -> symbolRows
            Mode.EMOJI -> emojiRows
            Mode.CLIPBOARD -> emptyList()
        }

        rows.forEach { row ->
            val line = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }

            row.forEach { label ->
                val special = label in listOf(
                    "⇧", "⌫", "123", "#+=", "ABC", "↵", "📋"
                )

                val key = TextView(this).apply {
                    text = when {
                        label == "space" -> " "
                        mode == Mode.LETTERS &&
                            label.length == 1 &&
                            label[0].isLetter() ->
                            if (shifted || capsLock) label
                            else label.lowercase()

                        label == "⇧" && capsLock -> "⬆"
                        else -> label
                    }

                    textSize = when {
                        mode == Mode.EMOJI -> 23f
                        label == "space" -> 13f
                        label.length > 2 -> 13f
                        else -> 18f
                    }

                    setTextColor(
                        if (theme == 0) Color.WHITE
                        else Color.rgb(25, 28, 35)
                    )

                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    isSingleLine = true

                    typeface = Typeface.create(
                        "sans-serif-medium",
                        Typeface.NORMAL
                    )

                    background = GradientDrawable().apply {
                        setColor(
                            if (special) accents[accent]
                            else if (theme == 0)
                                Color.rgb(48, 54, 66)
                            else Color.WHITE
                        )
                        cornerRadius = dp(keyRadius).toFloat()
                    }

                    val weight = when (label) {
                        "space" -> 4f
                        "🌐", "😊", "📋", "123",
                        "ABC", "⇧", "⌫", "#+=" -> 1.25f
                        else -> 1f
                    }

                    layoutParams = LinearLayout.LayoutParams(
                        0,
                        dp(keyHeight),
                        weight
                    ).apply {
                        setMargins(dp(2), dp(3), dp(2), dp(3))
                    }

                    setOnClickListener {
                        handleKey(label)
                    }
                }

                line.addView(key)
            }

            container.addView(
                line,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
    }

    private fun renderClipboard(container: LinearLayout) {
        val textColor = if (theme == 0) Color.WHITE else Color.BLACK
        val muted = if (theme == 0) Color.LTGRAY else Color.DKGRAY

        val title = TextView(this).apply {
            text = "Clipboard"
            textSize = 20f
            setTextColor(textColor)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }

        container.addView(title)

        val clipboard = getSystemService(
            Context.CLIPBOARD_SERVICE
        ) as ClipboardManager

        val clipText = try {
            if (clipboard.hasPrimaryClip()) {
                clipboard.primaryClip
                    ?.getItemAt(0)
                    ?.coerceToText(this)
                    ?.toString()
            } else null
        } catch (_: Exception) {
            null
        }

        val preview = TextView(this).apply {
            text = clipText ?: "Belum ada teks yang disalin."
            textSize = 15f
            setTextColor(
                if (clipText == null) muted else textColor
            )
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 4
            setPadding(dp(12), dp(12), dp(12), dp(12))

            background = GradientDrawable().apply {
                setColor(
                    if (theme == 0) Color.rgb(48, 54, 66)
                    else Color.WHITE
                )
                cornerRadius = dp(keyRadius).toFloat()
            }
        }

        container.addView(
            preview,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                setMargins(dp(5), dp(5), dp(5), dp(5))
            }
        )

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val paste = TextView(this).apply {
            text = "Tempel"
            gravity = Gravity.CENTER
            setTextColor(Color.BLACK)

            background = GradientDrawable().apply {
                setColor(accents[accent])
                cornerRadius = dp(keyRadius).toFloat()
            }

            layoutParams = LinearLayout.LayoutParams(
                0, dp(keyHeight), 2f
            ).apply {
                setMargins(dp(3), dp(3), dp(3), dp(3))
            }

            setOnClickListener {
                if (!clipText.isNullOrEmpty()) {
                    currentInputConnection?.commitText(clipText, 1)
                }
            }
        }

        val back = TextView(this).apply {
            text = "ABC"
            gravity = Gravity.CENTER
            setTextColor(textColor)

            background = GradientDrawable().apply {
                setColor(
                    if (theme == 0) Color.rgb(65, 72, 87)
                    else Color.WHITE
                )
                cornerRadius = dp(keyRadius).toFloat()
            }

            layoutParams = LinearLayout.LayoutParams(
                0, dp(keyHeight), 1f
            ).apply {
                setMargins(dp(3), dp(3), dp(3), dp(3))
            }

            setOnClickListener {
                mode = Mode.LETTERS
                renderKeyboard()
            }
        }

        actions.addView(paste)
        actions.addView(back)
        container.addView(actions)

        val cursorRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        listOf("←", "→").forEach { direction ->
            val cursor = TextView(this).apply {
                text = direction
                textSize = 22f
                gravity = Gravity.CENTER
                setTextColor(textColor)

                background = GradientDrawable().apply {
                    setColor(
                        if (theme == 0) Color.rgb(48, 54, 66)
                        else Color.WHITE
                    )
                    cornerRadius = dp(keyRadius).toFloat()
                }

                layoutParams = LinearLayout.LayoutParams(
                    0, dp(40), 1f
                ).apply {
                    setMargins(dp(3), dp(3), dp(3), dp(3))
                }

                setOnClickListener {
                    val code = if (direction == "←") {
                        KeyEvent.KEYCODE_DPAD_LEFT
                    } else {
                        KeyEvent.KEYCODE_DPAD_RIGHT
                    }

                    currentInputConnection?.sendKeyEvent(
                        KeyEvent(KeyEvent.ACTION_DOWN, code)
                    )

                    currentInputConnection?.sendKeyEvent(
                        KeyEvent(KeyEvent.ACTION_UP, code)
                    )
                }
            }

            cursorRow.addView(cursor)
        }

        container.addView(cursorRow)
    }

    private fun tapFeedback() {
        if (!vibration) return

        try {
            val vibrator = getSystemService(
                Context.VIBRATOR_SERVICE
            ) as Vibrator

            if (Build.VERSION.SDK_INT >= 26) {
                vibrator.vibrate(
                    VibrationEffect.createOneShot(
                        12,
                        VibrationEffect.DEFAULT_AMPLITUDE
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(12)
            }
        } catch (_: Exception) {
        }
    }

    private fun showKeyboardPicker() {
        try {
            val imm = getSystemService(
                Context.INPUT_METHOD_SERVICE
            ) as InputMethodManager

            imm.showInputMethodPicker()
        } catch (_: Exception) {
        }
    }

    private fun handleKey(key: String) {
        val ic = currentInputConnection ?: return
        tapFeedback()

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

            "space" -> {
                ic.commitText(" ", 1)
            }

            "🌐" -> {
                if (Build.VERSION.SDK_INT >= 28) {
                    val switched = switchToNextInputMethod(false)
                    if (!switched) showKeyboardPicker()
                } else {
                    showKeyboardPicker()
                }
            }

            "😊" -> {
                mode = if (mode == Mode.EMOJI) {
                    Mode.LETTERS
                } else {
                    Mode.EMOJI
                }
                renderKeyboard()
            }

            "📋" -> {
                mode = Mode.CLIPBOARD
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
                mode = Mode.NUMBERS
                shifted = false
                renderKeyboard()
            }

            "#+=" -> {
                mode = Mode.SYMBOLS
                renderKeyboard()
            }

            "ABC" -> {
                mode = Mode.LETTERS
                shifted = false
                renderKeyboard()
            }

            else -> {
                val output = if (
                    mode == Mode.LETTERS &&
                    key.length == 1 &&
                    key[0].isLetter()
                ) {
                    if (shifted || capsLock) {
                        key.uppercase()
                    } else {
                        key.lowercase()
                    }
                } else {
                    key
                }

                ic.commitText(output, 1)

                if (mode == Mode.LETTERS && shifted) {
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

        loadSettings()
        shifted = false
        capsLock = false
        mode = Mode.LETTERS

        renderKeyboard()
    }
}
