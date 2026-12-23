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
    fun find(context: Context, uri: Uri, durationSec: Double, samples: Int = 7): FaceInfo? {
        val detector = FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .build(),
        )
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val boxes = mutableListOf<Box>()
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
                boxes += box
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
            if (boxes.isEmpty()) return null
            // The usual spot, not everywhere the head ever went: one look down shouldn't push the captions away.
            fun mid(of: (Box) -> Double) = boxes.map(of).sorted()[boxes.size / 2]
            val found = Box(mid { it.left }, mid { it.top }, mid { it.right }, mid { it.bottom })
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

    /**
     * Where the eyes are at each of [times] (seconds into the clip), as fractions of its frame.
     * Moments without a clear face are left out. [onFrame] gets 0..1 as it goes.
     */
    fun eyes(context: Context, uri: Uri, times: List<Double>, onFrame: (Float) -> Unit = {}): List<Pair<Double, Pair<Double, Double>>> {
        if (times.isEmpty()) return emptyList()
        val detector = FaceDetection.getClient(
            FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST).setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL).build(),
        )
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            return times.mapIndexedNotNull { i, t ->
                onFrame(i.toFloat() / times.size)
                val us = (t * 1_000_000).toLong()
                val frame = runCatching {
                    if (android.os.Build.VERSION.SDK_INT >= 27) retriever.getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST, 480, 480)
                    else retriever.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST)?.let { scaleDown(it, 480) }
                }.getOrNull() ?: return@mapIndexedNotNull null
                val face = runCatching { Tasks.await(detector.process(InputImage.fromBitmap(frame, 0))) }.getOrNull()
                    ?.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() } ?: return@mapIndexedNotNull null
                val left = face.getLandmark(FaceLandmark.LEFT_EYE)?.position
                val right = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position
                if (left == null || right == null) null
                else t to ((left.x + right.x) / 2.0 / frame.width to (left.y + right.y) / 2.0 / frame.height)
            }
        } catch (e: Exception) {
            return emptyList()
        } finally {
            retriever.release()
            detector.close()
        }
    }

    /** True if there's a face in a picture file. */
    fun hasFace(file: java.io.File): Boolean {
        val bmp = android.graphics.BitmapFactory.decodeFile(file.path) ?: return false
        val detector = FaceDetection.getClient(FaceDetectorOptions.Builder().setMinFaceSize(0.12f).build())
        return try {
            Tasks.await(detector.process(InputImage.fromBitmap(bmp, 0))).isNotEmpty()
        } catch (_: Exception) {
            false
        } finally {
            detector.close()
            bmp.recycle()
        }
    }

    private fun scaleDown(b: Bitmap, maxSide: Int): Bitmap {
        val scale = maxSide.toFloat() / maxOf(b.width, b.height)
        return if (scale >= 1f) b else Bitmap.createScaledBitmap(b, (b.width * scale).toInt(), (b.height * scale).toInt(), true)
    }
}
