package com.mua.prayertracker.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkeletonEdgesTest {

    @Test
    fun totalEdgesMatchTheMoveNetTutorial() {
        assertEquals(18, SkeletonEdges.ALL.size)
        assertEquals(10, SkeletonEdges.HEAD_AND_ARMS.size)
        assertEquals(4, SkeletonEdges.TORSO.size)
        assertEquals(4, SkeletonEdges.LEGS.size)
    }

    @Test
    fun edgesDoNotReferenceUnknownKeypoints() {
        for (edge in SkeletonEdges.ALL) {
            assertTrue(edge.a.index in 0 until Keypoint.COUNT)
            assertTrue(edge.b.index in 0 until Keypoint.COUNT)
            assertTrue("edge connects a keypoint to itself: $edge", edge.a != edge.b)
        }
    }
}
