package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.CropAspectMode
import com.example.data.local.ImageEditParams
import com.example.data.local.NormalizedCropRect
import com.example.data.local.WallpaperCategory
import com.example.data.local.WallpaperEntity
import com.example.data.local.WallpaperTarget
import com.example.data.repository.LocalStorageStats
import com.example.data.repository.WallpaperRepository
import com.example.domain.AndroidWallpaperApplier
import com.example.domain.ApplyFailureReason
import com.example.domain.ImageProcessor
import com.example.domain.WallpaperApplier
import com.example.domain.WallpaperApplyResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class PreviewMode {
    HOME,
    LOCK,
    COMPARE
}

data class LibraryUiState(
    val items: List<WallpaperEntity> = emptyList(),
    val totalCount: Int = 0,
    val searchQuery: String = "",
    val selectedCategory: WallpaperCategory = WallpaperCategory.ALL,
    val favoritesOnly: Boolean = false
)

data class EditorUiState(
    val entity: WallpaperEntity? = null,
    val sourceBitmap: Bitmap? = null,
    val editedPreviewBitmap: Bitmap? = null,
    val title: String = "",
    val category: WallpaperCategory = WallpaperCategory.CUSTOM,
    val isFavorite: Boolean = false,
    val editParams: ImageEditParams = ImageEditParams(),
    val previewMode: PreviewMode = PreviewMode.HOME,
    val compareSplitFraction: Float = 0.5f,
    val isCropMode: Boolean = false,
    val isDecoding: Boolean = false,
    val isRendering: Boolean = false,
    val isApplying: Boolean = false,
    val loadingStatusText: String? = null,
    val errorMessage: String? = null
)

sealed interface UiEvent {
    data class ShowMessage(val message: String, val isError: Boolean = false) : UiEvent
    data object OpenEditor : UiEvent
}

