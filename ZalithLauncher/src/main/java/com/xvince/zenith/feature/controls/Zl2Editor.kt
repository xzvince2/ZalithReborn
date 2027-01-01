package com.xvince.zenith.feature.controls

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.inputmap.keycodes.ControlEventKeyName
import com.movtery.inputmap.keycodes.ControlEventKeycode
import com.movtery.layer_controller.ControlEditorLayer
import com.movtery.layer_controller.data.ButtonSize
import com.movtery.layer_controller.data.CenterPosition
import com.movtery.layer_controller.data.DefaultSize
import com.movtery.layer_controller.data.JoystickData
import com.movtery.layer_controller.data.NormalData
import com.movtery.layer_controller.data.TextAlignment
import com.movtery.layer_controller.data.TextData
import com.movtery.layer_controller.data.VisibilityType
import com.movtery.layer_controller.data.lang.TranslatableString
import com.movtery.layer_controller.event.ClickEvent
import com.movtery.layer_controller.layout.createNewLayer
import com.movtery.layer_controller.layout.loadLayoutFromFile
import com.movtery.layer_controller.observable.ObservableControlLayer
import com.movtery.layer_controller.observable.ObservableControlLayout
import com.movtery.layer_controller.observable.ObservableJoystickData
import com.movtery.layer_controller.observable.ObservableNormalData
import com.movtery.layer_controller.observable.ObservableTextData
import com.movtery.layer_controller.observable.ObservableTranslatableString
import com.movtery.layer_controller.observable.ObservableWidget
import com.movtery.layer_controller.observable.cloneNormal
import com.movtery.layer_controller.observable.cloneText
import com.movtery.layer_controller.utils.saveToFile
import com.movtery.layer_controller.utils.snap.SnapMode
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

/** State of one editing session of a ZalithLauncher 2 layout file */
class Zl2EditorState(val file: File, val onExit: () -> Unit) {
    val layout = ObservableControlLayout(loadLayoutFromFile(file))
    private var saved = layout.pack()
    var selected by mutableStateOf<ObservableWidget?>(null)
    var editing by mutableStateOf<ObservableWidget?>(null)
    var showLayers by mutableStateOf(false)
    var askExit by mutableStateOf(false)
    var snap by mutableStateOf(true)
    var currentLayer by mutableStateOf<ObservableControlLayer?>(null)

    fun requestExit() {
        if (layout.pack() != saved) askExit = true else onExit()
    }

    suspend fun save() {
        val packed = layout.pack()
        packed.saveToFile(file)
        saved = packed
    }
}

private fun newId() = UUID.randomUUID().toString().replace("-", "").take(18)

