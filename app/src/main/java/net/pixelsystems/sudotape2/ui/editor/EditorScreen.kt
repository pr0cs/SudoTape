package net.pixelsystems.sudotape2.ui.editor

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import net.pixelsystems.sudotape2.R
import net.pixelsystems.sudotape2.data.EndCap
import net.pixelsystems.sudotape2.data.LabelDirection
import net.pixelsystems.sudotape2.data.LabelSide
import net.pixelsystems.sudotape2.data.LineStyle
import net.pixelsystems.sudotape2.data.Marker
import net.pixelsystems.sudotape2.data.MarkerDefaults
import net.pixelsystems.sudotape2.data.MarkerPart
import net.pixelsystems.sudotape2.data.MarkerStyle
import net.pixelsystems.sudotape2.data.cap
import net.pixelsystems.sudotape2.data.capShape
import net.pixelsystems.sudotape2.data.endsLeftToRight
import net.pixelsystems.sudotape2.data.readsAsDrawn
import net.pixelsystems.sudotape2.data.withCap
import net.pixelsystems.sudotape2.ui.components.BackIcon
import net.pixelsystems.sudotape2.ui.components.CheckIcon
import net.pixelsystems.sudotape2.ui.components.DeleteIcon
import net.pixelsystems.sudotape2.ui.components.ExportSharePill
import net.pixelsystems.sudotape2.ui.components.HandlesIcon
import net.pixelsystems.sudotape2.ui.components.TopBarPill
import net.pixelsystems.sudotape2.ui.components.Exporter
import net.pixelsystems.sudotape2.ui.components.shareImages
import net.pixelsystems.sudotape2.ui.components.MarkerPainter
import net.pixelsystems.sudotape2.ui.components.RedoIcon
import net.pixelsystems.sudotape2.ui.components.RenameDialog
import net.pixelsystems.sudotape2.ui.components.StarIcon
import net.pixelsystems.sudotape2.ui.components.StarOutlineIcon
import net.pixelsystems.sudotape2.ui.components.UndoIcon
import net.pixelsystems.sudotape2.ui.components.contrast
import net.pixelsystems.sudotape2.ui.components.drawCap
import net.pixelsystems.sudotape2.ui.components.drawCapOutline
import net.pixelsystems.sudotape2.ui.components.haloColor
import net.pixelsystems.sudotape2.ui.components.photoLabel

/** How long the sheet must stay still before an open marker is slid into view, so it isn't chased mid-slide. */
private const val SHEET_SETTLE_MILLIS = 150L

