package com.github.grassyi.easyautoclicker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.colorResource
import com.github.grassyi.easyautoclicker.R

/**
 * 全局 Material 3 主题。颜色统一取自 res/values/colors.xml，保证与 XML 资源同源。
 */
@Composable
fun EasyAutoClickerTheme(content: @Composable () -> Unit) {
    val colors = lightColorScheme(
        primary = colorResource(R.color.primary),
        onPrimary = colorResource(R.color.white),
        primaryContainer = colorResource(R.color.primary_dark),
        onPrimaryContainer = colorResource(R.color.white),
        secondary = colorResource(R.color.accent),
        surface = colorResource(R.color.surface),
        onSurface = colorResource(R.color.on_surface),
        error = colorResource(R.color.error)
    )
    MaterialTheme(
        colorScheme = colors,
        typography = Typography(),
        content = content
    )
}
