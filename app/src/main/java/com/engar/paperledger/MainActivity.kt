package com.engar.paperledger

import android.os.Bundle
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

private enum class LineType { TITLE, TRANSACTION, NOTE }
private data class LedgerLine(
    val id: Long,
    val type: LineType,
    val content: String,
    val amount: Double = 0.0,
    val unit: String = "هزار تومان",
    val paid: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { PaperLedgerApp() }
    }
}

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
    var lines by remember {
        mutableStateOf(
            listOf(
                LedgerLine(1, LineType.TITLE, "حساب شخصی"),
                LedgerLine(2, LineType.TITLE, "کافه"),
                LedgerLine(3, LineType.TRANSACTION, "", -30.0),
                LedgerLine(4, LineType.TRANSACTION, "", 250.0)
            )
        )
    }
    var selected by remember { mutableStateOf<LedgerLine?>(null) }
    var editorOpen by remember { mutableStateOf(false) }
    var editContent by remember { mutableStateOf("") }
    var editAmount by remember { mutableStateOf("0") }
    var editUnit by remember { mutableStateOf("هزار تومان") }
    var editType by remember { mutableStateOf(LineType.TRANSACTION) }
    var editPaid by remember { mutableStateOf(false) }
    var dragAmount by remember { mutableDoubleStateOf(0.0) }

    val balances = lines.filter { it.type == LineType.TRANSACTION && !it.paid }
        .groupBy { it.unit }
        .mapValues { (_, rows) -> rows.sumOf { it.amount } }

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
            Column(Modifier.fillMaxSize().padding(padding)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("دفتر کاغذی", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = ink)
                        Text("آفلاین · مانده به تفکیک واحد", fontSize = 12.sp, color = Color.Gray)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("تم تیره", fontSize = 11.sp, color = ink)
                            Switch(
                                checked = isDark,
                                onCheckedChange = {
                                    isDark = it
                                    prefs.edit().putBoolean("dark_theme", it).apply()
                                }
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("راست‌چین", fontSize = 11.sp, color = ink)
                            Switch(
                                checked = isRtl,
                                onCheckedChange = {
                                    isRtl = it
                                    prefs.edit().putBoolean("rtl_layout", it).apply()
                                }
                            )
                        }
                        TextButton(onClick = {
                            selected = null
                            editType = lines.lastOrNull()?.type ?: LineType.TITLE
                            editContent = ""
                            editAmount = "0"
                            editUnit = "هزار تومان"
                            editPaid = false
                            editorOpen = true
                        }) { Text("+ ردیف") }
                    }
                }

                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    itemsIndexed(lines, key = { _, row -> row.id }) { index, row ->
                        Column(
                            Modifier.fillMaxWidth()
                                .background(paper)
                                .clickable {
                                    selected = row
                                    editType = row.type
                                    editContent = row.content
                                    editAmount = row.amount.toString().removeSuffix(".0")
                                    editUnit = row.unit
                                    editPaid = row.paid
                                    editorOpen = true
                                }
                        ) {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 42.dp).padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                when (row.type) {
                                    LineType.TITLE -> Text(row.content, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = ink)
                                    LineType.NOTE -> Text(row.content, fontSize = 15.sp, color = Color.DarkGray)
                                    LineType.TRANSACTION -> {
                                        val amountText = (if (row.amount > 0) "+ " else "") +
                                            row.amount.toString().removeSuffix(".0")
                                        Text(amountText, fontSize = 17.sp, color = if (row.paid) Color.Gray else ink)
                                        if (row.unit.isNotBlank()) Text(" ${row.unit}", fontSize = 11.sp, color = Color.Gray)
                                        Spacer(Modifier.width(8.dp))
                                        Text(row.content, fontSize = 14.sp, color = Color.Gray, modifier = Modifier.weight(1f))
                                        if (row.paid) Text("@", fontSize = 16.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFD8DDE2)))
                        }
                        if (index == lines.lastIndex) {
                            Text(
                                "برای افزودن، از «+ ردیف» استفاده کن. لمس هر خط آن را ویرایش می‌کند.",
                                Modifier.padding(8.dp), color = Color.Gray, fontSize = 11.sp
                            )
                        }
                    }
                }

                Column(Modifier.fillMaxWidth().background(secondaryPaper).padding(14.dp)) {
                    Text("ماندهٔ پرداخت‌نشده", fontWeight = FontWeight.Bold, color = ink)
                    if (balances.isEmpty()) Text("۰", color = ink)
                    balances.forEach { (unit, total) ->
                        Text("${total.toString().removeSuffix(".0")} $unit", color = ink)
                    }
                }
            }
        }

        if (editorOpen) {
            AlertDialog(
                onDismissRequest = { editorOpen = false },
                title = { Text(if (selected == null) "افزودن ردیف" else "ویرایش ردیف") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("نوع ردیف", fontSize = 12.sp, color = Color.Gray)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LineType.values().forEach { type ->
                                FilterChip(
                                    selected = editType == type,
                                    onClick = { editType = type },
                                    label = { Text(when(type) {
                                        LineType.TITLE -> "عنوان"
                                        LineType.TRANSACTION -> "تراکنش"
                                        LineType.NOTE -> "یادداشت"
                                    }) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = editContent, onValueChange = { editContent = it },
                            label = { Text(if (editType == LineType.TITLE) "عنوان" else "توضیح") },
                            singleLine = true
                        )
                        if (editType == LineType.TRANSACTION) {
                            OutlinedTextField(
                                value = editAmount,
                                onValueChange = { editAmount = it.filter { c -> c.isDigit() || c == '-' || c == '.' || c == '+' } },
                                label = { Text("عدد (+ ورودی، - خروجی)") },
                                singleLine = true
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("تغییر عدد", fontSize = 12.sp, color = Color.Gray)
                                OutlinedButton(onClick = {
                                    val current = editAmount.toLongOrNull() ?: 0L
                                    editAmount = (current - 10L).toString()
                                }) { Text("−۱۰") }
                                OutlinedButton(onClick = {
                                    val current = editAmount.toLongOrNull() ?: 0L
                                    editAmount = (current - 1L).toString()
                                }) { Text("−۱") }
                                OutlinedButton(onClick = {
                                    val current = editAmount.toLongOrNull() ?: 0L
                                    editAmount = (current + 1L).toString()
                                }) { Text("+۱") }
                                OutlinedButton(onClick = {
                                    val current = editAmount.toLongOrNull() ?: 0L
                                    editAmount = (current + 10L).toString()
                                }) { Text("+۱۰") }
                            }
                            OutlinedTextField(
                                value = editUnit, onValueChange = { editUnit = it },
                                label = { Text("واحد (پیش‌فرض: هزار تومان)") },
                                singleLine = true
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = editPaid, onCheckedChange = { editPaid = it })
                                Text("پرداخت شده (@)")
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val id = selected?.id ?: (System.currentTimeMillis())
                        val newLine = LedgerLine(
                            id = id, type = editType, content = editContent.trim(),
                            amount = if (editType == LineType.TRANSACTION) editAmount.toDoubleOrNull() ?: 0.0 else 0.0,
                            unit = editUnit.ifBlank { "هزار تومان" },
                            paid = editPaid,
                            timestamp = selected?.timestamp ?: System.currentTimeMillis()
                        )
                        lines = if (selected == null) lines + newLine
                        else lines.map { if (it.id == selected?.id) newLine else it }
                        selected = null
                        editorOpen = false
                    }) { Text("ذخیره") }
                },
                dismissButton = {
                    Row {
                        if (selected != null) {
                            TextButton(onClick = {
                                lines = lines.filterNot { it.id == selected?.id }
                                selected = null
                                editorOpen = false
                            }) { Text("حذف") }
                        }
                        TextButton(onClick = { editorOpen = false }) { Text("لغو") }
                    }
                }
            )
        }
        }
    }
}
