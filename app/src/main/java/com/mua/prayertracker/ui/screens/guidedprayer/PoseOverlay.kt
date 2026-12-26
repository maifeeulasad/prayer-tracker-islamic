package com.mua.prayertracker.ui.screens.guidedprayer

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.mua.prayertracker.ui.theme.IslamicGreen
import com.mua.prayertracker.vision.Keypoint
import com.mua.prayertracker.vision.Point2D
import com.mua.prayertracker.vision.PoseFrame
import com.mua.prayertracker.vision.SkeletonEdge
import com.mua.prayertracker.vision.SkeletonEdges
import kotlin.math.min

/**
 * Draws the MoveNet pose on top of the camera preview. Keypoints below
 * [KEYPOINT_THRESHOLD] (the value the TF Hub tutorial uses) are skipped.
 *
 * The overlay assumes [PreviewView.ScaleType.FIT_CENTER] — same aspect
 * mapping both for the preview and this canvas, so bone coordinates line
 * up precisely.
 */
@Composable
fun PoseOverlay(
    pose: PoseFrame?,
    modifier: Modifier = Modifier,
    keypointThreshold: Float = KEYPOINT_THRESHOLD,
) {
    Canvas(modifier = modifier) {
        if (pose == null) return@Canvas
        val mapping = PoseCanvasMapping.compute(size, pose.sourceWidth, pose.sourceHeight)

        drawEdges(pose, mapping, SkeletonEdges.HEAD_AND_ARMS, Color(0xFFB3E5FC), keypointThreshold)
        drawEdges(pose, mapping, SkeletonEdges.TORSO, Color(0xFFFFE082), keypointThreshold)
        drawEdges(pose, mapping, SkeletonEdges.LEGS, Color(0xFFCE93D8), keypointThreshold)
        drawKeypoints(pose, mapping, keypointThreshold)
    }
}

private fun DrawScope.drawEdges(
    pose: PoseFrame,
    mapping: PoseCanvasMapping,
    edges: List<SkeletonEdge>,
    tint: Color,
    threshold: Float,
) {
    val stroke = Stroke(width = 4.dp.toPx())
    for (edge in edges) {
        val a = pose[edge.a]
        val b = pose[edge.b]
        if (a.score < threshold || b.score < threshold) continue
        drawLine(
            color = tint,
            start = mapping.toCanvas(a),
            end = mapping.toCanvas(b),
            strokeWidth = stroke.width,
        )
    }
}

private fun DrawScope.drawKeypoints(
    pose: PoseFrame,
    mapping: PoseCanvasMapping,
    threshold: Float,
) {
    val radius = 5.dp.toPx()
    for (keypoint in Keypoint.entries) {
        val p = pose[keypoint]
        if (p.score < threshold) continue
        drawCircle(
            color = IslamicGreen,
            radius = radius,
            center = mapping.toCanvas(p),
        )
    }
}

/**
 * Maps a pose keypoint (normalized to the source frame) to a canvas
 * coordinate assuming FIT_CENTER aspect mapping.
 */
internal data class PoseCanvasMapping(
    val offsetX: Float,
    val offsetY: Float,
    val displayWidth: Float,
    val displayHeight: Float,
) {
    fun toCanvas(point: Point2D): Offset = Offset(
        x = offsetX + point.x * displayWidth,
        y = offsetY + point.y * displayHeight,
    )

    companion object {
        fun compute(canvasSize: Size, sourceWidth: Int, sourceHeight: Int): PoseCanvasMapping {
            if (sourceWidth <= 0 || sourceHeight <= 0) {
                return PoseCanvasMapping(0f, 0f, canvasSize.width, canvasSize.height)
            }
            val scale = min(
                canvasSize.width / sourceWidth.toFloat(),
                canvasSize.height / sourceHeight.toFloat(),
            )
            val displayW = sourceWidth * scale
            val displayH = sourceHeight * scale
            return PoseCanvasMapping(
                offsetX = (canvasSize.width - displayW) / 2f,
                offsetY = (canvasSize.height - displayH) / 2f,
                displayWidth = displayW,
                displayHeight = displayH,
            )
        }
    }
}

/**
 * Matches the MoveNet tutorial's `keypoint_threshold = 0.11`. We keep it
 * conservative — anything lower draws noise over the preview.
 */
internal const val KEYPOINT_THRESHOLD: Float = 0.11f
