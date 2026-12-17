package com.github.grassyi.easyautoclicker.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.github.grassyi.easyautoclicker.AppContainer
import com.github.grassyi.easyautoclicker.ui.screen.ActionEditorScreen
import com.github.grassyi.easyautoclicker.ui.screen.ActionListScreen
import com.github.grassyi.easyautoclicker.ui.screen.PermissionGuideScreen

private const val ROUTE_PERMISSION = "permission"
private const val ROUTE_LIST = "list"
private const val ROUTE_EDITOR = "editor"

/**
 * 应用导航图：权限引导 → 动作列表 → 动作编辑。
 */
@Composable
fun AppNavigation(container: AppContainer) {
    val navController = rememberNavController()

    val mainViewModel: MainViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                MainViewModel(container.repository, container.controller)
            }
        }
    )

    // 用户可能从系统设置返回，onResume 时重新查询无障碍服务状态。
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                mainViewModel.refreshAccessibility()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val startDestination = if (container.bridge.isConnected()) ROUTE_LIST else ROUTE_PERMISSION

    NavHost(navController = navController, startDestination = startDestination) {
        composable(ROUTE_PERMISSION) {
            val enabled by mainViewModel.accessibilityEnabled.collectAsState()
            PermissionGuideScreen(
                enabled = enabled,
                onEnter = {
                    navController.navigate(ROUTE_LIST) {
                        popUpTo(ROUTE_PERMISSION) { inclusive = true }
                    }
                }
            )
        }

        composable(ROUTE_LIST) {
            ActionListScreen(
                viewModel = mainViewModel,
                onAddAction = { navController.navigate("$ROUTE_EDITOR/-1") },
                onEditAction = { id -> navController.navigate("$ROUTE_EDITOR/$id") }
            )
        }

        composable("$ROUTE_EDITOR/{actionId}") { entry ->
            val actionId = entry.arguments?.getString("actionId")?.toLongOrNull() ?: -1L
            val editorViewModel: ActionEditorViewModel = viewModel(
                key = "editor_$actionId",
                factory = viewModelFactory {
                    initializer {
                        ActionEditorViewModel(container.repository, container.validator)
                    }
                }
            )
            LaunchedEffect(actionId) {
                if (actionId >= 0) editorViewModel.load(actionId)
            }
            ActionEditorScreen(
                viewModel = editorViewModel,
                container = container,
                isNew = actionId < 0,
                onSave = { navController.popBackStack() },
                onCancel = { navController.popBackStack() }
            )
        }
    }
}
