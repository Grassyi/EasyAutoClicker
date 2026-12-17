package com.github.grassyi.easyautoclicker.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.grassyi.easyautoclicker.R
import com.github.grassyi.easyautoclicker.data.model.Action
import com.github.grassyi.easyautoclicker.data.model.ActionType
import com.github.grassyi.easyautoclicker.data.model.RangeType
import com.github.grassyi.easyautoclicker.data.model.iconResId
import com.github.grassyi.easyautoclicker.data.model.labelResId

/**
 * 列表中的单个动作卡片：序号、类型图标、参数摘要与四个操作按钮。
 */
@Composable
fun ActionCard(
    index: Int,
    action: Action,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${index + 1}",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(12.dp))
            Icon(
                painter = painterResource(action.type.iconResId()),
                contentDescription = stringResource(action.type.labelResId()),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.action_index, index + 1),
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = actionSummary(action),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onUp, enabled = canMoveUp) {
                Icon(
                    painter = painterResource(R.drawable.ic_up),
                    contentDescription = stringResource(R.string.move_up)
                )
            }
            IconButton(onClick = onDown, enabled = canMoveDown) {
                Icon(
                    painter = painterResource(R.drawable.ic_down),
                    contentDescription = stringResource(R.string.move_down)
                )
            }
            IconButton(onClick = onEdit) {
                Icon(
                    painter = painterResource(R.drawable.ic_edit),
                    contentDescription = stringResource(R.string.edit)
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = stringResource(R.string.delete)
                )
            }
        }
    }
}

/** 动作参数摘要，文案来自 strings.xml。 */
@Composable
fun actionSummary(action: Action): String {
    return when (action.type) {
        ActionType.SINGLE_CLICK -> stringResource(
            R.string.action_summary_click,
            action.centerX.toInt(),
            action.centerY.toInt()
        )
        ActionType.RANDOM_CLICK -> when (action.rangeType) {
            RangeType.CIRCLE -> stringResource(
                R.string.action_summary_random_circle,
                action.centerX.toInt(),
                action.centerY.toInt(),
                action.radius.toInt()
            )
            RangeType.RECT -> stringResource(
                R.string.action_summary_random_rect,
                action.centerX.toInt(),
                action.centerY.toInt(),
                action.width.toInt(),
                action.height.toInt()
            )
            RangeType.NONE -> stringResource(
                R.string.action_summary_click,
                action.centerX.toInt(),
                action.centerY.toInt()
            )
        }
        ActionType.SWIPE -> stringResource(
            R.string.action_summary_swipe,
            action.swipeStartX.toInt(),
            action.swipeStartY.toInt(),
            action.swipeEndX.toInt(),
            action.swipeEndY.toInt()
        )
    }
}
