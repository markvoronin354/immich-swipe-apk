package com.markvoronin.immichswipe.feature.people

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.domain.model.AssetFace
import com.markvoronin.immichswipe.domain.model.Person
import com.markvoronin.immichswipe.feature.common.AppButton
import com.markvoronin.immichswipe.feature.common.AppIconButton
import com.markvoronin.immichswipe.feature.common.AppOutlinedButton
import com.markvoronin.immichswipe.feature.common.AppTextField
import com.markvoronin.immichswipe.feature.common.SolidShapeLoadingIndicator
import com.markvoronin.immichswipe.ui.theme.ReliefDepth
import com.markvoronin.immichswipe.ui.theme.isNeumorphic
import com.markvoronin.immichswipe.ui.theme.pressed
import com.markvoronin.immichswipe.ui.theme.raised
import com.markvoronin.immichswipe.ui.theme.reliefBleed
import com.markvoronin.immichswipe.ui.theme.reliefContainerColor
import com.markvoronin.immichswipe.ui.theme.reliefInset
import com.markvoronin.immichswipe.ui.theme.reliefLayer
import com.markvoronin.immichswipe.ui.theme.tileGap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private val PhotoCornerRadius = 16.dp

// Share of the window a tall photo may take, so the panel under it stays visible.
private const val MaxPhotoHeightFraction = 0.55f

private const val DisabledAlpha = 0.38f

// A drag has to cover this much of the picture, both ways, to count as drawing a face rather than a tap.
private const val MinDrawnFaceFraction = 0.03f

/** What the person picker does with the person it ends up with. */
private sealed interface PickerTarget {
    data class AssignFace(val faceId: String) : PickerTarget
    data class NewFace(val box: NormBox, val imageWidth: Int, val imageHeight: Int) : PickerTarget
}

/**
 * Shows the faces Immich found on an asset, over the photo. A face can be given to a person, renamed,
 * or removed, and a missed face can be drawn by hand.
 */
