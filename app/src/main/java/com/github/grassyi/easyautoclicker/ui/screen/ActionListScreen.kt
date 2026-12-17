package com.github.grassyi.easyautoclicker.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.grassyi.easyautoclicker.R
import com.github.grassyi.easyautoclicker.ui.MainViewModel
import com.github.grassyi.easyautoclicker.ui.component.ActionCard

/**
 * 动作列表主页：状态条、动作卡片列表、添加与启动/停止。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionListScreen(
    viewModel: MainViewModel,
    onAddAction: () -> Unit,
    onEditAction: (Long) -> Unit
) {
    val actions by viewModel.actions.collectAsState()
    val runState by viewModel.runState.collectAsState()
    val enabled by viewModel.accessibilityEnabled.collectAsState()

    val serviceText = stringResource(R.string.status_label) + ": " +
        stringResource(if (enabled) R.string.status_ready else R.string.status_not_enabled)
    val runText = if (runState.running) {
        stringResource(R.string.status_running)
    } else {
        stringResource(R.string.status_stopped)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    Text(
                        text = "$serviceText · $runText",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(end = 16.dp)
                    )
                }
            )
        },
        bottomBar = {
            Surface(tonalElevation = 2.dp) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (runState.message != null) {
                        Text(
                            text = runState.message.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            onClick = onAddAction
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_add),
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.add_action))
                        }
                        Button(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (runState.running) viewModel.stop() else viewModel.start()
                            }
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (runState.running) R.drawable.ic_stop else R.drawable.ic_play
                                ),
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                stringResource(if (runState.running) R.string.stop else R.string.start)
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        if (actions.isEmpty()) {
            Box(
                modifier = Modifier
                    .padding(padding)
                    .padding(24.dp)
                    .fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.action_list_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .padding(padding)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(items = actions, key = { _, action -> action.id }) { index, action ->
                    ActionCard(
                        index = index,
                        action = action,
                        canMoveUp = index > 0,
                        canMoveDown = index < actions.lastIndex,
                        onUp = { viewModel.moveAction(action.id, -1) },
                        onDown = { viewModel.moveAction(action.id, 1) },
                        onEdit = { onEditAction(action.id) },
                        onDelete = { viewModel.deleteAction(action.id) }
                    )
                }
            }
        }
    }
}