/**
 * The editor for one photo of a project: draw and adjust markers on it, and change one in the settings sheet.
 * [onBack] leaves it; the project is saved first, so the screen it returns to already sees the change.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(viewModel: EditorViewModel, onBack: () -> Unit) {
    val state = viewModel.state
    val leave = {
        viewModel.save()
        onBack()
    }
    var renaming by rememberSaveable { mutableStateOf(false) }
    val sheetState = rememberStandardBottomSheetState(initialValue = SheetValue.Hidden, skipHiddenState = false)
    val scaffoldState = rememberBottomSheetScaffoldState(bottomSheetState = sheetState)
    val saveFailedMessage = stringResource(R.string.save_failed)
    val defaultMadeMessage = stringResource(R.string.default_made)
    val undoLabel = stringResource(R.string.undo)
    val exportedMessage = stringResource(R.string.exported, Exporter.FOLDER)
    val exportFailedMessage = stringResource(R.string.export_failed)
    val valueFocus = remember { FocusRequester() }
    // A Delete asks for the whole photo back if the view is left showing nothing; see the sheet effect below
    var refitAfterDelete by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val edited = state.markers.find { it.id == state.editing }

    // Autosave, twice over: on leaving the editor (Back), and when the app goes to the background, the last
    // moment it is sure to be running
    BackHandler(onBack = leave)
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.save()
        viewModel.stopListening()
    }
    // Each "make default" says so, with Undo; a second one replaces the first's message
    LaunchedEffect(state.defaultsMade) {
        if (state.defaultsMade == 0) return@LaunchedEffect
        val result = scaffoldState.snackbarHostState.showSnackbar(
            defaultMadeMessage,
            actionLabel = undoLabel,
            duration = SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed) viewModel.undoMakeDefault()
    }
    // Each export says where it went; a second one replaces the first's message
    LaunchedEffect(state.exportsDone) {
        if (state.exportsDone > 0) scaffoldState.snackbarHostState.showSnackbar(exportedMessage)
    }
    LaunchedEffect(state.exportFailed) {
        if (state.exportFailed) {
            scaffoldState.snackbarHostState.showSnackbar(exportFailedMessage)
            viewModel.exportFailureShown()
        }
    }
    // An export made to share goes to Android's share sheet
    val context = LocalContext.current
    LaunchedEffect(state.toShare) {
        val uri = state.toShare ?: return@LaunchedEffect
        context.shareImages(listOf(uri))
        viewModel.shareShown()
    }
    // Dictation Mode: a new marker kept is listened for, and what is heard becomes its value. Listening stops when
    // the ViewModel stops it (a new touch), and the listener goes with the screen
    val listener = remember { ValueListener(context) }
    DisposableEffect(listener) { onDispose { listener.destroy() } }
    val needsMicrophone = stringResource(R.string.dictation_needs_microphone)
    val notHeardMessage = stringResource(R.string.not_heard)
    val scope = rememberCoroutineScope()
    LaunchedEffect(state.listeningFor) {
        val id = state.listeningFor
        when {
            id == null -> listener.cancel()
            // The microphone can be taken away in the phone settings after Dictation Mode was turned on
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED -> {
                viewModel.stopListening()
                // Not in this effect, which stopping restarts, taking its message along
                scope.launch { scaffoldState.snackbarHostState.showSnackbar(needsMicrophone) }
            }
            else -> listener.listen { viewModel.heard(id, it) }
        }
    }
    LaunchedEffect(state.notHeard) {
        if (state.notHeard > 0) scaffoldState.snackbarHostState.showSnackbar(notHeardMessage)
    }
    LaunchedEffect(state.saveFailed) {
        if (state.saveFailed) {
            scaffoldState.snackbarHostState.showSnackbar(saveFailedMessage)
            viewModel.saveFailureShown()
        }
    }

    // Back closes the sheet before it leaves the editor; this handler is later, so it is asked first
    BackHandler(enabled = state.editing != null, onBack = viewModel::closeSheet)

    // The sheet follows the ViewModel. The value field takes the keyboard only while the value is still the
    // default, so changing a marker that has a value doesn't bring the keyboard up
    LaunchedEffect(state.editing) {
        if (state.editing != null) {
            // The field is there only while the sheet shows the Value group; moving the sheet to another marker
            // keeps the group it was on
            val wantsValue = edited?.value == MarkerDefaults.VALUE && state.sheetGroup == SheetGroup.VALUE
            if (wantsValue) valueFocus.requestFocus() else focusManager.clearFocus()
            sheetState.expand()
        } else {
            focusManager.clearFocus()
            // With the sheet closed, any slide into view has stopped (it is keyed on the open marker too), so
            // this sees where the view really ends up. A Delete that left the view lost shows the whole photo;
            // otherwise a view the slide took past the limit eases back inside it
            val target = (if (refitAfterDelete) viewModel.refitTarget() else null) ?: viewModel.keptTarget()
            refitAfterDelete = false
            target?.let { launch { viewModel.slideTo(it) } }
            sheetState.hide()
        }
    }
    // A swipe down closes the sheet. Only a change away from open counts, so the sheet's own start (or a
    // rotation, which rebuilds it closed) never closes it
    LaunchedEffect(sheetState) {
        var previous = sheetState.currentValue
        snapshotFlow { sheetState.currentValue }.collect { value ->
            if (previous == SheetValue.Expanded && value != SheetValue.Expanded) viewModel.closeSheet()
            previous = value
        }
    }
    // Keep the open marker in sight: once the sheet settles (opened, or the keyboard came or went), a marker whose
    // middle is hidden behind it slides into the strip of photo above it, so its label previews as it is typed
    var photoTop by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    LaunchedEffect(state.editing) {
        if (state.editing == null) return@LaunchedEffect
        snapshotFlow { runCatching { sheetState.requireOffset() }.getOrNull() }
            .filterNotNull()
            .collectLatest { sheetTop ->
                delay(SHEET_SETTLE_MILLIS)
                val middle = viewModel.editingMiddleOnScreen() ?: return@collectLatest
                val shift = with(density) {
                    revealShift(middle.y, strip = sheetTop - photoTop, margin = 56.dp.toPx(), minStrip = 120.dp.toPx())
                }
                var moved = 0f
                animate(0f, shift, animationSpec = tween(durationMillis = 250)) { value, _ ->
                    viewModel.panBy(Offset(0f, value - moved))
                    moved = value
                }
            }
    }
    // The sheet keeps showing its last marker while it slides away, even one just deleted
    var sheetMarker by remember { mutableStateOf<Marker?>(null) }
    SideEffect { if (edited != null) sheetMarker = edited }

    BottomSheetScaffold(
        scaffoldState = scaffoldState,
        sheetPeekHeight = 0.dp,
        sheetContent = {
            (edited ?: sheetMarker)?.let { marker ->
                MarkerSheet(
                    marker = marker,
                    group = state.sheetGroup,
                    revertValue = viewModel.revertValue,
                    valueFocus = valueFocus,
                    onGroupChange = viewModel::showGroup,
                    onValueChange = viewModel::setValue,
                    onStyleChange = viewModel::setStyle,
                    onPickingEnd = viewModel::pickEnd,
                    isDefault = marker.style == viewModel.newMarkerStyle,
                    onMakeDefault = viewModel::makeDefault,
                    onDone = viewModel::closeSheet,
                    onDelete = {
                        // Checked once the sheet has closed, not now: a slide into view may still be running
                        refitAfterDelete = true
                        viewModel.deleteMarker()
                    },
                )
            }
        },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = leave) { Icon(BackIcon, contentDescription = stringResource(R.string.back)) }
                },
                title = {
                    val photo = state.project?.content?.photos?.getOrNull(viewModel.photoIndex)
                    if (photo != null) {
                        Text(
                            photoLabel(photo, viewModel.photoIndex),
                            Modifier.clickable(onClickLabel = stringResource(R.string.rename_photo)) { renaming = true },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    val project = state.project
                    val photo = project?.content?.photos?.getOrNull(viewModel.photoIndex)
                    if (state.photo != null && photo != null) {
                        val exportName = stringResource(
                            R.string.export_name,
                            project.content.name,
                            photoLabel(photo, viewModel.photoIndex),
                        )
                        // Three pills, one for each kind of thing the bar does: the photo out, the markers' history,
                        // and the handles
                        ExportSharePill(state.exporting) { viewModel.export(exportName, it) }
                        TopBarPill {
                            IconButton(onClick = viewModel::undo, enabled = state.canUndo) {
                                Icon(UndoIcon, contentDescription = stringResource(R.string.undo))
                            }
                            IconButton(onClick = viewModel::redo, enabled = state.canRedo) {
                                Icon(RedoIcon, contentDescription = stringResource(R.string.redo))
                            }
                        }
                        TopBarPill {
                            // Filled while the handles show; a toggle, so a screen reader says "on" or "off"
                            FilledIconToggleButton(checked = state.handlesShown, onCheckedChange = { viewModel.toggleHandles() }) {
                                Icon(HandlesIcon, contentDescription = stringResource(R.string.handles))
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).onGloballyPositioned { photoTop = it.positionInRoot().y }) {
            if (state.opening) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else if (state.photo == null) {
                Text(stringResource(R.string.photo_unopenable), Modifier.align(Alignment.Center).padding(16.dp))
            } else {
                PhotoCanvas(state, viewModel, Modifier.fillMaxSize())
            }
        }
    }

    val photo = state.project?.content?.photos?.getOrNull(viewModel.photoIndex)
    if (renaming && photo != null) {
        RenameDialog(
            title = stringResource(R.string.rename_photo),
            current = photoLabel(photo, viewModel.photoIndex),
            onRename = { name ->
                viewModel.renamePhoto(name)
                renaming = false
            },
            onDismiss = { renaming = false },
        )
    }
}

/** The height of the sheet's group area: the same for every group, so the sheet doesn't jump when switching. */
private val GROUP_HEIGHT = 72.dp

