package com.workbox.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.workbox.app.automation.CommandParser
import com.workbox.app.automation.Step
import com.workbox.app.automation.WorkBoxAccessibilityService

/** Ready-made examples; tapping one fills the Work box. */
private val examples = listOf(
    "Open an app" to "open youtube",
    "Wait & scroll" to "open youtube\nwait 3 seconds\nscroll down",
    "System actions" to "open settings\ngo back\nopen recents",
    "Open a website" to "open example.com",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkBoxScreen(
    onOpenAccessibilitySettings: () -> Unit,
    vm: WorkBoxViewModel = viewModel(),
) {
    val status by vm.status.collectAsStateWithLifecycle()
    val log by vm.log.collectAsStateWithLifecycle()
    val steps = remember(vm.taskText) { CommandParser.parse(vm.taskText) }

    val connected = status != WorkBoxAccessibilityService.Status.DISCONNECTED
    val running = status == WorkBoxAccessibilityService.Status.RUNNING

    Scaffold(
        topBar = { CenterAlignedTopAppBar(title = { Text("WorkBox") }) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!connected) {
                ServiceBanner(onOpenAccessibilitySettings)
            }

            OutlinedTextField(
                value = vm.taskText,
                onValueChange = vm::onTaskTextChanged,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp),
                label = { Text("Work box") },
                placeholder = {
                    Text("Write your task in English, one command per line:\nopen youtube\nclick subscribe")
                },
            )

            StepsPreview(steps)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = vm::run,
                    enabled = connected && !running && steps.isNotEmpty(),
                ) {
                    Text(if (running) "Running…" else "Run")
                }
                OutlinedButton(
                    onClick = vm::stop,
                    enabled = running,
                ) {
                    Text("Stop")
                }
            }

            TaskLog(log, modifier = Modifier.weight(1f, fill = false))

            ExamplesRow { sample -> vm.onTaskTextChanged(sample) }
        }
    }
}

@Composable
private fun ServiceBanner(onOpenSettings: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "The accessibility service is off",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                "WorkBox performs tasks through its accessibility service. Enable " +
                    "\"WorkBox\" in Android's accessibility settings. The service only " +
                    "acts while a task from this app is running and collects nothing.",
                style = MaterialTheme.typography.bodySmall,
            )
            Button(onClick = onOpenSettings) {
                Text("Open accessibility settings")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StepsPreview(steps: List<Step>) {
    if (steps.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        steps.take(10).forEach { step ->
            SuggestionChip(onClick = {}, label = { Text(CommandParser.describe(step)) })
        }
        if (steps.size > 10) {
            Text(
                "+${steps.size - 10} more",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

@Composable
private fun TaskLog(
    entries: List<WorkBoxAccessibilityService.LogEntry>,
    modifier: Modifier = Modifier,
) {
    if (entries.isEmpty()) return
    val listState = rememberLazyListState()
    LaunchedEffect(entries.size) {
        if (entries.isNotEmpty()) listState.animateScrollToItem(entries.size - 1)
    }
    Card(modifier = modifier.fillMaxWidth()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(entries) { entry ->
                Text(
                    entry.message,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = when (entry.level) {
                        WorkBoxAccessibilityService.Level.INFO -> Color.Unspecified
                        WorkBoxAccessibilityService.Level.WARN -> MaterialTheme.colorScheme.tertiary
                        WorkBoxAccessibilityService.Level.ERROR -> MaterialTheme.colorScheme.error
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExamplesRow(onPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Try an example:", style = MaterialTheme.typography.labelMedium)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            examples.forEach { (title, sample) ->
                AssistChip(onClick = { onPick(sample) }, label = { Text(title) })
            }
        }
    }
}
