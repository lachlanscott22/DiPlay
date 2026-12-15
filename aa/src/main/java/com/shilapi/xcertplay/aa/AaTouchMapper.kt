package com.shilapi.xcertplay.aa

import kotlin.math.abs

/** Receives pointer events in 0..1 surface coordinates, the shape CarPlay touch input wants. */
interface PointerSink {
    fun down(id: Int, x: Float, y: Float)
    fun move(id: Int, x: Float, y: Float)
    fun up(id: Int)
}

/**
 * Turns the only gestures a car surface delivers (tap, scroll deltas, fling, scale) into pointer
 * down/move/up. The car sends no gesture end and no scroll position, so a drag starts at the last
 * tap (or the centre) and ends on fling or after [idleMs] without events; call [tick] regularly.
 */
class AaTouchMapper(private val sink: PointerSink, private val idleMs: Long = 150L) {
    private var width = 1f
    private var height = 1f
    private var anchorX = 0.5f
    private var anchorY = 0.5f

    private enum class Mode { NONE, DRAG, PINCH }
    private var mode = Mode.NONE
    private var dragX = 0f
    private var dragY = 0f
    private var pinchX = 0f
    private var pinchY = 0f
    private var pinchHalf = 0f
    private var lastEventMs = 0L

    fun setSize(widthPx: Int, heightPx: Int) {
        width = widthPx.coerceAtLeast(1).toFloat()
        height = heightPx.coerceAtLeast(1).toFloat()
    }

    fun onClick(x: Float, y: Float, nowMs: Long) {
        end()
        val nx = norm(x / width)
        val ny = norm(y / height)
        anchorX = nx
        anchorY = ny
        sink.down(0, nx, ny)
        sink.up(0)
        lastEventMs = nowMs
    }

    /** [distanceX]/[distanceY] follow GestureDetector: previous minus current, so the finger moves the other way. */
    fun onScroll(distanceX: Float, distanceY: Float, nowMs: Long) {
        if (mode == Mode.PINCH) end()
        if (mode == Mode.NONE) {
            mode = Mode.DRAG
            dragX = anchorX
            dragY = anchorY
            sink.down(0, dragX, dragY)
        }
        dragX = norm(dragX - distanceX / width)
        dragY = norm(dragY - distanceY / height)
        sink.move(0, dragX, dragY)
        lastEventMs = nowMs
    }

    fun onFling(nowMs: Long) {
        end()
        lastEventMs = nowMs
    }

    /** [scaleFactor] is the change since the last call, as ScaleGestureDetector reports it. */
    fun onScale(x: Float, y: Float, scaleFactor: Float, nowMs: Long) {
        if (mode == Mode.DRAG) end()
        if (mode == Mode.NONE) {
            mode = Mode.PINCH
            pinchHalf = START_HALF_SPAN
            pinchX = norm(x / width)
            pinchY = norm(y / height)
            sink.down(0, pinchLeft(), pinchY)
            sink.down(1, pinchRight(), pinchY)
        } else {
            pinchX = norm(x / width)
            pinchY = norm(y / height)
        }
        pinchHalf = (pinchHalf * scaleFactor).coerceIn(MIN_HALF_SPAN, MAX_HALF_SPAN)
        sink.move(0, pinchLeft(), pinchY)
        sink.move(1, pinchRight(), pinchY)
        lastEventMs = nowMs
    }

    /** Releases a gesture that went quiet. */
    fun tick(nowMs: Long) {
        if (mode != Mode.NONE && abs(nowMs - lastEventMs) >= idleMs) end()
    }

    fun end() {
        when (mode) {
            Mode.DRAG -> sink.up(0)
            Mode.PINCH -> {
                sink.up(1)
                sink.up(0)
            }
            Mode.NONE -> Unit
        }
        mode = Mode.NONE
    }

    private fun pinchLeft() = norm(pinchX - pinchHalf)
    private fun pinchRight() = norm(pinchX + pinchHalf)
    private fun norm(v: Float) = v.coerceIn(0f, 1f)

    private companion object {
        const val START_HALF_SPAN = 0.08f
        const val MIN_HALF_SPAN = 0.02f
        const val MAX_HALF_SPAN = 0.45f
    }
}