/** A group's name on its chip. */
@get:StringRes
private val SheetGroup.label: Int
    get() = when (this) {
        SheetGroup.VALUE -> R.string.value
        SheetGroup.COLOUR -> R.string.colour
        SheetGroup.WIDTH -> R.string.width
        SheetGroup.LINE -> R.string.line
        SheetGroup.ENDS -> R.string.ends
        SheetGroup.LABEL -> R.string.label
    }

/**
 * The settings sheet's content for [marker]: a row of chips, one per [SheetGroup], with "make default" and Delete
 * fixed at its end, and below it the controls of the one group showing, [group]. The star is filled while the
 * marker's style is the default already, [isDefault]. Every change shows on the photo as it is made;
 * there is no OK or Cancel.
 */
@Composable
private fun MarkerSheet(
    marker: Marker,
    group: SheetGroup,
    revertValue: String,
    valueFocus: FocusRequester,
    onGroupChange: (SheetGroup) -> Unit,
    onValueChange: (String) -> Unit,
    onStyleChange: (MarkerStyle) -> Unit,
    onPickingEnd: (MarkerPart?) -> Unit,
    isDefault: Boolean,
    onMakeDefault: () -> Unit,
    onDone: () -> Unit,
    onDelete: () -> Unit,
) {
    val style = marker.style
    val focusManager = LocalFocusManager.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 4.dp, bottom = 16.dp)
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // The chips scroll sideways once there are more than fit; Delete stays put, always one tap away.
            // The chip picked slides toward the middle, so its neighbours come into view
            val chipScroll = rememberScrollState()
            val chipCentres = remember { IntArray(SheetGroup.entries.size) }
            LaunchedEffect(group) {
                chipScroll.animateScrollTo(
                    (chipCentres[group.ordinal] - chipScroll.viewportSize / 2).coerceIn(0, chipScroll.maxValue)
                )
            }
            Row(
                Modifier.weight(1f).horizontalScroll(chipScroll),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SheetGroup.entries.forEach { each ->
                    FilterChip(
                        selected = each == group,
                        onClick = {
                            // Leaving the value takes the keyboard down with it
                            if (each != SheetGroup.VALUE) focusManager.clearFocus()
                            onGroupChange(each)
                        },
                        label = { Text(stringResource(each.label)) },
                        modifier = Modifier.onPlaced {
                            chipCentres[each.ordinal] = it.positionInParent().x.toInt() + it.size.width / 2
                        },
                    )
                }
            }
            // The star and Delete act on the marker whichever group is showing, so they sit in a pill of their own,
            // apart from the chips
            Surface(
                Modifier.padding(start = 8.dp, end = 12.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
            ) {
                Row {
                    // A filled star: this marker's style is already what new markers get
                    IconButton(onClick = onMakeDefault) {
                        Icon(
                            if (isDefault) StarIcon else StarOutlineIcon,
                            contentDescription = stringResource(R.string.make_default),
                            tint = if (isDefault) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            DeleteIcon,
                            contentDescription = stringResource(R.string.delete_marker),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().height(GROUP_HEIGHT).padding(end = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            when (group) {
                SheetGroup.VALUE -> ValueField(marker, revertValue, valueFocus, onValueChange, onDone)
                SheetGroup.COLOUR -> ColourSwatches(style.color) { onStyleChange(style.copy(color = it)) }
                SheetGroup.WIDTH -> WidthSlider(style.width) { onStyleChange(style.copy(width = it)) }
                SheetGroup.LINE -> ChoiceRow(LineStyle.entries, style.line, { it.label }) {
                    onStyleChange(style.copy(line = it))
                }
                SheetGroup.LABEL -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ChoiceRow(LabelSide.entries, style.labelSide, { it.label }, Modifier.weight(1f)) {
                        onStyleChange(style.copy(labelSide = it))
                    }
                    // A line that reads the right way up as drawn looks the same either way, so the choice is off
                    // for it, and comes on as soon as an end is dragged round past upright
                    ChoiceRow(
                        LabelDirection.entries,
                        style.labelDirection,
                        { it.label },
                        Modifier.weight(1f),
                        enabled = !marker.readsAsDrawn,
                    ) {
                        onStyleChange(style.copy(labelDirection = it))
                    }
                }
                SheetGroup.ENDS -> EndPickers(
                    marker,
                    onPicking = onPickingEnd,
                    onCapChange = { part, cap -> onStyleChange(style.withCap(part, cap)) },
                )
            }
        }
    }
}

/**
 * The Value group: the marker's value. The field selects all its text when it gains focus, so it reads as
 * replaceable and the first key typed replaces it. Emptied, it shows [revertValue] faintly: what the value goes
 * back to if it is left blank.
 */
@Composable
private fun ValueField(
    marker: Marker,
    revertValue: String,
    valueFocus: FocusRequester,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    // The field keeps its own selection; the text is the marker's value
    var field by remember(marker.id) { mutableStateOf(TextFieldValue(marker.value)) }
    // A tap that focuses the field then puts the cursor where it landed, undoing the select-all; this keeps
    // everything selected through that one cursor move. A second tap places the cursor as usual
    var keepSelectAll by remember { mutableStateOf(false) }
    // The value can change from outside the field (Undo, Redo, a blank value put back): follow it
    LaunchedEffect(marker.value) {
        if (field.text != marker.value) field = TextFieldValue(marker.value, TextRange(marker.value.length))
    }
    OutlinedTextField(
        value = field,
        onValueChange = { changed ->
            if (keepSelectAll && changed.text == field.text) {
                field = changed.copy(selection = TextRange(0, changed.text.length))
            } else {
                field = changed
                if (changed.text != marker.value) onValueChange(changed.text)
            }
            keepSelectAll = false
        },
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged {
                keepSelectAll = it.isFocused
                if (it.isFocused) field = field.copy(selection = TextRange(0, field.text.length))
            }
            .focusRequester(valueFocus),
        label = { Text(stringResource(R.string.value)) },
        placeholder = { Text(revertValue) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
    )
}

/** A colour a marker can be, and its name for a screen reader. */
private class Swatch(val color: Color, @param:StringRes val name: Int)

/** High-contrast colours, so a line shows on most photos; white and black for the photos the others don't. */
private val SWATCHES = listOf(
    Swatch(MarkerDefaults.COLOR, R.string.colour_red),
    Swatch(Color(0xFFFFEB3B), R.string.colour_yellow), // Material Yellow 500
    Swatch(Color(0xFF00E676), R.string.colour_green), // Green A400
    Swatch(Color(0xFF00E5FF), R.string.colour_cyan), // Cyan A400
    Swatch(Color(0xFF2979FF), R.string.colour_blue), // Blue A400
    Swatch(Color(0xFFE040FB), R.string.colour_magenta), // Purple A200
    Swatch(Color.White, R.string.colour_white),
    Swatch(Color.Black, R.string.colour_black),
)

/**
 * The Colour group: a row of [SWATCHES], the one matching [selected] ringed. Each has a thin outline, so white
 * and black show on a sheet of either theme.
 */
@Composable
private fun ColourSwatches(selected: Color, onColorChange: (Color) -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SWATCHES.forEach { swatch ->
            val chosen = swatch.color == selected
            val name = stringResource(swatch.name)
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .selectable(selected = chosen, role = Role.RadioButton) { onColorChange(swatch.color) }
                    .semantics { contentDescription = name },
                contentAlignment = Alignment.Center,
            ) {
                if (chosen) Box(Modifier.size(44.dp).border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape))
                Box(
                    Modifier
                        .size(34.dp)
                        .background(swatch.color, CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                )
            }
        }
    }
}

/** The widths the slider offers, in units (dp); the default, 2.7, is a little under a third of the way along. */
private val WIDTHS = 1f..10f

/**
 * The Width group: a slider for the line's [width], in units. Each change shows on the photo as it is dragged.
 * It is kept out of the strips along the screen's edges where a swipe means Back, so its knob can always be
 * dragged back from either end. Asking Android to leave the slider's own drags alone there (gesture exclusion)
 * was tried first, and Back still took them.
 */
@Composable
private fun WidthSlider(width: Float, onWidthChange: (Float) -> Unit) {
    val name = stringResource(R.string.width)
    Slider(
        value = width.coerceIn(WIDTHS),
        onValueChange = onWidthChange,
        modifier = Modifier
            .windowInsetsPadding(WindowInsets.systemGestures.only(WindowInsetsSides.Horizontal))
            .fillMaxWidth()
            .semantics { contentDescription = name },
        valueRange = WIDTHS,
    )
}

/** A line style's name on its button. */
@get:StringRes
private val LineStyle.label: Int
    get() = when (this) {
        LineStyle.SOLID -> R.string.line_solid
        LineStyle.DASHED -> R.string.line_dashed
    }

/** Which side of the line a label sits on, on its button. */
@get:StringRes
private val LabelSide.label: Int
    get() = when (this) {
        LabelSide.ABOVE -> R.string.label_above
        LabelSide.BELOW -> R.string.label_below
    }

/** Which way a label reads, on its button. */
@get:StringRes
private val LabelDirection.label: Int
    get() = when (this) {
        LabelDirection.UPRIGHT -> R.string.label_upright
        LabelDirection.ALONG_LINE -> R.string.label_along_line
    }

/**
 * A row of segmented buttons, one per [options], each named by [label], with [selected] chosen: the Line group's
 * Solid / Dashed, the Label group's side and direction. A tap on one tells [onChange]; while not [enabled], the
 * row shows its choice greyed and can't be changed.
 */
@Composable
private fun <T> ChoiceRow(
    options: List<T>,
    selected: T,
    label: (T) -> Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onChange: (T) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onChange(option) },
                enabled = enabled,
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                label = { Text(stringResource(label(option))) },
            )
        }
    }
}

