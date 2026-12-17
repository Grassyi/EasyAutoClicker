package com.github.grassyi.easyautoclicker.data.validator

import android.content.Context
import com.github.grassyi.easyautoclicker.R
import com.github.grassyi.easyautoclicker.data.model.Action
import com.github.grassyi.easyautoclicker.data.model.ActionType
import com.github.grassyi.easyautoclicker.data.model.RangeType
import com.github.grassyi.easyautoclicker.data.model.ValidationResult

/**
 * 动作参数校验器。所有错误文案来自 strings.xml，保证中文文案集中管理。
 */
class ActionValidator(private val context: Context) {

    /** 校验单个动作，返回第一条命中的错误。 */
    fun validate(action: Action): ValidationResult {
        if (action.centerX < 0f || action.centerY < 0f) {
            return ValidationResult.error(context.getString(R.string.error_coordinate_negative))
        }
        if (action.clickDurationMs <= 0L || action.swipeDurationMs <= 0L) {
            return ValidationResult.error(context.getString(R.string.error_duration_positive))
        }
        if (action.delayMs < 0L) {
            return ValidationResult.error(context.getString(R.string.error_delay_negative))
        }
        if (action.useRandomDelay) {
            if (action.delayMinMs < 0L || action.delayMaxMs < 0L) {
                return ValidationResult.error(context.getString(R.string.error_delay_negative))
            }
            if (action.delayMaxMs < action.delayMinMs) {
                return ValidationResult.error(context.getString(R.string.error_delay_range))
            }
        }
        if (action.rangeType == RangeType.CIRCLE && action.radius < 0f) {
            return ValidationResult.error(context.getString(R.string.error_radius_negative))
        }
        if (action.rangeType == RangeType.RECT && (action.width < 0f || action.height < 0f)) {
            return ValidationResult.error(context.getString(R.string.error_size_negative))
        }
        if (action.type == ActionType.SWIPE &&
            (action.swipeStartX < 0f || action.swipeStartY < 0f ||
                action.swipeEndX < 0f || action.swipeEndY < 0f)
        ) {
            return ValidationResult.error(context.getString(R.string.error_swipe_end))
        }
        return ValidationResult.ok()
    }
}
