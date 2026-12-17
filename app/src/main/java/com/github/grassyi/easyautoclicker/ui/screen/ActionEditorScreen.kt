package com.github.grassyi.easyautoclicker.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.github.grassyi.easyautoclicker.AppContainer
import com.github.grassyi.easyautoclicker.R
import com.github.grassyi.easyautoclicker.data.model.ActionType
import com.github.grassyi.easyautoclicker.data.model.RangeType
import com.github.grassyi.easyautoclicker.data.model.labelResId
import com.github.grassyi.easyautoclicker.ui.ActionEditorViewModel
import com.github.grassyi.easyautoclicker.ui.component.RangePreview

private const val PICK_CENTER = "center"
private const val PICK_START = "start"
private const val PICK_END = "end"
private const val MAX_RANGE = 2000f

/**
 * 动作编辑页：类型、取点、范围、时序参数与实时预览。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionEditorScreen(
    viewModel: ActionEditorViewModel,
    container: AppContainer,
    isNew: Boolean,
    onSave: () -> Unit,
    onCancel: () -> Unit
) {
    val draft by viewModel.draft.collectAsState()
    val validation by viewModel.validation.collectAsState()
    var pickTarget by rememberSaveable { mutableStateOf(PICK_CENTER) }
    var serviceMissing by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            if (isNew) R.string.editor_new_title else R.string.editor_title
                        )
                    )
                }
            )
        },
        bottomBar = {
            Surface(tonalElevation = 2.dp) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        onClick = onCancel
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                    Button(
                        modifier = Modifier.weight(1f),
                        enabled = validation.valid,
                        onClick = {
                            if (viewModel.save()) onSave()
                        }
                    ) {
                        Text(stringResource(R.string.save))
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 动作类型
            Text(
                text = stringResource(R.string.label_action_type),
                style = MaterialTheme.typography.titleSmall
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionType.values().forEach { type ->
                    FilterChip(
                        selected = draft.type == type,
                        onClick = { viewModel.setType(type) },
                        label = { Text(stringResource(type.labelResId())) }
                    )
                }
            }

            // 屏幕取点：必须从无障碍服务的 WindowManager 添加覆盖层
            val openPicker: (String) -> Unit = { target ->
                val service = container.bridge.getService()
                if (service == null) {
                    serviceMissing = true
                } else {
                    serviceMissing = false
                    pickTarget = target
                    service.openPickPointOverlay(draft) { point ->
                        when (pickTarget) {
                            PICK_START -> viewModel.setStart(point.x, point.y)
                            PICK_END -> viewModel.setEnd(point.x, point.y)
                            else -> viewModel.setCenter(point.x, point.y)
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        openPicker(if (draft.type == ActionType.SWIPE) PICK_START else PICK_CENTER)
                    }
                ) {
                    Text(
                        stringResource(
                            if (draft.type == ActionType.SWIPE) R.string.hint_pick_start else R.string.hint_point
                        )
                    )
                }
                if (draft.type == ActionType.SWIPE) {
                    Button(
                        modifier = Modifier.weight(1f),
                        onClick = { openPicker(PICK_END) }
                    ) {
                        Text(stringResource(R.string.hint_pick_end))
                    }
                }
            }
            Text(
                text = stringResource(R.string.hint_tap_to_pick),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (serviceMissing) {
                Text(
                    text = stringResource(R.string.error_service_not_connected),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            // 坐标（取点后回填，只读展示）
            if (draft.type == ActionType.SWIPE) {
                Text("${stringResource(R.string.hint_pick_start)}: (${draft.swipeStartX.toInt()}, ${draft.swipeStartY.toInt()})")
                Text("${stringResource(R.string.hint_pick_end)}: (${draft.swipeEndX.toInt()}, ${draft.swipeEndY.toInt()})")
            } else {
                Text("${stringResource(R.string.label_x)} ${draft.centerX.toInt()} · ${stringResource(R.string.label_y)} ${draft.centerY.toInt()}")
            }

            // 范围：滑动Adjust时实时重绘预览
            if (draft.type != ActionType.SWIPE) {
                Text(
                    text = stringResource(R.string.label_range_type),
                    style = MaterialTheme.typography.titleSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RangeType.values().forEach { range ->
                        FilterChip(
                            selected = draft.rangeType == range,
                            onClick = { viewModel.setRange(range, draft.radius, draft.height) },
                            label = { Text(stringResource(range.labelResId())) }
                        )
                    }
                }

                if (draft.rangeType == RangeType.CIRCLE) {
                    Text("${stringResource(R.string.label_radius)}: ${draft.radius.toInt()}")
                    Slider(
                        value = draft.radius.coerceIn(0f, MAX_RANGE),
                        onValueChange = { value ->
                            viewModel.setRange(RangeType.CIRCLE, value, draft.height)
                        },
                        valueRange = 0f..MAX_RANGE
                    )
                }
                if (draft.rangeType == RangeType.RECT) {
                    Text("${stringResource(R.string.label_width)}: ${draft.width.toInt()}")
                    Slider(
                        value = draft.width.coerceIn(0f, MAX_RANGE),
                        onValueChange = { value ->
                            viewModel.setRange(RangeType.RECT, value, draft.height)
                        },
                        valueRange = 0f..MAX_RANGE
                    )
                    Text("${stringResource(R.string.label_height)}: ${draft.height.toInt()}")
                    Slider(
                        value = draft.height.coerceIn(0f, MAX_RANGE),
                        onValueChange = { value ->
                            viewModel.setRange(RangeType.RECT, draft.width, value)
                        },
                        valueRange = 0f..MAX_RANGE
                    )
                }

                RangePreview(action = draft)
            }

            // 延时：固定值或随机区间
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(stringResource(R.string.label_random_delay))
                Switch(
                    checked = draft.useRandomDelay,
                    onCheckedChange = { checked ->
                        viewModel.setDelay(checked, draft.delayMinMs, draft.delayMaxMs)
                    }
                )
            }
            if (draft.useRandomDelay) {
                NumberField(
                    label = stringResource(R.string.label_delay_min),
                    value = draft.delayMinMs,
                    onValueChange = { value ->
                        viewModel.setDelay(true, value, draft.delayMaxMs)
                    }
                )
                NumberField(
                    label = stringResource(R.string.label_delay_max),
                    value = draft.delayMaxMs,
                    onValueChange = { value ->
                        viewModel.setDelay(true, draft.delayMinMs, value)
                    }
                )
            } else {
                NumberField(
                    label = stringResource(R.string.label_delay),
                    value = draft.delayMs,
                    onValueChange = { value -> viewModel.setFixedDelay(value) }
                )
            }

            // 时长
            NumberField(
                label = stringResource(R.string.label_click_duration),
                value = draft.clickDurationMs,
                onValueChange = { value -> viewModel.setDurations(value, draft.swipeDurationMs) }
            )
            NumberField(
                label = stringResource(R.string.label_swipe_duration),
                value = draft.swipeDurationMs,
                onValueChange = { value -> viewModel.setDurations(draft.clickDurationMs, value) }
            )

            if (!validation.valid && validation.errorMessage != null) {
                Text(
                    text = validation.errorMessage.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

/** 数字输入框，输入非法时回退为 0。 */
@Composable
private fun NumberField(
    label: String,
    value: Long,
    onValueChange: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    androidx.compose.material3.OutlinedTextField(
        value = value.toString(),
        onValueChange = { text -> onValueChange(text.toLongOrNull() ?: 0L) },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = modifier.fillMaxWidth()
    )
}
