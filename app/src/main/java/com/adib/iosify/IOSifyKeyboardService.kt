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
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.text.InputType
import android.widget.TextView

class IOSifyKeyboardService : InputMethodService() {

    private enum class Mode {
        LETTERS, NUMBERS, SYMBOLS, EMOJI, EMOJI_SEARCH, CLIPBOARD
    }

    private var mode = Mode.LETTERS
    private var shifted = false
    private var capsLock = false
    private var root: LinearLayout? = null

    private var theme = 0
    private var accent = 0
    private var keyHeight = 50
    private var keyRadius = 5
    private var vibration = true
    private var textReplacements: Map<String, String> = emptyMap()
    private var suggestionBar: LinearLayout? = null
    private val correctionMap = mapOf(
        "teh" to "the", "adn" to "and", "taht" to "that",
        "wiht" to "with", "becuase" to "because", "dont" to "don't",
        "cant" to "can't", "wont" to "won't", "im" to "I'm",
        "ive" to "I've", "youre" to "you're", "thier" to "their"
    )
    private val commonWords = listOf(
        "aku", "kamu", "dia", "kami", "kita", "mereka", "yang", "dan",
        "untuk", "dengan", "tidak", "bisa", "sudah", "belum", "akan",
        "ini", "itu", "apa", "ada", "jadi", "juga", "lebih", "baik",
        "the", "and", "you", "your", "this", "that", "with", "have",
        "what", "when", "where", "hello", "thanks", "good", "great"
    )
    private val clipboardHistory = mutableListOf<String>()
    private val pinnedClipboard = mutableSetOf<String>()
    private var clipboardLoaded = false
    private val recentEmoji = mutableListOf<String>()
    private var recentEmojiLoaded = false
    private var emojiQuery = ""
    private var emojiSearchNumbers = false
    private var emojiSearchSymbols = false
    private var emojiCategory = "Semua"
    private val emojiGroups = linkedMapOf(
        "Wajah" to listOf("😀","😁","😂","🤣","😊","😍","🥰","😘","🥹","😭","😎","🤔","🙄","😴","🤯","🥳"),
        "Gestur" to listOf("👍","👎","👏","🙏","🤝","💪","👋","👌","✌️","🤞","🫶","🙌"),
        "Hati" to listOf("❤️","🧡","💛","💚","💙","💜","🖤","🤍","🤎","💔","💕","💞"),
        "Alam" to listOf("🔥","✨","⭐","🌙","☀️","🌈","🌸","🌻","🍀","🌊","❄️"),
        "Makanan" to listOf("🍎","🍓","🍕","🍔","🍟","🍜","🍰","☕","🧋","🍩"),
        "Simbol" to listOf("💀","💯","🎉","🎵","✅","❌","💡","📌","⚡","🎯")
    )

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

    private fun loadSettings() {
        val p = getSharedPreferences(
            "iosify_settings",
            Context.MODE_PRIVATE
        )

        theme = p.getInt("theme", 0)
        accent = p.getInt("color", 0).coerceIn(0, 4)
        keyHeight = p.getFloat("height", 44f)
            .toInt().coerceIn(42, 52)
        keyRadius = p.getFloat("radius", 5f)
            .toInt().coerceIn(3, 12)
        vibration = p.getBoolean("vibration", true)
        textReplacements = p.getString("text_replacements", "").orEmpty()
            .lineSequence()
            .mapNotNull { line ->
                val separator = line.indexOf('=')
                if (separator <= 0) null
                else {
                    val shortcut = line.substring(0, separator).trim().lowercase()
                    val replacement = line.substring(separator + 1).trim()
                    if (shortcut.isEmpty() || replacement.isEmpty()) null
                    else shortcut to replacement
                }
            }.toMap()
    }