@Composable
fun Zl2Editor(state: Zl2EditorState) {
    MaterialTheme(colorScheme = darkColorScheme()) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val layers by state.layout.layers.collectAsStateWithLifecycle()
        val layer = state.currentLayer?.takeIf { it in layers } ?: layers.firstOrNull()

        /** The layer new widgets go into, created on demand */
        fun targetLayer() = layer ?: state.layout.addLayer(createNewLayer("Layer 1"))

        fun save(then: () -> Unit = {}) {
            scope.launch {
                runCatching { state.save() }
                    .onSuccess {
                        Toast.makeText(context, "Saved", Toast.LENGTH_SHORT).show()
                        then()
                    }
                    .onFailure { Toast.makeText(context, "Could not save: ${it.message}", Toast.LENGTH_LONG).show() }
            }
        }

        ControlEditorLayer(
            observedLayout = state.layout,
            selectedWidget = state.selected,
            onButtonTap = { widget, owner ->
                state.currentLayer = owner
                //First tap selects (and shows the resize handles), second tap opens the settings
                if (state.selected === widget) state.editing = widget else state.selected = widget
            },
            onBackgroundClick = { state.selected = null },
            floatingButtons = {
                var adding by remember { mutableStateOf(false) }
                if (adding) {
                    FilledTonalButton(onClick = {
                        adding = false
                        targetLayer().addNormalButton(
                            NormalData(
                                text = TranslatableString("Button", emptyList()), uuid = newId(),
                                position = CenterPosition, buttonSize = DefaultSize,
                                visibilityType = VisibilityType.ALWAYS,
                                isSwipple = false, isPenetrable = false, isToggleable = false
                            )
                        )
                    }) { Text("Button") }
                    FilledTonalButton(onClick = {
                        adding = false
                        targetLayer().addTextBox(
                            TextData(
                                text = TranslatableString("Text", emptyList()), uuid = newId(),
                                position = CenterPosition, buttonSize = DefaultSize,
                                visibilityType = VisibilityType.ALWAYS
                            )
                        )
                    }) { Text("Text") }
                    FilledTonalButton(onClick = {
                        adding = false
                        targetLayer().addJoystickButton(JoystickData(uuid = newId(), position = CenterPosition))
                    }) { Text("Joystick") }
                    TextButton(onClick = { adding = false }) { Text("Cancel") }
                } else {
                    FilledTonalButton(onClick = { adding = true }) { Text("Add") }
                    state.selected?.let { FilledTonalButton(onClick = { state.editing = it }) { Text("Edit") } }
                    FilledTonalButton(onClick = { state.showLayers = true }) { Text("Layers") }
                    FilterChip(selected = state.snap, onClick = { state.snap = !state.snap }, label = { Text("Snap") })
                    FilledTonalButton(onClick = { save() }) { Text("Save") }
                    TextButton(onClick = { state.requestExit() }) { Text("Exit") }
                }
            },
            enableSnap = state.snap,
            snapInAllLayers = true,
            snapMode = SnapMode.FullScreen,
            isDark = true
        )

        state.editing?.let { widget ->
            WidgetDialog(state, widget, layers)
        }

        if (state.showLayers) LayersDialog(state, layers, layer)

        if (state.askExit) {
            AlertDialog(
                onDismissRequest = { state.askExit = false },
                title = { Text("Save changes?") },
                confirmButton = {
                    TextButton(onClick = { save { state.onExit() } }) { Text("Save") }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = { state.askExit = false }) { Text("Cancel") }
                        TextButton(onClick = state.onExit) { Text("Discard") }
                    }
                }
            )
        }
    }
}

@Composable
private fun DialogBody(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) { content() }
}

@Composable
private fun Toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = onChange)
    }
}

@Composable
private fun <T> Choice(label: String, options: List<Pair<T, String>>, value: T, onChange: (T) -> Unit) {
    Text(label, style = MaterialTheme.typography.labelLarge)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { (option, name) ->
            FilterChip(selected = option == value, onClick = { onChange(option) }, label = { Text(name) })
        }
    }
}

@Composable
private fun LabelledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Text(label)
    Slider(value = value.coerceIn(range), onValueChange = onChange, valueRange = range)
}

private val visibilityOptions = listOf(
    VisibilityType.ALWAYS to "Always",
    VisibilityType.IN_GAME to "In game",
    VisibilityType.IN_MENU to "In menus"
)

@Composable
private fun SizeSettings(size: ButtonSize, onChange: (ButtonSize) -> Unit) {
    Choice(
        "Size", listOf(
            ButtonSize.Type.Percentage to "% of screen",
            ButtonSize.Type.Dp to "Fixed",
            ButtonSize.Type.WrapContent to "Fit text"
        ), size.type
    ) { onChange(size.copy(type = it)) }
    when (size.type) {
        ButtonSize.Type.Percentage -> {
            LabelledSlider("Width ${size.widthPercentage / 100}%", size.widthPercentage / 100f, 1f..100f) {
                onChange(size.copy(widthPercentage = (it * 100).toInt().coerceIn(100, 10000)))
            }
            LabelledSlider("Height ${size.heightPercentage / 100}%", size.heightPercentage / 100f, 1f..100f) {
                onChange(size.copy(heightPercentage = (it * 100).toInt().coerceIn(100, 10000)))
            }
        }
        ButtonSize.Type.Dp -> {
            LabelledSlider("Width ${size.widthDp.toInt()} dp", size.widthDp, 5f..300f) { onChange(size.copy(widthDp = it)) }
            LabelledSlider("Height ${size.heightDp.toInt()} dp", size.heightDp, 5f..300f) { onChange(size.copy(heightDp = it)) }
        }
        ButtonSize.Type.WrapContent -> {}
    }
}

