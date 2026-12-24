package com.dawray.edity.render

import android.opengl.EGL14
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.GlObjectsProvider
import androidx.media3.common.GlTextureInfo
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.DefaultGlObjectsProvider
import androidx.media3.effect.DefaultVideoFrameProcessor

/**
 * The preview and Edity's own screens draw through one EGL display, which counts how often it was
 * opened and closes for good at zero. Media3 1.5.1 loses count: every drawing context it fails to
 * make closes the display once more than it was opened, and it does that twice for an HDR clip on a
 * phone without 10-bit drawing. A few HDR clips later Android can't draw the app any more and ends it.
 * It also shares one list of contexts between all previews and never empties it, so contexts leak.
 *
 * This keeps the count right: one opening, one closing, for each preview.
 */
@OptIn(UnstableApi::class)
class SharedDisplay : GlObjectsProvider {
    private val media3 = DefaultGlObjectsProvider()

    /** Each preview has a drawing thread of its own, so its contexts are the ones made on that thread. */
    private val contexts = ThreadLocal<MutableList<EGLContext>>()

    override fun createEglContext(eglDisplay: EGLDisplay, openGlVersion: Int, configAttributes: IntArray): EGLContext {
        // Media3 closes the display itself when this fails, so it's opened once more first.
        val held = EGL14.eglInitialize(eglDisplay, IntArray(1), 0, IntArray(1), 0)
        val made = try {
            GlUtil.createEglContext(EGL14.EGL_NO_CONTEXT, eglDisplay, openGlVersion, configAttributes)
        } catch (e: GlUtil.GlException) {
            Log.i(TAG, "No drawing context (OpenGL ES $openGlVersion): ${e.message}")
            throw e
        }
        if (held) EGL14.eglTerminate(eglDisplay)
        (contexts.get() ?: mutableListOf<EGLContext>().also { contexts.set(it) }).add(made)
        return made
    }

    override fun release(eglDisplay: EGLDisplay) {
        EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        contexts.get()?.forEach { EGL14.eglDestroyContext(eglDisplay, it) }
        contexts.remove()
        EGL14.eglReleaseThread()
        EGL14.eglTerminate(eglDisplay)
    }

    override fun createEglSurface(eglDisplay: EGLDisplay, surface: Any, colorTransfer: Int, isEncoderInputSurface: Boolean): EGLSurface =
        media3.createEglSurface(eglDisplay, surface, colorTransfer, isEncoderInputSurface)

    override fun createFocusedPlaceholderEglSurface(eglContext: EGLContext, eglDisplay: EGLDisplay): EGLSurface =
        media3.createFocusedPlaceholderEglSurface(eglContext, eglDisplay)

    override fun createBuffersForTexture(texId: Int, width: Int, height: Int): GlTextureInfo =
        media3.createBuffersForTexture(texId, width, height)

    companion object {
        private const val TAG = "SharedDisplay"

        /**
         * Puts this in the one factory Media3 makes all previews with. Media3 has no setting for it,
         * so it's reached by name; SharedDisplayTest fails if an update of Media3 moves it.
         */
        fun install(): Boolean = runCatching {
            val factory = previewFactory()
            val field = DefaultVideoFrameProcessor.Factory::class.java.getDeclaredField("glObjectsProvider").apply { isAccessible = true }
            if (field.get(factory) !is SharedDisplay) field.set(factory, SharedDisplay())
            field.get(factory) is SharedDisplay
        }.onFailure { Log.w(TAG, "Media3 keeps its own count", it) }.getOrDefault(false)

        private fun previewFactory(): Any {
            val holder = Class.forName("androidx.media3.exoplayer.video.PlaybackVideoGraphWrapper\$ReflectiveDefaultVideoFrameProcessorFactory")
            val supplier = holder.getDeclaredField("VIDEO_FRAME_PROCESSOR_FACTORY_SUPPLIER").apply { isAccessible = true }.get(null)
            return (supplier as com.google.common.base.Supplier<*>).get()!!
        }
    }
}
