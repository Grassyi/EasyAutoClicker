package com.github.grassyi.easyautoclicker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.github.grassyi.easyautoclicker.ui.AppNavigation
import com.github.grassyi.easyautoclicker.ui.theme.EasyAutoClickerTheme

/**
 * 单 Activity 入口，全部界面由 Compose Navigation 承载。
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            EasyAutoClickerTheme {
                val container = (application as EasyAutoClickerApp).container
                AppNavigation(container)
            }
        }
    }
}
