package io.github.shibmagit.originmediaisland.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.shibmagit.originmediaisland.data.InstalledAppInfo
import io.github.shibmagit.originmediaisland.data.SourceFilterMode
import io.github.shibmagit.originmediaisland.ui.theme.IslandCyan
import io.github.shibmagit.originmediaisland.ui.theme.IslandSurface
import io.github.shibmagit.originmediaisland.ui.theme.IslandTextPrimary
import io.github.shibmagit.originmediaisland.ui.theme.IslandTextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppPickerSheet(
    filterMode: SourceFilterMode,
    apps: List<InstalledAppInfo>,
    selectedPackages: Set<String>,
    excludedPackages: Set<String>,
    onToggleSelected: (String) -> Unit,
    onToggleExcluded: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }

    val activeSet = if (filterMode == SourceFilterMode.SPECIFIC_APPS) {
        selectedPackages
    } else {
        excludedPackages
    }

    val filtered = remember(apps, query, activeSet) {
        val needle = query.trim().lowercase()
        apps.filter {
            needle.isEmpty() ||
                it.label.lowercase().contains(needle) ||
                it.packageName.lowercase().contains(needle)
        }.sortedWith(
            compareByDescending<InstalledAppInfo> { it.packageName in activeSet }
                .thenBy { it.label.lowercase() }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = IslandSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = if (filterMode == SourceFilterMode.SPECIFIC_APPS) {
                    "Select apps to bridge"
                } else {
                    "Exclude apps from bridge"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = IslandTextPrimary
            )
            Text(
                text = if (filterMode == SourceFilterMode.SPECIFIC_APPS) {
                    "Only checked apps will be mirrored to Origin Island."
                } else {
                    "Checked apps will be ignored when mirroring automatically."
                },
                style = MaterialTheme.typography.bodySmall,
                color = IslandTextSecondary
            )
            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = { Text("Search apps or package ID") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
            ) {
                items(filtered, key = { it.packageName }) { app ->
                    val checked = app.packageName in activeSet
                    val onToggle = {
                        if (filterMode == SourceFilterMode.SPECIFIC_APPS) {
                            onToggleSelected(app.packageName)
                        } else {
                            onToggleExcluded(app.packageName)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onToggle)
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = checked, onCheckedChange = { onToggle() })
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = IslandTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = app.packageName,
                                style = MaterialTheme.typography.labelSmall,
                                color = IslandTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (app.isNativeSupported) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Native",
                                style = MaterialTheme.typography.labelSmall,
                                color = IslandCyan
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