/** A cap's name, in its picker's menu. */
@get:StringRes
private val EndCap.label: Int
    get() = when (this) {
        EndCap.FLUSH -> R.string.cap_flush
        EndCap.CIRCLE -> R.string.cap_circle
        EndCap.SQUARE -> R.string.cap_square
        EndCap.CONVEX -> R.string.cap_convex
        EndCap.CONCAVE -> R.string.cap_concave
        EndCap.TEE -> R.string.cap_tee
    }

/** The thickness of the line in the cap icons; their caps are in proportion to it, as on the photo. */
private val CAP_ICON_LINE = 2.5.dp

/** The outline round a cap icon whose colour would vanish into the menu behind it. */
private val CAP_ICON_OUTLINE = 1.dp

/** Below this contrast with the menu behind it, a cap icon gets an outline: WCAG's 3:1 for graphics. */
private const val CAP_ICON_MIN_CONTRAST = 3f

/**
 * How far above its button a cap menu's bottom edge sits: level with the bottom of the chips. The button's touch
 * area starts 12 dp below the group area's top, and the chips' borders end 8 dp above it.
 */
private val CAP_MENU_LIFT = 20.dp

/** What the cap icons are drawn in: the marker's [color], and an [outline] colour if it needs one to show. */
private class CapInk(val color: Color, val outline: Color?)

