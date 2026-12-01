package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.CropAspectMode
import com.example.data.local.NormalizedCropRect
import com.example.data.local.WallpaperCategory
import com.example.data.local.WallpaperTarget
import com.example.ui.components.CropImageOverlay
import com.example.ui.viewmodel.EditorUiState
import com.example.ui.viewmodel.PreviewMode
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(
    state: EditorUiState,
    targetWidth: Int,
    targetHeight: Int,
    onBack: () -> Unit,
    onSetPreviewMode: (PreviewMode) -> Unit,
    onSetCompareSplit: (Float) -> Unit,
    onRotate90: () -> Unit,
    onOpenCropMode: () -> Unit,
    onApplyCrop: (NormalizedCropRect, CropAspectMode) -> Unit,
    onCancelCrop: () -> Unit,
    onSelectAspectMode: (CropAspectMode) -> Unit,
    onUpdateScale: (Float) -> Unit,
    onTransformGesture: (Float, Float, Float) -> Unit,
    onResetEdits: () -> Unit,
    onUpdateTitle: (String) -> Unit,
    onSelectCategory: (WallpaperCategory) -> Unit,
    onAutoDetectCategory: () -> Unit = {},
    onToggleFavorite: () -> Unit,
    onSaveToLibrary: () -> Unit,
    onApplyWallpaper: (WallpaperTarget) -> Unit,
    onDismissError: () -> Unit
) {
    var showApplySheet by remember { mutableStateOf(false) }

    BackHandler {
        if (state.isCropMode) onCancelCrop() else onBack()
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onBackground
                ),
                title = {
                    Text(
                        text = stringResource(R.string.editor_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("editor_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.testTag("editor_favorite_button")
                    ) {
                        Icon(
                            imageVector = if (state.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = stringResource(R.string.cd_toggle_favorite),
                            tint = if (state.isFavorite) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            )
        },
        bottomBar = {
            if (!state.isCropMode) {
                Surface(
                    tonalElevation = 4.dp,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onSaveToLibrary,
                        enabled = state.entity != null && !state.isDecoding && !state.isApplying,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("editor_save_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Save,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_save_library))
                    }

                    Button(
                        onClick = { showApplySheet = true },
                        enabled = state.entity != null && !state.isDecoding && !state.isApplying,
                        modifier = Modifier
                            .weight(1.6f)
                            .height(50.dp)
                            .testTag("editor_apply_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Wallpaper,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.action_apply_wallpaper))
                    }
                }
            }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (state.errorMessage != null) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = state.errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onDismissError) {
                                Text("Dismiss")
                            }
                        }
                    }
                }

                if (state.isCropMode && state.sourceBitmap != null) {
                    CropImageOverlay(
                        sourceBitmap = state.sourceBitmap,
                        rotationDegrees = state.editParams.rotationDegrees,
                        initialCropRect = state.editParams.cropRect,
                        initialAspectMode = state.editParams.cropAspectMode,
                        targetWidth = targetWidth,
                        targetHeight = targetHeight,
                        onApplyCrop = onApplyCrop,
                        onCancel = onCancelCrop
                    )
                } else {
                    // Preview Mode Switcher: Home | Lock | Before / After
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("preview_mode_selector")
                    ) {
                        val modes = listOf(
                            Triple(PreviewMode.HOME, stringResource(R.string.preview_mode_home), Icons.Filled.Home),
                            Triple(PreviewMode.LOCK, stringResource(R.string.preview_mode_lock), Icons.Filled.Lock),
                            Triple(PreviewMode.COMPARE, stringResource(R.string.preview_mode_compare), Icons.Filled.Compare)
                        )
                        modes.forEachIndexed { index, (mode, label, icon) ->
                            SegmentedButton(
                                selected = state.previewMode == mode,
                                onClick = { onSetPreviewMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                                icon = {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("preview_tab_${mode.name.lowercase()}")
                            ) {
                                Text(label, maxLines = 1)
                            }
                        }
                    }

                    // Live Phone Frame Mockup or Before/After Comparison Stage
                    val screenAspect = (targetWidth.toFloat() / targetHeight.coerceAtLeast(1).toFloat())
                        .coerceIn(0.42f, 0.7f)

                    BoxWithConstraints(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        val previewWidth = (maxWidth * 0.62f).coerceIn(190.dp, 270.dp)
                        Box(
                            modifier = Modifier
                                .width(previewWidth + 32.dp)
                                .aspectRatio(screenAspect)
                                .background(
                                    brush = androidx.compose.ui.graphics.Brush.radialGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                            Color.Transparent
                                        )
                                    ),
                                    shape = RoundedCornerShape(36.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            DevicePreviewFrame(
                                sourceBitmap = state.sourceBitmap,
                                editedBitmap = state.editedPreviewBitmap,
                                previewMode = state.previewMode,
                                compareSplitFraction = state.compareSplitFraction,
                                screenAspect = screenAspect,
                                onTransformGesture = onTransformGesture,
                                onDragCompareSplit = onSetCompareSplit,
                                modifier = Modifier
                                    .width(previewWidth)
                                    .aspectRatio(screenAspect)
                                    .testTag("editor_preview_frame")
                            )
                        }
                    }

                    if (state.previewMode == PreviewMode.COMPARE) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.compare_before_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(R.string.compare_after_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = state.compareSplitFraction,
                                onValueChange = onSetCompareSplit,
                                valueRange = 0.05f..0.95f,
                                modifier = Modifier.testTag("compare_split_slider")
                            )
                        }
                    }

                    // Crop + Rotate + Reset Quick Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onOpenCropMode,
                            enabled = state.sourceBitmap != null,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("editor_crop_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Crop,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Crop")
                        }

                        OutlinedButton(
                            onClick = onRotate90,
                            modifier = Modifier
                                .weight(1.1f)
                                .height(48.dp)
                                .testTag("editor_rotate_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.RotateRight,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("${state.editParams.rotationDegrees}°")
                        }

                        OutlinedButton(
                            onClick = onResetEdits,
                            enabled = state.editParams.isModified,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("editor_reset_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.action_reset_edits))
                        }
                    }

                // Scale Slider (Accessible alternative to pinch gesture)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.label_zoom),
                            style = MaterialTheme.typography.labelLarge
                        )
                        Text(
                            text = String.format(Locale.getDefault(), "%.2fx", state.editParams.scale),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = state.editParams.scale,
                        onValueChange = onUpdateScale,
                        valueRange = 1f..3.5f,
                        modifier = Modifier.testTag("editor_zoom_slider")
                    )
                }

                // Crop Framing Aspect Chips
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.label_aspect_mode),
                        style = MaterialTheme.typography.labelLarge
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(end = 8.dp)
                    ) {
                        items(CropAspectMode.entries) { mode ->
                            FilterChip(
                                selected = state.editParams.cropAspectMode == mode,
                                onClick = { onSelectAspectMode(mode) },
                                label = { Text(mode.displayName) },
                                leadingIcon = if (state.editParams.cropAspectMode == mode) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                modifier = Modifier.testTag("aspect_chip_${mode.name.lowercase()}")
                            )
                        }
                    }
                }

                // Wallpaper Title & Category Assignment
                OutlinedTextField(
                    value = state.title,
                    onValueChange = onUpdateTitle,
                    label = { Text(stringResource(R.string.label_title_input)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_title_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.label_category),
                            style = MaterialTheme.typography.labelLarge
                        )
                        TextButton(
                            onClick = onAutoDetectCategory,
                            modifier = Modifier.testTag("editor_auto_categorize_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Auto-Detect")
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        WallpaperCategory.assignableCategories.forEach { category ->
                            FilterChip(
                                selected = state.category == category,
                                onClick = { onSelectCategory(category) },
                                label = { Text(category.displayName) },
                                modifier = Modifier.testTag("editor_category_${category.name.lowercase()}")
                            )
                        }
                    }
                }
                }

                state.entity?.let { entity ->
                    Text(
                        text = "Source: ${entity.originalWidth} × ${entity.originalHeight} px • Target: $targetWidth × $targetHeight px",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(12.dp))
            }

            if (state.isDecoding || state.isApplying) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 8.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                            Text(
                                text = state.loadingStatusText ?: stringResource(R.string.loading_rendering),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
            }
        }
    }

    if (showApplySheet) {
        ModalBottomSheet(
            onDismissRequest = { showApplySheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.apply_sheet_title),
                    style = MaterialTheme.typography.headlineSmall
                )

                ApplyTargetOption(
                    title = stringResource(R.string.apply_home_title),
                    subtitle = stringResource(R.string.apply_home_sub),
                    icon = Icons.Filled.Home,
                    onClick = {
                        showApplySheet = false
                        onApplyWallpaper(WallpaperTarget.HOME)
                    },
                    modifier = Modifier.testTag("apply_target_home")
                )

                ApplyTargetOption(
                    title = stringResource(R.string.apply_lock_title),
                    subtitle = stringResource(R.string.apply_lock_sub),
                    icon = Icons.Filled.Lock,
                    onClick = {
                        showApplySheet = false
                        onApplyWallpaper(WallpaperTarget.LOCK)
                    },
                    modifier = Modifier.testTag("apply_target_lock")
                )

                ApplyTargetOption(
                    title = stringResource(R.string.apply_both_title),
                    subtitle = stringResource(R.string.apply_both_sub),
                    icon = Icons.Filled.Smartphone,
                    onClick = {
                        showApplySheet = false
                        onApplyWallpaper(WallpaperTarget.BOTH)
                    },
                    modifier = Modifier.testTag("apply_target_both")
                )
            }
        }
    }
}