class WallpaperViewModel(
    application: Application,
    private val repository: WallpaperRepository,
    private val wallpaperApplier: WallpaperApplier
) : AndroidViewModel(application) {

    constructor(application: Application) : this(
        application = application,
        repository = WallpaperRepository(
            context = application,
            dao = AppDatabase.getInstance(application).wallpaperDao()
        ),
        wallpaperApplier = AndroidWallpaperApplier(application)
    )

    private val _targetWidth = MutableStateFlow(1080)
    val targetWidth: StateFlow<Int> = _targetWidth.asStateFlow()

    private val _targetHeight = MutableStateFlow(2400)
    val targetHeight: StateFlow<Int> = _targetHeight.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    private val _selectedCategory = MutableStateFlow(WallpaperCategory.ALL)
    private val _favoritesOnly = MutableStateFlow(false)

    val libraryState: StateFlow<LibraryUiState> = combine(
        repository.allWallpapers,
        _searchQuery,
        _selectedCategory,
        _favoritesOnly
    ) { allItems, query, category, favOnly ->
        val trimmed = query.trim()
        val filtered = allItems.filter { item ->
            val matchesFav = !favOnly || item.isFavorite
            val matchesCategory = category == WallpaperCategory.ALL ||
                item.category.equals(category.name, ignoreCase = true)
            val matchesQuery = trimmed.isEmpty() ||
                item.title.contains(trimmed, ignoreCase = true) ||
                WallpaperCategory.fromStorage(item.category).displayName.contains(trimmed, ignoreCase = true)
            matchesFav && matchesCategory && matchesQuery
        }
        LibraryUiState(
            items = filtered,
            totalCount = allItems.size,
            searchQuery = query,
            selectedCategory = category,
            favoritesOnly = favOnly
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState()
    )

    val recentWallpapers: StateFlow<List<WallpaperEntity>> = repository.allWallpapers
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _editorState = MutableStateFlow(EditorUiState())
    val editorState: StateFlow<EditorUiState> = _editorState.asStateFlow()

    private val _storageStats = MutableStateFlow(LocalStorageStats(0L, 0, 0))
    val storageStats: StateFlow<LocalStorageStats> = _storageStats.asStateFlow()

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>()
    val events = _events.asSharedFlow()

    private var previewRenderJob: Job? = null

    fun setTargetDisplaySize(widthPx: Int, heightPx: Int) {
        if (widthPx > 0 && heightPx > 0) {
            _targetWidth.value = widthPx
            _targetHeight.value = heightPx
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectCategoryFilter(category: WallpaperCategory) {
        _selectedCategory.value = category
    }

    fun toggleFavoritesOnly() {
        _favoritesOnly.value = !_favoritesOnly.value
    }

    fun importFromUri(uri: Uri, sourceType: String) {
        viewModelScope.launch {
            _isImporting.value = true
            val stamp = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date())
            val prefix = if (sourceType == "CAMERA") "Camera" else "Gallery"
            val imported = repository.importFromUri(
                uri = uri,
                sourceType = sourceType,
                targetWidth = _targetWidth.value,
                targetHeight = _targetHeight.value,
                defaultTitle = "$prefix • $stamp"
            )
            _isImporting.value = false
            if (imported == null) {
                _events.emit(
                    UiEvent.ShowMessage(
                        getApplication<Application>().getString(R.string.error_load_image),
                        isError = true
                    )
                )
            } else {
                openWallpaperInEditor(imported)
                val catName = WallpaperCategory.fromStorage(imported.category).displayName
                _events.emit(UiEvent.ShowMessage("Auto-categorized as $catName"))
            }
        }
    }

    fun openWallpaperInEditor(entity: WallpaperEntity) {
        viewModelScope.launch {
            val prevSource = _editorState.value.sourceBitmap
            val prevEdited = _editorState.value.editedPreviewBitmap

            _editorState.value = EditorUiState(
                entity = entity,
                title = entity.title,
                category = WallpaperCategory.fromStorage(entity.category),
                isFavorite = entity.isFavorite,
                editParams = entity.toEditParams(),
                isDecoding = true,
                loadingStatusText = getApplication<Application>().getString(R.string.loading_decoding)
            )
            _events.emit(UiEvent.OpenEditor)

            val previewMaxW = _targetWidth.value.coerceAtMost(1080)
            val previewMaxH = _targetHeight.value.coerceAtMost(2400)
            val decoded = ImageProcessor.decodeSampledBitmapFromFile(
                filePath = entity.filePath,
                reqWidth = previewMaxW,
                reqHeight = previewMaxH
            )

            if (prevSource != null && !prevSource.isRecycled) prevSource.recycle()
            if (prevEdited != null && !prevEdited.isRecycled) prevEdited.recycle()

            if (decoded == null) {
                _editorState.update {
                    it.copy(
                        isDecoding = false,
                        loadingStatusText = null,
                        errorMessage = getApplication<Application>().getString(R.string.error_load_image)
                    )
                }
                return@launch
            }

            _editorState.update {
                it.copy(
                    sourceBitmap = decoded.bitmap,
                    isDecoding = false,
                    loadingStatusText = null,
                    errorMessage = null
                )
            }
            schedulePreviewRender(immediate = true)
        }
    }

    fun updateEditorTitle(title: String) {
        _editorState.update { it.copy(title = title) }
    }

    fun autoDetectEditorCategory() {
        val currentEntity = _editorState.value.entity ?: return
        viewModelScope.launch {
            val detected = repository.autoDetectCategory(currentEntity) ?: return@launch
            _editorState.update { state ->
                state.copy(
                    category = detected.category,
                    entity = state.entity?.copy(category = detected.category.name)
                )
            }
            val labelHint = detected.detectedLabel?.let { " ($it)" } ?: ""
            _events.emit(UiEvent.ShowMessage("Auto-categorized as ${detected.category.displayName}$labelHint"))
        }
    }

    fun updateEditorCategory(category: WallpaperCategory) {
        val currentEntity = _editorState.value.entity
        _editorState.update { state ->
            state.copy(
                category = category,
                entity = state.entity?.copy(category = category.name)
            )
        }
        if (currentEntity != null) {
            viewModelScope.launch {
                repository.updateDetails(currentEntity.id, _editorState.value.title, category)
            }
        }
    }

    fun toggleEditorFavorite() {
        val nextFav = !_editorState.value.isFavorite
        val currentEntity = _editorState.value.entity
        _editorState.update { state ->
            state.copy(
                isFavorite = nextFav,
                entity = state.entity?.copy(isFavorite = nextFav)
            )
        }
        if (currentEntity != null) {
            viewModelScope.launch {
                repository.setFavorite(currentEntity.id, nextFav)
            }
        }
    }

    fun setPreviewMode(mode: PreviewMode) {
        _editorState.update { it.copy(previewMode = mode) }
    }

    fun setCompareSplit(fraction: Float) {
        _editorState.update { it.copy(compareSplitFraction = fraction.coerceIn(0.05f, 0.95f)) }
    }

    fun rotate90Clockwise() {
        _editorState.update { state ->
            val nextRot = (state.editParams.rotationDegrees + 90) % 360
            state.copy(editParams = state.editParams.copy(rotationDegrees = nextRot))
        }
        schedulePreviewRender(immediate = true)
    }

    fun openCropMode() {
        _editorState.update { it.copy(isCropMode = true) }
    }

    fun closeCropMode() {
        _editorState.update { it.copy(isCropMode = false) }
    }

    fun applyCrop(cropRect: NormalizedCropRect, aspectMode: CropAspectMode) {
        _editorState.update { state ->
            state.copy(
                isCropMode = false,
                editParams = state.editParams.copy(
                    cropRect = cropRect.clamped(),
                    cropAspectMode = aspectMode,
                    offsetXFraction = 0f,
                    offsetYFraction = 0f
                )
            )
        }
        schedulePreviewRender(immediate = true)
    }

    fun updateCropAspectMode(mode: CropAspectMode) {
        _editorState.update { state ->
            state.copy(editParams = state.editParams.copy(cropAspectMode = mode))
        }
        schedulePreviewRender(immediate = true)
    }

    fun updateScale(scale: Float) {
        _editorState.update { state ->
            state.copy(
                editParams = state.editParams.copy(scale = scale.coerceIn(1f, 3.5f))
            )
        }
        schedulePreviewRender(immediate = false)
    }

    fun updatePan(deltaXFraction: Float, deltaYFraction: Float) {
        _editorState.update { state ->
            val nextX = (state.editParams.offsetXFraction + deltaXFraction).coerceIn(-1f, 1f)
            val nextY = (state.editParams.offsetYFraction + deltaYFraction).coerceIn(-1f, 1f)
            state.copy(
                editParams = state.editParams.copy(
                    offsetXFraction = nextX,
                    offsetYFraction = nextY
                )
            )
        }
        schedulePreviewRender(immediate = false)
    }

    fun updateTransformGesture(zoomFactor: Float, panDeltaX: Float, panDeltaY: Float) {
        _editorState.update { state ->
            val nextScale = (state.editParams.scale * zoomFactor).coerceIn(1f, 3.5f)
            val nextX = (state.editParams.offsetXFraction + panDeltaX).coerceIn(-1f, 1f)
            val nextY = (state.editParams.offsetYFraction + panDeltaY).coerceIn(-1f, 1f)
            state.copy(
                editParams = state.editParams.copy(
                    scale = nextScale,
                    offsetXFraction = nextX,
                    offsetYFraction = nextY
                )
            )
        }
        schedulePreviewRender(immediate = false)
    }

    fun resetEdits() {
        _editorState.update { state ->
            state.copy(editParams = ImageEditParams())
        }
        schedulePreviewRender(immediate = true)
    }

    fun dismissEditorError() {
        _editorState.update { it.copy(errorMessage = null) }
    }

    private fun schedulePreviewRender(immediate: Boolean) {
        previewRenderJob?.cancel()
        previewRenderJob = viewModelScope.launch {
            if (!immediate) delay(45L)
            val snapshot = _editorState.value
            val source = snapshot.sourceBitmap ?: return@launch
            if (source.isRecycled) return@launch

            _editorState.update { it.copy(isRendering = true) }
            val previewW = (_targetWidth.value / 2).coerceIn(480, 720)
            val previewH = (_targetHeight.value / 2).coerceIn(800, 1600)
            val rendered = ImageProcessor.renderEditedWallpaper(
                source = source,
                editParams = snapshot.editParams,
                targetWidth = previewW,
                targetHeight = previewH
            )
            val oldPreview = _editorState.value.editedPreviewBitmap
            _editorState.update {
                it.copy(
                    editedPreviewBitmap = rendered,
                    isRendering = false
                )
            }
            if (oldPreview != null && oldPreview !== rendered && !oldPreview.isRecycled) {
                oldPreview.recycle()
            }
        }
    }

    fun saveCurrentToLibrary() {
        viewModelScope.launch {
            val state = _editorState.value
            val entity = state.entity ?: return@launch
            val saved = repository.saveEditedState(
                entity = entity,
                title = state.title,
                category = state.category,
                isFavorite = state.isFavorite,
                editParams = state.editParams,
                renderedPreview = state.editedPreviewBitmap
            )
            _editorState.update { it.copy(entity = saved, title = saved.title) }
            _events.emit(
                UiEvent.ShowMessage(getApplication<Application>().getString(R.string.msg_saved_to_library))
            )
        }
    }

    fun applyCurrentWallpaper(target: WallpaperTarget) {
        viewModelScope.launch {
            val state = _editorState.value
            val entity = state.entity ?: return@launch

            if (target == WallpaperTarget.LOCK && !wallpaperApplier.isLockScreenSupported()) {
                _editorState.update {
                    it.copy(
                        errorMessage = getApplication<Application>().getString(R.string.error_lock_screen_unsupported)
                    )
                }
                return@launch
            }

            _editorState.update {
                it.copy(
                    isApplying = true,
                    loadingStatusText = getApplication<Application>().getString(R.string.loading_applying),
                    errorMessage = null
                )
            }

            val fullW = _targetWidth.value
            val fullH = _targetHeight.value
            val fullDecoded = ImageProcessor.decodeSampledBitmapFromFile(
                filePath = entity.filePath,
                reqWidth = fullW,
                reqHeight = fullH
            )

            if (fullDecoded == null) {
                _editorState.update {
                    it.copy(
                        isApplying = false,
                        loadingStatusText = null,
                        errorMessage = getApplication<Application>().getString(R.string.error_load_image)
                    )
                }
                return@launch
            }

            val finalBitmap = ImageProcessor.renderEditedWallpaper(
                source = fullDecoded.bitmap,
                editParams = state.editParams,
                targetWidth = fullW,
                targetHeight = fullH
            )
            if (!fullDecoded.bitmap.isRecycled) {
                fullDecoded.bitmap.recycle()
            }

            val applyResult = wallpaperApplier.applyWallpaper(finalBitmap, target)
            if (!finalBitmap.isRecycled) {
                finalBitmap.recycle()
            }

            when (applyResult) {
                is WallpaperApplyResult.Success -> {
                    val saved = repository.saveEditedState(
                        entity = entity,
                        title = state.title,
                        category = state.category,
                        isFavorite = state.isFavorite,
                        editParams = state.editParams,
                        renderedPreview = state.editedPreviewBitmap,
                        appliedTarget = target
                    )
                    _editorState.update {
                        it.copy(
                            entity = saved,
                            isApplying = false,
                            loadingStatusText = null
                        )
                    }
                    val msgRes = when (target) {
                        WallpaperTarget.HOME -> R.string.msg_wallpaper_applied_home
                        WallpaperTarget.LOCK -> R.string.msg_wallpaper_applied_lock
                        WallpaperTarget.BOTH -> R.string.msg_wallpaper_applied_both
                    }
                    _events.emit(UiEvent.ShowMessage(getApplication<Application>().getString(msgRes)))
                }
                is WallpaperApplyResult.Failure -> {
                    val errRes = when (applyResult.reason) {
                        ApplyFailureReason.LOCK_SCREEN_UNSUPPORTED -> R.string.error_lock_screen_unsupported
                        else -> R.string.error_apply_wallpaper
                    }
                    _editorState.update {
                        it.copy(
                            isApplying = false,
                            loadingStatusText = null,
                            errorMessage = getApplication<Application>().getString(errRes)
                        )
                    }
                }
            }
        }
    }

    fun toggleFavorite(entity: WallpaperEntity) {
        viewModelScope.launch {
            repository.setFavorite(entity.id, !entity.isFavorite)
            if (_editorState.value.entity?.id == entity.id) {
                _editorState.update { it.copy(isFavorite = !entity.isFavorite) }
            }
        }
    }

    fun updateWallpaperDetails(id: Long, title: String, category: WallpaperCategory) {
        viewModelScope.launch {
            repository.updateDetails(id, title, category)
            if (_editorState.value.entity?.id == id) {
                _editorState.update {
                    it.copy(
                        title = title,
                        category = category,
                        entity = it.entity?.copy(title = title, category = category.name)
                    )
                }
            }
            _events.emit(UiEvent.ShowMessage("Updated category to ${category.displayName}."))
        }
    }

    fun deleteWallpaper(entity: WallpaperEntity) {
        viewModelScope.launch {
            repository.deleteWallpaper(entity)
            refreshStorageStats()
        }
    }

    fun refreshStorageStats() {
        viewModelScope.launch {
            _storageStats.value = repository.getLocalStorageStats()
        }
    }

    fun clearNonFavorites() {
        viewModelScope.launch {
            repository.clearNonFavorites()
            refreshStorageStats()
            _events.emit(UiEvent.ShowMessage("Cleared non-favorite history."))
        }
    }

    fun deleteAllLocalData() {
        viewModelScope.launch {
            repository.deleteAllData()
            refreshStorageStats()
            _events.emit(UiEvent.ShowMessage("All local wallpapers deleted."))
        }
    }

    override fun onCleared() {
        super.onCleared()
        _editorState.value.sourceBitmap?.let { if (!it.isRecycled) it.recycle() }
        _editorState.value.editedPreviewBitmap?.let { if (!it.isRecycled) it.recycle() }
    }

    companion object {
        fun provideFactory(
            application: Application,
            repository: WallpaperRepository,
            wallpaperApplier: WallpaperApplier
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                return WallpaperViewModel(application, repository, wallpaperApplier) as T
            }
        }
    }
}
