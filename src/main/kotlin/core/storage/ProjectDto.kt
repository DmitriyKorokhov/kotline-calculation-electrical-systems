
package core.storage

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Корневой объект, который сохраняется в файл проекта.
 */
@Serializable
data class ProjectFile(
    val version: Int = 1,
    val scale: Float,
    val offsetX: Float,
    val offsetY: Float,
    val nodes: List<SerializableNode>,
    val connections: List<SerializableConnection>,
    val levels: List<SerializableLevelLine>,
    val shieldsData: Map<Int, SerializableShieldData> = emptyMap()
)

/** Базовый сериализуемый узел. */
@Serializable
sealed class SerializableNode {
    abstract val id: Int
    abstract val name: String
    abstract val x: Float
    abstract val y: Float
}

@Serializable
@SerialName("system")
data class SerializableSystemNode(
    override val id: Int,
    override val name: String,
    override val x: Float,
    override val y: Float,
    val radius: Float,
    val labelSide: SerializableAnchorSide = SerializableAnchorSide.RIGHT,
    val nominalVoltageV: Float,
    val shortCircuitPowerMVA: Float
) : SerializableNode()

@Serializable
@SerialName("shield")
data class SerializableShieldNode(
    override val id: Int,
    override val name: String,
    override val x: Float,
    override val y: Float,
    val labelSide: SerializableAnchorSide = SerializableAnchorSide.RIGHT
) : SerializableNode()

@Serializable
@SerialName("transformer")
data class SerializableTransformerNode(
    override val id: Int,
    override val name: String,
    override val x: Float,
    override val y: Float,
    val radiusOuter: Float,
    val radiusInner: Float,
    val labelSide: SerializableAnchorSide = SerializableAnchorSide.RIGHT
) : SerializableNode()

@Serializable
@SerialName("generator")
data class SerializableGeneratorNode(
    override val id: Int,
    override val name: String,
    override val x: Float,
    override val y: Float,
    val radius: Float,
    val labelSide: SerializableAnchorSide = SerializableAnchorSide.RIGHT
) : SerializableNode()

@Serializable
@SerialName("ups")
data class SerializableUpsNode(
    override val id: Int,
    override val name: String,
    override val x: Float,
    override val y: Float,
    val labelSide: SerializableAnchorSide = SerializableAnchorSide.RIGHT,
    val activePowerW: Float,
    val batteryVoltageV: Float
) : SerializableNode()

@Serializable
@SerialName("battery")
data class SerializableBatteryNode(
    override val id: Int,
    override val name: String,
    override val x: Float,
    override val y: Float,
    val labelSide: SerializableAnchorSide = SerializableAnchorSide.RIGHT,
    val capacityAh: Float,
    val voltageV: Float
) : SerializableNode()

@Serializable
@SerialName("solar_panel")
data class SerializableSolarPanelNode(
    override val id: Int,
    override val name: String,
    override val x: Float,
    override val y: Float,
    val labelSide: SerializableAnchorSide = SerializableAnchorSide.RIGHT,
    val maxPowerW: Float,
    val vocV: Float
) : SerializableNode()

@Serializable
@SerialName("inverter")
data class SerializableInverterNode(
    override val id: Int,
    override val name: String,
    override val x: Float,
    override val y: Float,
    val labelSide: SerializableAnchorSide = SerializableAnchorSide.RIGHT,
    val nominalPowerW: Float,
    val isGridTie: Boolean
) : SerializableNode()

@Serializable
data class SerializableLevelLine(
    val id: Int,
    val yPosition: Float
)

@Serializable
data class SerializableShieldData(
    val consumers: List<SerializableConsumerModel>,
    val shieldName: String,
    val inputInfo: String,
    val maxShortCircuitCurrent: String,
    val protectionStandard: String,
    val protectionManufacturer: String,
    val phaseL1: String,
    val phaseL2: String,
    val phaseL3: String,
    val phaseImbalancePercent: String = "0.0",
    val demandFactor: String,
    val simultaneityFactor: String,
    val totalInstalledPower: String,
    val totalCalculatedPower: String,
    val averageCosPhi: String,
    val totalCurrent: String,
    val shieldDemandFactor: String,
    val hasOverloadProtection: Boolean = true,
    val protectionCurrentThreshold: String = "40",
    val protectionFactorLow: String = "0.87",
    val protectionFactorHigh: String = "0.93",
    val cableMaterial: String = "Copper",
    val cableInsulation: String = "PVC",
    val cableDescentPercent: String = "6",
    val cableTerminationMeters: String = "6",
    val maxVoltageDropPercent: String = "5",
    val cableTemperature: String = "70",
    val cableInductiveResistance: String = "0.08",
    val cableIsFlexible: Boolean = false,
    val reserveTier1: String = "25",
    val reserveTier2: String = "17",
    val reserveTier3: String = "12",
    val reserveTier4: String = "10",
    val singleCoreThreshold: String = "70",
    val numberingOrder: String = "Parallel",
    val numberingLeftToRight: Boolean = true,
    val groupNumberingOrder: String = "Auto",
    val phaseDistributionMode: String = "Auto"
)

