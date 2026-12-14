package feature.shieldeditor.ui.calculation

import core.view.NumberUtils
import data.CableCurrentRatings
import feature.shieldeditor.domain.ConsumerModel
import feature.shieldeditor.state.ShieldData
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.select
import org.jetbrains.exposed.sql.transactions.transaction
import java.util.Locale
import kotlin.math.sqrt

object CableCalculator {

    private data class CableSpec(
        val isAluminum: Boolean,
        val materialCode: String,   // "Cu" | "Al"
        val insulationCode: String  // "PVC" | "XLPE"
    )

    private fun parseCableSpec(cableType: String, fallbackMaterial: String): CableSpec {
        if (cableType.isBlank()) {
            val isAl = fallbackMaterial.equals("Aluminum", ignoreCase = true)
            return CableSpec(isAl, if (isAl) "Al" else "Cu", "PVC")
        }
        val clean = if (cableType.startsWith("КГ", ignoreCase = true)) cableType.substring(2) else cableType
        val isAluminum = clean.startsWith("А", ignoreCase = true)
        val materialCode = if (isAluminum) "Al" else "Cu"
        val withoutConductor = if (isAluminum) clean.substring(1) else clean

        val insulationCode = when {
            withoutConductor.startsWith("Пв", ignoreCase = true) -> "XLPE"
            withoutConductor.startsWith("В", ignoreCase = true) ||
                    withoutConductor.startsWith("П", ignoreCase = true) -> "PVC"
            else -> "PVC"
        }
        return CableSpec(isAluminum, materialCode, insulationCode)
    }

    private fun extractSection(cableLine: String): Double? {
        // Поддерживает "3x2.5", "5x16", "5x(1x70)" с латинской и кириллической 'x'
        val match = Regex("""[xхXХ]\s*(\d+(?:[.,]\d+)?)\s*\)?$""").find(cableLine.trim())
        return NumberUtils.parseDouble(match?.groupValues?.get(1))
    }

    private fun calcRho(isAluminum: Boolean, tempC: Double): Double {
        return if (!isAluminum) {
            0.018 * (1.0 + 0.00393 * (tempC - 20.0))
        } else {
            0.028 * (1.0 + 0.00403 * (tempC - 20.0))
        }
    }

    fun calculateCable(consumer: ConsumerModel, data: ShieldData) {
        if (consumer.isReserve) {
            consumer.cableLine = ""
            consumer.voltageDropV = ""
            consumer.shortCircuitCurrentkA = ""
            return
        }

        val thresholdSection = NumberUtils.parseDouble(data.singleCoreThreshold) ?: 70.0
        val cableType = consumer.cableType
        val protectionStr = consumer.protectionDevice

        if (cableType.isBlank() || protectionStr.isBlank()) return

        // Ищем номинальный ток автомата (например "C 16A" или "C 16 A")
        val match = Regex("""(\d+(?:[.,]\d+)?)\s*[AА]""").find(protectionStr) ?: return
        val inAmps = NumberUtils.parseDouble(match.groupValues[1])?.toFloat() ?: return

        // Коэффициент запаса (1.45 при наличии защиты от перегрузки, 1.13 без неё)
        val kSafety = if (data.hasOverloadProtection) 1.45f else 1.13f
        val requiredCurrent = inAmps * kSafety

        val spec = parseCableSpec(cableType, data.cableMaterial)
        val voltage = NumberUtils.parseDouble(consumer.voltage)?.toInt() ?: 230
        val cores = if (voltage >= 380) 5 else 3
        val isGround = consumer.layingMethod.contains("Земля", ignoreCase = true)

        transaction {
            val rows = CableCurrentRatings
                .select {
                    (CableCurrentRatings.material eq spec.materialCode) and
                            (CableCurrentRatings.insulation eq spec.insulationCode)
                }
                .map { row ->
                    val structure = row[CableCurrentRatings.structure]
                    val section = row[CableCurrentRatings.crossSection]
                    val current = if (isGround) row[CableCurrentRatings.currentInGround]
                    else row[CableCurrentRatings.currentInAir]
                    Triple(structure, section, current)
                }

            fun findBestSection(structureType: String): Pair<Double, Double>? {
                val kCores = if (structureType == "SingleCore") 1.0f else (if (cores == 5) 0.93f else 1.0f)
                val targetCurrent = requiredCurrent / kCores

                return rows
                    .filter { it.first == structureType && it.third > 0f && it.third >= targetCurrent }
                    .minByOrNull { it.second }
                    ?.let { it.second.toDouble() to it.third.toDouble() }
            }

            val multiVariant = findBestSection("MultiCore")
            val singleVariant = findBestSection("SingleCore")

            var finalStructure = "MultiCore"
            var finalSection: Double? = null

            if (multiVariant != null && multiVariant.first <= thresholdSection) {
                finalStructure = "MultiCore"
                finalSection = multiVariant.first
            } else if (singleVariant != null) {
                finalStructure = "SingleCore"
                finalSection = singleVariant.first
            } else if (multiVariant != null) {
                finalStructure = "MultiCore"
                finalSection = multiVariant.first
            }

            if (finalSection != null) {
                val sectionStr = if (finalSection % 1.0 == 0.0) finalSection.toInt().toString() else finalSection.toString()
                consumer.cableLine = if (finalStructure == "SingleCore") {
                    "${cores}x(1x$sectionStr)"
                } else {
                    "${cores}x$sectionStr"
                }
            } else {
                consumer.cableLine = "Нет сечения"
            }
        }
    }

