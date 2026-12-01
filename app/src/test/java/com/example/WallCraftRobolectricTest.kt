package com.example

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CropAspectMode
import com.example.data.local.ImageEditParams
import com.example.data.local.NormalizedCropRect
import com.example.data.local.WallpaperCategory
import com.example.data.local.WallpaperEntity
import com.example.data.local.WallpaperTarget
import com.example.data.repository.WallpaperRepository
import com.example.domain.ImageProcessor
import com.example.ui.theme.WallCraftTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WallCraftRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var repository: WallpaperRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext<Application>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = WallpaperRepository(context, database.wallpaperDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `image processor handles portrait HD resolution 1080x1920 to 1080x2400`() = runTest {
        val tempFile = File(context.cacheDir, "test_hd_1080x1920.jpg")
        val srcBitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(30, 90, 160))
        }
        val saved = ImageProcessor.saveBitmapAsJpeg(srcBitmap, tempFile, quality = 90)
        srcBitmap.recycle()
        assertTrue(saved)

        val decoded = ImageProcessor.decodeSampledBitmapFromFile(
            filePath = tempFile.absolutePath,
            reqWidth = 1080,
            reqHeight = 2400
        )
        assertNotNull(decoded)
        assertEquals(1080, decoded!!.originalWidth)
        assertEquals(1920, decoded.originalHeight)

        val rendered = ImageProcessor.renderEditedWallpaper(
            source = decoded.bitmap,
            editParams = ImageEditParams(
                rotationDegrees = 90,
                scale = 1.4f,
                offsetXFraction = 0.25f,
                offsetYFraction = -0.25f,
                cropAspectMode = CropAspectMode.FILL_SCREEN
            ),
            targetWidth = 1080,
            targetHeight = 2400
        )
        assertEquals(1080, rendered.width)
        assertEquals(2400, rendered.height)

        decoded.bitmap.recycle()
        rendered.recycle()
        tempFile.delete()
    }

    @Test
    fun `image processor slices NormalizedCropRect accurately`() = runTest {
        val splitBitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        for (y in 0 until 100) {
            for (x in 0 until 100) {
                splitBitmap.setPixel(x, y, if (x < 50) Color.RED else Color.BLUE)
            }
        }

        val region = ImageProcessor.cropBitmapRegion(
            source = splitBitmap,
            cropRect = NormalizedCropRect(left = 0.6f, top = 0.1f, right = 0.9f, bottom = 0.9f)
        )
        assertEquals(30, region.width)
        assertEquals(80, region.height)
        assertEquals(Color.BLUE, region.getPixel(15, 40))

        val rendered = ImageProcessor.renderEditedWallpaper(
            source = splitBitmap,
            editParams = ImageEditParams(
                cropAspectMode = CropAspectMode.FREE,
                cropRect = NormalizedCropRect(left = 0.6f, top = 0.1f, right = 0.9f, bottom = 0.9f)
            ),
            targetWidth = 600,
            targetHeight = 1200
        )
        assertEquals(600, rendered.width)
        assertEquals(1200, rendered.height)

        region.recycle()
        splitBitmap.recycle()
        rendered.recycle()
    }

    @Test
    fun `image processor downsamples ultra high resolution 4K 3840x2160 to 1440x3120 without OOM`() = runTest {
        val sampleForHuge = ImageProcessor.calculateInSampleSize(
            rawWidth = 6000,
            rawHeight = 4000,
            reqWidth = 1080,
            reqHeight = 2400
        )
        assertTrue("Expected inSampleSize >= 2 for 24MP image, got $sampleForHuge", sampleForHuge >= 2)

        val tempFile = File(context.cacheDir, "test_4k_3840x2160.jpg")
        val srcBitmap = Bitmap.createBitmap(3840, 2160, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(210, 120, 45))
        }
        val saved = ImageProcessor.saveBitmapAsJpeg(srcBitmap, tempFile, quality = 85)
        srcBitmap.recycle()
        assertTrue(saved)

        val decoded = ImageProcessor.decodeSampledBitmapFromFile(
            filePath = tempFile.absolutePath,
            reqWidth = 1440,
            reqHeight = 3120
        )
        assertNotNull(decoded)
        assertEquals(3840, decoded!!.originalWidth)
        assertEquals(2160, decoded.originalHeight)

        val rendered = ImageProcessor.renderEditedWallpaper(
            source = decoded.bitmap,
            editParams = ImageEditParams(
                rotationDegrees = 0,
                scale = 1.8f,
                cropAspectMode = CropAspectMode.SQUARE_1_1
            ),
            targetWidth = 1440,
            targetHeight = 3120
        )
        assertEquals(1440, rendered.width)
        assertEquals(3120, rendered.height)

        decoded.bitmap.recycle()
        rendered.recycle()
        tempFile.delete()
    }

    @Test
    fun `room repository persists favorites categories and supports deletion`() = runTest {
        val dao = database.wallpaperDao()
        val f1 = File(context.filesDir, "wallpapers/f1.jpg").apply {
            parentFile?.mkdirs()
            writeText("mock-image-1")
        }
        val f2 = File(context.filesDir, "wallpapers/f2.jpg").apply {
            parentFile?.mkdirs()
            writeText("mock-image-2")
        }

        val id1 = dao.insert(
            WallpaperEntity(
                title = "Alpine Sunset",
                filePath = f1.absolutePath,
                previewFilePath = f1.absolutePath,
                category = WallpaperCategory.NATURE.name,
                isFavorite = true,
                lastAppliedTarget = WallpaperTarget.HOME.name
            )
        )
        val id2 = dao.insert(
            WallpaperEntity(
                title = "Neon Grid",
                filePath = f2.absolutePath,
                previewFilePath = f2.absolutePath,
                category = WallpaperCategory.ABSTRACT.name,
                isFavorite = false
            )
        )

        val allBefore = repository.allWallpapers.first()
        assertEquals(2, allBefore.size)

        repository.updateDetails(id2, "Cyber Grid", WallpaperCategory.MINIMAL)
        val updated2 = repository.getById(id2)
        assertEquals("Cyber Grid", updated2?.title)
        assertEquals(WallpaperCategory.MINIMAL.name, updated2?.category)

        repository.clearNonFavorites()
        val remaining = repository.allWallpapers.first()
        assertEquals(1, remaining.size)
        assertEquals(id1, remaining.first().id)
        assertFalse(f2.exists())
        assertTrue(f1.exists())

        repository.deleteWallpaper(remaining.first())
        assertNull(repository.getById(id1))
        assertFalse(f1.exists())
    }

    @Test
    fun `studio and library UI render primary controls and privacy sheet`() {
        composeTestRule.setContent {
            WallCraftTheme {
                WallCraftApp(
                    initialTargetWidth = 1080,
                    initialTargetHeight = 2400
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("WallCraft").assertIsDisplayed()
        composeTestRule.onNodeWithTag("studio_theme_toggle").assertIsDisplayed()
        composeTestRule.onNodeWithTag("studio_pick_photo_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("studio_take_photo_card").assertIsDisplayed()

        composeTestRule.onNodeWithTag("studio_privacy_badge").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Privacy & Local Storage").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_tab_library").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Your Collection").assertIsDisplayed()
        composeTestRule.onNodeWithTag("library_theme_toggle").assertIsDisplayed()
        composeTestRule.onNodeWithTag("library_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("filter_favorites_chip").assertIsDisplayed()
    }

    @Test
    fun `image categorizer maps visual labels to Nature Architecture Portrait Abstract and Minimal`() = runTest {
        val mountainResult = com.example.domain.ImageCategorizer.classifyLabels(
            labels = listOf(
                com.example.domain.DetectedVisualLabel("Mountain", 0.92f),
                com.example.domain.DetectedVisualLabel("Sky", 0.85f)
            ),
            sourceType = "GALLERY"
        )
        assertEquals(WallpaperCategory.NATURE, mountainResult.category)
        assertEquals("Mountain", mountainResult.detectedLabel)

        val buildingResult = com.example.domain.ImageCategorizer.classifyLabels(
            labels = listOf(
                com.example.domain.DetectedVisualLabel("Building", 0.88f),
                com.example.domain.DetectedVisualLabel("Skyscraper", 0.80f)
            ),
            sourceType = "GALLERY"
        )
        assertEquals(WallpaperCategory.ARCHITECTURE, buildingResult.category)

        val portraitResult = com.example.domain.ImageCategorizer.classifyLabels(
            labels = listOf(
                com.example.domain.DetectedVisualLabel("Portrait", 0.87f),
                com.example.domain.DetectedVisualLabel("Face", 0.81f)
            ),
            sourceType = "CAMERA"
        )
        assertEquals(WallpaperCategory.PORTRAIT, portraitResult.category)

        val abstractResult = com.example.domain.ImageCategorizer.classifyLabels(
            labels = listOf(
                com.example.domain.DetectedVisualLabel("Pattern", 0.78f),
                com.example.domain.DetectedVisualLabel("Fractal", 0.74f)
            ),
            sourceType = "GALLERY"
        )
        assertEquals(WallpaperCategory.ABSTRACT, abstractResult.category)

        val solidMinimalBitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(220, 224, 230))
        }
        assertTrue(com.example.domain.ImageCategorizer.isVisuallyMinimal(solidMinimalBitmap))
        val minimalResult = com.example.domain.ImageCategorizer.categorizeBitmap(
            bitmap = solidMinimalBitmap,
            sourceType = "GALLERY"
        )
        assertEquals(WallpaperCategory.MINIMAL, minimalResult.category)
        solidMinimalBitmap.recycle()

        val unmatchedCameraResult = com.example.domain.ImageCategorizer.classifyLabels(
            labels = emptyList(),
            sourceType = "CAMERA",
            isVisuallyMinimal = false
        )
        assertEquals(WallpaperCategory.CAPTURED, unmatchedCameraResult.category)
    }
}
