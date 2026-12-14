package core.storage

import feature.projecteditor.domain.*
import kotlinx.serialization.json.Json
import feature.projecteditor.state.ProjectCanvasState
import feature.shieldeditor.domain.ConsumerModel
import feature.shieldeditor.state.ShieldData
import feature.shieldeditor.state.ShieldStorage
import feature.shieldeditor.domain.AdditionalProtection
import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

/**
 * Объект-хранилище для всего проекта.
 * Содержит логику I/O и мапперы для конвертации данных.
 */
object ProjectStorage {

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true // Полезно для совместимости версий
    }

    fun saveProject(state: ProjectCanvasState) {
        val fileChooser = JFileChooser().apply {
            dialogTitle = "Сохранить проект как..."
            fileFilter = FileNameExtensionFilter("Файлы проекта (*.elc)", "elc")
        }

        if (fileChooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
            var selectedFile = fileChooser.selectedFile
            if (!selectedFile.name.endsWith(".elc")) {
                selectedFile = File(selectedFile.absolutePath + ".elc")
            }

            // Конвертация и сохранение
            val projectFile = state.toProjectFile()
            val jsonString = json.encodeToString(ProjectFile.serializer(), projectFile)
            selectedFile.writeText(jsonString)
        }
    }

    fun loadProject(state: ProjectCanvasState): Boolean {
        val fileChooser = JFileChooser().apply {
            dialogTitle = "Открыть проект"
            fileFilter = FileNameExtensionFilter("Файлы проекта (*.elc)", "elc")
        }

        if (fileChooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
            val selectedFile = fileChooser.selectedFile
            if (selectedFile.exists() && selectedFile.canRead()) {
                try {
                    val jsonString = selectedFile.readText()
                    val projectFile = json.decodeFromString(ProjectFile.serializer(), jsonString)

                    // Загрузка данных в State
                    state.loadFromProjectFile(projectFile)
                    return true
                } catch (e: Exception) {
                    e.printStackTrace()
                    return false
                }
            }
        }
        return false
    }
}

// ==========================================
// MAPPERS (Функции конвертации)
// ==========================================

