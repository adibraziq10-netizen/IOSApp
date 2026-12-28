
package com.adib.iosify

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { IOSifyApp() }
    }
}

@Composable
fun IOSifyApp() {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("iosify_settings", Context.MODE_PRIVATE)
    }

    var tab by remember { mutableStateOf("Home") }
    var theme by remember { mutableIntStateOf(prefs.getInt("theme", 0)) }
    var color by remember { mutableIntStateOf(prefs.getInt("color", 0)) }
    var height by remember { mutableFloatStateOf(prefs.getFloat("height", 44f)) }
    var radius by remember { mutableFloatStateOf(prefs.getFloat("radius", 5f)) }
    var vibration by remember { mutableStateOf(prefs.getBoolean("vibration", true)) }
    var numberRow by remember { mutableStateOf(prefs.getBoolean("number_row", false)) }
    var replacements by remember { mutableStateOf(prefs.getString("text_replacements", "").orEmpty()) }

    val bg = if (theme == 0) Color(0xFF090B10) else Color(0xFFF2F3F7)
    val panel = if (theme == 0) Color(0xFF171B24) else Color.White
    val fg = if (theme == 0) Color.White else Color(0xFF171923)
    val muted = if (theme == 0) Color(0xFF9AA4B5) else Color(0xFF606775)
    val accents = listOf(
        Color(0xFF9BBEFF), Color(0xFF65D6A5),
        Color(0xFFFF9FAD), Color(0xFFB69CFF),
        Color(0xFFFFC36B)
    )

    MaterialTheme(
        colorScheme = if (theme == 0) darkColorScheme(
            background = bg, surface = panel, primary = accents[color],
            onBackground = fg, onSurface = fg
        ) else lightColorScheme(
            background = bg, surface = panel, primary = accents[color],
            onBackground = fg, onSurface = fg
        )
    ) {
        Scaffold(
            containerColor = bg,
            bottomBar = {
                NavigationBar(containerColor = panel) {
                    listOf("Home", "Keyboard", "Settings").forEach {
                        NavigationBarItem(
                            selected = tab == it,
                            onClick = { tab = it },
                            icon = {
                                Icon(
                                    when (it) {
                                        "Keyboard" -> Icons.Rounded.Keyboard
                                        "Settings" -> Icons.Rounded.Settings
                                        else -> Icons.Rounded.Home
                                    }, null
                                )
                            },
                            label = { Text(it) }
                        )
                    }
                }
            }
        ) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).padding(20.dp).verticalScroll(rememberScrollState())
            ) {
                when (tab) {
                    "Settings" -> {
                        Text("Keyboard Settings", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(20.dp))

                        Text("Theme", color = muted)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = theme == 0,
                                onClick = {
                                    theme = 0
                                    prefs.edit().putInt("theme", 0).apply()
                                },
                                label = { Text("Dark") }
                            )
                            FilterChip(
                                selected = theme == 1,
                                onClick = {
                                    theme = 1
                                    prefs.edit().putInt("theme", 1).apply()
                                },
                                label = { Text("Light") }
                            )
                        }

                        Spacer(Modifier.height(18.dp))
                        Text("Keyboard color", color = muted)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            accents.forEachIndexed { index, accent ->
                                Surface(
                                    onClick = {
                                        color = index
                                        prefs.edit().putInt("color", index).apply()
                                    },
                                    shape = RoundedCornerShape(50),
                                    color = accent,
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    if (color == index) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.Check, null, tint = Color.Black)
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(20.dp))
                        Text("Key height: ${height.toInt()} dp", color = muted)
                        Slider(
                            value = height,
                            onValueChange = {
                                height = it
                                prefs.edit().putFloat("height", it).apply()
                            },
                            valueRange = 42f..52f
                        )

                        Text("Corner radius: ${radius.toInt()} dp", color = muted)
                        Slider(
                            value = radius,
                            onValueChange = {
                                radius = it
                                prefs.edit().putFloat("radius", it).apply()
                            },
                            valueRange = 3f..12f
                        )

                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Key vibration", modifier = Modifier.weight(1f))
                            Switch(
                                checked = vibration,
                                onCheckedChange = {
                                    vibration = it
                                    prefs.edit().putBoolean("vibration", it).apply()
                                }
                            )
                        }

                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Number row", modifier = Modifier.weight(1f))
                            Switch(
                                checked = numberRow,
                                onCheckedChange = {
                                    numberRow = it
                                    prefs.edit().putBoolean("number_row", it).apply()
                                }
                            )
                        }

                        Spacer(Modifier.height(12.dp))
                        Text("Text replacement", color = muted)
                        Text(
                            "Satu aturan per baris. Format: singkatan=kalimat lengkap",
                            color = muted,
                            fontSize = 12.sp
                        )
                        OutlinedTextField(
                            value = replacements,
                            onValueChange = {
                                replacements = it
                                prefs.edit().putString("text_replacements", it).apply()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2,
                            placeholder = { Text("otw=On the way") }
                        )
                    }

                    "Keyboard" -> {
                        Text("iOSify Keyboard", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(20.dp))
                        IOSKeyboardPreview(dark = theme == 0, radius = radius)
                        Spacer(Modifier.height(20.dp))
                        Button(
                            onClick = {
                                context.startActivity(
                                    Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Enable keyboard") }

                        OutlinedButton(
                            onClick = {
                                val imm = context.getSystemService(
                                    Context.INPUT_METHOD_SERVICE
                                ) as InputMethodManager
                                imm.showInputMethodPicker()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Select iOSify") }
                    }

                    else -> {
                        Text("iOSify", fontSize = 34.sp, fontWeight = FontWeight.Bold)
                        Text("Your Android, with an iOS touch.", color = muted)
                        Spacer(Modifier.height(24.dp))
                        Surface(color = panel, shape = RoundedCornerShape(24.dp)) {
                            Column(Modifier.padding(20.dp)) {
                                Text("iOSify Keyboard", color = accents[color])
                                Text("A familiar typing experience.", fontSize = 23.sp)
                                Text("Customize your keyboard appearance and typing experience.", color = muted)
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = { tab = "Settings" },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Customize keyboard") }
                    }
                }
            }
        }
    }
}


@Composable
private fun IOSKeyboardPreview(dark: Boolean, radius: Float) {
    val board = if (dark) Color(0xFF2C2C2E) else Color(0xFFD1D1D6)
    val key = if (dark) Color(0xFF636366) else Color.White
    val utility = if (dark) Color(0xFF48484A) else Color(0xFFACB0B8)
    val mainText = if (dark) Color.White else Color(0xFF202228)
    Column(
        Modifier.fillMaxWidth()
            .background(board, RoundedCornerShape(16.dp))
            .padding(horizontal = 5.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().height(32.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("the", "you", "and").forEachIndexed { index, word ->
                if (index > 0) {
                    Box(
                        Modifier.width(1.dp).height(20.dp)
                            .background(if (dark) Color(0xFF53565C) else Color(0xFFB8BBC1))
                    )
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(word, color = mainText, fontSize = 13.sp)
                }
            }
        }
        PreviewKeyRow(listOf("Q","W","E","R","T","Y","U","I","O","P"), key, mainText, radius = radius)
        PreviewKeyRow(listOf("A","S","D","F","G","H","J","K","L"), key, mainText, inset = 12.dp, radius = radius)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            PreviewKey("⇧", 1.35f, Color.White, Color(0xFF202228), radius = radius)
            listOf("Z","X","C","V","B","N","M").forEach { PreviewKey(it, 1f, key, mainText, radius = radius) }
            PreviewKey("⌫", 1.35f, utility, mainText, radius = radius)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            PreviewKey("🌐", 1.15f, utility, mainText, 13, radius)
            PreviewKey("😊", 1.15f, utility, mainText, 13, radius)
            PreviewKey("123", 1.2f, utility, mainText, 12, radius)
            PreviewKey(",", 0.65f, key, mainText, radius = radius)
            PreviewKey("English (US)", 4.2f, key, mainText, 10, radius)
            PreviewKey(".", 0.65f, key, mainText, radius = radius)
            PreviewKey("return", 1.2f, utility, mainText, 11, radius)
        }
    }
}

@Composable
private fun PreviewKeyRow(
    labels: List<String>,
    color: Color,
    textColor: Color,
    inset: androidx.compose.ui.unit.Dp = 0.dp,
    radius: Float = 5f
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = inset),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        labels.forEach { PreviewKey(it, 1f, color, textColor, radius = radius) }
    }
}

@Composable
private fun RowScope.PreviewKey(
    label: String,
    weight: Float,
    color: Color,
    textColor: Color,
    size: Int = 16,
    radius: Float = 5f
) {
    Surface(
        modifier = Modifier.weight(weight).height(38.dp),
        color = color,
        shape = RoundedCornerShape(radius.dp),
        shadowElevation = 1.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, color = textColor, fontSize = size.sp, maxLines = 1)
        }
    }
}