@Composable
fun PeopleDialog(
    assetId: String,
    baseUrl: String,
    onDismiss: () -> Unit,
    viewModel: PeopleViewModel = hiltViewModel()
) {
    LaunchedEffect(assetId) { viewModel.load(assetId) }
    val state by viewModel.uiState.collectAsState()
    // Until load() has switched over, the state may still be the previous asset's.
    val isCurrent = state.assetId == assetId

    var imageSizePx by remember(assetId) { mutableStateOf(IntSize.Zero) }
    var addMode by remember { mutableStateOf(false) }
    var pickerTarget by remember { mutableStateOf<PickerTarget?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val faces = if (isCurrent) state.faces else emptyList()
    // The picture is drawn at its own proportions: the loaded image's, else the faces' picture's.
    val aspectRatio = when {
        imageSizePx.width > 0 && imageSizePx.height > 0 -> imageSizePx.width.toFloat() / imageSizePx.height
        faces.isNotEmpty() -> faces.first().imageWidth.toFloat() / faces.first().imageHeight.coerceAtLeast(1)
        else -> 1f
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.92f),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                PeopleHeader(onClose = onDismiss)

                Spacer(Modifier.height(12.dp))

                // Tall photos are capped so the panel below stays on screen.
                val maxPhotoHeight = with(LocalDensity.current) {
                    (LocalWindowInfo.current.containerSize.height * MaxPhotoHeightFraction).toDp()
                }
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val frameHeight = minOf(maxWidth / aspectRatio, maxPhotoHeight)
                    val photoWidth = minOf(maxWidth, frameHeight * aspectRatio)
                    val photoHeight = photoWidth / aspectRatio

                    val context = LocalContext.current
                    val request = remember(assetId, baseUrl) {
                        ImageRequest.Builder(context)
                            // The edited picture, like the rest of the app: the faces' boxes are in its pixels,
                            // so on a rotated photo the unedited one would put them in the wrong place.
                            .data("${baseUrl.removeSuffix("/")}/api/assets/$assetId/thumbnail?size=preview&format=JPEG&edited=true")
                            .crossfade(enable = true)
                            .build()
                    }
                    var photoPx by remember { mutableStateOf(IntSize.Zero) }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(frameHeight)
                            .raised(RoundedCornerShape(PhotoCornerRadius), ReliefDepth.MEDIUM)
                            .clip(RoundedCornerShape(PhotoCornerRadius))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(photoWidth, photoHeight)
                                .onSizeChanged { photoPx = it }
                        ) {
                            AsyncImage(
                                model = request,
                                contentDescription = null,
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize(),
                                onSuccess = { success ->
                                    val size = success.painter.intrinsicSize
                                    if (size.width > 0f && size.height > 0f) {
                                        imageSizePx = IntSize(size.width.toInt(), size.height.toInt())
                                    }
                                }
                            )
    
                            faces.forEach { face ->
                                FaceBox(
                                    face = face,
                                    photoWidth = photoWidth,
                                    photoHeight = photoHeight,
                                    selected = face.id == state.selectedFaceId,
                                    clickable = !addMode,
                                    onClick = { viewModel.selectFace(face.id) }
                                )
                            }
    
                            if (addMode) {
                                DrawFaceOverlay(
                                    photoSizePx = photoPx,
                                    onBoxDrawn = { box ->
                                        val (width, height) = facesPictureSize(state.faces, imageSizePx, aspectRatio)
                                        pickerTarget = PickerTarget.NewFace(box, width, height)
                                    }
                                )
                            }
    
                            if (!isCurrent || state.isLoading || state.isBusy) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.25f)),
                                    contentAlignment = Alignment.Center
                                ) { SolidShapeLoadingIndicator(size = 40.dp, color = Color.White) }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                AddFaceButton(
                    addMode = addMode,
                    // Not while loading: a face drawn then would miss the existing faces' pixel space.
                    enabled = isCurrent && !state.isBusy && !state.isLoading,
                    onClick = {
                        addMode = !addMode
                        viewModel.selectFace(null)
                    }
                )

                Spacer(Modifier.height(12.dp))

                PeopleBottomPanel(
                    state = state,
                    isCurrent = isCurrent,
                    addMode = addMode,
                    baseUrl = baseUrl,
                    onClearError = viewModel::clearError,
                    onSelectFace = viewModel::selectFace,
                    onAssign = { faceId -> pickerTarget = PickerTarget.AssignFace(faceId) },
                    onRename = viewModel::renamePerson,
                    onDelete = { showDeleteConfirm = true }
                )
            }
        }
    }

    pickerTarget?.let { target ->
        PersonPickerDialog(
            people = state.people,
            isLoading = state.isLoadingPeople,
            baseUrl = baseUrl,
            onPick = { person ->
                when (target) {
                    is PickerTarget.AssignFace -> viewModel.assignFace(target.faceId, person)
                    is PickerTarget.NewFace -> {
                        viewModel.addFace(person.id, target.box, target.imageWidth, target.imageHeight)
                        addMode = false
                    }
                }
                pickerTarget = null
            },
            onCreate = { name ->
                when (target) {
                    is PickerTarget.AssignFace -> viewModel.assignFaceToNewPerson(target.faceId, name)
                    is PickerTarget.NewFace -> {
                        viewModel.addFaceForNewPerson(name, target.box, target.imageWidth, target.imageHeight)
                        addMode = false
                    }
                }
                pickerTarget = null
            },
            onDismiss = { pickerTarget = null }
        )
    }

    if (showDeleteConfirm) {
        val faceId = state.selectedFaceId
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.people_remove_face)) },
            text = { Text(stringResource(R.string.people_remove_face_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        if (faceId != null) viewModel.deleteFace(faceId)
                    }
                ) { Text(stringResource(R.string.common_confirm), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }
}

/**
 * The pixel space a hand-drawn face is sent in: the existing faces' picture, so every box on the asset
 * shares one space, or else the picture that was loaded.
 */
private fun facesPictureSize(faces: List<AssetFace>, loaded: IntSize, aspectRatio: Float): Pair<Int, Int> {
    faces.firstOrNull()?.let { return it.imageWidth to it.imageHeight }
    if (loaded.width > 0 && loaded.height > 0) return loaded.width to loaded.height
    val height = 1000
    return (height * aspectRatio).toInt().coerceAtLeast(1) to height
}

/** Close on the left and a centred icon and title, like the add-to-album dialog. */
@Composable
private fun PeopleHeader(onClose: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIconButton(onClick = onClose, modifier = Modifier.size(44.dp)) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.common_close),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(26.dp)
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = Icons.Default.Face,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.people_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(Modifier.size(44.dp))
    }
}