/** Сохранение: State -> DTO */
private fun ProjectCanvasState.toProjectFile(): ProjectFile {
    val serializableNodes = nodes.map { node ->
        when (node) {
            is ShieldNode -> SerializableShieldNode(node.id, node.name, node.position.x, node.position.y, SerializableAnchorSide.valueOf(node.labelSide.name))
            is TransformerNode -> SerializableTransformerNode(
                node.id,
                node.name,
                node.position.x,
                node.position.y,
                node.radiusOuter,
                node.radiusInner,
                SerializableAnchorSide.valueOf(node.labelSide.name)
            )
            is GeneratorNode -> SerializableGeneratorNode(
                node.id,
                node.name,
                node.position.x,
                node.position.y,
                node.radius,
                SerializableAnchorSide.valueOf(node.labelSide.name)
            )
            is UpsNode -> SerializableUpsNode(node.id, node.name, node.position.x, node.position.y,SerializableAnchorSide.valueOf(node.labelSide.name), node.activePowerW, node.batteryVoltageV)
            is BatteryNode -> SerializableBatteryNode(node.id, node.name, node.position.x, node.position.y, SerializableAnchorSide.valueOf(node.labelSide.name), node.capacityAh, node.voltageV)
            is SolarPanelNode -> SerializableSolarPanelNode(node.id, node.name, node.position.x, node.position.y, SerializableAnchorSide.valueOf(node.labelSide.name), node.maxPowerW, node.vocV)
            is InverterNode -> SerializableInverterNode(node.id, node.name, node.position.x, node.position.y, SerializableAnchorSide.valueOf(node.labelSide.name), node.nominalPowerW, node.isGridTie)
            is SystemNode -> SerializableSystemNode(id = node.id, name = node.name, x = node.position.x, y = node.position.y, radius = node.radius, nominalVoltageV = node.nominalVoltageV, shortCircuitPowerMVA = node.shortCircuitPowerMVA, labelSide = SerializableAnchorSide.valueOf(node.labelSide.name))
            is ItRackRowNode -> SerializableItRackRowNode(
                node.id,
                node.name,
                node.position.x,
                node.position.y,
                SerializableAnchorSide.valueOf(node.labelSide.name),
                node.racks.map { SerializableRack(it.index, it.powerW) },
                node.feeds.map { SerializableRackFeed(it.name, it.connectedRacks, it.isTop, it.colorArgb) } // Добавили it.colorArgb
            )
            is RectifierNode -> SerializableRectifierNode(node.id, node.name, node.position.x, node.position.y, SerializableAnchorSide.valueOf(node.labelSide.name), node.nominalPowerW)
            is TextNode -> SerializableTextNode(
                node.id, node.name, node.position.x, node.position.y,
                node.fontSize, node.colorArgb, node.isBold, node.isItalic,
                node.isUnderline, node.isStrikethrough, // Добавили новые поля
                node.align, node.hasBackground, node.backgroundColorArgb
            )
            is CalloutNode -> SerializableCalloutNode(
                node.id, node.name, node.position.x, node.position.y,
                node.targetPoint.x, node.targetPoint.y,
                node.fontSize, node.colorArgb, node.isBold, node.isItalic,
                node.isUnderline, node.isStrikethrough, // Добавили новые поля
                node.hasBackground, node.backgroundColorArgb
            )
            is CircleNode -> SerializableCircleNode(node.id, node.name, node.position.x, node.position.y, node.radius, node.colorArgb, node.lineWeight, node.lineType)
            is RectangleNode -> SerializableRectangleNode(node.id, node.name, node.position.x, node.position.y, node.width, node.height, node.colorArgb, node.lineWeight, node.lineType, node.rotationDegrees)
            is PolylineNode -> SerializablePolylineNode(node.id, node.name, node.position.x, node.position.y, node.points.map { SerializablePoint(it.x, it.y) }, node.colorArgb, node.lineWeight, node.lineType)
        }
    }

    val serializableLevels = levels.map { SerializableLevelLine(it.id, it.yPosition) }

    // Сохраняем данные щитов
    val shieldsMap = mutableMapOf<Int, SerializableShieldData>()
    nodes.filterIsInstance<ShieldNode>().forEach { node ->
        val data = ShieldStorage.loadOrCreate(node.id)
        shieldsMap[node.id] = data.toSerializable()
    }

    val serializableConnections = connections.map { conn ->
        SerializableConnection(
            conn.fromId,
            conn.toId,
            SerializableAnchorSide.valueOf(conn.fromSide.name),
            SerializableAnchorSide.valueOf(conn.toSide.name),
            conn.waypoints.map { wp -> SerializablePoint(wp.x, wp.y) },
            conn.fromSubId,
            conn.toSubId
        )
    }

    return ProjectFile(
        scale = this.scale,
        offsetX = this.offset.x,
        offsetY = this.offset.y,
        nodes = serializableNodes,
        connections = serializableConnections,
        levels = serializableLevels,
        shieldsData = shieldsMap
    )
}

