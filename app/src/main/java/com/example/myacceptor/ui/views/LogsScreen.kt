package com.example.myacceptor.ui.views

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.myacceptor.AppLogger

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogViewerScreen(
    context: Context,
    defaultSearch: String = ""
) {
    var logs by remember {
        mutableStateOf(AppLogger.readLogs(context))
    }

    var searchText by remember {
        mutableStateOf(defaultSearch)
    }

    val parsedLogs = remember(logs, searchText) {
        logs.lines()
            .filter { it.isNotBlank() }
            .filter { it.contains(searchText, ignoreCase = true) }
            .reversed() // Show newest logs first
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Column {
                        Text(
                            "Activity Logs",
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "${parsedLogs.size} events recorded (newest first)",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        logs = AppLogger.readLogs(context)
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                    IconButton(onClick = {
                        AppLogger.clearLogs(context)
                        logs = ""
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = "Clear")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            OutlinedTextField(
                value = searchText,
                onValueChange = { searchText = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Filter logs (e.g. Accepted, Filter, Error)...") },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null)
                },
                singleLine = true
            )

            Spacer(modifier = Modifier.height(10.dp))

            if (parsedLogs.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (logs.isBlank()) "No activity logged yet.\nAccepted rides will appear here." else "No matching logs found",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(parsedLogs) { _, logLine ->
                        val isAccepted = logLine.contains("[Accepted]", ignoreCase = true)
                        val isFilter = logLine.contains("[Filter]", ignoreCase = true)
                        val isError = logLine.contains("[Error]", ignoreCase = true)

                        val cardColors = when {
                            isAccepted -> CardDefaults.cardColors(
                                containerColor = Color(0xFFE8F5E9),
                                contentColor = Color(0xFF1B5E20)
                            )
                            isFilter -> CardDefaults.cardColors(
                                containerColor = Color(0xFFFFF3E0),
                                contentColor = Color(0xFFE65100)
                            )
                            isError -> CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                            else -> CardDefaults.cardColors()
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = cardColors
                        ) {
                            Text(
                                text = logLine,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
