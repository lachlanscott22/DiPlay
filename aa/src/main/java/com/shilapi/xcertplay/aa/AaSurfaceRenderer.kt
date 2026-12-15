package com.shilapi.xcertplay.aa

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.Surface
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import com.shilapi.xcertplay.ExternalDisplayBridge
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Owns the car surface. Until a CarPlay session runs it shows a test pattern (grid, areas, the touch
 * the car sends) encoded to H.264 and decoded onto the surface, the route CarPlay video takes. Once
 * [ExternalDisplayBridge] has a session, the pattern stops and the session's video decoder takes the
 * surface; touch then goes to the iPhone. A Surface has one producer, so the two never overlap.
 * Everything runs on one render thread; the car delivers callbacks on the main thread.
 */
class AaSurfaceRenderer : SurfaceCallback, PointerSink {
    private val thread = HandlerThread("diplay-aa-render").apply { start() }
    private val handler = Handler(thread.looper)
    private val mapper = AaTouchMapper(this)

    private var surface: Surface? = null
    private var width = 0
    private var height = 0
    private var dpi = 0
    private var visible: Rect? = null
    private var stable: Rect? = null
    private var lastEvent = "no touch yet"
    private val pointers = HashMap<Int, FloatArray>()
    private var released = false
    private var pipeline: AaVideoPipeline? = null
    private var carPlay = false
    private var fps = 0f
    private var fpsWindowStart = 0L
    private var fpsWindowFrames = 0L

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val frame = object : Runnable {
        override fun run() {
            if (released) return
            mapper.tick(SystemClock.uptimeMillis())
            val s = surface
            if (s != null) {
                val hasSession = ExternalDisplayBridge.hasSession()
                if (!carPlay && hasSession) enterCarPlay(s)
                else if (carPlay && !hasSession) leaveCarPlay(s)
            }
            if (!carPlay) draw()
            handler.postDelayed(this, if (carPlay) CARPLAY_POLL_MS else FRAME_MS)
        }
    }

    override fun onSurfaceAvailable(container: SurfaceContainer) {
        handler.post {
            surface = container.surface
            width = container.width
            height = container.height
            dpi = container.dpi
            mapper.setSize(width, height)
            // CarPlay is asked for this size when it starts, so the video fills the surface unstretched.
            ExternalDisplayBridge.setTargetSize(width, height)
            handler.removeCallbacks(frame)
            carPlay = false
            startPattern()
            handler.post(frame)
        }
    }

    override fun onSurfaceDestroyed(container: SurfaceContainer) {
        // The car expects the surface to be free when this returns.
        val done = CountDownLatch(1)
        handler.post {
            try {
                handler.removeCallbacks(frame)
                stopPattern()
                if (carPlay) {
                    carPlay = false
                    surface?.let(ExternalDisplayBridge::detach)
                }
                pointers.clear()
                surface = null
                ExternalDisplayBridge.clearTargetSize()
            } finally {
                done.countDown()
            }
        }
        done.await(2, TimeUnit.SECONDS)
    }

    private fun startPattern() {
        stopPattern()
        pipeline = surface?.let { AaVideoPipeline.create(it, width, height) }
        fpsWindowStart = SystemClock.uptimeMillis()
        fpsWindowFrames = 0L
    }

    private fun stopPattern() {
        pipeline?.release()
        pipeline = null
    }

    private fun enterCarPlay(s: Surface) {
        stopPattern()
        mapper.end()
        pointers.clear()
        carPlay = ExternalDisplayBridge.attach(s)
    }

    private fun leaveCarPlay(s: Surface) {
        carPlay = false
        mapper.end()
        ExternalDisplayBridge.detach(s)
        pointers.clear()
        startPattern()
    }

    override fun onVisibleAreaChanged(visibleArea: Rect) {
        handler.post { visible = Rect(visibleArea) }
    }

    override fun onStableAreaChanged(stableArea: Rect) {
        handler.post { stable = Rect(stableArea) }
    }

    override fun onClick(x: Float, y: Float) {
        handler.post {
            lastEvent = "tap %.0f,%.0f".format(x, y)
            mapper.onClick(x, y, SystemClock.uptimeMillis())
        }
    }

    override fun onScroll(distanceX: Float, distanceY: Float) {
        handler.post {
            lastEvent = "drag %.1f,%.1f".format(distanceX, distanceY)
            mapper.onScroll(distanceX, distanceY, SystemClock.uptimeMillis())
        }
    }

    override fun onFling(velocityX: Float, velocityY: Float) {
        handler.post {
            lastEvent = "fling %.0f,%.0f".format(velocityX, velocityY)
            mapper.onFling(SystemClock.uptimeMillis())
        }
    }

