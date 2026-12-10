package com.example.myacceptor.ui.views

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.navigation.NavHostController
import com.example.myacceptor.AppSelectionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppModel(
    val appInfo: ApplicationInfo,
    val packageName: String,
    val label: String,
    val isDriverApp: Boolean
)

enum class AppFilter {
    ALL,
    AUTHORIZED_ONLY,
    DRIVER_ONLY
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsScreen(
    navController: NavHostController,
    context: Context
) {
    val pm = context.packageManager

    var search by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(AppFilter.ALL) }
    var selectedApps by remember {
        mutableStateOf<Set<String>>(AppSelectionManager.getSelectedApps(context))
    }

    val popularGigKeywords = remember {
        listOf("rapido", "uber", "ola", "swiggy", "zomato", "porter", "shadowfax", "zepto", "blinkit", "yatri", "driver", "captain", "rider", "partner")
    }

    // Load installed apps asynchronously on IO thread to prevent UI freezing
    var installedApps by remember { mutableStateOf<List<AppModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        // Load on IO, but publish results to Compose state back on the main thread
        installedApps = withContext(Dispatchers.IO) {
            try {
                // Launcher apps only (matches the <queries> declaration in the manifest)
                val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val rawApps = pm.queryIntentActivities(launcherIntent, 0)
                    .map { it.activityInfo.applicationInfo }
                    .filter { it.packageName != context.packageName }
                    .distinctBy { it.packageName }

                rawApps.map { app ->
                    val pkg = app.packageName.lowercase()
                    val label = pm.getApplicationLabel(app).toString()
                    val lowerLabel = label.lowercase()
                    val isDriver = popularGigKeywords.any { pkg.contains(it) || lowerLabel.contains(it) }
                    AppModel(app, app.packageName, label, isDriver)
                }.sortedWith(
                    compareByDescending<AppModel> { it.isDriverApp }
                        .thenBy { it.label.lowercase() }
                )
            } catch (_: Exception) {
                emptyList()
            }
        }
        isLoading = false
    }

    // Filtered apps based on search query and selected filter chip
    val filteredApps = remember(search, activeFilter, installedApps, selectedApps) {
        installedApps.filter { app ->
            // Filter by category
            val matchesCategory = when (activeFilter) {
                AppFilter.ALL -> true
                AppFilter.AUTHORIZED_ONLY -> selectedApps.contains(app.packageName)
                AppFilter.DRIVER_ONLY -> app.isDriverApp
            }

            // Filter by search query
            val matchesSearch = if (search.isBlank()) true else {
                app.label.contains(search, ignoreCase = true) ||
                        app.packageName.contains(search, ignoreCase = true)
            }

            matchesCategory && matchesSearch
        }
    }

    fun saveAndReturn() {
        AppSelectionManager.saveSelectedApps(context, selectedApps)
        Toast.makeText(
            context,
            "${selectedApps.size} authorized driver apps saved",
            Toast.LENGTH_SHORT
        ).show()
        navController.popBackStack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Authorized Apps", fontWeight = FontWeight.Bold)
                        Text(
                            "${selectedApps.size} apps authorized for auto-accept",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Button(
                        onClick = { saveAndReturn() },
                        modifier = Modifier.padding(end = 8.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Done")
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Button(
                        onClick = { saveAndReturn() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Save Authorized Apps (${selectedApps.size} Selected)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // Enhanced Search Bar with Clear Button
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = "Search", tint = MaterialTheme.colorScheme.primary)
                },
                trailingIcon = {
                    if (search.isNotEmpty()) {
                        IconButton(onClick = { search = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                placeholder = { Text("Search apps by name (e.g. Uber, Rapido, Ola)...") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                )
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Filter Chips Bar
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    FilterChip(
                        selected = activeFilter == AppFilter.ALL,
                        onClick = { activeFilter = AppFilter.ALL },
                        label = { Text("All (${installedApps.size})") }
                    )
                }
                item {
                    FilterChip(
                        selected = activeFilter == AppFilter.AUTHORIZED_ONLY,
                        onClick = { activeFilter = AppFilter.AUTHORIZED_ONLY },
                        label = { Text("Authorized (${selectedApps.size})") }
                    )
                }
                item {
                    val driverCount = installedApps.count { it.isDriverApp }
                    FilterChip(
                        selected = activeFilter == AppFilter.DRIVER_ONLY,
                        onClick = { activeFilter = AppFilter.DRIVER_ONLY },
                        label = { Text("Driver & Delivery ($driverCount)") }
                    )
                }
            }

            // Quick Actions Bar
            val driverAppsList = remember(installedApps) { installedApps.filter { it.isDriverApp } }
            if (driverAppsList.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            val allDriverPackages = driverAppsList.map { it.packageName }
                            val updated = selectedApps.toMutableSet().apply { addAll(allDriverPackages) }
                            selectedApps = updated
                            AppSelectionManager.saveSelectedApps(context, updated)
                        },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Authorize All Driver Apps", style = MaterialTheme.typography.labelMedium)
                    }

                    if (selectedApps.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                selectedApps = emptySet<String>()
                                AppSelectionManager.saveSelectedApps(context, emptySet())
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Text("Clear All", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(8.dp))
            }

            // App List or Loading State
            if (isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Scanning installed driver apps...", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else if (filteredApps.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (search.isNotBlank()) "No apps found matching \"$search\"" else "No apps found in this category",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (search.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(onClick = { search = "" }) {
                                Text("Clear Search")
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredApps, key = { it.packageName }) { app ->
                        val packageName = app.packageName
                        val isSelected = selectedApps.contains(packageName)

                        val iconBitmap = remember(packageName) {
                            try {
                                pm.getApplicationIcon(packageName).toBitmap(96, 96)
                            } catch (_: Exception) {
                                null
                            }
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected)
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                else
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (iconBitmap != null) {
                                    Image(
                                        bitmap = iconBitmap.asImageBitmap(),
                                        contentDescription = null,
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = app.label,
                                            fontWeight = FontWeight.SemiBold,
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                        if (app.isDriverApp) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(
                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                                shape = RoundedCornerShape(4.dp)
                                            ) {
                                                Text(
                                                    text = "Driver",
                                                    color = MaterialTheme.colorScheme.primary,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = packageName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }

                                Switch(
                                    checked = isSelected,
                                    onCheckedChange = { checked ->
                                        val updated = selectedApps.toMutableSet().apply {
                                            if (checked) add(packageName) else remove(packageName)
                                        }
                                        selectedApps = updated
                                        AppSelectionManager.saveSelectedApps(context, updated)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
