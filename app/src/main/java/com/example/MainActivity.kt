package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.CameraPermissionDeniedDialog
import com.example.ui.components.CameraPermissionRationaleDialog
import com.example.ui.components.PrivacyAndStorageSheet
import com.example.ui.components.StudioAmbientBackground
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.WallCraftTheme
import com.example.ui.viewmodel.UiEvent
import com.example.ui.viewmodel.WallpaperViewModel
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

const val ROUTE_STUDIO = "studio"
const val ROUTE_LIBRARY = "library"
const val ROUTE_EDITOR = "editor"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val (displayW, displayH) = readRealScreenResolution(this)

        setContent {
            var isDarkStudio by remember { mutableStateOf(false) }
            androidx.compose.runtime.DisposableEffect(isDarkStudio) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDarkStudio) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDarkStudio) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    }
                )
                onDispose {}
            }
            WallCraftTheme(darkTheme = isDarkStudio) {
                WallCraftApp(
                    initialTargetWidth = displayW,
                    initialTargetHeight = displayH,
                    isDarkStudio = isDarkStudio,
                    onToggleTheme = { isDarkStudio = !isDarkStudio }
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun readRealScreenResolution(context: Context): Pair<Int, Int> {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width().coerceAtLeast(720) to bounds.height().coerceAtLeast(1280)
        } else {
            val metrics = DisplayMetrics()
            wm.defaultDisplay.getRealMetrics(metrics)
            metrics.widthPixels.coerceAtLeast(720) to metrics.heightPixels.coerceAtLeast(1280)
        }
    }
}