/** Загрузка: DTO -> State */
private fun ProjectCanvasState.loadFromProjectFile(file: ProjectFile) {
    this.scale = file.scale
    this.offset = Point(file.offsetX, file.offsetY)

    nodes.clear()
    connections.clear()
    levels.clear()

    nodes.addAll(file.nodes.map { it.toDomainNode() })
    connections.addAll(file.connections.map { conn ->
        Connection(
            conn.fromId,
            conn.toId,
            AnchorSide.valueOf(conn.fromSide.name),
            AnchorSide.valueOf(conn.toSide.name),
            conn.waypoints.map { wp -> Point(wp.x, wp.y) },
            conn.fromSubId,
            conn.toSubId
        )
    })
    levels.addAll(file.levels.map { LevelLine(it.id, it.yPosition) })

    // Восстанавливаем данные щитов
    ShieldStorage.clearAll()
    file.shieldsData.forEach { (id, sData) ->
        val shieldData = ShieldData()

        // Простые поля
        shieldData.shieldName = sData.shieldName
        shieldData.inputInfo = sData.inputInfo
        shieldData.maxShortCircuitCurrent = sData.maxShortCircuitCurrent
        shieldData.protectionStandard = sData.protectionStandard
        shieldData.protectionManufacturer = sData.protectionManufacturer
        shieldData.phaseL1 = sData.phaseL1
        shieldData.phaseL2 = sData.phaseL2
        shieldData.phaseL3 = sData.phaseL3
        shieldData.demandFactor = sData.demandFactor
        shieldData.simultaneityFactor = sData.simultaneityFactor
        shieldData.totalInstalledPower = sData.totalInstalledPower
        shieldData.totalCalculatedPower = sData.totalCalculatedPower
        shieldData.averageCosPhi = sData.averageCosPhi
        shieldData.totalCurrent = sData.totalCurrent
        shieldData.shieldDemandFactor = sData.shieldDemandFactor
        shieldData.hasOverloadProtection = sData.hasOverloadProtection
        shieldData.protectionCurrentThreshold = sData.protectionCurrentThreshold
        shieldData.protectionFactorLow = sData.protectionFactorLow
        shieldData.protectionFactorHigh = sData.protectionFactorHigh
        shieldData.cableMaterial = sData.cableMaterial
        shieldData.cableInsulation = sData.cableInsulation
        shieldData.cableDescentPercent = sData.cableDescentPercent
        shieldData.cableTerminationMeters = sData.cableTerminationMeters
        shieldData.maxVoltageDropPercent = sData.maxVoltageDropPercent
        shieldData.cableTemperature = sData.cableTemperature
        shieldData.cableInductiveResistance = sData.cableInductiveResistance
        shieldData.cableIsFlexible = sData.cableIsFlexible
        shieldData.reserveTier1 = sData.reserveTier1
        shieldData.reserveTier2 = sData.reserveTier2
        shieldData.reserveTier3 = sData.reserveTier3
        shieldData.reserveTier4 = sData.reserveTier4
        shieldData.singleCoreThreshold = sData.singleCoreThreshold
        shieldData.numberingOrder = sData.numberingOrder
        shieldData.numberingLeftToRight = sData.numberingLeftToRight
        shieldData.groupNumberingOrder = sData.groupNumberingOrder
        shieldData.phaseDistributionMode = sData.phaseDistributionMode

        // Потребители
        shieldData.consumers.clear()
        sData.consumers.forEach { c ->
            val consumer = ConsumerModel(
                name = c.name,
                roomNumber = c.roomNumber,
                voltage = c.voltage,
                cosPhi = c.cosPhi,
                powerKw = c.powerKw,
                installedPowerW = c.installedPowerW,
                modes = c.modes,
                cableLine = c.cableLine,
                layingMethod = c.layingMethod,
                currentA = c.currentA,
                phaseNumber = c.phaseNumber,
                lineName = c.lineName,
                breakerNumber = c.breakerNumber,
                protectionDevice = c.protectionDevice,
                protectionPoles = c.protectionPoles,
                cableType = c.cableType,
                voltageDropV = c.voltageDropV,
                cableLength = c.cableLength,
                shortCircuitCurrentkA = c.shortCircuitCurrentkA,
                protectionType = c.protectionType,
                isReserve = c.isReserve
            )
            c.additionalProtections.forEach { ap ->
                consumer.additionalProtections.add(
                    AdditionalProtection(
                        breakerNumber = ap.breakerNumber,
                        protectionDevice = ap.protectionDevice,
                        protectionPoles = ap.protectionPoles,
                        protectionType = ap.protectionType
                    )
                )
            }
            shieldData.consumers.add(consumer)
        }
        ShieldStorage.save(id, shieldData)
    }
}

// Вспомогательные функции конвертации
private fun SerializableNode.toDomainNode(): ProjectNode {
    val pos = Point(x, y)
    return when (this) {
        is SerializableShieldNode -> ShieldNode(id, name, pos)
        is SerializableTransformerNode -> TransformerNode(id, name, pos, radiusOuter, radiusInner)
        is SerializableGeneratorNode -> GeneratorNode(id, name, pos, radius)
        is SerializableUpsNode -> UpsNode(id = id, name = name, position = pos, activePowerW = activePowerW, batteryVoltageV = batteryVoltageV, labelSide = AnchorSide.valueOf(labelSide.name))
        is SerializableBatteryNode -> BatteryNode(id, name, pos, AnchorSide.valueOf(labelSide.name), capacityAh, voltageV)
        is SerializableSolarPanelNode -> SolarPanelNode(id, name, pos, AnchorSide.valueOf(labelSide.name), maxPowerW, vocV)
        is SerializableInverterNode -> InverterNode(id, name, pos, AnchorSide.valueOf(labelSide.name), nominalPowerW, isGridTie)
        is SerializableSystemNode -> SystemNode(id = id, name = name, position = pos, radius = radius, nominalVoltageV = nominalVoltageV, shortCircuitPowerMVA = shortCircuitPowerMVA, labelSide = AnchorSide.valueOf(labelSide.name))
        is SerializableItRackRowNode -> ItRackRowNode(
            id,
            name,
            pos,
            AnchorSide.valueOf(labelSide.name),
            racks.map { Rack(it.index, it.powerW) },
            feeds.map { RackFeed(it.name, it.connectedRacks, it.isTop, it.colorArgb) }
        )
        is SerializableRectifierNode -> RectifierNode(id, name, pos, AnchorSide.valueOf(labelSide.name), nominalPowerW)
        is SerializableTextNode -> TextNode(
            id, name, pos, fontSize, colorArgb, isBold, isItalic,
            isUnderline, isStrikethrough,
            align, hasBackground, backgroundColorArgb
        )
        is SerializableCalloutNode -> CalloutNode(
            id, name, pos, Point(targetX, targetY), fontSize, colorArgb, isBold, isItalic,
            isUnderline, isStrikethrough,
            hasBackground, backgroundColorArgb
        )
        is SerializableCircleNode -> CircleNode(id, name, pos, radius, colorArgb, lineWeight, lineType)
        is SerializableRectangleNode -> RectangleNode(id, name, pos, width, height, colorArgb, lineWeight, lineType, rotationDegrees)
        is SerializablePolylineNode -> PolylineNode(id, name, pos, points.map { Point(it.x, it.y) }, colorArgb, lineWeight, lineType)
    }
}

