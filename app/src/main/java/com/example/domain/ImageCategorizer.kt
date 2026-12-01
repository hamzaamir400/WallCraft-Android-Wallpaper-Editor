package com.example.domain

import android.graphics.Bitmap
import android.graphics.Color
import com.example.data.local.WallpaperCategory
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.sqrt

data class DetectedVisualLabel(
    val text: String,
    val confidence: Float
)

data class CategorizationResult(
    val category: WallpaperCategory,
    val detectedLabel: String? = null,
    val confidence: Float = 0f
)

object ImageCategorizer {

    private val natureKeywords = setOf(
        "mountain", "mountains", "hill", "valley", "ridge", "peak", "alpine",
        "forest", "tree", "trees", "wood", "woods", "jungle", "rainforest",
        "plant", "flower", "blossom", "petal", "leaf", "leaves", "foliage",
        "grass", "meadow", "field", "garden", "park", "botanical",
        "nature", "landscape", "natural landscape", "wilderness", "outdoors",
        "sky", "cloud", "clouds", "sunset", "sunrise", "dawn", "dusk", "horizon",
        "ocean", "sea", "water", "lake", "river", "stream", "waterfall",
        "beach", "coast", "shore", "wave", "island", "lagoon",
        "desert", "sand", "dune", "snow", "glacier", "ice", "winter",
        "rock", "cliff", "canyon", "volcano", "aurora", "moon", "star", "stars",
        "animal", "bird", "wildlife", "cat", "dog", "horse", "butterfly", "fish"
    )

    private val architectureKeywords = setOf(
        "building", "buildings", "architecture", "skyscraper", "tower", "bridge",
        "house", "home", "cabin", "cottage", "villa", "apartment",
        "castle", "palace", "temple", "church", "cathedral", "mosque", "shrine",
        "monument", "statue", "landmark", "museum", "library", "stadium",
        "city", "cityscape", "urban", "metropolis", "downtown", "skyline",
        "street", "road", "highway", "alley", "avenue", "sidewalk", "crosswalk",
        "roof", "window", "door", "facade", "balcony", "stairs", "staircase",
        "arch", "column", "pillar", "dome", "interior", "room", "hall", "corridor",
        "brick", "concrete", "construction", "station", "metro", "airport"
    )

    private val portraitKeywords = setOf(
        "person", "people", "human", "face", "portrait", "selfie", "headshot",
        "smile", "smiling", "man", "woman", "boy", "girl", "child", "baby",
        "hair", "eye", "eyes", "eyebrow", "lip", "nose", "beard", "moustache",
        "glasses", "sunglasses", "hat", "cap", "fashion", "model", "clothing",
        "skin", "forehead", "cheek", "chin", "neck", "shoulder", "crowd"
    )

    private val abstractKeywords = setOf(
        "art", "artwork", "painting", "illustration", "drawing", "sketch",
        "pattern", "texture", "fractal", "geometric", "geometry", "symmetry",
        "neon", "gradient", "psychedelic", "mosaic", "kaleidoscope", "graffiti",
        "digital art", "graphic", "design", "spiral", "confetti", "fireworks",
        "laser", "bokeh", "abstract", "prism", "crystal", "rainbow", "glow",
        "animation", "cartoon", "anime", "cgi", "3d"
    )

    private val minimalKeywords = setOf(
        "minimal", "minimalist", "monochrome", "black and white", "grayscale",
        "paper", "wall", "plaster", "linen", "fabric", "canvas", "matte",
        "shadow", "silhouette", "solid", "clean", "simple", "empty", "blank"
    )

    suspend fun categorizeBitmap(
        bitmap: Bitmap,
        sourceType: String
    ): CategorizationResult = withContext(Dispatchers.Default) {
        val analysisBitmap = createAnalysisBitmap(bitmap)
        val mlLabels = runOnDeviceLabeler(analysisBitmap)
        val isLowVariance = isVisuallyMinimal(analysisBitmap)
        if (analysisBitmap !== bitmap && !analysisBitmap.isRecycled) {
            analysisBitmap.recycle()
        }

        classifyLabels(
            labels = mlLabels,
            sourceType = sourceType,
            isVisuallyMinimal = isLowVariance
        )
    }

