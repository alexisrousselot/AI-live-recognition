package com.example.ar

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import android.media.Image
import android.view.Surface
import java.io.ByteArrayOutputStream
import kotlin.math.max

/**
 * Safely converts an ARCore YUV_420_888 camera Image to an upright, reasonably sized Bitmap
 * suitable for fast Gemini Vision analysis.
 */
object YuvBitmapConverter {

    private const val MAX_DIMENSION = 768

    fun yuvImageToBitmap(
        image: Image,
        displayRotation: Int,
        sensorOrientationDegrees: Int = 90
    ): Bitmap? {
        if (image.format != ImageFormat.YUV_420_888 || image.planes.size < 3) {
            return null
        }

        val width = image.width
        val height = image.height
        val nv21 = yuv420888ToNv21(image)

        val yuvImage = YuvImage(nv21, ImageFormat.NV21, width, height, null)
        val out = ByteArrayOutputStream()
        yuvImage.compressToJpeg(Rect(0, 0, width, height), 84, out)
        val jpegBytes = out.toByteArray()

        val rawBitmap = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size) ?: return null

        val displayDegrees = when (displayRotation) {
            Surface.ROTATION_0 -> 0
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
        val rotationDegrees = (sensorOrientationDegrees - displayDegrees + 360) % 360

        return rotateAndScaleBitmap(rawBitmap, rotationDegrees.toFloat())
    }

    fun scaleDownBitmap(source: Bitmap, maxDimension: Int = MAX_DIMENSION): Bitmap {
        val longest = max(source.width, source.height)
        if (longest <= maxDimension) return source
        val scale = maxDimension.toFloat() / longest.toFloat()
        val targetW = (source.width * scale).toInt().coerceAtLeast(1)
        val targetH = (source.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    private fun rotateAndScaleBitmap(source: Bitmap, rotationDegrees: Float): Bitmap {
        val longest = max(source.width, source.height)
        val scale = if (longest > MAX_DIMENSION) {
            MAX_DIMENSION.toFloat() / longest.toFloat()
        } else {
            1f
        }
        val matrix = Matrix().apply {
            if (scale < 1f) postScale(scale, scale)
            if (rotationDegrees != 0f) postRotate(rotationDegrees)
        }
        val transformed = Bitmap.createBitmap(
            source,
            0,
            0,
            source.width,
            source.height,
            matrix,
            true
        )
        if (transformed !== source) {
            source.recycle()
        }
        return transformed
    }

    private fun yuv420888ToNv21(image: Image): ByteArray {
        val width = image.width
        val height = image.height
        val ySize = width * height
        val uvSize = width * height / 4
        val nv21 = ByteArray(ySize + uvSize * 2)

        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val yBuffer = yPlane.buffer
        val uBuffer = uPlane.buffer
        val vBuffer = vPlane.buffer

        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride

        var pos = 0
        if (yPixelStride == 1 && yRowStride == width) {
            yBuffer.position(0)
            yBuffer.get(nv21, 0, ySize)
            pos = ySize
        } else {
            for (row in 0 until height) {
                val rowStart = row * yRowStride
                for (col in 0 until width) {
                    nv21[pos++] = yBuffer.get(rowStart + col * yPixelStride)
                }
            }
        }

        val uvRowStride = vPlane.rowStride
        val uvPixelStride = vPlane.pixelStride
        val chromaHeight = height / 2
        val chromaWidth = width / 2

        for (row in 0 until chromaHeight) {
            val rowStart = row * uvRowStride
            for (col in 0 until chromaWidth) {
                val offset = rowStart + col * uvPixelStride
                nv21[pos++] = vBuffer.get(offset)
                nv21[pos++] = uBuffer.get(offset)
            }
        }

        return nv21
    }
}
