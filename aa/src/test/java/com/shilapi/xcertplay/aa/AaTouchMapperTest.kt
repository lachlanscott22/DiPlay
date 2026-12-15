package com.shilapi.xcertplay.aa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AaTouchMapperTest {
    private class Recorder : PointerSink {
        val log = mutableListOf<String>()
        override fun down(id: Int, x: Float, y: Float) { log += "down$id" }
        override fun move(id: Int, x: Float, y: Float) { log += "move$id" }
        override fun up(id: Int) { log += "up$id" }
    }

    private fun mapper(r: Recorder) = AaTouchMapper(r).apply { setSize(800, 480) }

    @Test fun tapIsDownThenUp() {
        val r = Recorder()
        mapper(r).onClick(400f, 240f, 0)
        assertEquals(listOf("down0", "up0"), r.log)
    }

    @Test fun scrollStartsOneFingerDragAndIdleReleasesIt() {
        val r = Recorder()
        val m = mapper(r)
        m.onScroll(10f, 0f, 0)
        m.onScroll(10f, 0f, 20)
        m.tick(100)
        assertEquals(listOf("down0", "move0", "move0"), r.log)
        m.tick(400)
        assertEquals("up0", r.log.last())
    }

    @Test fun flingEndsDrag() {
        val r = Recorder()
        val m = mapper(r)
        m.onScroll(5f, 5f, 0)
        m.onFling(10)
        assertEquals("up0", r.log.last())
    }

    @Test fun scaleUsesTwoPointersAndReleasesBoth() {
        val r = Recorder()
        val m = mapper(r)
        m.onScale(400f, 240f, 1.1f, 0)
        m.tick(500)
        assertEquals(listOf("down0", "down1", "move0", "move1", "up1", "up0"), r.log)
    }

    @Test fun dragMovesOppositeToDistance() {
        var y = 0f
        val m = AaTouchMapper(object : PointerSink {
            override fun down(id: Int, x: Float, yy: Float) { y = yy }
            override fun move(id: Int, x: Float, yy: Float) { y = yy }
            override fun up(id: Int) {}
        }).apply { setSize(800, 480) }
        m.onScroll(0f, -48f, 0) // distance negative: finger moved down
        assertTrue(y > 0.5f)
    }
}
