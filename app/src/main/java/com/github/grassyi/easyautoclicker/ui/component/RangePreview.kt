package com.github.grassyi.easyautoclicker.ui.component

import android.content.res.Resources
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.dp
import com.github.grassyi.easyautoclicker.R
import com.github.grassyi.easyautoclicker.data.model.Action
import com.github.grassyi.easyautoclicker.data.model.RangeType
import kotlin.math.min

/**
 * 编辑页内的范围预览。
 *
 * 使用与 RandomPointGenerator / PickPointOverlay 相同的 radius/width/height 字段，
 * 仅按屏幕宽度等比缩放到预览区域中，保证所见即所得的语义一致。
 */
@Composable
fun RangePreview(action: Action, modifier: Modifier = Modifier) {
    val fillColor = colorResource(R.color.range_preview)
    val strokeColor = colorResource(R.color.range_stroke)
    val backgroundColor = colorResource(R.color.white)
    val shape = RoundedCornerShape(12.dp)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(180.dp)
            .clip(shape)
            .background(backgroundColor)
            .border(1.dp, strokeColor, shape)
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val maxSide = min(size.width, size.height)
        val referencePx = Resources.getSystem().displayMetrics.widthPixels.coerceAtLeast(1).toFloat()
        val scale = (maxSide / 2f) / referencePx

        when (action.rangeType) {
            RangeType.NONE -> {
                drawCircle(color = fillColor, radius = 18f, center = Offset(cx, cy))
                drawCircle(
                    color = strokeColor,
                    radius = 18f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2f)
                )
            }
            RangeType.CIRCLE -> {
                val radius = (action.radius * scale).coerceAtMost(maxSide / 2f)
                drawCircle(color = fillColor, radius = radius, center = Offset(cx, cy))
                drawCircle(
                    color = strokeColor,
                    radius = radius,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2f)
                )
            }
            RangeType.RECT -> {
                val width = (action.width * scale).coerceAtMost(size.width)
                val height = (action.height * scale).coerceAtMost(size.height)
                val topLeft = Offset(cx - width / 2f, cy - height / 2f)
                drawRect(color = fillColor, topLeft = topLeft, size = Size(width, height))
                drawRect(
                    color = strokeColor,
                    topLeft = topLeft,
                    size = Size(width, height),
                    style = Stroke(width = 2f)
                )
            }
        }
    }
}
