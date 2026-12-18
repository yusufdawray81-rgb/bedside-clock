package com.dawray.edity.render

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import com.dawray.edity.look.Box
import com.dawray.edity.look.FaceInfo

object FaceFinder {
    /** Looks at a few frames spread through the clip. Null if no face is found (or the clip can't be read). */
    fun find(context: Context, uri: Uri, durationSec: Double, samples: Int = 5): FaceInfo? {
        val detector = FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .build(),
        )
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            var union: Box? = null
            val eyesX = mutableListOf<Double>()
            val eyesY = mutableListOf<Double>()
            var w = 0
            var h = 0
            for (i in 0 until samples) {
                val t = durationSec * (i + 0.5) / samples
                val frame: Bitmap = retriever.getFrameAtTime((t * 1_000_000).toLong(), MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: continue
                val small = scaleDown(frame, 480)
                w = small.width
                h = small.height
                val faces = runCatching { Tasks.await(detector.process(InputImage.fromBitmap(small, 0))) }.getOrNull().orEmpty()
                val face = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() } ?: continue
                val b = face.boundingBox
                val box = Box(b.left.toDouble() / w, b.top.toDouble() / h, b.right.toDouble() / w, b.bottom.toDouble() / h)
                union = union?.union(box) ?: box
                val left = face.getLandmark(FaceLandmark.LEFT_EYE)?.position
                val right = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position
                if (left != null && right != null) {
                    eyesX += (left.x + right.x) / 2.0 / w
                    eyesY += (left.y + right.y) / 2.0 / h
                } else {
                    eyesX += box.centerX
                    eyesY += box.top + box.height * 0.4
                }
            }
            val found = union ?: return null
            return FaceInfo(
                box = Box(found.left.coerceIn(0.0, 1.0), found.top.coerceIn(0.0, 1.0), found.right.coerceIn(0.0, 1.0), found.bottom.coerceIn(0.0, 1.0)),
                eyeX = eyesX.sorted()[eyesX.size / 2],
                eyeY = eyesY.sorted()[eyesY.size / 2],
                frameW = w,
                frameH = h,
            )
        } catch (e: Exception) {
            return null
        } finally {
            retriever.release()
            detector.close()
        }
    }

    private fun scaleDown(b: Bitmap, maxSide: Int): Bitmap {
        val scale = maxSide.toFloat() / maxOf(b.width, b.height)
        return if (scale >= 1f) b else Bitmap.createScaledBitmap(b, (b.width * scale).toInt(), (b.height * scale).toInt(), true)
    }
}
