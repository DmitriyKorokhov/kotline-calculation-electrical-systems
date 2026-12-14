import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Share
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import feature.projecteditor.state.ProjectRepository
import feature.projecteditor.state.ProjectCanvasState
import data.DatabaseFactory
import kotlinx.coroutines.runBlocking
import feature.home.HomeScreen
import feature.home.HomeTitleBar
import feature.projecteditor.ui.ProjectView
import feature.projecteditor.ui.components.ProjectTitleBar
import feature.shieldeditor.ui.ShieldEditorView
import core.theme.AppDarkColors
import core.storage.ProjectStorage

sealed class Screen {
    object Home : Screen()
    object ProjectEditor : Screen()
    data class ShieldEditor(val shieldId: Int) : Screen()
}

fun main() = application {
    runBlocking {
        try {
            DatabaseFactory.init()
        } catch (ex: Exception) {
            println("Ошибка инициализации БД: ${ex.message}")
        }
    }

    val windowState = rememberWindowState(width = 1200.dp, height = 800.dp)

    Window(
        onCloseRequest = ::exitApplication,
        state = windowState,
        undecorated = true
    ) {
        var currentScreen by remember { mutableStateOf<Screen>(Screen.Home) }

        // 1. СОЗДАЕМ СОСТОЯНИЕ ОКНА ЗДЕСЬ
        val canvasState = remember { ProjectCanvasState() }
        var shieldExportTrigger by remember { mutableStateOf(0) }
        var shieldUndoTrigger by remember { mutableStateOf(0) }
        var shieldRedoTrigger by remember { mutableStateOf(0) }

        MaterialTheme(colors = AppDarkColors) {
            Surface(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.fillMaxSize()) {

                    when (currentScreen) {
                        is Screen.Home -> {
                            HomeTitleBar(windowState, onClose = ::exitApplication)
                        }
                        is Screen.ProjectEditor -> {
                            ProjectTitleBar(
                                windowState = windowState,
                                onClose = ::exitApplication,
                                // 2. ПЕРЕДАЕМ СОСТОЯНИЕ
                                onSaveProject = { ProjectStorage.saveProject(canvasState) },
                                onLoadProject = { ProjectStorage.loadProject(canvasState) }
                            )
                        }
                        is Screen.ShieldEditor -> {
                            HomeTitleBar(
                                windowState = windowState,
                                onClose = ::exitApplication,
                                showTitle = false,
                                quickActions = {
                                    androidx.compose.material.IconButton(
                                        onClick = { ProjectStorage.saveProject(canvasState) },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        androidx.compose.material.Icon(
                                            painter = painterResource("save.svg"), // или "save.png"
                                            contentDescription = "Сохранить проект",
                                            tint = MaterialTheme.colors.onSurface,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    androidx.compose.material.IconButton(
                                        onClick = { shieldExportTrigger++ },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        androidx.compose.material.Icon(
                                            painter = painterResource("export.svg"),
                                            contentDescription = "Экспорт DWG",
                                            tint = MaterialTheme.colors.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    androidx.compose.material.IconButton(
                                        onClick = { shieldUndoTrigger++ },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        androidx.compose.material.Icon(
                                            imageVector = androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Отменить (Ctrl+Z)",
                                            tint = MaterialTheme.colors.onSurface,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    androidx.compose.material.IconButton(
                                        onClick = { shieldRedoTrigger++ },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        androidx.compose.material.Icon(
                                            imageVector = androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowForward,
                                            contentDescription = "Повторить (Ctrl+Shift+Z)",
                                            tint = MaterialTheme.colors.onSurface,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            )
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        when (val screen = currentScreen) {
                            is Screen.Home -> {
                                HomeScreen(
                                    canvasState = canvasState, // 3. ПЕРЕДАЕМ В HOME
                                    onNewProject = {
                                        ProjectRepository.createNewProject()
                                        canvasState.resetCamera()
                                        currentScreen = Screen.ProjectEditor
                                    },
                                    onOpenProject = {
                                        canvasState.resetCamera()
                                        currentScreen = Screen.ProjectEditor
                                    }
                                )
                            }
                            is Screen.ProjectEditor -> {
                                ProjectView(
                                    state = canvasState, // 4. ПЕРЕДАЕМ В ПРОЕКТ
                                    onOpenShield = { shieldId ->
                                        currentScreen = Screen.ShieldEditor(shieldId)
                                    }
                                )
                            }
                            is Screen.ShieldEditor -> {
                                ShieldEditorView(
                                    shieldId = screen.shieldId,
                                    onBack = { currentScreen = Screen.ProjectEditor },
                                    onSaveProject = { ProjectStorage.saveProject(canvasState) },
                                    exportTrigger = shieldExportTrigger,
                                    undoTrigger = shieldUndoTrigger,
                                    redoTrigger = shieldRedoTrigger
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}