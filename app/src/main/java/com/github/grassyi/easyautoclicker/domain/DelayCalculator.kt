package com.github.grassyi.easyautoclicker.domain

import com.github.grassyi.easyautoclicker.data.model.Action
import kotlin.random.Random

/**
 * 延时计算器。固定值直接返回；随机值在 [min, max] 闭区间内均匀取样。
 */
class DelayCalculator {

    /** 计算该动作执行前需要等待的毫秒数。 */
    fun computeDelay(action: Action): Long {
        if (!action.useRandomDelay) {
            return action.delayMs.coerceAtLeast(0L)
        }
        val min = action.delayMinMs
        val max = action.delayMaxMs
        if (min < 0L || max < min) {
            return action.delayMs.coerceAtLeast(0L)
        }
        // Random.nextLong 的上界是开区间，因此 +1 以包含 max；
        // 当 max 为 Long.MAX_VALUE 时防止溢出，退化为 [min, MAX_VALUE)。
        val upperExclusive = if (max == Long.MAX_VALUE) Long.MAX_VALUE else max + 1L
        if (upperExclusive <= min) {
            return min
        }
        return Random.nextLong(min, upperExclusive)
    }
}