    fun calculateVoltageDrop(consumer: ConsumerModel, data: ShieldData) {
        if (consumer.isReserve) {
            consumer.cableLine = ""
            consumer.voltageDropV = ""
            consumer.shortCircuitCurrentkA = ""
            return
        }

        val lengthInput = NumberUtils.parseDouble(consumer.cableLength) ?: 0.0
        if (lengthInput <= 0.0) {
            consumer.voltageDropV = ""
            return
        }

        val lengthFull = getFullLength(lengthInput, data)
        val uNom = NumberUtils.parseDouble(consumer.voltage) ?: 230.0
        val cosPhi = (NumberUtils.parseDouble(consumer.cosPhi) ?: 1.0).coerceIn(0.0, 1.0)
        val sinPhi = sqrt(1.0 - cosPhi * cosPhi)
        val current = NumberUtils.parseDouble(consumer.currentA) ?: 0.0

        val section = extractSection(consumer.cableLine)
        if (section == null || section <= 0.0) {
            consumer.voltageDropV = "Нет сечения"
            return
        }

        val spec = parseCableSpec(consumer.cableType, data.cableMaterial)
        val defaultTemp = if (spec.insulationCode == "XLPE") 90.0 else 70.0
        val temp = NumberUtils.parseDouble(data.cableTemperature) ?: defaultTemp
        val rho = calcRho(spec.isAluminum, temp)

        val rLine = (rho * lengthFull) / section
        val xMilli = NumberUtils.parseDouble(data.cableInductiveResistance) ?: 0.08
        val xLine = (xMilli / 1000.0) * lengthFull

        val isThreePhase = uNom >= 380.0
        val dU = if (isThreePhase) {
            1.73205 * current * (rLine * cosPhi + xLine * sinPhi)
        } else {
            2.0 * current * (rLine * cosPhi + xLine * sinPhi)
        }

        val dUPercent = (dU / uNom) * 100.0
        consumer.voltageDropV = String.format(Locale.US, "%.2f В (%.2f%%)", dU, dUPercent)
    }

    /**
     * Расчёт минимального тока однофазного металлического КЗ (петля «фаза-ноль») в конце линии.
     * Используется для проверки чувствительности электромагнитного расцепителя (ПУЭ 1.7.79, 3.1.8).
     */
    fun calculateShortCircuitCurrent(consumer: ConsumerModel, data: ShieldData) {
        if (consumer.isReserve) {
            consumer.cableLine = ""
            consumer.voltageDropV = ""
            consumer.shortCircuitCurrentkA = ""
            return
        }

        val ikMaxKA = NumberUtils.parseDouble(data.maxShortCircuitCurrent) ?: 0.0
        if (ikMaxKA <= 0.0) {
            consumer.shortCircuitCurrentkA = ""
            return
        }

        val lengthInput = NumberUtils.parseDouble(consumer.cableLength) ?: 0.0
        if (lengthInput <= 0.0) {
            consumer.shortCircuitCurrentkA = ""
            return
        }

        val section = extractSection(consumer.cableLine)
        if (section == null || section <= 0.0) {
            consumer.shortCircuitCurrentkA = ""
            return
        }

        val uPhase = 230.0
        val xSystem = uPhase / (ikMaxKA * 1000.0)
        val lengthFull = getFullLength(lengthInput, data)

        val spec = parseCableSpec(consumer.cableType, data.cableMaterial)
        val defaultTemp = if (spec.insulationCode == "XLPE") 90.0 else 70.0
        val temp = NumberUtils.parseDouble(data.cableTemperature) ?: defaultTemp
        val rho = calcRho(spec.isAluminum, temp)

        // Петля «фаза-ноль» (2 жилы) — минимальный ток КЗ для проверки отключения защиты
        val loopMultiplier = 2.0
        val rCable = (rho * lengthFull / section) * loopMultiplier
        val xMilli = NumberUtils.parseDouble(data.cableInductiveResistance) ?: 0.08
        val xCable = (xMilli / 1000.0 * lengthFull) * loopMultiplier

        val zTotal = sqrt(rCable * rCable + (xCable + xSystem) * (xCable + xSystem))

        if (zTotal > 0.0) {
            val ikEndKA = (uPhase / zTotal) / 1000.0
            consumer.shortCircuitCurrentkA = String.format(Locale.US, "%.3f", ikEndKA)
        } else {
            consumer.shortCircuitCurrentkA = "∞"
        }
    }

    fun getFullLength(inputLength: Double, data: ShieldData): Double {
        val reservePercent = when {
            inputLength <= 20.0 -> NumberUtils.parseDouble(data.reserveTier1) ?: 25.0
            inputLength <= 50.0 -> NumberUtils.parseDouble(data.reserveTier2) ?: 17.0
            inputLength <= 90.0 -> NumberUtils.parseDouble(data.reserveTier3) ?: 12.0
            else -> NumberUtils.parseDouble(data.reserveTier4) ?: 10.0
        }

        val descent = NumberUtils.parseDouble(data.cableDescentPercent) ?: 0.0
        val termination = NumberUtils.parseDouble(data.cableTerminationMeters) ?: 0.0

        return inputLength * (1.0 + (reservePercent + descent) / 100.0) + termination
    }
}