    override fun onScale(focusX: Float, focusY: Float, scaleFactor: Float) {
        handler.post {
            lastEvent = "pinch %.0f,%.0f x%.3f".format(focusX, focusY, scaleFactor)
            mapper.onScale(focusX, focusY, scaleFactor, SystemClock.uptimeMillis())
        }
    }

    // PointerSink: what CarPlay receives.
    override fun down(id: Int, x: Float, y: Float) {
        pointers[id] = floatArrayOf(x, y)
        if (carPlay) ExternalDisplayBridge.pointerDown(id, x, y)
    }

    override fun move(id: Int, x: Float, y: Float) {
        pointers[id] = floatArrayOf(x, y)
        if (carPlay) ExternalDisplayBridge.pointerMove(id, x, y)
    }

    override fun up(id: Int) {
        pointers.remove(id)
        if (carPlay) ExternalDisplayBridge.pointerUp(id)
    }

    fun release() {
        released = true
        handler.post {
            handler.removeCallbacks(frame)
            stopPattern()
            if (carPlay) {
                carPlay = false
                surface?.let(ExternalDisplayBridge::detach)
            }
            surface = null
            ExternalDisplayBridge.clearTargetSize()
            thread.quitSafely()
        }
    }

    private fun draw() {
        val p = pipeline
        if (p != null) {
            p.frame(::paintFrame)
            val now = SystemClock.uptimeMillis()
            if (now - fpsWindowStart >= 1000) {
                fps = (p.renderedFrames - fpsWindowFrames) * 1000f / (now - fpsWindowStart)
                fpsWindowStart = now
                fpsWindowFrames = p.renderedFrames
            }
            return
        }
        // No codec on this device: draw straight onto the surface.
        val s = surface?.takeIf { it.isValid } ?: return
        val canvas: Canvas = try {
            s.lockCanvas(null)
        } catch (_: Exception) {
            return
        }
        try {
            paintFrame(canvas)
        } finally {
            s.unlockCanvasAndPost(canvas)
        }
    }

    private fun paintFrame(canvas: Canvas) {
        canvas.drawColor(Color.rgb(16, 24, 40))
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = Color.argb(90, 255, 255, 255)
        val step = (width / 8f).coerceAtLeast(1f)
        var gx = 0f
        while (gx <= width) {
            canvas.drawLine(gx, 0f, gx, height.toFloat(), paint)
            gx += step
        }
        var gy = 0f
        while (gy <= height) {
            canvas.drawLine(0f, gy, width.toFloat(), gy, paint)
            gy += step
        }
        // A moving bar makes dropped or late frames visible.
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(160, 0, 200, 255)
        val sweep = (SystemClock.uptimeMillis() / 4 % width.coerceAtLeast(1)).toFloat()
        canvas.drawRect(sweep, height - 24f, sweep + 24f, height.toFloat(), paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        visible?.let {
            paint.color = Color.GREEN
            canvas.drawRect(it, paint)
        }
        stable?.let {
            paint.color = Color.YELLOW
            canvas.drawRect(it, paint)
        }
        paint.color = Color.WHITE
        canvas.drawRect(2f, 2f, width - 2f, height - 2f, paint)

        paint.style = Paint.Style.FILL
        paint.textSize = (height / 14f).coerceAtLeast(12f)
        val line = paint.textSize * 1.3f
        canvas.drawText("DiPlay AA  ${width}x$height  ${dpi}dpi", 24f, 80f + line, paint)
        canvas.drawText("visible ${visible?.flattenToString() ?: "-"}", 24f, 80f + 2 * line, paint)
        canvas.drawText("stable ${stable?.flattenToString() ?: "-"}", 24f, 80f + 3 * line, paint)
        canvas.drawText(lastEvent, 24f, 80f + 4 * line, paint)
        val mode = if (pipeline != null) "H.264 -> MediaCodec -> car surface, %.0f fps".format(fps) else "canvas"
        canvas.drawText(mode, 24f, 80f + 5 * line, paint)
        canvas.drawText("Waiting for CarPlay. Open DiPlay on the phone and connect the iPhone.",
            24f, 80f + 6 * line, paint)

        paint.color = Color.argb(200, 255, 80, 80)
        for ((id, point) in pointers) {
            val cx = point[0] * width
            val cy = point[1] * height
            canvas.drawCircle(cx, cy, height / 14f, paint)
            paint.color = Color.WHITE
            canvas.drawText("$id", cx - paint.textSize / 4f, cy + paint.textSize / 3f, paint)
            paint.color = Color.argb(200, 255, 80, 80)
        }
    }

    private companion object {
        const val FRAME_MS = 33L
        const val CARPLAY_POLL_MS = 250L
    }
}
