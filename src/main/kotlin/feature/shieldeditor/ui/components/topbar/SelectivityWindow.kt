package feature.shieldeditor.ui.components.topbar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.rememberWindowState
import core.view.NumberUtils
import feature.shieldeditor.state.ShieldData
import kotlin.math.log10
import kotlin.math.pow

private data class ParsedBreaker(
    val label: String,
    val inAmps: Double,
    val curve: String
) {
    val magMin: Double get() = when (curve) { "A", "Z" -> 2.0; "B" -> 3.0; "C" -> 5.0; "D" -> 10.0; else -> 5.0 }
    val magMax: Double get() = when (curve) { "A", "Z" -> 3.0; "B" -> 5.0; "C" -> 10.0; "D" -> 20.0; else -> 10.0 }
}

private fun parseBreakerFromText(text: String, fallbackLabel: String): ParsedBreaker? {
    if (text.isBlank()) return null
    val inMatch = Regex("""(\d+(?:[.,]\d+)?)\s*[AА]""").find(text) ?: return null
    val inVal = NumberUtils.parseDouble(inMatch.groupValues[1]) ?: return null
    val curve = Regex("""\b([ABCDZ])\b""").find(text)?.groupValues?.get(1) ?: "C"
    return ParsedBreaker("$fallbackLabel ($curve ${inVal.toInt()}A)", inVal, curve)
}

@Composable
fun SelectivityWindow(
    data: ShieldData,
    onDismiss: () -> Unit
) {
    val windowState = rememberWindowState(width = 860.dp, height = 620.dp)

    val upstream = parseBreakerFromText(data.inputInfo, "Вводной")
    val downstream = data.consumers
        .mapNotNull { c ->
            parseBreakerFromText(c.protectionDevice, c.breakerNumber.ifBlank { "Отходящий" })
        }
        .maxByOrNull { it.inAmps }

    val ikMaxA = (NumberUtils.parseDouble(data.maxShortCircuitCurrent) ?: 0.0) * 1000.0

    // Оценка селективности
    val selectivityLimitA = upstream?.let { it.inAmps * it.magMin } ?: 0.0
    val (verdictText, verdictColor) = when {
        upstream == null || downstream == null ->
            "Недостаточно данных (выберите вводной и отходящий автоматы)" to Color(0xFFFFB74D)
        upstream.inAmps <= downstream.inAmps ->
            "Селективность не обеспечена (Iном вводного ≤ Iном отходящего)" to Color(0xFFFF6B6B)
        ikMaxA > 0.0 && ikMaxA < selectivityLimitA ->
            "Полная селективность до Iк.макс = ${(ikMaxA / 1000.0)} кА" to Color(0xFF66BB6A)
        else ->
            "Частичная селективность (предел Is ≈ ${selectivityLimitA.toInt()} А)" to Color(0xFFFFB74D)
    }

    Window(
        onCloseRequest = onDismiss,
        state = windowState,
        undecorated = true,
        transparent = true
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colors.surface, RoundedCornerShape(4.dp))
                .border(1.dp, Color.Gray.copy(alpha = 0.3f), RoundedCornerShape(4.dp))
        ) {
            Column(Modifier.fillMaxSize()) {
                WindowDraggableArea {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .background(MaterialTheme.colors.primary.copy(alpha = 0.08f)),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Карта селективности (ВТХ)",
                            style = MaterialTheme.typography.subtitle1,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 16.dp)
                        )
                        IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Default.Close, "Закрыть")
                        }
                    }
                }
                Divider(color = Color.Gray.copy(alpha = 0.2f))

                Column(Modifier.weight(1f).padding(16.dp)) {
                    // Таблица параметров
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color.Gray.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Вводной автомат", fontSize = 11.sp, color = Color.Gray)
                            Text(upstream?.label ?: "Не задан", fontWeight = FontWeight.Bold, color = Color(0xFF4FC3F7))
                        }
                        Column {
                            Text("Макс. автомат в щите", fontSize = 11.sp, color = Color.Gray)
                            Text(downstream?.label ?: "Не задан", fontWeight = FontWeight.Bold, color = Color(0xFFFFB74D))
                        }
                        Column {
                            Text("Iк.макс на шинах", fontSize = 11.sp, color = Color.Gray)
                            Text(if (ikMaxA > 0) "${data.maxShortCircuitCurrent} кА" else "Не задан", fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(verdictText, color = verdictColor, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(Modifier.height(12.dp))

                    // Логарифмический график ВТХ: I ∈ [10^0 .. 10^5] А, t ∈ [10^-2 .. 10^3] с
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(Color(0xFF1E1E1E), RoundedCornerShape(4.dp))
                            .border(1.dp, Color.Gray.copy(alpha = 0.3f), RoundedCornerShape(4.dp))
                            .padding(16.dp)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val minLogI = 0.0; val maxLogI = 5.0   // 1 А .. 100 кА
                            val minLogT = -2.0; val maxLogT = 3.0  // 0.01 с .. 1000 с

                            fun xOf(amps: Double): Float {
                                val lg = log10(amps.coerceIn(1.0, 100000.0))
                                return ((lg - minLogI) / (maxLogI - minLogI)).toFloat() * size.width
                            }
                            fun yOf(sec: Double): Float {
                                val lg = log10(sec.coerceIn(0.01, 1000.0))
                                return size.height - ((lg - minLogT) / (maxLogT - minLogT)).toFloat() * size.height
                            }

                            // Логарифмическая сетка
                            for (p in 0..5) {
                                val x = xOf(10.0.pow(p))
                                drawLine(Color.Gray.copy(alpha = 0.25f), Offset(x, 0f), Offset(x, size.height), 1f)
                            }
                            for (p in -2..3) {
                                val y = yOf(10.0.pow(p))
                                drawLine(Color.Gray.copy(alpha = 0.25f), Offset(0f, y), Offset(size.width, y), 1f)
                            }

                            fun drawVtx(b: ParsedBreaker, color: Color) {
                                // Нижняя (холодная) и верхняя (горячая) границы ВТХ по IEC 60898-1
                                listOf(
                                    Pair(1.13, b.magMin),
                                    Pair(1.45, b.magMax)
                                ).forEach { (kTherm, kMag) ->
                                    val path = Path()
                                    val iStart = b.inAmps * kTherm
                                    val iMag = b.inAmps * kMag
                                    path.moveTo(xOf(iStart), yOf(1000.0))
                                    // Тепловой участок: t ~ 1 / ((I/In)^2 - 1)
                                    val steps = 24
                                    for (s in 1..steps) {
                                        val frac = s.toDouble() / steps
                                        val curI = iStart * (iMag / iStart).pow(frac)
                                        val m = curI / b.inAmps
                                        val t = (30.0 / (m * m - 1.0)).coerceIn(0.05, 1000.0)
                                        path.lineTo(xOf(curI), yOf(t))
                                    }
                                    // Мгновенное расцепление
                                    path.lineTo(xOf(iMag), yOf(0.01))
                                    path.lineTo(xOf(100000.0), yOf(0.01))
                                    drawPath(path, color = color, style = Stroke(width = 2.5f))
                                }
                            }

                            downstream?.let { drawVtx(it, Color(0xFFFFB74D)) }
                            upstream?.let { drawVtx(it, Color(0xFF4FC3F7)) }

                            // Вертикальная линия Iк.макс
                            if (ikMaxA > 1.0) {
                                val xKz = xOf(ikMaxA)
                                drawLine(
                                    color = Color(0xFFFF5252),
                                    start = Offset(xKz, 0f),
                                    end = Offset(xKz, size.height),
                                    strokeWidth = 2f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f))
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}