private fun ShieldData.toSerializable(): SerializableShieldData {
    return SerializableShieldData(
        consumers = this.consumers.map { it.toSerializable() },
        shieldName = this.shieldName,
        inputInfo = this.inputInfo,
        maxShortCircuitCurrent = this.maxShortCircuitCurrent,
        protectionStandard = this.protectionStandard,
        protectionManufacturer = this.protectionManufacturer,
        phaseL1 = this.phaseL1,
        phaseL2 = this.phaseL2,
        phaseL3 = this.phaseL3,
        phaseImbalancePercent = this.phaseImbalancePercent,
        demandFactor = this.demandFactor,
        simultaneityFactor = this.simultaneityFactor,
        totalInstalledPower = this.totalInstalledPower,
        totalCalculatedPower = this.totalCalculatedPower,
        averageCosPhi = this.averageCosPhi,
        totalCurrent = this.totalCurrent,
        shieldDemandFactor = this.shieldDemandFactor,
        hasOverloadProtection = this.hasOverloadProtection,
        protectionCurrentThreshold = this.protectionCurrentThreshold,
        protectionFactorLow = this.protectionFactorLow,
        protectionFactorHigh = this.protectionFactorHigh,
        cableMaterial = this.cableMaterial,
        cableInsulation = this.cableInsulation,
        cableDescentPercent = this.cableDescentPercent,
        cableTerminationMeters = this.cableTerminationMeters,
        maxVoltageDropPercent = this.maxVoltageDropPercent,
        cableTemperature = this.cableTemperature,
        cableInductiveResistance = this.cableInductiveResistance,
        cableIsFlexible = this.cableIsFlexible,
        reserveTier1 = this.reserveTier1,
        reserveTier2 = this.reserveTier2,
        reserveTier3 = this.reserveTier3,
        reserveTier4 = this.reserveTier4,
        singleCoreThreshold = this.singleCoreThreshold,
        numberingOrder = this.numberingOrder,
        numberingLeftToRight = this.numberingLeftToRight,
        groupNumberingOrder = this.groupNumberingOrder,
        phaseDistributionMode = this.phaseDistributionMode
    )
}

private fun ConsumerModel.toSerializable(): SerializableConsumerModel {
    return SerializableConsumerModel(
        name = name,
        roomNumber = roomNumber,
        voltage = voltage,
        cosPhi = cosPhi,
        powerKw = powerKw,
        installedPowerW = installedPowerW,
        modes = modes,
        cableLine = cableLine,
        layingMethod = layingMethod,
        currentA = currentA,
        phaseNumber = phaseNumber,
        lineName = lineName,
        breakerNumber = breakerNumber,
        protectionDevice = protectionDevice,
        protectionPoles = protectionPoles,
        cableType = cableType,
        voltageDropV = voltageDropV,
        cableLength = cableLength,
        shortCircuitCurrentkA = shortCircuitCurrentkA,
        protectionType = protectionType,
        isReserve = isReserve,
        additionalProtections = this.additionalProtections.map {
            SerializableAdditionalProtection(
                breakerNumber = it.breakerNumber,
                protectionDevice = it.protectionDevice,
                protectionPoles = it.protectionPoles,
                protectionType = it.protectionType
            )
        }
    )
}