/** The ink for a marker in [color], on the menus' background. */
@Composable
private fun rememberCapInk(color: Color): CapInk {
    val background = MaterialTheme.colorScheme.surfaceContainer
    return remember(color, background) {
        CapInk(color, if (contrast(color, background) < CAP_ICON_MIN_CONTRAST) haloColor(color) else null)
    }
}

/**
 * The Ends group: a picker at each end of a short line, laid out as [marker]'s ends lie on the photo (left to
 * right, or top to bottom when it is upright), each showing its end's cap and opening a menu of all six, all in
 * the marker's colour. While a menu is open, [onPicking] is told which end it is for, so its handle can be
 * filled; then null.
 */
@Composable
private fun EndPickers(marker: Marker, onPicking: (MarkerPart?) -> Unit, onCapChange: (MarkerPart, EndCap) -> Unit) {
    val (first, second) = marker.endsLeftToRight()
    val upright = marker.let { abs(it.end.x - it.start.x) < abs(it.end.y - it.start.y) }
    val ink = rememberCapInk(marker.color)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        CapPicker(
            cap = marker.style.cap(first),
            pointsLeft = true,
            ink = ink,
            description = stringResource(if (upright) R.string.top_end else R.string.left_end),
            onOpenChange = { onPicking(if (it) first else null) },
        ) { onCapChange(first, it) }
        Canvas(Modifier.weight(1f).height(24.dp)) {
            val width = CAP_ICON_LINE.toPx()
            val left = Offset(0f, center.y)
            val right = Offset(size.width, center.y)
            ink.outline?.let { drawLine(it, left, right, width + 2f * CAP_ICON_OUTLINE.toPx()) }
            drawLine(ink.color, left, right, width)
        }
        CapPicker(
            cap = marker.style.cap(second),
            pointsLeft = false,
            ink = ink,
            description = stringResource(if (upright) R.string.bottom_end else R.string.right_end),
            onOpenChange = { onPicking(if (it) second else null) },
        ) { onCapChange(second, it) }
    }
}

