package org.fossify.messages.helpers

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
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
    val avatarColor = remember(avatarKey, isDarkTheme) {
        getContactAvatarColor(avatarKey, isDarkTheme)
    }

    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val sizePx = with(LocalDensity.current) { size.roundToPx() }

    val imageBitmap by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = photoUri,
        key2 = sizePx,
        key3 = refreshKey,
    ) {
        value = if (photoUri.isBlank() || sizePx <= 0) {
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
            .background(avatarColor.background),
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
                tint = avatarColor.content,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

private suspend fun loadContactPhotoBitmap(
    appContext: android.content.Context,
    photoUri: String,
    sizePx: Int,
    refreshKey: Int,
): ImageBitmap? = withContext(Dispatchers.IO) {
    var futureTarget: FutureTarget<android.graphics.Bitmap>? = null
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
        futureTarget.get().asImageBitmap()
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