    override fun onCreateInputView(): View {
        loadSettings()

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(3), dp(4), dp(3), dp(5))
            setBackgroundColor(
                if (theme == 0) Color.rgb(22, 25, 33)
                else Color.rgb(225, 228, 235)
            )
        }

        renderKeyboard()
        return root!!
    }

    private fun editorActionLabel(): String {
        return when (currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)) {
            EditorInfo.IME_ACTION_GO -> "go"
            EditorInfo.IME_ACTION_SEARCH -> "search"
            EditorInfo.IME_ACTION_SEND -> "send"
            EditorInfo.IME_ACTION_NEXT -> "next"
            EditorInfo.IME_ACTION_DONE -> "done"
            else -> "return"
        }
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    private fun renderKeyboard() {
        val container = root ?: return
        suggestionBar = null
        container.removeAllViews()

        val keyboardBackground = if (theme == 0) Color.rgb(44, 44, 46) else Color.rgb(209, 211, 217)
        container.setBackgroundColor(keyboardBackground)

        if (mode == Mode.CLIPBOARD) {
            renderClipboard(container)
            return
        }
        if (mode == Mode.EMOJI) {
            renderEmojiPicker(container)
            return
        }
        if (mode == Mode.EMOJI_SEARCH) renderEmojiSearchHeader(container)

        if (mode == Mode.LETTERS) renderSuggestionBar(container)

        val rows = when (mode) {
            Mode.LETTERS -> letterRows
            Mode.NUMBERS -> numberRows
            Mode.SYMBOLS -> symbolRows
            Mode.EMOJI_SEARCH -> when {
                emojiSearchSymbols -> symbolRows
                emojiSearchNumbers -> numberRows
                else -> letterRows
            }
            else -> emptyList()
        }
        val showNumberRow = mode == Mode.LETTERS &&
            getSharedPreferences("iosify_settings", Context.MODE_PRIVATE)
                .getBoolean("number_row", false)
        val displayRows = if (showNumberRow) {
            listOf(listOf("1","2","3","4","5","6","7","8","9","0")) + rows
        } else rows

        displayRows.forEachIndexed { rowIndex, row ->
            val line = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                val homeRowIndex = if (showNumberRow) 2 else 1
                val sideInset = when {
                    mode == Mode.LETTERS && rowIndex == homeRowIndex -> dp(10)
                    mode != Mode.LETTERS && rowIndex == 1 -> dp(10)
                    else -> 0
                }
                setPadding(sideInset, 0, sideInset, 0)
            }

            row.forEach { label ->
                val isLetter = mode in listOf(Mode.LETTERS, Mode.EMOJI_SEARCH) && label.length == 1 && label[0].isLetter()
                val isUtility = label in listOf("⇧", "⌫", "123", "#+=", "ABC", "↵", "🌐", "😊")
                val isBottomUtility = label in listOf("🌐", "😊")
                val isActiveShift = label == "⇧" && (shifted || capsLock)
                val keyText = when {
                    label == "space" -> if (mode == Mode.LETTERS) "English (US)" else " "
                    label == "↵" -> if (mode == Mode.EMOJI_SEARCH) "search" else editorActionLabel()
                    isLetter -> if (shifted || capsLock) label.uppercase() else label.lowercase()
                    label == "⇧" && capsLock -> "⬆"
                    else -> label
                }

                val key = TextView(this).apply {
                    text = keyText
                    textSize = when {
                        label == "space" -> 11f
                        label == "↵" -> 13f
                        label in listOf("123", "ABC", "#+=") -> 14f
                        isBottomUtility -> 17f
                        else -> 18f
                    }
                    setTextColor(
                        when {
                            isActiveShift -> Color.BLACK
                            label == "space" -> if (theme == 0) Color.WHITE else Color.rgb(65, 68, 75)
                            isUtility -> if (theme == 0) Color.WHITE else Color.rgb(30, 34, 40)
                            else -> if (theme == 0) Color.WHITE else Color.rgb(27, 29, 33)
                        }
                    )
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    isSingleLine = true
                    typeface = Typeface.create(
                        if (isLetter || label == "space") "sans-serif" else "sans-serif-medium",
                        Typeface.NORMAL
                    )

                    val keyColor = when {
                        isActiveShift -> Color.WHITE
                        label == "space" -> if (theme == 0) Color.rgb(99, 99, 102) else Color.rgb(250, 250, 252)
                        isUtility -> if (theme == 0) Color.rgb(72, 72, 74) else Color.rgb(174, 178, 187)
                        theme == 0 -> Color.rgb(99, 99, 102)
                        else -> Color.WHITE
                    }
                    val shape = GradientDrawable().apply {
                        setColor(keyColor)
                        cornerRadius = dp(keyRadius.coerceIn(3, 12)).toFloat()
                    }
                    val rippleColor = if (theme == 0) Color.argb(55, 255, 255, 255) else Color.argb(45, 0, 0, 0)
                    background = android.graphics.drawable.RippleDrawable(
                        android.content.res.ColorStateList.valueOf(rippleColor),
                        shape,
                        null
                    )
                    elevation = dp(if (theme == 0) 0 else 1).toFloat()

                    val weight = when (label) {
                        "space" -> 4.4f
                        "🌐", "😊", "123", "ABC", "⇧", "⌫", "#+=" -> 1.35f
                        "," , "." -> 0.65f
                        else -> 1f
                    }
                    layoutParams = LinearLayout.LayoutParams(0, dp(keyHeight.coerceIn(42, 52)), weight).apply {
                        setMargins(dp(2), dp(3), dp(2), dp(3))
                    }
                    setOnClickListener { handleKey(label) }
                    if (isLetter) {
                        setOnLongClickListener {
                            showAlternateCharacters(label)
                            true
                        }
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

    private val emojiAliases = mapOf(
        "😀" to "senyum bahagia happy", "😁" to "senyum lebar grin",
        "😂" to "tertawa ngakak lucu laugh", "🤣" to "ketawa ngakak rofl",
        "😊" to "senyum malu bahagia", "😍" to "cinta love mata hati",
        "🥰" to "sayang cinta love", "😘" to "cium kiss",
        "🥹" to "terharu menangis", "😭" to "sedih menangis cry",
        "😎" to "keren cool", "🤔" to "berpikir mikir",
        "🙄" to "kesal rolling eyes", "😴" to "tidur mengantuk",
        "🤯" to "terkejut mind blown", "🥳" to "pesta ulang tahun",
        "👍" to "jempol setuju bagus like", "👎" to "tidak setuju dislike",
        "👏" to "tepuk tangan", "🙏" to "terima kasih doa please",
        "🤝" to "setuju salaman kerja sama", "💪" to "kuat otot",
        "👋" to "dadah halo hai", "👌" to "oke okay",
        "✌️" to "peace damai", "🤞" to "semoga beruntung",
        "🫶" to "hati sayang cinta", "🙌" to "angkat tangan hore",
        "❤️" to "hati merah cinta love", "🧡" to "hati orange",
        "💛" to "hati kuning", "💚" to "hati hijau",
        "💙" to "hati biru", "💜" to "hati ungu",
        "🖤" to "hati hitam", "🤍" to "hati putih",
        "🤎" to "hati cokelat", "💔" to "patah hati",
        "💕" to "dua hati", "💞" to "hati berputar",
        "🔥" to "api keren hot", "✨" to "kilau bintang sparkle",
        "⭐" to "bintang", "🌙" to "bulan malam",
        "☀️" to "matahari", "🌈" to "pelangi",
        "🌸" to "bunga sakura", "🌻" to "bunga matahari",
        "🍀" to "semanggi keberuntungan", "🌊" to "ombak laut",
        "❄️" to "salju dingin", "🍎" to "apel buah",
        "🍓" to "stroberi buah", "🍕" to "pizza makanan",
        "🍔" to "burger hamburger", "🍟" to "kentang goreng",
        "🍜" to "mie ramen", "🍰" to "kue cake",
        "☕" to "kopi", "🧋" to "boba minuman",
        "🍩" to "donat", "💀" to "tengkorak skull",
        "💯" to "seratus sempurna", "🎉" to "pesta perayaan",
        "🎵" to "musik lagu nada", "✅" to "centang benar",
        "❌" to "salah silang", "💡" to "ide lampu",
        "📌" to "pin semat", "⚡" to "petir cepat",
        "🎯" to "target sasaran"
    )

    private fun renderEmojiPicker(container: LinearLayout) {
        if (!recentEmojiLoaded) {
            recentEmoji.addAll(
                getSharedPreferences("iosify_settings", Context.MODE_PRIVATE)
                    .getString("recent_emoji", "").orEmpty()
                    .split("\u001F").filter { it.isNotBlank() }.take(24)
            )
            recentEmojiLoaded = true
        }

        val dark = theme == 0
        val panelColor = if (dark) Color.rgb(42, 44, 50) else Color.rgb(238, 240, 244)
        val mutedColor = if (dark) Color.rgb(160, 164, 172) else Color.rgb(105, 110, 120)
        val textColor = if (dark) Color.WHITE else Color.rgb(28, 30, 35)

        val search = TextView(this).apply {
            text = if (emojiQuery.isBlank()) "⌕  Cari Emoji" else "⌕  " + emojiQuery
            textSize = 14f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(if (emojiQuery.isBlank()) mutedColor else textColor)
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                setColor(panelColor)
                cornerRadius = dp(12).toFloat()
            }
            setPadding(dp(14), 0, dp(14), 0)
            setOnClickListener {
                mode = Mode.EMOJI_SEARCH
                emojiSearchNumbers = false
                emojiSearchSymbols = false
                shifted = false
                capsLock = false
                renderKeyboard()
            }
        }
        val searchHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        searchHeader.addView(search, LinearLayout.LayoutParams(0, dp(42), 1f).apply {
            setMargins(dp(5), dp(2), dp(5), dp(8))
        })
        searchHeader.addView(TextView(this).apply {
            text = "📋"
            textSize = 19f
            gravity = Gravity.CENTER
            setTextColor(textColor)
            background = GradientDrawable().apply {
                setColor(if (dark) Color.rgb(72, 72, 74) else Color.WHITE)
                cornerRadius = dp(11).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42)).apply {
                setMargins(0, dp(2), dp(5), dp(8))
            }
            setOnClickListener {
                mode = Mode.CLIPBOARD
                renderKeyboard()
            }
        })
        container.addView(searchHeader)

        val categories = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val categoryScroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(categories)
        }
        val results = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        fun renderCategories() {
            categories.removeAllViews()
            (listOf("Semua", "Terbaru") + emojiGroups.keys).forEach { category ->
                val selected = emojiCategory == category
                categories.addView(TextView(this).apply {
                    text = category
                    textSize = 12f
                    gravity = Gravity.CENTER
                    setTextColor(if (selected) Color.WHITE else mutedColor)
                    background = GradientDrawable().apply {
                        setColor(if (selected) Color.rgb(0, 122, 255) else panelColor)
                        cornerRadius = dp(14).toFloat()
                    }
                    setPadding(dp(13), dp(7), dp(13), dp(7))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, dp(32)
                    ).apply { setMargins(dp(3), dp(2), dp(3), dp(2)) }
                    setOnClickListener {
                        emojiCategory = category
                        renderCategories()
                        renderEmojiResults(results)
                    }
                })
            }
        }

        renderCategories()
        container.addView(categoryScroll, LinearLayout.LayoutParams(-1, dp(40)))
        container.addView(results, LinearLayout.LayoutParams(-1, 0, 1f))
        renderEmojiResults(results)

        container.addView(TextView(this).apply {
            text = "ABC"
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.rgb(0, 122, 255))
                cornerRadius = dp(9).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(-1, dp(42)).apply {
                setMargins(dp(4), dp(5), dp(4), dp(2))
            }
            setOnClickListener {
                mode = Mode.LETTERS
                emojiQuery = ""
                renderKeyboard()
            }
        })
    }

    private fun renderEmojiSearchHeader(container: LinearLayout) {
        val dark = theme == 0
        val textColor = if (dark) Color.WHITE else Color.rgb(28, 30, 35)
        val mutedColor = if (dark) Color.rgb(160, 164, 172) else Color.rgb(105, 110, 120)
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = if (emojiQuery.isBlank()) "⌕  Cari Emoji" else emojiQuery
            textSize = 15f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(if (emojiQuery.isBlank()) mutedColor else textColor)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(13), 0, dp(8), 0)
            background = GradientDrawable().apply {
                setColor(if (dark) Color.rgb(42, 44, 50) else Color.rgb(238, 240, 244))
                cornerRadius = dp(11).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f).apply {
                setMargins(dp(4), dp(2), dp(5), dp(7))
            }
        })
        header.addView(TextView(this).apply {
            text = "×"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(mutedColor)
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(42))
            setOnClickListener {
                emojiQuery = ""
                renderKeyboard()
            }
        })
        header.addView(TextView(this).apply {
            text = "Selesai"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.rgb(0, 122, 255))
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(dp(68), dp(38)).apply {
                setMargins(dp(3), dp(2), dp(4), dp(7))
            }
            setOnClickListener {
                mode = Mode.EMOJI
                renderKeyboard()
            }
        })
        container.addView(header)
    }

    private fun renderEmojiResults(results: LinearLayout) {
        results.removeAllViews()
        val all = when (emojiCategory) {
            "Terbaru" -> recentEmoji.toList()
            "Semua" -> emojiGroups.values.flatten()
            else -> emojiGroups[emojiCategory].orEmpty()
        }
        val query = emojiQuery.trim().lowercase()
        val filtered = if (query.isBlank()) all else all.filter { emoji ->
            emojiAliases[emoji].orEmpty().contains(query) ||
                emojiGroups.any { (category, values) ->
                    values.contains(emoji) && category.lowercase().contains(query)
                }
        }

        if (filtered.isEmpty()) {
            results.addView(TextView(this).apply {
                text = "Emoji tidak ditemukan"
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(if (theme == 0) Color.LTGRAY else Color.GRAY)
                layoutParams = LinearLayout.LayoutParams(-1, dp(72))
            })
            return
        }

        filtered.chunked(8).forEach { group ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            group.forEach { emoji ->
                row.addView(TextView(this).apply {
                    text = emoji
                    textSize = 25f
                    gravity = Gravity.CENTER
                    setTextColor(if (theme == 0) Color.WHITE else Color.BLACK)
                    layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f)
                    setOnClickListener {
                        currentInputConnection?.commitText(emoji, 1)
                        recentEmoji.remove(emoji)
                        recentEmoji.add(0, emoji)
                        while (recentEmoji.size > 24) recentEmoji.removeAt(recentEmoji.lastIndex)
                        getSharedPreferences("iosify_settings", Context.MODE_PRIVATE).edit()
                            .putString("recent_emoji", recentEmoji.joinToString("\u001F"))
                            .apply()
                        if (emojiCategory == "Terbaru") renderEmojiResults(results)
                    }
                })
            }
            results.addView(row)
        }
    }

    private fun showAlternateCharacters(label: String) {
        val alternatives = mapOf(
            "a" to "á à â ä æ ã å", "e" to "é è ê ë", "i" to "í ì î ï",
            "o" to "ó ò ô ö õ ø", "u" to "ú ù û ü", "c" to "ç ć č",
            "n" to "ñ ń", "s" to "ß ś š", "y" to "ý ÿ"
        )[label.lowercase()] ?: return
        val popupContent = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            alternatives.split(" ").forEach { character ->
                addView(TextView(this@IOSifyKeyboardService).apply {
                    text = character; textSize = 19f; gravity = Gravity.CENTER
                    setTextColor(Color.BLACK); setPadding(dp(10), dp(8), dp(10), dp(8))
                })
            }
        }
        val anchor = root ?: return
        val popup = android.widget.PopupWindow(popupContent, -2, -2, true).apply {
            setBackgroundDrawable(GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(12).toFloat() })
            showAtLocation(anchor, Gravity.CENTER, 0, -dp(120))
        }
        for (index in 0 until popupContent.childCount) {
            val child = popupContent.getChildAt(index) as TextView
            child.setOnClickListener {
                if (mode == Mode.EMOJI_SEARCH) {
                    emojiQuery += child.text.toString()
                    renderKeyboard()
                } else {
                    currentInputConnection?.commitText(child.text, 1)
                }
                popup.dismiss()
            }
        }
    }

    private fun isPasswordField(info: EditorInfo? = currentInputEditorInfo): Boolean {
        val inputType = info?.inputType ?: return false
        if (inputType and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return false
        return when (inputType and InputType.TYPE_MASK_VARIATION) {
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD -> true
            else -> false
        }
    }

    private fun shouldAutoCapitalize(info: EditorInfo? = currentInputEditorInfo): Boolean {
        if (isPasswordField(info)) return false
        val inputType = info?.inputType ?: return false
        if (inputType and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return false
        val flags = inputType and (
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                InputType.TYPE_TEXT_FLAG_CAP_WORDS or
                InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            )
        if (flags == 0) return false
        if (flags and InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS != 0) return true
        val before = currentInputConnection?.getTextBeforeCursor(80, 0)?.toString().orEmpty()
        if (flags and InputType.TYPE_TEXT_FLAG_CAP_WORDS != 0) {
            return before.isEmpty() || before.last().isWhitespace()
        }
        val lastMeaningful = before.trimEnd().lastOrNull()
        return lastMeaningful == null || lastMeaningful in listOf('.', '?', '!', '\n')
    }

    private fun renderSuggestionBar(container: LinearLayout) {
        suggestionBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(5), 0, dp(5), 0)
        }
        container.addView(
            suggestionBar,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(38)
            )
        )
        updateSuggestionBar()
    }

    private fun updateSuggestionBar() {
        val bar = suggestionBar ?: return
        bar.removeAllViews()
        val dark = theme == 0
        val textColor = if (dark) Color.WHITE else Color.rgb(35, 37, 42)
        if (isPasswordField()) return
        val before = currentInputConnection?.getTextBeforeCursor(40, 0)?.toString().orEmpty()
        val currentWord = before.takeLastWhile { it.isLetter() }
        val suggestions = if (currentWord.isBlank()) {
            emptyList()
        } else {
            RustEngine.suggestWords(currentWord).ifEmpty {
                commonWords.filter {
                    it.startsWith(currentWord.lowercase()) && it != currentWord.lowercase()
                }.take(3)
            }.ifEmpty { listOf(currentWord) }
        }

        suggestions.take(3).forEachIndexed { index, suggestion ->
            val item = TextView(this).apply {
                text = suggestion
                textSize = if (suggestion.length > 8) 13f else 14f
                gravity = Gravity.CENTER
                setTextColor(textColor)
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f)
                setOnClickListener {
                    val word = currentInputConnection?.getTextBeforeCursor(40, 0)?.toString()
                        ?.takeLastWhile { it.isLetter() }.orEmpty()
                    if (word.isNotEmpty()) {
                        currentInputConnection?.deleteSurroundingText(word.length, 0)
                    }
                    currentInputConnection?.commitText(suggestion, 1)
                    updateSuggestionBar()
                }
            }
            bar.addView(item)
            if (index < suggestions.take(3).lastIndex) {
                bar.addView(View(this).apply {
                    setBackgroundColor(if (dark) Color.rgb(83, 86, 92) else Color.rgb(184, 187, 193))
                    layoutParams = LinearLayout.LayoutParams(dp(1), dp(22)).apply {
                        setMargins(dp(3), 0, dp(3), 0)
                    }
                })
            }
        }
    }

    private fun saveClipboardEntry(value: String) {
        val clean = value.trim()
        if (clean.isEmpty()) return
        clipboardHistory.remove(clean)
        clipboardHistory.add(0, clean.take(2000))
        while (clipboardHistory.size > 20) clipboardHistory.removeAt(20)
        getSharedPreferences("iosify_settings", Context.MODE_PRIVATE).edit()
            .putString("clipboard_history", clipboardHistory.joinToString("\u001F")).apply()
    }

    private fun renderClipboard(container: LinearLayout) {
        val textColor = if (theme == 0) Color.WHITE else Color.BLACK
        val muted = if (theme == 0) Color.LTGRAY else Color.DKGRAY
        val prefs = getSharedPreferences("iosify_settings", Context.MODE_PRIVATE)
        if (!clipboardLoaded) {
            clipboardHistory.addAll(prefs.getString("clipboard_history", "").orEmpty()
                .split("\u001F").filter { it.isNotBlank() }.take(20))
            pinnedClipboard.addAll(prefs.getString("pinned_clipboard", "").orEmpty()
                .split("\u001F").filter { it.isNotBlank() })
            clipboardLoaded = true
        }
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val latest = try {
            if (clipboard.hasPrimaryClip()) clipboard.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
            else null
        } catch (_: Exception) { null }
        if (!latest.isNullOrBlank()) saveClipboardEntry(latest)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = "Clipboard history"
            textSize = 19f
            setTextColor(textColor)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f)
        })
        header.addView(TextView(this).apply {
            text = "Hapus"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(accents[accent])
            setPadding(dp(10), 0, dp(10), 0)
            setOnClickListener {
                clipboardHistory.clear()
                pinnedClipboard.clear()
                prefs.edit()
                    .remove("clipboard_history")
                    .remove("pinned_clipboard")
                    .apply()
                renderKeyboard()
            }
        })
        container.addView(header)

        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (clipboardHistory.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "Belum ada teks tersimpan. Salin teks saat keyboard aktif."
                setTextColor(muted)
                textSize = 14f
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(24), dp(12), dp(24))
            })
        } else (pinnedClipboard.toList() + clipboardHistory.filterNot { it in pinnedClipboard }).forEach { entry ->
            list.addView(TextView(this).apply {
                text = (if (entry in pinnedClipboard) "📌 " else "") + entry.replace("\n", " ")
                textSize = 14f
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(textColor)
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(9), dp(12), dp(9))
                background = GradientDrawable().apply {
                    setColor(if (theme == 0) Color.rgb(48, 54, 66) else Color.WHITE)
                    cornerRadius = dp(keyRadius).toFloat()
                }
                setOnClickListener { currentInputConnection?.commitText(entry, 1) }
                setOnLongClickListener {
                    if (entry in pinnedClipboard) pinnedClipboard.remove(entry) else pinnedClipboard.add(entry)
                    prefs.edit().putString("pinned_clipboard", pinnedClipboard.joinToString("\u001F")).apply()
                    renderKeyboard()
                    true
                }
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) })
        }
        container.addView(android.widget.ScrollView(this).apply { addView(list) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        container.addView(TextView(this).apply {
            text = "ABC"
            gravity = Gravity.CENTER
            setTextColor(Color.BLACK)
            background = GradientDrawable().apply {
                setColor(accents[accent])
                cornerRadius = dp(keyRadius).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(keyHeight)
            ).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) }
            setOnClickListener {
                mode = Mode.LETTERS
                renderKeyboard()
            }
        })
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

    private fun handleEmojiSearchKey(key: String) {
        when (key) {
            "⌫" -> if (emojiQuery.isNotEmpty()) emojiQuery = emojiQuery.dropLast(1)
            "space" -> emojiQuery += " "
            "↵", "😊" -> {
                mode = Mode.EMOJI
                emojiSearchNumbers = false
                emojiSearchSymbols = false
                renderKeyboard()
                return
            }
            "🌐" -> {
                showKeyboardPicker()
                return
            }
            "123" -> {
                emojiSearchNumbers = true
                emojiSearchSymbols = false
            }
            "#+=" -> {
                emojiSearchNumbers = true
                emojiSearchSymbols = true
            }
            "ABC" -> {
                emojiSearchNumbers = false
                emojiSearchSymbols = false
            }
            "⇧" -> {
                if (shifted) {
                    capsLock = !capsLock
                    shifted = false
                } else {
                    shifted = true
                }
            }
            else -> if (key.length == 1) {
                emojiQuery += if (shifted || capsLock) key.uppercase() else key.lowercase()
                if (shifted && !capsLock) shifted = false
            }
        }
        renderKeyboard()
    }

    private fun handleKey(key: String) {
        tapFeedback()
        if (mode == Mode.EMOJI_SEARCH) {
            handleEmojiSearchKey(key)
            return
        }
        val ic = currentInputConnection ?: return

        when (key) {
            "⌫" -> {
                ic.deleteSurroundingTextInCodePoints(1, 0)
                if (mode == Mode.LETTERS) {
                    updateSuggestionBar()
                    val autoShift = shouldAutoCapitalize()
                    if (autoShift != shifted) {
                        shifted = autoShift
                        renderKeyboard()
                    }
                }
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
                shifted = shouldAutoCapitalize()
                renderKeyboard()
            }

            "space" -> {
                val before = ic.getTextBeforeCursor(40, 0)?.toString().orEmpty()
                val word = before.takeLastWhile { it.isLetter() || it.code == 39 }
                val customReplacement = textReplacements[word.lowercase()]
                val fallback = customReplacement ?: correctionMap[word.lowercase()] ?: word
                val corrected = when {
                    isPasswordField() || word.isEmpty() -> word
                    customReplacement != null -> customReplacement
                    else -> RustEngine.correctWord(word, fallback)
                }
                if (word.isNotEmpty() && corrected != word) {
                    ic.deleteSurroundingText(word.length, 0)
                    ic.commitText(corrected + " ", 1)
                } else {
                    ic.commitText(" ", 1)
                }
                shifted = shouldAutoCapitalize()
                renderKeyboard()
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
                if (mode == Mode.LETTERS) {
                    val wasShifted = shifted
                    shifted = shouldAutoCapitalize()
                    updateSuggestionBar()
                    if (wasShifted != shifted) renderKeyboard()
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
        shifted = shouldAutoCapitalize(attribute)
        capsLock = false
        mode = Mode.LETTERS
        emojiSearchNumbers = false
        emojiSearchSymbols = false

        renderKeyboard()
    }
}