@Serializable
data class SerializableConsumerModel(
    val name: String,
    val roomNumber: String,
    val voltage: String,
    val cosPhi: String,
    val powerKw: String,
    val installedPowerW: String,
    val modes: String,
    val cableLine: String,
    val layingMethod: String,
    val currentA: String,
    val phaseNumber: String,
    val lineName: String,
    val breakerNumber: String,
    val protectionDevice: String,
    val protectionPoles: String,
    val cableType: String,
    val voltageDropV: String,
    val cableLength: String = "",
    val shortCircuitCurrentkA: String = "",
    val additionalProtections: List<SerializableAdditionalProtection> = emptyList(),
    val protectionType: String = "",
    val isReserve: Boolean = false
)

@Serializable
data class SerializableAdditionalProtection(
    val breakerNumber: String,
    val protectionDevice: String,
    val protectionPoles: String,
    val protectionType: String = ""
)

@Serializable
data class SerializablePoint(val x: Float, val y: Float)

@Serializable
data class SerializableConnection(
    val fromId: Int,
    val toId: Int,
    val fromSide: SerializableAnchorSide = SerializableAnchorSide.BOTTOM,
    val toSide: SerializableAnchorSide = SerializableAnchorSide.TOP,
    val waypoints: List<SerializablePoint> = emptyList(),
    val fromSubId: Int? = null,
    val toSubId: Int? = null
)

@Serializable
data class SerializableRack(val index: Int, val powerW: Float)

@Serializable
data class SerializableRackFeed(
    val name: String,
    val connectedRacks: Set<Int>,
    val isTop: Boolean,
    val colorArgb: Long
)

@Serializable
@SerialName("it_rack_row")
data class SerializableItRackRowNode(
    override val id: Int,
    override val name: String,
    override val x: Float,
    override val y: Float,
    val labelSide: SerializableAnchorSide = SerializableAnchorSide.RIGHT,
    val racks: List<SerializableRack>,
    val feeds: List<SerializableRackFeed>
) : SerializableNode()

@Serializable
@SerialName("rectifier")
data class SerializableRectifierNode(
    override val id: Int,
    override val name: String,
    override val x: Float,
    override val y: Float,
    val labelSide: SerializableAnchorSide = SerializableAnchorSide.RIGHT,
    val nominalPowerW: Float
) : SerializableNode()

@Serializable
enum class SerializableAnchorSide {
    TOP, BOTTOM, LEFT, RIGHT
}

@Serializable
@SerialName("text_node")
data class SerializableTextNode(
    override val id: Int,
    override val name: String,
    override val x: Float,
    override val y: Float,
    val fontSize: Float,
    val colorArgb: Long,
    val isBold: Boolean,
    val isItalic: Boolean,
    val isUnderline: Boolean,
    val isStrikethrough: Boolean,
    val align: Int,
    val hasBackground: Boolean,
    val backgroundColorArgb: Long
) : SerializableNode()

@Serializable
@SerialName("callout_node")
data class SerializableCalloutNode(
    override val id: Int,
    override val name: String,
    override val x: Float,
    override val y: Float,
    val targetX: Float,
    val targetY: Float,
    val fontSize: Float,
    val colorArgb: Long,
    val isBold: Boolean,
    val isItalic: Boolean,
    val isUnderline: Boolean,
    val isStrikethrough: Boolean,
    val hasBackground: Boolean,
    val backgroundColorArgb: Long
) : SerializableNode()

@Serializable
@SerialName("circle_node")
data class SerializableCircleNode(
    override val id: Int,
    override val name: String,
    override val x: Float,
    override val y: Float,
    val radius: Float,
    val colorArgb: Long,
    val lineWeight: Int,
    val lineType: Int
) : SerializableNode()

@Serializable
@SerialName("rectangle_node")
data class SerializableRectangleNode(
    override val id: Int,
    override val name: String,
    override val x: Float,
    override val y: Float,
    val width: Float,
    val height: Float,
    val colorArgb: Long,
    val lineWeight: Int,
    val lineType: Int,
    val rotationDegrees: Float
) : SerializableNode()

@Serializable
@SerialName("polyline_node")
data class SerializablePolylineNode(
    override val id: Int,
    override val name: String,
    override val x: Float,
    override val y: Float,
    val points: List<SerializablePoint>,
    val colorArgb: Long,
    val lineWeight: Int,
    val lineType: Int
) : SerializableNode()