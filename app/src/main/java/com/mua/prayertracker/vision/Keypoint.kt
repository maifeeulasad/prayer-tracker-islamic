package com.mua.prayertracker.vision

/**
 * The 17 COCO body keypoints MoveNet SinglePose emits, in the index order
 * TensorFlow Hub documents for both Lightning and Thunder.
 *
 * Reference: https://www.tensorflow.org/hub/tutorials/movenet
 */
enum class Keypoint(val index: Int) {
    NOSE(0),
    LEFT_EYE(1),
    RIGHT_EYE(2),
    LEFT_EAR(3),
    RIGHT_EAR(4),
    LEFT_SHOULDER(5),
    RIGHT_SHOULDER(6),
    LEFT_ELBOW(7),
    RIGHT_ELBOW(8),
    LEFT_WRIST(9),
    RIGHT_WRIST(10),
    LEFT_HIP(11),
    RIGHT_HIP(12),
    LEFT_KNEE(13),
    RIGHT_KNEE(14),
    LEFT_ANKLE(15),
    RIGHT_ANKLE(16);

    companion object {
        const val COUNT: Int = 17

        private val BY_INDEX = entries.sortedBy { it.index }

        fun byIndex(index: Int): Keypoint = BY_INDEX[index]
    }
}

/** Two keypoints joined by a skeleton bone. */
data class SkeletonEdge(val a: Keypoint, val b: Keypoint)

/**
 * The 18 skeleton edges the MoveNet tutorial draws. Head / arms / torso /
 * legs are kept as separate lists so the overlay can tint them.
 */
object SkeletonEdges {
    val HEAD_AND_ARMS: List<SkeletonEdge> = listOf(
        SkeletonEdge(Keypoint.NOSE, Keypoint.LEFT_EYE),
        SkeletonEdge(Keypoint.NOSE, Keypoint.RIGHT_EYE),
        SkeletonEdge(Keypoint.LEFT_EYE, Keypoint.LEFT_EAR),
        SkeletonEdge(Keypoint.RIGHT_EYE, Keypoint.RIGHT_EAR),
        SkeletonEdge(Keypoint.NOSE, Keypoint.LEFT_SHOULDER),
        SkeletonEdge(Keypoint.NOSE, Keypoint.RIGHT_SHOULDER),
        SkeletonEdge(Keypoint.LEFT_SHOULDER, Keypoint.LEFT_ELBOW),
        SkeletonEdge(Keypoint.LEFT_ELBOW, Keypoint.LEFT_WRIST),
        SkeletonEdge(Keypoint.RIGHT_SHOULDER, Keypoint.RIGHT_ELBOW),
        SkeletonEdge(Keypoint.RIGHT_ELBOW, Keypoint.RIGHT_WRIST),
    )

    val TORSO: List<SkeletonEdge> = listOf(
        SkeletonEdge(Keypoint.LEFT_SHOULDER, Keypoint.RIGHT_SHOULDER),
        SkeletonEdge(Keypoint.LEFT_SHOULDER, Keypoint.LEFT_HIP),
        SkeletonEdge(Keypoint.RIGHT_SHOULDER, Keypoint.RIGHT_HIP),
        SkeletonEdge(Keypoint.LEFT_HIP, Keypoint.RIGHT_HIP),
    )

    val LEGS: List<SkeletonEdge> = listOf(
        SkeletonEdge(Keypoint.LEFT_HIP, Keypoint.LEFT_KNEE),
        SkeletonEdge(Keypoint.LEFT_KNEE, Keypoint.LEFT_ANKLE),
        SkeletonEdge(Keypoint.RIGHT_HIP, Keypoint.RIGHT_KNEE),
        SkeletonEdge(Keypoint.RIGHT_KNEE, Keypoint.RIGHT_ANKLE),
    )

    val ALL: List<SkeletonEdge> = HEAD_AND_ARMS + TORSO + LEGS
}
