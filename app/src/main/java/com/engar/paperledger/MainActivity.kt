package com.engar.paperledger

import android.os.Bundle
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { PaperLedgerApp() }
    }
}

private const val SAMPLE = """** حساب شخصی
* کافه
+ 250 فروش
- 30 صبحانه
=
* /کافه
===
** /حساب شخصی"""

@Composable
private fun PaperLedgerApp() {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("paper_ledger_settings", Context.MODE_PRIVATE)
    }
    var isDark by remember {
        mutableStateOf(prefs.getBoolean("dark_theme", false))
    }
    var isRtl by remember {
        mutableStateOf(prefs.getBoolean("rtl_layout", true))
    }

    val ink = if (isDark) Color(0xFFF2F0E9) else Color(0xFF222222)
    val paper = if (isDark) Color(0xFF17191C) else Color(0xFFFFFDF7)
    val secondaryPaper = if (isDark) Color(0xFF25282D) else Color(0xFFF2F0E9)
    var value by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(SAMPLE))
    }
    val text = value.text
    val parsed = remember(text) { LedgerParser.parse(text) }
    val insertions = remember(parsed) {
        GhostText.build(text, LedgerCalculator.calculate(parsed))
    }

    val colors = if (isDark) {
        darkColorScheme(
            primary = Color(0xFF80CBC4),
            background = paper,
            surface = paper,
            onBackground = ink,
            onSurface = ink
        )
    } else {
        lightColorScheme(
            primary = ink,
            background = paper,
            surface = paper,
            onBackground = ink,
            onSurface = ink
        )
    }

    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(
            LocalLayoutDirection provides
                if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
        ) {
        Scaffold(containerColor = paper) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("دفتر کاغذی", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = ink)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("تیره", fontSize = 11.sp, color = ink)
                        Switch(
                            checked = isDark,
                            onCheckedChange = {
                                isDark = it
                                prefs.edit().putBoolean("dark_theme", it).apply()
                            }
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("راست‌چین", fontSize = 11.sp, color = ink)
                        Switch(
                            checked = isRtl,
                            onCheckedChange = {
                                isRtl = it
                                prefs.edit().putBoolean("rtl_layout", it).apply()
                            }
                        )
                    }
                }

                LedgerEditor(
                    value = value,
                    onValueChange = { value = it },
                    diagnostics = parsed.diagnostics,
                    insertions = insertions,
                    ink = ink,
                    isRtl = isRtl,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )

                if (parsed.diagnostics.isNotEmpty()) {
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = 96.dp)
                            .background(secondaryPaper)
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp)
                    ) {
                        parsed.diagnostics.sortedBy { it.lineNumber }.forEach {
                            Text(
                                "خط ${it.lineNumber}: ${it.message}",
                                fontSize = 12.sp,
                                color = severityColor(it.severity)
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

private fun severityColor(severity: LedgerParser.Severity) =
    if (severity == LedgerParser.Severity.ERROR) Color(0xFFD32F2F) else Color(0xFFE67E00)

@Composable
private fun LedgerEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    diagnostics: List<LedgerParser.Diagnostic>,
    insertions: List<GhostText.Insertion>,
    ink: Color,
    isRtl: Boolean,
    modifier: Modifier
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val measurer = rememberTextMeasurer()
    val transformation = VisualTransformation { source ->
        decorate(source.text, diagnostics, insertions)
    }
    val lineStarts = remember(value.text) {
        listOf(0) + value.text.indices.filter { value.text[it] == '\n' }.map { it + 1 }
    }

    Row(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
        // Numbers only real lines; result lines stay unnumbered.
        Canvas(Modifier.width(32.dp)) {
            val result = layout ?: return@Canvas
            lineStarts.forEachIndexed { index, start ->
                val offset = GhostText.toDisplay(start, insertions)
                    .coerceAtMost(result.layoutInput.text.length)
                // Measured first: the canvas has no height to constrain the text.
                val number = measurer.measure(
                    "${index + 1}",
                    TextStyle(fontSize = 11.sp, color = Color.Gray)
                )
                val top = result.getLineTop(result.getLineForOffset(offset))
                drawText(number, topLeft = Offset(0f, top))
            }
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f).heightIn(min = 400.dp),
            textStyle = TextStyle(
                color = ink,
                fontSize = 17.sp,
                lineHeight = 30.sp,
                textDirection =
                    if (isRtl) TextDirection.ContentOrRtl else TextDirection.ContentOrLtr
            ),
            cursorBrush = SolidColor(ink),
            visualTransformation = transformation,
            onTextLayout = { layout = it }
        )
    }
}

private fun decorate(
    source: String,
    diagnostics: List<LedgerParser.Diagnostic>,
    insertions: List<GhostText.Insertion>
): TransformedText {
    val shown = AnnotatedString.Builder()
    var copied = 0
    insertions.forEach {
        shown.append(source.substring(copied, it.offset))
        val start = shown.length
        shown.append(it.text)
        shown.addStyle(SpanStyle(color = Color.Gray), start, shown.length)
        copied = it.offset
    }
    shown.append(source.substring(copied))

    val lines = source.split('\n')
    val starts = lines.runningFold(0) { total, line -> total + line.length + 1 }
    // Errors are applied last so they win over warnings on the same line.
    diagnostics.sortedBy { it.severity }.forEach {
        val start = starts[it.lineNumber - 1]
        val end = start + lines[it.lineNumber - 1].length
        shown.addStyle(
            SpanStyle(color = severityColor(it.severity)),
            GhostText.toDisplay(start, insertions),
            GhostText.toDisplay(end, insertions)
        )
    }

    return TransformedText(
        shown.toAnnotatedString(),
        object : OffsetMapping {
            override fun originalToTransformed(offset: Int) =
                GhostText.toDisplay(offset, insertions)

            override fun transformedToOriginal(offset: Int) =
                GhostText.toSource(offset, insertions)
        }
    )
}
