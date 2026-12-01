package com.example.domain

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import com.example.data.local.WallpaperTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface WallpaperApplyResult {
    data class Success(val target: WallpaperTarget) : WallpaperApplyResult
    data class Failure(val reason: ApplyFailureReason) : WallpaperApplyResult
}

enum class ApplyFailureReason {
    UNSUPPORTED_ON_DEVICE,
    RESTRICTED_BY_POLICY,
    LOCK_SCREEN_UNSUPPORTED,
    IO_OR_UNKNOWN
}

interface WallpaperApplier {
    suspend fun applyWallpaper(bitmap: Bitmap, target: WallpaperTarget): WallpaperApplyResult
    fun isLockScreenSupported(): Boolean
}

class AndroidWallpaperApplier(context: Context) : WallpaperApplier {

    private val appContext = context.applicationContext

    override fun isLockScreenSupported(): Boolean {
        val manager = WallpaperManager.getInstance(appContext)
        return manager.isWallpaperSupported && manager.isSetWallpaperAllowed
    }

    override suspend fun applyWallpaper(
        bitmap: Bitmap,
        target: WallpaperTarget
    ): WallpaperApplyResult = withContext(Dispatchers.IO) {
        val manager = WallpaperManager.getInstance(appContext)
        if (!manager.isWallpaperSupported) {
            return@withContext WallpaperApplyResult.Failure(ApplyFailureReason.UNSUPPORTED_ON_DEVICE)
        }
        if (!manager.isSetWallpaperAllowed) {
            return@withContext WallpaperApplyResult.Failure(ApplyFailureReason.RESTRICTED_BY_POLICY)
        }

        val flags = when (target) {
            WallpaperTarget.HOME -> WallpaperManager.FLAG_SYSTEM
            WallpaperTarget.LOCK -> WallpaperManager.FLAG_LOCK
            WallpaperTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
        }

        try {
            val resultId = manager.setBitmap(bitmap, null, true, flags)
            if (resultId == 0 && target == WallpaperTarget.LOCK) {
                WallpaperApplyResult.Failure(ApplyFailureReason.LOCK_SCREEN_UNSUPPORTED)
            } else {
                WallpaperApplyResult.Success(target)
            }
        } catch (_: SecurityException) {
            WallpaperApplyResult.Failure(ApplyFailureReason.RESTRICTED_BY_POLICY)
        } catch (_: Exception) {
            WallpaperApplyResult.Failure(ApplyFailureReason.IO_OR_UNKNOWN)
        }
    }
}
