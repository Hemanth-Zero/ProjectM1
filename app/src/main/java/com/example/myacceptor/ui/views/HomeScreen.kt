package com.example.myacceptor.ui.views

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.navigation.NavHostController
import com.example.myacceptor.AppLogger
import com.example.myacceptor.AppSelectionManager
import com.example.myacceptor.MainActivity
import com.example.myacceptor.ScreenReaderService

@Composable
fun HomeScreen(
    navController: NavHostController,
    context: Context
) {
    var buttonName by remember {
        mutableStateOf(AppSelectionManager.getButtonName(context))
    }
    var enabled by remember {
        mutableStateOf(AppSelectionManager.getAppOn(context))
    }
    var selectedAppsCount by remember {
        mutableIntStateOf(AppSelectionManager.getSelectedApps(context).size)
    }
    var fareAmount by remember {
        mutableFloatStateOf(AppSelectionManager.getSelectAmount(context))
    }
    var isMoneyFilterOn by remember {
        mutableStateOf(AppSelectionManager.getMoneyOn(context))
    }
    var totalEarned by remember {
        mutableFloatStateOf(AppSelectionManager.getEarnAmount(context))
    }
    var isAccessibilityOn by remember {
        mutableStateOf(ScreenReaderService.isServiceEnabled(context))
    }

    // Refresh state whenever user returns to HomeScreen
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isAccessibilityOn = ScreenReaderService.isServiceEnabled(context)
                enabled = AppSelectionManager.getAppOn(context)
                buttonName = AppSelectionManager.getButtonName(context)
                selectedAppsCount = AppSelectionManager.getSelectedApps(context).size
                fareAmount = AppSelectionManager.getSelectAmount(context)
                isMoneyFilterOn = AppSelectionManager.getMoneyOn(context)
                totalEarned = AppSelectionManager.getEarnAmount(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Automation Dashboard",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
        }

        // Accessibility Service Status Banner
        item {
            if (!isAccessibilityOn) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            MainActivity.openAccessibilitySettings(context)
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = "Warning",
                            modifier = Modifier.size(32.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Accessibility Service OFF",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                "Tap here to enable MyAcceptor in Android Settings so it can auto-accept rides.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Button(
                            onClick = {
                                MainActivity.openAccessibilitySettings(context)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text("Enable")
                        }
                    }
                }
            } else {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = "Active",
                            modifier = Modifier.size(24.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                "Accessibility Service Active",
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                if (enabled) "Monitoring whitelisted apps in background" else "Ready (Turn ON switch below to start)",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }

        // Master Automation Card
        item {
            Card {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Master Automation",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            if (enabled) "Accepting bookings automatically" else "Automation paused",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = { isChecked ->
                            if (isChecked && !isAccessibilityOn) {
                                Toast.makeText(
                                    context,
                                    "Please enable Accessibility Service first!",
                                    Toast.LENGTH_LONG
                                ).show()
                                MainActivity.openAccessibilitySettings(context)
                            }
                            enabled = isChecked
                            AppSelectionManager.saveAppOn(context, isChecked)
                            AppLogger.log(
                                context,
                                if (isChecked) "Master automation enabled" else "Master automation disabled",
                                "Status"
                            )
                        }
                    )
                }

                if (enabled) {
                    HorizontalDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp)
                    ) {
                        Text(
                            "Target Button Keywords",
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            "Comma-separated words to match (e.g. Accept, Roll, Book, Confirm)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = buttonName,
                            onValueChange = {
                                buttonName = it
                                AppSelectionManager.setButtonName(context, it)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            placeholder = {
                                Text(AppSelectionManager.DEFAULT_BUTTON_NAME)
                            }
                        )
                    }
                }
            }
        }

        // Dashboard Metric Cards
        item {
            DashboardCard(
                title = "Authorized Apps",
                value = "$selectedAppsCount Authorized",
                icon = {
                    Icon(
                        Icons.Default.Apps,
                        contentDescription = null
                    )
                }
            ) {
                navController.navigate(Screen.Apps.route)
            }
        }

        item {
            val fareDisplay = if (isMoneyFilterOn) "≥ ₹${fareAmount.toInt()}" else "Filter Disabled"
            DashboardCard(
                title = "Fare Limit",
                value = fareDisplay,
                icon = {
                    Icon(
                        Icons.Default.Tune,
                        contentDescription = null
                    )
                }
            ) {
                navController.navigate(Screen.Fare.route)
            }
        }

        item {
            DashboardCard(
                title = "Total Earned",
                value = "₹${totalEarned.toInt()}",
                icon = {
                    Icon(
                        Icons.AutoMirrored.Filled.List,
                        contentDescription = null
                    )
                }
            ) {
                navController.navigate(Screen.Logs.route)
            }
        }
    }
}
