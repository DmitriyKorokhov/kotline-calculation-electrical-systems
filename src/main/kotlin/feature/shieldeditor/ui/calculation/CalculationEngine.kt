package feature.shieldeditor.ui.calculation

import core.view.NumberUtils
import feature.shieldeditor.domain.ConsumerModel
import feature.shieldeditor.state.ShieldData
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

object CalculationEngine {

    private fun parse(value: String?): Double = NumberUtils.parseDouble(value) ?: 0.0

    /**
     * Единая точка полного пересчёта щита:
     * нумерация -> токи и мощности -> фазы -> кабели, dU и КЗ.
     */
    fun recalculateShield(data: ShieldData) {
        calculateAll(data)
        PhaseDistributor.distributePhases(data)
        data.consumers.forEach { consumer ->
            CableCalculator.calculateCable(consumer, data)
            CableCalculator.calculateVoltageDrop(consumer, data)
            CableCalculator.calculateShortCircuitCurrent(consumer, data)
        }
    }

    /**
     * Выполняет пересчёт токов потребителей и общих параметров щита.
     */
    fun calculateAll(data: ShieldData) {
        ProtectionNumberingEngine.applyNumbering(data)

        // 1. Расчёт токов для каждого потребителя
        data.consumers.forEach { c ->
            if (c.isReserve) {
                c.currentA = ""
                return@forEach
            }
            val u = parse(c.voltage)
            val cosPhi = (NumberUtils.parseDouble(c.cosPhi) ?: 1.0).coerceIn(0.01, 1.0)
            val pW = parse(c.powerKw) * 1000.0

            if (u > 0.0) {
                val isThreePhase = abs(u - 400.0) < 5.0
                val denominator = if (isThreePhase) u * cosPhi * 1.73205 else u * cosPhi
                val i = if (denominator > 0.001) pW / denominator else 0.0
                c.currentA = String.format(Locale.US, "%.2f", i)
            } else {
                c.currentA = ""
            }
        }

        // 2. Общие параметры щита (только по нерезервным потребителям)
        val activeConsumers = data.consumers.filter { !it.isReserve }

        val demandFactor = NumberUtils.parseDouble(data.demandFactor) ?: 1.0
        val simultaneityFactor = NumberUtils.parseDouble(data.simultaneityFactor) ?: 1.0

        val totalInstalledKw = activeConsumers.sumOf { parse(it.installedPowerW) }
        data.totalInstalledPower = String.format(Locale.US, "%.2f", totalInstalledKw)

        val sumPowerKw = activeConsumers.sumOf { parse(it.powerKw) }
        val totalCalculatedKw = sumPowerKw * demandFactor * simultaneityFactor
        data.totalCalculatedPower = String.format(Locale.US, "%.2f", totalCalculatedKw)

        // Средневзвешенный cos(φ)
        var totalP = 0.0
        var totalQ = 0.0
        activeConsumers.forEach { c ->
            val p = parse(c.powerKw)
            if (p > 0.0) {
                val cosPhi = (NumberUtils.parseDouble(c.cosPhi) ?: 1.0).coerceIn(0.01, 1.0)
                val sinPhi = sqrt(1.0 - cosPhi * cosPhi)
                val tgPhi = sinPhi / cosPhi
                totalP += p
                totalQ += p * tgPhi
            }
        }
        val avgCosPhi = if (totalP > 0.001) {
            totalP / sqrt(totalP * totalP + totalQ * totalQ)
        } else {
            0.0
        }
        data.averageCosPhi = String.format(Locale.US, "%.3f", avgCosPhi)

        val totalCurrent = if (avgCosPhi > 0.001) {
            (totalCalculatedKw * 1000.0) / (1.73205 * 400.0 * avgCosPhi)
        } else {
            0.0
        }
        data.totalCurrent = String.format(Locale.US, "%.2f", totalCurrent)

        val shieldDemand = if (totalInstalledKw > 0.001) totalCalculatedKw / totalInstalledKw else 0.0
        data.shieldDemandFactor = String.format(Locale.US, "%.2f", shieldDemand)
    }

    /**
     * Проверка чувствительности электромагнитного расцепителя к току однофазного КЗ (ПУЭ 1.7.79, 3.1.8).
     * Возвращает true, если проверка пройдена или недостаточно данных; false — если ток КЗ мал.
     */
    fun isShortCircuitSensitivityOk(consumer: ConsumerModel): Boolean {
        val ikEndKA = NumberUtils.parseDouble(consumer.shortCircuitCurrentkA) ?: return true
        val protectionStr = consumer.protectionDevice
        if (protectionStr.isBlank()) return true

        val inMatch = Regex("""(\d+(?:[.,]\d+)?)\s*[AА]""").find(protectionStr) ?: return true
        val inAmps = NumberUtils.parseDouble(inMatch.groupValues[1]) ?: return true

        // Кратность электромагнитного расцепителя (A=3, Z=3, B=5, C=10, D=20)
        val curveMatch = Regex("""\b([ABCDZ])\b""").find(protectionStr)
        val kCurve = when (curveMatch?.groupValues?.get(1)) {
            "A", "Z" -> 3.0
            "B" -> 5.0
            "C" -> 10.0
            "D" -> 20.0
            else -> 10.0
        }

        // Коэффициент надёжности 1.1
        val requiredIkA = 1.1 * kCurve * inAmps
        return (ikEndKA * 1000.0) >= requiredIkA
    }
}