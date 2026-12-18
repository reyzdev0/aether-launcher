package com.aether.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.aether.launcher.model.PlayerProfile

/**
 * Kepala skin 8x8 (plus layer topi) yang dipotong dari tekstur skin 64x64.
 * Akun tanpa skin (offline) memakai avatar piksel yang diturunkan dari username.
 */
@Composable
internal fun SkinHead(profile: PlayerProfile, size: Dp, modifier: Modifier = Modifier) {
    val skin by produceState<ImageBitmap?>(initialValue = null, key1 = profile.skinUrl) {
        value = profile.skinUrl?.let { loadRemoteBitmap(it) }
    }
    val shape = RoundedCornerShape(size * 0.2f)
    val img = skin
    if (img != null && img.width >= 64 && img.height >= 16) {
        Canvas(modifier = modifier.size(size).clip(shape)) {
            val dst = IntSize(this.size.width.toInt(), this.size.height.toInt())
            drawImage(
                img,
                srcOffset = IntOffset(8, 8),
                srcSize = IntSize(8, 8),
                dstSize = dst,
                filterQuality = FilterQuality.None
            )
            drawImage(
                img,
                srcOffset = IntOffset(40, 8),
                srcSize = IntSize(8, 8),
                dstSize = dst,
                filterQuality = FilterQuality.None
            )
        }
    } else {
        FallbackHead(profile.username, size, modifier.clip(shape))
    }
}

@Composable
private fun FallbackHead(username: String, size: Dp, modifier: Modifier) {
    val h = username.hashCode() and 0x7fffffff
    val skinTones = listOf(Color(0xFFE0AC69), Color(0xFFC68642), Color(0xFFF1C27D), Color(0xFF8D5524), Color(0xFFFFDBAC))
    val hairs = listOf(Color(0xFF3B2A1A), Color(0xFF1B1B1B), Color(0xFF8B5A2B), Color(0xFFD9A441), Color(0xFF6B3E26))
    val skin = skinTones[h % skinTones.size]
    val hair = hairs[(h / skinTones.size) % hairs.size]

    Canvas(modifier = modifier.size(size)) {
        val px = this.size.width / 8f
        drawRect(skin)
        drawRect(hair, Offset(0f, 0f), Size(8 * px, 2 * px))
        drawRect(hair, Offset(0f, 2 * px), Size(px, px))
        drawRect(hair, Offset(7 * px, 2 * px), Size(px, px))
        drawRect(Color.White, Offset(1 * px, 4 * px), Size(2 * px, px))
        drawRect(Color(0xFF3B5BA9), Offset(2 * px, 4 * px), Size(px, px))
        drawRect(Color.White, Offset(5 * px, 4 * px), Size(2 * px, px))
        drawRect(Color(0xFF3B5BA9), Offset(5 * px, 4 * px), Size(px, px))
        drawRect(Color(0xFF7A3B2E), Offset(3 * px, 6 * px), Size(2 * px, px))
    }
}