@Composable
private fun LabelSettings(
    text: ObservableTranslatableString,
    alignment: TextAlignment, onAlignment: (TextAlignment) -> Unit,
    bold: Boolean, onBold: (Boolean) -> Unit,
    italic: Boolean, onItalic: (Boolean) -> Unit,
    underline: Boolean, onUnderline: (Boolean) -> Unit
) {
    OutlinedTextField(value = text.default, onValueChange = { text.default = it }, label = { Text("Text") })
    Choice(
        "Alignment",
        listOf(TextAlignment.Left to "Left", TextAlignment.Center to "Center", TextAlignment.Right to "Right"),
        alignment, onAlignment
    )
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(selected = bold, onClick = { onBold(!bold) }, label = { Text("Bold") })
        FilterChip(selected = italic, onClick = { onItalic(!italic) }, label = { Text("Italic") })
        FilterChip(selected = underline, onClick = { onUnderline(!underline) }, label = { Text("Underline") })
    }
}

@Composable
private fun WidgetDialog(state: Zl2EditorState, widget: ObservableWidget, layers: List<ObservableControlLayer>) {
    val styles by state.layout.styles.collectAsStateWithLifecycle()
    val joystickStyles by state.layout.joystickStyles.collectAsStateWithLifecycle()
    var pickingKey by remember { mutableStateOf(false) }

    val owner = layers.find { layer ->
        layer.normalButtons.value.any { it === widget } ||
                layer.textBoxes.value.any { it === widget } ||
                layer.joystickButtons.value.any { it === widget }
    }

    fun close() {
        state.editing = null
    }

    AlertDialog(
        onDismissRequest = ::close,
        confirmButton = { TextButton(onClick = ::close) { Text("Done") } },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    when (widget) {
                        is ObservableNormalData -> owner?.removeNormalButton(widget.uuid)
                        is ObservableTextData -> owner?.removeTextBox(widget.uuid)
                        is ObservableJoystickData -> owner?.removeJoystickButton(widget.uuid)
                    }
                    state.selected = null
                    close()
                }) { Text("Delete") }
                TextButton(onClick = {
                    when (widget) {
                        is ObservableNormalData -> owner?.addNormalButton(widget.cloneNormal())
                        is ObservableTextData -> owner?.addTextBox(widget.cloneText())
                        is ObservableJoystickData -> owner?.addJoystickButton(
                            widget.packJoystick().copy(uuid = newId(), position = CenterPosition)
                        )
                    }
                    close()
                }) { Text("Duplicate") }
            }
        },
        text = {
            DialogBody {
                when (widget) {
                    is ObservableNormalData -> {
                        LabelSettings(
                            widget.text, widget.textAlignment, { widget.textAlignment = it },
                            widget.textBold, { widget.textBold = it },
                            widget.textItalic, { widget.textItalic = it },
                            widget.textUnderline, { widget.textUnderline = it }
                        )
                        Text("Actions", style = MaterialTheme.typography.labelLarge)
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            widget.clickEvents.forEach { event ->
                                InputChip(
                                    selected = false,
                                    onClick = { widget.removeEvent(event) },
                                    label = { Text(describe(event, layers) + "  ✕") }
                                )
                            }
                        }
                        FilledTonalButton(onClick = { pickingKey = true }) { Text("Add action") }
                        Toggle("Toggle (stays pressed)", widget.isToggleable) { widget.isToggleable = it }
                        Toggle("Slide onto it to press", widget.isSwipple) { widget.isSwipple = it }
                        Toggle("Also moves the camera", widget.isPenetrable) { widget.isPenetrable = it }
                        SizeSettings(widget.buttonSize) { widget.buttonSize = it }
                        Choice("Show", visibilityOptions, widget.visibilityType) { widget.visibilityType = it }
                        Choice("Style", listOf<Pair<String?, String>>(null to "Default") + styles.map { it.uuid to it.name }, widget.buttonStyle) {
                            widget.buttonStyle = it
                        }
                    }
                    is ObservableTextData -> {
                        LabelSettings(
                            widget.text, widget.textAlignment, { widget.textAlignment = it },
                            widget.textBold, { widget.textBold = it },
                            widget.textItalic, { widget.textItalic = it },
                            widget.textUnderline, { widget.textUnderline = it }
                        )
                        SizeSettings(widget.buttonSize) { widget.buttonSize = it }
                        Choice("Show", visibilityOptions, widget.visibilityType) { widget.visibilityType = it }
                        Choice("Style", listOf<Pair<String?, String>>(null to "Default") + styles.map { it.uuid to it.name }, widget.buttonStyle) {
                            widget.buttonStyle = it
                        }
                    }
                    is ObservableJoystickData -> {
                        Choice(
                            "Size", listOf(ButtonSize.Type.Percentage to "% of screen", ButtonSize.Type.Dp to "Fixed"),
                            widget.sizeType
                        ) { widget.sizeType = it }
                        if (widget.sizeType == ButtonSize.Type.Dp) {
                            LabelledSlider("${widget.sizeDp.toInt()} dp", widget.sizeDp, 20f..400f) { widget.sizeDp = it }
                        } else {
                            LabelledSlider("${widget.sizePercentage / 100}%", widget.sizePercentage / 100f, 20f..100f) {
                                widget.sizePercentage = (it * 100).toInt().coerceIn(2000, 10000)
                            }
                        }
                        LabelledSlider("Dead zone", widget.deadZoneRatio, 0f..0.9f) { widget.deadZoneRatio = it }
                        Toggle("Forward lock", widget.canLock) { widget.canLock = it }
                        Choice("Show", visibilityOptions, widget.visibilityType) { widget.visibilityType = it }
                        Choice(
                            "Style",
                            listOf<Pair<String?, String>>(null to "Default") +
                                    joystickStyles.mapIndexed { i, style -> style.uuid to "Style ${i + 1}" },
                            widget.joystickStyleId
                        ) { widget.joystickStyleId = it }
                    }
                }
            }
        }
    )

    if (pickingKey && widget is ObservableNormalData) {
        ActionPicker(layers, onDismiss = { pickingKey = false }) {
            widget.addEvent(it)
            pickingKey = false
        }
    }
}