    fun classifyLabels(
        labels: List<DetectedVisualLabel>,
        sourceType: String,
        isVisuallyMinimal: Boolean = false
    ): CategorizationResult {
        if (labels.isEmpty()) {
            return if (isVisuallyMinimal) {
                CategorizationResult(WallpaperCategory.MINIMAL, "Minimal Tone", 0.7f)
            } else {
                val fallback = if (sourceType == "CAMERA") WallpaperCategory.CAPTURED else WallpaperCategory.CUSTOM
                CategorizationResult(fallback, null, 0f)
            }
        }

        val scores = mutableMapOf<WallpaperCategory, Float>()
        val topLabelForCategory = mutableMapOf<WallpaperCategory, DetectedVisualLabel>()

        for (label in labels) {
            val normalized = label.text.lowercase().trim()
            val tokens = normalized.split(" ", "-", "_", "/").filter { it.isNotBlank() }

            fun addScore(cat: WallpaperCategory, weight: Float) {
                scores[cat] = (scores[cat] ?: 0f) + weight
                val existing = topLabelForCategory[cat]
                if (existing == null || label.confidence > existing.confidence) {
                    topLabelForCategory[cat] = label
                }
            }

            if (normalized in natureKeywords || tokens.any { it in natureKeywords }) {
                addScore(WallpaperCategory.NATURE, label.confidence * 1.15f)
            }
            if (normalized in architectureKeywords || tokens.any { it in architectureKeywords }) {
                addScore(WallpaperCategory.ARCHITECTURE, label.confidence * 1.15f)
            }
            if (normalized in portraitKeywords || tokens.any { it in portraitKeywords }) {
                addScore(WallpaperCategory.PORTRAIT, label.confidence * 1.10f)
            }
            if (normalized in abstractKeywords || tokens.any { it in abstractKeywords }) {
                addScore(WallpaperCategory.ABSTRACT, label.confidence * 1.05f)
            }
            if (normalized in minimalKeywords || tokens.any { it in minimalKeywords }) {
                addScore(WallpaperCategory.MINIMAL, label.confidence * 1.0f)
            }
        }

        if (isVisuallyMinimal && scores.isEmpty()) {
            return CategorizationResult(WallpaperCategory.MINIMAL, "Minimal Tone", 0.72f)
        }

        val bestEntry = scores.maxByOrNull { it.value }
        return if (bestEntry != null && bestEntry.value >= 0.45f) {
            val bestLabel = topLabelForCategory[bestEntry.key]
            CategorizationResult(
                category = bestEntry.key,
                detectedLabel = bestLabel?.text,
                confidence = bestLabel?.confidence ?: bestEntry.value
            )
        } else if (isVisuallyMinimal) {
            CategorizationResult(WallpaperCategory.MINIMAL, "Minimal Tone", 0.65f)
        } else {
            val fallback = if (sourceType == "CAMERA") WallpaperCategory.CAPTURED else WallpaperCategory.CUSTOM
            val firstLabel = labels.maxByOrNull { it.confidence }
            CategorizationResult(fallback, firstLabel?.text, firstLabel?.confidence ?: 0f)
        }
    }

    private suspend fun runOnDeviceLabeler(bitmap: Bitmap): List<DetectedVisualLabel> {
        return try {
            val options = ImageLabelerOptions.Builder()
                .setConfidenceThreshold(0.45f)
                .build()
            val labeler = ImageLabeling.getClient(options)
            val inputImage = InputImage.fromBitmap(bitmap, 0)

            suspendCancellableCoroutine { cont ->
                labeler.process(inputImage)
                    .addOnSuccessListener { labels ->
                        val mapped = labels.map {
                            DetectedVisualLabel(text = it.text, confidence = it.confidence)
                        }
                        if (cont.isActive) cont.resume(mapped)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(emptyList())
                    }
                    .addOnCanceledListener {
                        if (cont.isActive) cont.resume(emptyList())
                    }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun createAnalysisBitmap(source: Bitmap): Bitmap {
        val maxDim = 512
        val longest = max(source.width, source.height)
        if (longest <= maxDim) return source
        val scale = maxDim.toFloat() / longest.toFloat()
        val w = (source.width * scale).toInt().coerceAtLeast(1)
        val h = (source.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, w, h, true)
    }

    fun isVisuallyMinimal(bitmap: Bitmap): Boolean {
        val sampleStepX = (bitmap.width / 12).coerceAtLeast(1)
        val sampleStepY = (bitmap.height / 12).coerceAtLeast(1)
        var count = 0
        var sumR = 0.0
        var sumG = 0.0
        var sumB = 0.0
        var sumSqR = 0.0
        var sumSqG = 0.0
        var sumSqB = 0.0

        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                val r = Color.red(pixel).toDouble()
                val g = Color.green(pixel).toDouble()
                val b = Color.blue(pixel).toDouble()
                sumR += r
                sumG += g
                sumB += b
                sumSqR += r * r
                sumSqG += g * g
                sumSqB += b * b
                count++
                x += sampleStepX
            }
            y += sampleStepY
        }
        if (count < 4) return false
        val varR = (sumSqR / count) - (sumR / count) * (sumR / count)
        val varG = (sumSqG / count) - (sumG / count) * (sumG / count)
        val varB = (sumSqB / count) - (sumB / count) * (sumB / count)
        val avgStdDev = (sqrt(max(0.0, varR)) + sqrt(max(0.0, varG)) + sqrt(max(0.0, varB))) / 3.0
        return avgStdDev < 22.0
    }
}
