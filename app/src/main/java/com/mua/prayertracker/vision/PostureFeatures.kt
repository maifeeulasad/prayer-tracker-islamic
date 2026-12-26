package com.mua.prayertracker.vision

/**
 * Geometric features derived from a single [PoseFrame].
 *
 * All coordinates are normalized to the source frame (0..1). All angles
 * are degrees.
 *
 * - [torsoAngleFromVertical] — 0° upright, 90° horizontal, scale-free.
 * - [hipFlexionAngle] — three-point angle at the hip midpoint
 *   (shoulder-mid → hip-mid → knee-mid). ~180° standing straight,
 *   ~90° bowed or sitting on the heels.
 * - [kneeAngle] — three-point angle at the knee (hip-mid → knee-mid →
 *   ankle-mid). ~180° standing straight, <100° kneeling / sitting.
 * - [headY], [hipY], [shoulderY] — vertical positions, image y-axis
 *   (0 at the top of the frame, 1 at the bottom).
 * - [torsoVisibility] — min score of the four torso keypoints (both
 *   shoulders + both hips). Used as the bail-out signal: if the trunk
 *   isn't visible we don't trust any angle.
 * - [trackedCount] — keypoints at or above [PoseFrame.DEFAULT_TRACK_THRESHOLD].
 * - [confidence] — mean score of the keypoints the classifier leans on
 *   most heavily (torso + knees). Fed to the [StablePostureGate] later.
 */
data class PostureFeatures(
    val torsoAngleFromVertical: Float,
    val hipFlexionAngle: Float,
    val kneeAngle: Float,
    val headY: Float,
    val hipY: Float,
    val shoulderY: Float,
    val torsoVisibility: Float,
    val trackedCount: Int,
    val confidence: Float,
) {
    companion object {
        /**
         * Features for a frame too poor to be worth classifying. Anywhere
         * the extractor bails, it returns this and the classifier reports
         * `UNKNOWN`.
         */
        val UNKNOWN: PostureFeatures = PostureFeatures(
            torsoAngleFromVertical = Float.NaN,
            hipFlexionAngle = Float.NaN,
            kneeAngle = Float.NaN,
            headY = Float.NaN,
            hipY = Float.NaN,
            shoulderY = Float.NaN,
            torsoVisibility = 0f,
            trackedCount = 0,
            confidence = 0f,
        )
    }
}

/**
 * Extracts [PostureFeatures] from a [PoseFrame].
 *
 * Returns [PostureFeatures.UNKNOWN] when the torso isn't visible enough —
 * every subsequent classifier is free to assume the trunk points exist.
 */
object PostureFeatureExtractor {

    const val MIN_TORSO_VISIBILITY: Float = 0.3f
    const val MIN_TRACKED_KEYPOINTS: Int = 8

    fun extract(pose: PoseFrame): PostureFeatures {
        val leftShoulder = pose[Keypoint.LEFT_SHOULDER]
        val rightShoulder = pose[Keypoint.RIGHT_SHOULDER]
        val leftHip = pose[Keypoint.LEFT_HIP]
        val rightHip = pose[Keypoint.RIGHT_HIP]

        val torsoVisibility = minOf(
            leftShoulder.score,
            rightShoulder.score,
            leftHip.score,
            rightHip.score,
        )
        val tracked = pose.tracked()
        if (torsoVisibility < MIN_TORSO_VISIBILITY || tracked < MIN_TRACKED_KEYPOINTS) {
            return PostureFeatures.UNKNOWN
        }

        val shoulderMid = Geometry.midpoint(leftShoulder, rightShoulder)
        val hipMid = Geometry.midpoint(leftHip, rightHip)

        val leftKnee = pose[Keypoint.LEFT_KNEE]
        val rightKnee = pose[Keypoint.RIGHT_KNEE]
        val leftAnkle = pose[Keypoint.LEFT_ANKLE]
        val rightAnkle = pose[Keypoint.RIGHT_ANKLE]
        val kneeMid = Geometry.midpoint(leftKnee, rightKnee)
        val ankleMid = Geometry.midpoint(leftAnkle, rightAnkle)

        val torsoAngle = Geometry.angleFromVertical(from = hipMid, to = shoulderMid)
        val hipFlexion = Geometry.angleAt(shoulderMid, hipMid, kneeMid)
        val knee = Geometry.angleAt(hipMid, kneeMid, ankleMid)

        val confidence = Geometry.meanScore(
            leftShoulder, rightShoulder, leftHip, rightHip, leftKnee, rightKnee,
        ).coerceIn(0f, 1f)

        return PostureFeatures(
            torsoAngleFromVertical = torsoAngle,
            hipFlexionAngle = hipFlexion,
            kneeAngle = knee,
            headY = pose[Keypoint.NOSE].y,
            hipY = hipMid.y,
            shoulderY = shoulderMid.y,
            torsoVisibility = torsoVisibility,
            trackedCount = tracked,
            confidence = confidence,
        )
    }
}