private val launcherEvents = listOf(
    "GLFW_MOUSE_BUTTON_LEFT" to "Left click",
    "GLFW_MOUSE_BUTTON_RIGHT" to "Right click",
    "GLFW_MOUSE_BUTTON_MIDDLE" to "Middle click",
    "launcher.event.scroll_up" to "Scroll up (hold repeats)",
    "launcher.event.scroll_up.single" to "Scroll up once",
    "launcher.event.scroll_down" to "Scroll down (hold repeats)",
    "launcher.event.scroll_down.single" to "Scroll down once",
    "launcher.event.switch_ime" to "Keyboard",
    "launcher.event.switch_menu" to "Game menu"
)

/** Every keyboard key the input map knows about */
private val keyboardKeys: List<String> by lazy {
    ControlEventKeycode::class.java.fields
        .filter { it.type == String::class.java && it.name.startsWith("GLFW_KEY_") }
        .mapNotNull { it.get(null) as? String }
        .filter { it != "GLFW_KEY_UNKNOWN" }
}

private fun keyName(key: String) = ControlEventKeyName.getNameByKey(key) ?: key.removePrefix("GLFW_KEY_")

private fun describe(event: ClickEvent, layers: List<ObservableControlLayer>): String {
    fun layerName() = layers.find { it.uuid == event.key }?.name ?: "?"
    return when (event.type) {
        ClickEvent.Type.Key -> launcherEvents.find { it.first == event.key }?.second ?: keyName(event.key)
        ClickEvent.Type.LauncherEvent -> launcherEvents.find { it.first == event.key }?.second ?: event.key
        ClickEvent.Type.SendText -> "Send \"${event.key}\""
        ClickEvent.Type.SwitchLayer -> "Switch ${layerName()}"
        ClickEvent.Type.ShowLayer -> "Show ${layerName()}"
        ClickEvent.Type.HideLayer -> "Hide ${layerName()}"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActionPicker(
    layers: List<ObservableControlLayer>,
    onDismiss: () -> Unit,
    onPick: (ClickEvent) -> Unit
) {
    var message by remember { mutableStateOf("") }

    @Composable
    fun Group(title: String, items: List<Pair<ClickEvent, String>>) {
        Text(title, style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items.forEach { (event, name) ->
                FilterChip(selected = false, onClick = { onPick(event) }, label = { Text(name) })
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        text = {
            DialogBody {
                Group("Mouse and launcher", launcherEvents.map { (key, name) ->
                    val type = if (key.startsWith("GLFW_")) ClickEvent.Type.Key else ClickEvent.Type.LauncherEvent
                    ClickEvent(type, key) to name
                })
                Group("Keys", keyboardKeys.map { ClickEvent(ClickEvent.Type.Key, it) to keyName(it) })
                if (layers.isNotEmpty()) {
                    Group("Switch layer", layers.map { ClickEvent(ClickEvent.Type.SwitchLayer, it.uuid) to it.name })
                    Group("Show layer", layers.map { ClickEvent(ClickEvent.Type.ShowLayer, it.uuid) to it.name })
                    Group("Hide layer", layers.map { ClickEvent(ClickEvent.Type.HideLayer, it.uuid) to it.name })
                }
                OutlinedTextField(value = message, onValueChange = { message = it }, label = { Text("Chat text or command") })
                FilledTonalButton(
                    enabled = message.isNotBlank(),
                    onClick = { onPick(ClickEvent(ClickEvent.Type.SendText, message)) }
                ) { Text("Send this text") }
            }
        }
    )
}

@Composable
private fun LayersDialog(state: Zl2EditorState, layers: List<ObservableControlLayer>, current: ObservableControlLayer?) {
    AlertDialog(
        onDismissRequest = { state.showLayers = false },
        confirmButton = { TextButton(onClick = { state.showLayers = false }) { Text("Done") } },
        dismissButton = {
            TextButton(onClick = {
                state.currentLayer = state.layout.addLayer(createNewLayer("Layer ${layers.size + 1}"))
            }) { Text("New layer") }
        },
        title = { Text("Layers") },
        text = {
            DialogBody {
                layers.forEach { layer ->
                    Text(
                        (if (layer === current) "● " else "○ ") + layer.name + if (layer.editorHide) " (hidden)" else "",
                        modifier = Modifier.fillMaxWidth().clickable { state.currentLayer = layer }
                    )
                }
                current?.let { layer ->
                    val index = layers.indexOf(layer)
                    OutlinedTextField(value = layer.name, onValueChange = { layer.name = it }, label = { Text("Name") })
                    Toggle("Hidden", layer.editorHide) {
                        layer.editorHide = it
                        layer.hide = it
                    }
                    Toggle("Hide while a mouse is used", layer.hideWhenMouse) { layer.hideWhenMouse = it }
                    Toggle("Hide while a gamepad is used", layer.hideWhenGamepad) { layer.hideWhenGamepad = it }
                    Choice("Show", visibilityOptions, layer.visibilityType) { layer.visibilityType = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(enabled = index > 0, onClick = { state.layout.reorder(index, index - 1) }) { Text("Up") }
                        TextButton(enabled = index < layers.lastIndex, onClick = { state.layout.reorder(index, index + 1) }) { Text("Down") }
                        TextButton(enabled = index < layers.lastIndex, onClick = { state.layout.mergeDownward(layer) }) { Text("Merge down") }
                        TextButton(onClick = {
                            state.selected = null
                            state.layout.removeLayer(layer.uuid)
                        }) { Text("Delete") }
                    }
                }
            }
        }
    )
}
