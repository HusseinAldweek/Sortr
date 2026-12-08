package com.sortr.desktop.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.sortr.desktop.data.FaceEngine
import com.sortr.desktop.data.FaceView
import com.sortr.desktop.data.ImageReading
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File

/**
 * Small square pictures of faces, cut from the photo at the size faces were found at. They are
 * kept in memory only, for the most recent few hundred faces, and never written to disk.
 */
object FaceCrops {
    private const val MAX = 400
    private const val SIDE = 192

    /** How much of the photo around the face box is shown, so hair and chin fit. */
    private const val MARGIN = 1.6f

    private val cache = object : LinkedHashMap<String, ImageBitmap>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>) = size > MAX
    }
    private val reader = Dispatchers.IO.limitedParallelism(2)

    fun key(face: FaceView): String = "${face.path}#${face.left},${face.top},${face.right},${face.bottom}"

    fun cached(key: String): ImageBitmap? = synchronized(cache) { cache[key] }

    suspend fun load(face: FaceView): ImageBitmap? {
        val key = key(face)
        cached(key)?.let { return it }
        return withContext(reader) {
            cached(key) ?: crop(face)?.also { synchronized(cache) { cache[key] = it } }
        }
    }

    private fun crop(face: FaceView): ImageBitmap? = runCatching {
        val image = ImageReading.readScaled(File(face.path), FaceEngine.FIRST_SIDE)?.image ?: return null
        val centreX = (face.left + face.right) / 2 * image.width
        val centreY = (face.top + face.bottom) / 2 * image.height
        val box = maxOf((face.right - face.left) * image.width, (face.bottom - face.top) * image.height)
        val side = (box * MARGIN).toInt().coerceIn(1, minOf(image.width, image.height))
        val x = (centreX - side / 2f).toInt().coerceIn(0, image.width - side)
        val y = (centreY - side / 2f).toInt().coerceIn(0, image.height - side)
        val out = BufferedImage(SIDE, SIDE, BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        g.drawImage(image, 0, 0, SIDE, SIDE, x, y, x + side, y + side, null)
        g.dispose()
        out.toComposeImageBitmap()
    }.getOrNull()
}

/** A face, round by default. A grey person symbol while it loads or if the photo can't be read. */
@Composable
fun FaceImage(face: FaceView?, modifier: Modifier = Modifier, shape: Shape = CircleShape) {
    val key = face?.let(FaceCrops::key)
    var bitmap by remember(key) { mutableStateOf(key?.let(FaceCrops::cached)) }
    LaunchedEffect(key) {
        if (bitmap == null && face != null) bitmap = FaceCrops.load(face)
    }
    Box(modifier.clip(shape).background(MaterialTheme.palette.fill), contentAlignment = Alignment.Center) {
        val picture = bitmap
        if (picture != null) {
            Image(picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Rounded.Person, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.fillMaxSize().padding(12.dp))
        }
    }
}