@Composable
private fun DevicePreviewFrame(
    sourceBitmap: Bitmap?,
    editedBitmap: Bitmap?,
    previewMode: PreviewMode,
    compareSplitFraction: Float,
    screenAspect: Float,
    onTransformGesture: (Float, Float, Float) -> Unit,
    onDragCompareSplit: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val previewCd = stringResource(R.string.cd_wallpaper_preview)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(28.dp))
            .background(Color(0xFF0E1017))
            .border(
                width = 3.dp,
                color = MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(28.dp)
            )
            .semantics { contentDescription = previewCd }
            .pointerInput(previewMode) {
                if (previewMode != PreviewMode.COMPARE) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val normX = pan.x / size.width.coerceAtLeast(1)
                        val normY = pan.y / size.height.coerceAtLeast(1)
                        onTransformGesture(zoom, normX, normY)
                    }
                } else {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val fraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
                        onDragCompareSplit(fraction)
                    }
                }
            }
    ) {
        if (previewMode == PreviewMode.COMPARE) {
            // Base layer: Edited result
            if (editedBitmap != null && !editedBitmap.isRecycled) {
                Image(
                    bitmap = editedBitmap.asImageBitmap(),
                    contentDescription = stringResource(R.string.compare_after_label),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Left clipped layer: Original unedited image
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val fullFrameWidth = maxWidth
                val totalWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val splitWidth = fullFrameWidth * compareSplitFraction
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .width(splitWidth)
                        .fillMaxHeight()
                        .clipToBounds()
                        .background(Color(0xFF0B0D12))
                ) {
                    if (sourceBitmap != null && !sourceBitmap.isRecycled) {
                        Image(
                            bitmap = sourceBitmap.asImageBitmap(),
                            contentDescription = stringResource(R.string.compare_before_label),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .requiredWidth(fullFrameWidth)
                                .fillMaxHeight()
                        )
                    }
                }

                // Divider line & handle
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset((totalWidthPx * compareSplitFraction).roundToInt() - 2, 0)
                        }
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(Color.White)
                )

                // Labels
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.compare_before_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.compare_after_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        } else {
            val displayBitmap = editedBitmap ?: sourceBitmap
            if (displayBitmap != null && !displayBitmap.isRecycled) {
                Image(
                    bitmap = displayBitmap.asImageBitmap(),
                    contentDescription = previewCd,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (previewMode == PreviewMode.HOME) {
                HomeScreenOverlay()
            } else {
                LockScreenOverlay()
            }
        }
    }
}

@Composable
private fun HomeScreenOverlay() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 14.dp)
    ) {
        // Status bar dots + punch hole
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "9:41",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White
            )
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.85f))
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .size(width = 12.dp, height = 6.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.85f))
                )
            }
        }

        // Minimal weather/date widget silhouette
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = 28.dp)
        ) {
            Text(
                text = "Fri, Nov 27",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )
            Text(
                text = "22° • Clear",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.85f)
            )
        }

        // Translucent app icon dock at bottom
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            repeat(4) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color.White.copy(alpha = 0.28f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(9.dp))
                )
            }
        }
    }
}

@Composable
private fun LockScreenOverlay() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 18.dp)
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "09:41",
                style = MaterialTheme.typography.displaySmall,
                color = Color.White
            )
            Text(
                text = "Friday, November 27",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.9f)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.4f))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
            )
            Box(
                modifier = Modifier
                    .width(64.dp)
                    .height(4.dp)
                    .align(Alignment.CenterVertically)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.8f))
            )
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.4f))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
            )
        }
    }
}

@Composable
private fun ApplyTargetOption(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