/** Pill that turns face drawing on and off; filled while drawing so the mode is obvious. */
@Composable
private fun AddFaceButton(addMode: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = reliefContainerColor(
            if (addMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        contentColor = if (addMode) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .reliefLayer { alpha = if (enabled) 1f else DisabledAlpha }
            .raised(CircleShape, ReliefDepth.MEDIUM, if (addMode) MaterialTheme.colorScheme.primary else Color.Unspecified)
    ) {
        Row(
            modifier = Modifier.padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (addMode) Icons.Default.Check else Icons.Default.PersonAdd,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(if (addMode) R.string.people_add_face_done else R.string.people_add_face),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/** A soft tonal note for hints and empty states, rounded like the album tiles. */
@Composable
private fun PeopleNote(icon: ImageVector, text: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = reliefContainerColor(MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth().pressed(RoundedCornerShape(16.dp), ReliefDepth.MEDIUM)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PeopleBottomPanel(
    state: PeopleUiState,
    isCurrent: Boolean,
    addMode: Boolean,
    baseUrl: String,
    onClearError: () -> Unit,
    onSelectFace: (String?) -> Unit,
    onAssign: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onDelete: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        state.error?.takeIf { isCurrent }?.let { error ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = error.missingPermission
                            ?.let { stringResource(R.string.people_error_permission, it) }
                            ?: stringResource(R.string.people_error),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onClearError) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.common_close))
                    }
                }
            }
        }

        val selected = state.selectedFace.takeIf { isCurrent }
        when {
            addMode -> PeopleNote(icon = Icons.Default.Draw, text = stringResource(R.string.people_add_face_hint))

            selected != null -> SelectedFacePanel(
                face = selected,
                baseUrl = baseUrl,
                enabled = !state.isBusy,
                onAssign = { onAssign(selected.id) },
                onRename = { name -> selected.person?.let { onRename(it.id, name) } },
                onDelete = onDelete
            )

            isCurrent && state.faces.isEmpty() && !state.isLoading ->
                PeopleNote(icon = Icons.Outlined.Info, text = stringResource(R.string.people_no_faces))

            else -> LazyRow(
                modifier = Modifier.reliefBleed(),
                contentPadding = PaddingValues(horizontal = reliefInset()),
                horizontalArrangement = Arrangement.spacedBy(if (isNeumorphic()) 14.dp else 8.dp)
            ) {
                items(if (isCurrent) state.faces else emptyList(), key = { it.id }) { face ->
                    FaceChip(face = face, baseUrl = baseUrl, onClick = { onSelectFace(face.id) })
                }
            }
        }
    }
}

@Composable
private fun FaceBox(
    face: AssetFace,
    photoWidth: Dp,
    photoHeight: Dp,
    selected: Boolean,
    clickable: Boolean,
    onClick: () -> Unit
) {
    val name = face.person?.name?.takeIf { it.isNotBlank() }
    val color = when {
        selected -> MaterialTheme.colorScheme.primary
        name != null -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.outline
    }
    val labelTextColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onTertiary
    val x = photoWidth * face.left
    val y = photoHeight * face.top
    val width = photoWidth * (face.right - face.left)
    val height = photoHeight * (face.bottom - face.top)

    Box(
        modifier = Modifier
            .offset(x, y)
            .size(width, height)
            .border(if (selected) 3.dp else 2.dp, color, RoundedCornerShape(4.dp))
            .then(if (clickable) Modifier.clickable(onClick = onClick) else Modifier)
    )
    if (name != null) {
        Text(
            text = name,
            color = labelTextColor,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .offset(x, y + height)
                .background(color.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                .padding(horizontal = 4.dp, vertical = 1.dp)
        )
    }
}

/** A see-through layer to draw a rectangle on with a finger; [onBoxDrawn] gets it as fractions of [photoSizePx] when the finger lifts. */
@Composable
private fun DrawFaceOverlay(
    photoSizePx: IntSize,
    onBoxDrawn: (NormBox) -> Unit
) {
    var start by remember { mutableStateOf<Offset?>(null) }
    var current by remember { mutableStateOf<Offset?>(null) }
    val color = MaterialTheme.colorScheme.primary

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(photoSizePx) {
                detectDragGestures(
                    onDragStart = { offset ->
                        start = offset
                        current = offset
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        current = change.position
                    },
                    onDragEnd = {
                        val from = start
                        val to = current
                        val hasPhoto = photoSizePx.width > 0 && photoSizePx.height > 0
                        if (from != null && to != null && hasPhoto) {
                            val width = photoSizePx.width.toFloat()
                            val height = photoSizePx.height.toFloat()
                            val box = NormBox(
                                left = (min(from.x, to.x) / width).coerceIn(0f, 1f),
                                top = (min(from.y, to.y) / height).coerceIn(0f, 1f),
                                right = (max(from.x, to.x) / width).coerceIn(0f, 1f),
                                bottom = (max(from.y, to.y) / height).coerceIn(0f, 1f)
                            )
                            if (box.right - box.left > MinDrawnFaceFraction && box.bottom - box.top > MinDrawnFaceFraction) {
                                onBoxDrawn(box)
                            }
                        }
                        start = null
                        current = null
                    },
                    onDragCancel = {
                        start = null
                        current = null
                    }
                )
            }
    ) {
        val from = start
        val to = current
        if (from != null && to != null) {
            drawRect(
                color = color,
                topLeft = Offset(min(from.x, to.x), min(from.y, to.y)),
                size = Size(abs(to.x - from.x), abs(to.y - from.y)),
                style = Stroke(width = 3.dp.toPx())
            )
        }
    }
}

