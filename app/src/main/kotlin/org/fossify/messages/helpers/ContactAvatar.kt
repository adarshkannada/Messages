package org.fossify.messages.helpers

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.request.FutureTarget
import com.bumptech.glide.request.RequestOptions
import com.bumptech.glide.signature.ObjectKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ContactAvatar(
    photoUri: String,
    avatarKey: String,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    iconSize: Dp = 32.dp,
    isGroup: Boolean = false,
    refreshKey: Int = 0,
    fallbackIcon: ImageVector = Icons.Default.Person,
) {
    val isDarkTheme = isSystemInDarkTheme()
    val (backgroundColor, contentColor) = remember(avatarKey, isDarkTheme) {
        getContactAvatarColor(avatarKey, isDarkTheme)
    }

    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val sizePx = with(LocalDensity.current) { size.roundToPx() }

    // Keyed on photoUri so switching contacts clears stale imagery immediately,
    // while refreshKey updates keep the previous photo visible until reload completes.
    var imageBitmap by remember(photoUri) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(photoUri, sizePx, refreshKey) {
        imageBitmap = if (photoUri.isBlank() || (sizePx <= 0)) {
            null
        } else {
            loadContactPhotoBitmap(
                appContext = appContext,
                photoUri = photoUri,
                sizePx = sizePx,
                refreshKey = refreshKey,
            )
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(backgroundColor),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = imageBitmap
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = if (isGroup) Icons.Default.Group else fallbackIcon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

private suspend fun loadContactPhotoBitmap(
    appContext: Context,
    photoUri: String,
    sizePx: Int,
    refreshKey: Int,
): ImageBitmap? = withContext(Dispatchers.IO) {
    var futureTarget: FutureTarget<Bitmap>? = null
    try {
        val options = RequestOptions()
            .centerCrop()
            .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
            .signature(ObjectKey(refreshKey))
        futureTarget = Glide.with(appContext)
            .asBitmap()
            .load(photoUri)
            .apply(options)
            .submit(sizePx, sizePx)
        val pooledBitmap = futureTarget.get()
        // Copy out of Glide's BitmapPool before clearing the target in finally
        // so Compose never draws a recycled or overwritten bitmap.
        pooledBitmap.copy(pooledBitmap.config ?: Bitmap.Config.ARGB_8888, false)?.asImageBitmap()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    } finally {
        if (futureTarget != null) {
            try {
                Glide.with(appContext).clear(futureTarget)
            } catch (_: Exception) {
                // Ignore cleanup errors during shutdown/cancellation
            }
        }
    }
}
