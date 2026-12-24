package dev.chopchop.search.search

import android.content.Context
import android.content.pm.LauncherApps
import android.os.Process
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Thread-safe bounded LRU cache for lazily decoded application launcher icons.
 */
object AppIconCache {
    private const val MAX_CACHE_ENTRIES = 80
    private const val ICON_SIZE_PX = 96

    private val cache = LruCache<String, ImageBitmap>(MAX_CACHE_ENTRIES)

    internal fun cacheKey(
        packageName: String,
        className: String,
    ): String = "$packageName/$className"

    fun getCached(
        packageName: String,
        className: String,
    ): ImageBitmap? = cache.get(cacheKey(packageName, className))

    fun invalidatePackage(packageName: String) {
        val prefix = "$packageName/"
        val keys = cache.snapshot().keys.filter { it.startsWith(prefix) }
        for (key in keys) {
            cache.remove(key)
        }
    }

    fun clear() {
        cache.evictAll()
    }

    suspend fun loadIcon(
        context: Context,
        packageName: String,
        className: String,
    ): ImageBitmap? {
        val key = cacheKey(packageName, className)
        cache.get(key)?.let { return it }

        val appContext = context.applicationContext ?: context
        return withContext(Dispatchers.IO) {
            cache.get(key)?.let { return@withContext it }
            val decoded = decodeIcon(appContext, packageName, className)
            if (decoded != null) {
                cache.put(key, decoded)
            }
            decoded
        }
    }

    private fun decodeIcon(
        context: Context,
        packageName: String,
        className: String,
    ): ImageBitmap? =
        try {
            val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
            val activities = launcherApps?.getActivityList(packageName, Process.myUserHandle()).orEmpty()
            val target =
                activities.firstOrNull { it.componentName.className == className }
                    ?: activities.firstOrNull()
            target
                ?.getBadgedIcon(0)
                ?.toBitmap(width = ICON_SIZE_PX, height = ICON_SIZE_PX)
                ?.asImageBitmap()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
}

@Composable
fun rememberAppIcon(
    packageName: String,
    className: String,
): ImageBitmap? {
    val context = LocalContext.current
    val isPreview = LocalInspectionMode.current
    val cached = AppIconCache.getCached(packageName, className)
    var loadedIcon by remember(packageName, className) { mutableStateOf(cached) }
    val resolved = cached ?: loadedIcon

    if (resolved == null && !isPreview) {
        LaunchedEffect(packageName, className) {
            loadedIcon = AppIconCache.loadIcon(context, packageName, className)
        }
    }
    return resolved
}
