package com.shilapi.xcertplay

import android.view.Surface
import com.shilapi.xcertplay.airplay.AirPlayContact

/**
 * Lets a second screen, such as the Android Auto surface of the :aa module, show the running CarPlay
 * session and drive its touch input. [CarPlayHostActivity] still owns the session; this object adopts
 * its retained controller and video sink (see CarPlayBackgroundSession) and takes over the main video
 * surface while one is attached.
 *
 * Start order matters: the iPhone is told the video size when CarPlay starts, so the external screen
 * reports its size ([setTargetSize]) first and the host then starts CarPlay at that size.
 */
object ExternalDisplayBridge {
    /** The main screen's stream type: CarPlayHostActivity.SCREEN_TYPE_MAIN, whose companion is private. */
    private const val MAIN_SCREEN_TYPE = 110

    @Volatile private var target: Pair<Int, Int>? = null
    @Volatile private var attached: Surface? = null

    /** The host calls this to repaint its own surface after the external one goes. */
    @Volatile internal var hostReattach: (() -> Unit)? = null

    /** The host calls this to ask CarPlay for the size now in force, so a running session reconnects at it. */
    @Volatile internal var hostResize: (() -> Unit)? = null

    /** Where touch goes; replaceable for tests. */
    @Volatile internal var touchSender: (List<AirPlayContact>) -> Boolean = { contacts ->
        CarPlayBackgroundSession.snapshot()?.controller?.sendTouch(contacts) ?: false
    }

    private val pointers = LinkedHashMap<Int, Pair<Double, Double>>()

    /** Size in pixels of the external screen, or null to follow the host window. */
    fun setTargetSize(width: Int, height: Int) {
        val next = if (width > 0 && height > 0) width to height else null
        if (next == target) return
        target = next
        hostResize?.invoke()
    }

    fun clearTargetSize() = setTargetSize(0, 0)

    /** The host's own window size, or the external screen's while one is attached. */
    internal fun displaySize(width: Int, height: Int): Pair<Int, Int> = target ?: (width to height)

    /** True once the host has a running session whose video can be shown elsewhere. */
    fun hasSession(): Boolean = CarPlayBackgroundSession.snapshot() != null

    /** Shows the main CarPlay video on [surface]. False when no session is running yet. */
    fun attach(surface: Surface): Boolean {
        attached = surface
        val snapshot = CarPlayBackgroundSession.snapshot() ?: return false
        snapshot.sink.setSurface(MAIN_SCREEN_TYPE, surface)
        return true
    }

    /** Stops drawing on [surface]; returns after the decoder has let go of it. */
    fun detach(surface: Surface) {
        if (attached === surface) attached = null
        releaseAllTouches()
        CarPlayBackgroundSession.snapshot()?.sink?.beginSurfaceDetach(surface, parkMain = false)?.await()
        hostReattach?.invoke()
    }

    /** The surface the host should draw on: the external one while attached. */
    internal fun surfaceFor(hostSurface: Surface): Surface = attached ?: hostSurface

    @Synchronized
    fun pointerDown(id: Int, x: Float, y: Float) {
        pointers[id] = x.toDouble() to y.toDouble()
        sendLocked(null)
    }

    @Synchronized
    fun pointerMove(id: Int, x: Float, y: Float) {
        if (!pointers.containsKey(id)) return
        pointers[id] = x.toDouble() to y.toDouble()
        sendLocked(null)
    }

    /** A lifted finger is reported once with down = false, like a MotionEvent's pointer-up. */
    @Synchronized
    fun pointerUp(id: Int) {
        if (!pointers.containsKey(id)) return
        sendLocked(id)
        pointers.remove(id)
    }

    @Synchronized
    fun releaseAllTouches() {
        if (pointers.isEmpty()) return
        pointers.clear()
        touchSender(emptyList())
    }

    private fun sendLocked(lifted: Int?) {
        val contacts = pointers.map { (id, p) -> AirPlayContact(id, p.first, p.second, down = id != lifted) }
        touchSender(contacts)
    }
}
