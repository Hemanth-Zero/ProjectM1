package com.example.myacceptor.ui.views

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.example.myacceptor.AppSelectionManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FareLimitScreen(
    navController: NavHostController,
    context: Context
) {
    // Default to ₹100 when nothing is saved yet so the big display, slider and text field agree
    var amount by remember {
        mutableFloatStateOf(
            AppSelectionManager.getSelectAmount(context).takeIf { it > 0f } ?: 100f
        )
    }

    var amountText by remember {
        mutableStateOf(amount.toInt().toString())
    }

    var moneyEnabled by remember {
        mutableStateOf(AppSelectionManager.getMoneyOn(context))
    }

    val presets = remember {
        listOf(50, 100, 150, 200, 250, 300, 400, 500)
    }

    val scrollState = rememberScrollState()

    fun saveAndReturn() {
        // Save both filter toggle and threshold atomically
        AppSelectionManager.saveMoneyOn(context, moneyEnabled)
        val finalAmount = (amountText.toFloatOrNull() ?: amount).coerceIn(0f, 10000f)
        AppSelectionManager.saveSelectAmount(context, finalAmount)

        val message = if (moneyEnabled) {
            "Fare limit saved: ₹${finalAmount.toInt()}"
        } else {
            "Fare filter disabled (All bookings will be accepted)"
        }
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        navController.popBackStack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Fare Limit", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    // Always-visible Save button in TopAppBar so it's accessible without scrolling
                    Button(
                        onClick = { saveAndReturn() },
                        modifier = Modifier.padding(end = 8.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = "Save",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save")
                    }
                }
            )
        },
        bottomBar = {
            // Sticky Bottom Bar with prominent Save Button (always visible above navigation)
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
                        Icon(Icons.Default.Save, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (moneyEnabled) "Save Fare Limit (₹${amount.toInt()})" else "Save Settings (Filter Off)",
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
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Filter Toggle Card
            Card {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Enable Fare Filter",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            if (moneyEnabled)
                                "Only accept bookings with fare ≥ your set limit"
                            else
                                "Accept all incoming bookings automatically regardless of fare",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Switch(
                        checked = moneyEnabled,
                        onCheckedChange = { isChecked ->
                            moneyEnabled = isChecked
                        }
                    )
                }
            }

            if (moneyEnabled) {
                Card {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp)
                    ) {
                        Text(
                            text = "Minimum Fare Threshold",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Text(
                                text = "₹${amount.toInt()}",
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "or higher",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Interactive Slider
                        Text(
                            text = "Adjust with Slider (₹0 to ₹1,500)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = amount.coerceIn(0f, 1500f),
                            onValueChange = { newValue ->
                                amount = newValue
                                amountText = newValue.toInt().toString()
                            },
                            valueRange = 0f..1500f,
                            steps = 29 // intervals of 50
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        // Quick Presets Row (Horizontally scrollable to avoid screen overflow)
                        Text(
                            "Quick Presets",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(presets) { preset ->
                                val isSelected = amount.toInt() == preset
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        amount = preset.toFloat()
                                        amountText = preset.toString()
                                    },
                                    label = { Text("₹$preset", fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Custom Numeric Input
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { input ->
                                // Digits only (KeyboardType.Number still allows '-', ',' and '.')
                                val digits = input.filter { it.isDigit() }.take(5)
                                amountText = digits
                                digits.toFloatOrNull()?.let { parsed ->
                                    amount = parsed.coerceIn(0f, 10000f)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Custom Amount") },
                            prefix = { Text("₹ ") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number
                            )
                        )
                    }
                }
            } else {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Text(
                            "Fare filter is currently disabled",
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "MyAcceptor will automatically accept every incoming trip regardless of the fare amount. Turn on the switch above if you want to set a minimum earning requirement.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