@Composable
private fun PersonAvatar(person: Person?, baseUrl: String, size: Dp) {
    // The face icon sits under the photo, so it shows while the photo loads and stays when there is none
    // (a person just created has no thumbnail yet).
    Box(
        modifier = Modifier
            .size(size)
            .raised(CircleShape, ReliefDepth.LOW)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.Face,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(size * 0.6f)
        )
        if (person != null) {
            val context = LocalContext.current
            val request = remember(person.id, baseUrl) {
                ImageRequest.Builder(context)
                    .data("${baseUrl.removeSuffix("/")}/api/people/${person.id}/thumbnail")
                    .crossfade(enable = true)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun FaceChip(face: AssetFace, baseUrl: String, onClick: () -> Unit) {
    val name = face.person?.name?.takeIf { it.isNotBlank() }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = reliefContainerColor(MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.raised(RoundedCornerShape(24.dp), ReliefDepth.MEDIUM)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PersonAvatar(person = face.person, baseUrl = baseUrl, size = 32.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                text = name ?: stringResource(R.string.people_unnamed),
                style = MaterialTheme.typography.bodyMedium,
                color = if (name == null) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SelectedFacePanel(
    face: AssetFace,
    baseUrl: String,
    enabled: Boolean,
    onAssign: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit
) {
    val person = face.person
    var nameText by remember(person?.id, person?.name) { mutableStateOf(person?.name.orEmpty()) }
    val canSaveName = person != null && nameText.isNotBlank() && nameText.trim() != person.name

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PersonAvatar(person = person, baseUrl = baseUrl, size = 44.dp)
            Spacer(Modifier.width(12.dp))
            if (person != null) {
                AppTextField(
                    value = nameText,
                    onValueChange = { nameText = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    enabled = enabled,
                    label = stringResource(R.string.people_rename),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (canSaveName) onRename(nameText) }),
                    trailingIcon = {
                        if (canSaveName) {
                            IconButton(onClick = { onRename(nameText) }) {
                                Icon(Icons.Default.Check, contentDescription = stringResource(R.string.people_save))
                            }
                        }
                    }
                )
            } else {
                Text(
                    text = stringResource(R.string.people_unnamed),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(if (isNeumorphic()) 14.dp else 8.dp)) {
            AppButton(onClick = onAssign, enabled = enabled, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Face, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.people_assign))
            }
            AppOutlinedButton(
                onClick = onDelete,
                enabled = enabled,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.people_remove_face), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** Picks a person from the list, or creates one from what was typed in the search field. */
@Composable
private fun PersonPickerDialog(
    people: List<Person>,
    isLoading: Boolean,
    baseUrl: String,
    onPick: (Person) -> Unit,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val trimmed = query.trim()
    val filtered = remember(people, trimmed) {
        if (trimmed.isEmpty()) people else people.filter { it.name.orEmpty().contains(trimmed, ignoreCase = true) }
    }
    // Not until the list is in, or a name already taken could be created a second time.
    val canCreate = !isLoading && trimmed.isNotEmpty() && people.none { it.name.orEmpty().equals(trimmed, ignoreCase = true) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.75f),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shadowElevation = 10.dp
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = stringResource(R.string.people_pick_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressed(CircleShape, ReliefDepth.MEDIUM)
                        .clip(CircleShape),
                    placeholder = { Text(stringResource(R.string.people_search_placeholder)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.common_close))
                            }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = reliefContainerColor(MaterialTheme.colorScheme.surfaceContainerHigh),
                        unfocusedContainerColor = reliefContainerColor(MaterialTheme.colorScheme.surfaceContainerHigh),
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent
                    )
                )

                Spacer(Modifier.height(if (isNeumorphic()) 4.dp else 12.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f).reliefBleed(),
                    contentPadding = PaddingValues(reliefInset()),
                    verticalArrangement = Arrangement.spacedBy(if (isNeumorphic()) tileGap() else 4.dp)
                ) {
                    if (isLoading) {
                        item(key = "loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) { SolidShapeLoadingIndicator(size = 32.dp, color = MaterialTheme.colorScheme.primary) }
                        }
                    }
                    if (canCreate) {
                        item(key = "create") {
                            Surface(
                                onClick = { onCreate(trimmed) },
                                shape = RoundedCornerShape(16.dp),
                                color = reliefContainerColor(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)),
                                modifier = Modifier.raised(RoundedCornerShape(16.dp), ReliefDepth.MEDIUM)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = stringResource(R.string.people_create_named, trimmed),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                    items(filtered, key = { it.id }) { person ->
                        Surface(
                            onClick = { onPick(person) },
                            shape = RoundedCornerShape(16.dp),
                            color = reliefContainerColor(MaterialTheme.colorScheme.surfaceContainerHigh),
                            modifier = Modifier.raised(RoundedCornerShape(16.dp), ReliefDepth.MEDIUM)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PersonAvatar(person = person, baseUrl = baseUrl, size = 44.dp)
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = person.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.people_unnamed),
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        }
    }
}