/**
 * A button showing [cap], at the end of a line [pointsLeft] or right, that opens a menu of all six caps drawn
 * the same way, in [ink]. [description] names the end for a screen reader; [onOpenChange] hears the menu open
 * and close.
 *
 * The menu is a plain popup of Material's menu items, not a DropdownMenu: that keeps 48 dp clear of the window's
 * bottom, and this button sits lower, so its menu opened far above it.
 */
@Composable
private fun CapPicker(
    cap: EndCap,
    pointsLeft: Boolean,
    ink: CapInk,
    description: String,
    onOpenChange: (Boolean) -> Unit,
    onCapChange: (EndCap) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    // Tells the editor while the menu is open, and that it closed if the sheet goes while it is
    DisposableEffect(open) {
        onOpenChange(open)
        onDispose { if (open) onOpenChange(false) }
    }
    val named = "$description: ${stringResource(cap.label)}"
    val lift = with(LocalDensity.current) { CAP_MENU_LIFT.roundToPx() }
    Box {
        OutlinedButton(
            onClick = { open = true },
            modifier = Modifier.semantics { contentDescription = named },
            contentPadding = PaddingValues(horizontal = 12.dp),
        ) {
            CapIcon(cap, pointsLeft, ink)
        }
        if (open) {
            Popup(
                popupPositionProvider = remember(lift, pointsLeft) { AboveAnchor(lift, alignEnd = !pointsLeft) },
                onDismissRequest = { open = false },
                properties = PopupProperties(focusable = true),
            ) {
                Surface(
                    shape = MenuDefaults.shape,
                    color = MenuDefaults.containerColor,
                    tonalElevation = MenuDefaults.TonalElevation,
                    shadowElevation = MenuDefaults.ShadowElevation,
                ) {
                    Column(Modifier.width(IntrinsicSize.Max).padding(vertical = 8.dp)) {
                        EndCap.entries.forEach { each ->
                            DropdownMenuItem(
                                text = { Text(stringResource(each.label)) },
                                onClick = {
                                    onCapChange(each)
                                    open = false
                                },
                                leadingIcon = { CapIcon(each, pointsLeft, ink, Modifier.padding(end = 4.dp)) },
                                // Every row keeps the check's room, so the checks line up, clear of the longest name
                                trailingIcon = {
                                    Box(Modifier.padding(start = 12.dp).size(24.dp)) {
                                        if (each == cap) Icon(CheckIcon, contentDescription = null)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Places a popup above its anchor, its bottom edge [lift] pixels above the anchor's top, lined up with the
 * anchor's left edge, or its right if [alignEnd]; kept inside the window.
 */
private class AboveAnchor(private val lift: Int, private val alignEnd: Boolean) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x = if (alignEnd) anchorBounds.right - popupContentSize.width else anchorBounds.left
        val y = anchorBounds.top - lift - popupContentSize.height
        return IntOffset(
            x.coerceIn(0, maxOf(0, windowSize.width - popupContentSize.width)),
            y.coerceIn(0, maxOf(0, windowSize.height - popupContentSize.height)),
        )
    }
}

/**
 * [cap] as the photo draws it, by the same code, on the end of a line pointing left if [pointsLeft], else right,
 * in [ink]. The line runs on far past the icon's other side, so the cap is never shortened as a short marker's
 * would be, and shows in its true proportion to the line.
 */
@Composable
private fun CapIcon(cap: EndCap, pointsLeft: Boolean, ink: CapInk, modifier: Modifier = Modifier) {
    Canvas(modifier.size(width = 44.dp, height = 24.dp)) {
        val width = CAP_ICON_LINE.toPx()
        // Room for a Convex cap's barbs, which reach past the end
        val margin = 10.dp.toPx()
        val at = Offset(if (pointsLeft) margin else size.width - margin, center.y)
        val inward = if (pointsLeft) 1f else -1f
        val lineEnd = Offset(if (pointsLeft) size.width else 0f, center.y)
        val shape = capShape(cap, at, toward = at + Offset(inward * size.width * 100f, 0f), width)
        ink.outline?.let { outline ->
            val grow = CAP_ICON_OUTLINE.toPx()
            drawLine(outline, at, lineEnd, width + 2f * grow)
            shape?.let { drawCapOutline(it, outline, width, grow) }
        }
        drawLine(ink.color, at, lineEnd, width)
        shape?.let { drawCap(it, ink.color, width) }
    }
}

/**
 * Moves the view to [target] over a quarter second, zoom and position together. Both change in step, so every
 * point of the photo travels in a straight line.
 */
private suspend fun EditorViewModel.slideTo(target: ViewTransform) {
    val from = state.transform
    animate(0f, 1f, animationSpec = tween(durationMillis = 250)) { t, _ ->
        setTransform(ViewTransform(lerp(from.scale, target.scale, t), lerp(from.offset, target.offset, t)))
    }
}

/** The photo and its markers, drawn through the one view transform, with the touch rules on top. */
@Composable
private fun PhotoCanvas(state: EditorState, viewModel: EditorViewModel, modifier: Modifier) {
    val photo = state.photo ?: return
    val density = LocalDensity.current
    // The screen's shorter side, the same whichever way up the phone is
    val shortSide = LocalConfiguration.current.smallestScreenWidthDp.toFloat()
    val touch = remember(density, shortSide) {
        with(density) {
            TouchSizes(handleReach = 28.dp.toPx(), minDrawLength = 32.dp.toPx(), screenShortSideDp = shortSide)
        }
    }
    val handleRadius = with(density) { 6.dp.toPx() }
    val handleOutline = with(density) { 1.5.dp.toPx() }
    val painter = remember { MarkerPainter() }
    val listening = stringResource(R.string.listening)
    // Handles fade in and out, so toggling them previews the clean markers
    val handleAlpha by animateFloatAsState(
        targetValue = if (state.handlesShown) 1f else 0f,
        animationSpec = tween(durationMillis = 300),
        label = "handles",
    )

    Canvas(
        modifier
            .clipToBounds()
            .onSizeChanged { viewModel.onViewChanged(it.toSize(), touch) }
            .editorGestures(viewModel)
    ) {
        val transform = state.transform
        withTransform({
            translate(transform.offset.x, transform.offset.y)
            scale(transform.scale, transform.scale, pivot = Offset.Zero)
        }) {
            drawImage(photo.image, dstSize = photo.size)
            with(painter) {
                val halfSide = handleHalfSide(handleRadius, handleOutline) / transform.scale
                state.markers.forEach {
                    // A marker being listened for says so in place of its value
                    val shown = if (it.id == state.listeningFor) it.copy(value = listening) else it
                    drawMarker(shown, handleHalfSide = halfSide)
                }
                state.draft?.let { drawMarker(it, handleHalfSide = halfSide) }
                if (handleAlpha > 0f) {
                    state.markers.forEach {
                        val radius = handleRadius / transform.scale
                        val editing = it.id == state.editing
                        val filledEnd = if (editing) state.pickingEnd else null
                        drawHandles(it, radius, handleOutline / transform.scale, handleAlpha, editing, filledEnd)
                    }
                }
            }
        }
    }
}