@Composable
fun WallCraftApp(
    initialTargetWidth: Int = 1080,
    initialTargetHeight: Int = 2400,
    isDarkStudio: Boolean = false,
    onToggleTheme: () -> Unit = {},
    viewModel: WallpaperViewModel = viewModel()
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val recentWallpapers by viewModel.recentWallpapers.collectAsStateWithLifecycle()
    val libraryState by viewModel.libraryState.collectAsStateWithLifecycle()
    val editorState by viewModel.editorState.collectAsStateWithLifecycle()
    val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()
    val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()
    val targetWidth by viewModel.targetWidth.collectAsStateWithLifecycle()
    val targetHeight by viewModel.targetHeight.collectAsStateWithLifecycle()

    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var showCameraRationale by remember { mutableStateOf(false) }
    var showCameraDenied by remember { mutableStateOf(false) }
    var showPrivacySheet by remember { mutableStateOf(false) }

    LaunchedEffect(initialTargetWidth, initialTargetHeight) {
        viewModel.setTargetDisplaySize(initialTargetWidth, initialTargetHeight)
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.ShowMessage -> {
                    snackbarHostState.showSnackbar(event.message)
                }
                UiEvent.OpenEditor -> {
                    if (navController.currentDestination?.route != ROUTE_EDITOR) {
                        navController.navigate(ROUTE_EDITOR)
                    }
                }
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.importFromUri(uri = uri, sourceType = "PICKER")
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            viewModel.importFromUri(uri = uri, sourceType = "CAMERA")
        }
    }

    fun launchCameraCapture() {
        try {
            val capturesDir = File(context.cacheDir, "captures").apply { mkdirs() }
            val photoFile = File(capturesDir, "cap_${UUID.randomUUID()}.jpg")
            val photoUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                photoFile
            )
            pendingCameraUri = photoUri
            takePictureLauncher.launch(photoUri)
        } catch (_: Exception) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.error_no_camera))
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            showCameraDenied = true
        }
    }

    fun startPhotoPicker() {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    fun requestCameraFlow() {
        val hasCamera = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
        if (!hasCamera) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.error_no_camera))
            }
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchCameraCapture()
        } else {
            showCameraRationale = true
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_STUDIO
    val isTopLevelRoute = currentRoute == ROUTE_STUDIO || currentRoute == ROUTE_LIBRARY

    val focusShift = when (currentRoute) {
        ROUTE_LIBRARY -> 0.5f
        ROUTE_EDITOR -> -0.5f
        else -> 0f
    }

    StudioAmbientBackground(focusShift = focusShift) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onBackground,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                contentWindowInsets = if (isTopLevelRoute) WindowInsets.safeDrawing else WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (isTopLevelRoute && !useNavigationRail) {
                        NavigationBar(
                            windowInsets = WindowInsets.navigationBars,
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                        ) {
                        NavigationBarItem(
                            selected = currentRoute == ROUTE_STUDIO,
                            onClick = {
                                navController.navigate(ROUTE_STUDIO) {
                                    popUpTo(ROUTE_STUDIO) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == ROUTE_STUDIO) {
                                        Icons.Filled.AutoAwesome
                                    } else {
                                        Icons.Outlined.AutoAwesome
                                    },
                                    contentDescription = null
                                )
                            },
                            label = { Text(stringResource(R.string.nav_studio)) },
                            modifier = Modifier.testTag("nav_tab_studio")
                        )
                        NavigationBarItem(
                            selected = currentRoute == ROUTE_LIBRARY,
                            onClick = {
                                navController.navigate(ROUTE_LIBRARY) {
                                    popUpTo(ROUTE_STUDIO) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == ROUTE_LIBRARY) {
                                        Icons.Filled.Collections
                                    } else {
                                        Icons.Outlined.Collections
                                    },
                                    contentDescription = null
                                )
                            },
                            label = { Text(stringResource(R.string.nav_library)) },
                            modifier = Modifier.testTag("nav_tab_library")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isTopLevelRoute && useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                    ) {
                        NavigationRailItem(
                            selected = currentRoute == ROUTE_STUDIO,
                            onClick = {
                                navController.navigate(ROUTE_STUDIO) {
                                    popUpTo(ROUTE_STUDIO) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == ROUTE_STUDIO) {
                                        Icons.Filled.AutoAwesome
                                    } else {
                                        Icons.Outlined.AutoAwesome
                                    },
                                    contentDescription = null
                                )
                            },
                            label = { Text(stringResource(R.string.nav_studio)) },
                            modifier = Modifier.testTag("nav_rail_studio")
                        )
                        NavigationRailItem(
                            selected = currentRoute == ROUTE_LIBRARY,
                            onClick = {
                                navController.navigate(ROUTE_LIBRARY) {
                                    popUpTo(ROUTE_STUDIO) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == ROUTE_LIBRARY) {
                                        Icons.Filled.Collections
                                    } else {
                                        Icons.Outlined.Collections
                                    },
                                    contentDescription = null
                                )
                            },
                            label = { Text(stringResource(R.string.nav_library)) },
                            modifier = Modifier.testTag("nav_rail_library")
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_STUDIO
                    ) {
                        composable(ROUTE_STUDIO) {
                            StudioScreen(
                                recentWallpapers = recentWallpapers,
                                targetWidth = targetWidth,
                                targetHeight = targetHeight,
                                isImporting = isImporting,
                                onPickPhotoClick = ::startPhotoPicker,
                                onTakePhotoClick = ::requestCameraFlow,
                                onOpenWallpaper = viewModel::openWallpaperInEditor,
                                onViewAllLibrary = {
                                    navController.navigate(ROUTE_LIBRARY) {
                                        popUpTo(ROUTE_STUDIO) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                onOpenPrivacySheet = {
                                    viewModel.refreshStorageStats()
                                    showPrivacySheet = true
                                },
                                isDarkStudio = isDarkStudio,
                                onToggleTheme = onToggleTheme
                            )
                        }

                        composable(ROUTE_LIBRARY) {
                            LibraryScreen(
                                state = libraryState,
                                onSearchQueryChange = viewModel::updateSearchQuery,
                                onSelectCategory = viewModel::selectCategoryFilter,
                                onToggleFavoritesOnly = viewModel::toggleFavoritesOnly,
                                onOpenWallpaper = viewModel::openWallpaperInEditor,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onUpdateDetails = viewModel::updateWallpaperDetails,
                                onDeleteWallpaper = viewModel::deleteWallpaper,
                                onOpenPrivacySheet = {
                                    viewModel.refreshStorageStats()
                                    showPrivacySheet = true
                                },
                                isDarkStudio = isDarkStudio,
                                onToggleTheme = onToggleTheme
                            )
                        }

                        composable(ROUTE_EDITOR) {
                            EditorScreen(
                                state = editorState,
                                targetWidth = targetWidth,
                                targetHeight = targetHeight,
                                onBack = { navController.popBackStack() },
                                onSetPreviewMode = viewModel::setPreviewMode,
                                onSetCompareSplit = viewModel::setCompareSplit,
                                onRotate90 = viewModel::rotate90Clockwise,
                                onOpenCropMode = viewModel::openCropMode,
                                onApplyCrop = viewModel::applyCrop,
                                onCancelCrop = viewModel::closeCropMode,
                                onSelectAspectMode = viewModel::updateCropAspectMode,
                                onUpdateScale = viewModel::updateScale,
                                onTransformGesture = viewModel::updateTransformGesture,
                                onResetEdits = viewModel::resetEdits,
                                onUpdateTitle = viewModel::updateEditorTitle,
                                onSelectCategory = viewModel::updateEditorCategory,
                                onAutoDetectCategory = viewModel::autoDetectEditorCategory,
                                onToggleFavorite = viewModel::toggleEditorFavorite,
                                onSaveToLibrary = viewModel::saveCurrentToLibrary,
                                onApplyWallpaper = viewModel::applyCurrentWallpaper,
                                onDismissError = viewModel::dismissEditorError
                            )
                        }
                    }
                }
            }
        }
        }
    }

    if (showCameraRationale) {
        CameraPermissionRationaleDialog(
            onConfirm = {
                showCameraRationale = false
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            },
            onUsePhotoPicker = {
                showCameraRationale = false
                startPhotoPicker()
            },
            onDismiss = { showCameraRationale = false }
        )
    }

    if (showCameraDenied) {
        CameraPermissionDeniedDialog(
            onOpenSettings = {
                showCameraDenied = false
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
                context.startActivity(intent)
            },
            onUsePhotoPicker = {
                showCameraDenied = false
                startPhotoPicker()
            },
            onDismiss = { showCameraDenied = false }
        )
    }

    if (showPrivacySheet) {
        PrivacyAndStorageSheet(
            stats = storageStats,
            onClearNonFavorites = {
                viewModel.clearNonFavorites()
            },
            onDeleteAll = {
                viewModel.deleteAllLocalData()
                showPrivacySheet = false
            },
            onDismiss = { showPrivacySheet = false }
        )
    }
}
