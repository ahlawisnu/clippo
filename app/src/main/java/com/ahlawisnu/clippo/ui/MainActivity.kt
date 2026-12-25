package com.ahlawisnu.clippo.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Merge
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ahlawisnu.clippo.data.db.AppDatabase
import com.ahlawisnu.clippo.data.repository.ClipboardRepository
import com.ahlawisnu.clippo.service.FloatingClipboardService
import com.ahlawisnu.clippo.service.SyncServerService
import com.ahlawisnu.clippo.ui.theme.ClipboardManagerTheme
import com.ahlawisnu.clippo.util.ClipboardHelper

class MainActivity : ComponentActivity() {

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            ClipboardManagerTheme {
                val ctx = LocalContext.current
                val repo = remember {
                    ClipboardRepository(AppDatabase.get(ctx).clipboardDao())
                }
                val vm: ClipboardViewModel = viewModel(
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T {
                            return ClipboardViewModel(repo) as T
                        }
                    }
                )
                ClipboardScreen(vm)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClipboardScreen(vm: ClipboardViewModel) {
    val ctx = LocalContext.current
    val items by vm.items.collectAsState()
    val filter by vm.filterState.collectAsState()

    var selectionMode by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateListOf<String>() }
    var showMergeDialog by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<com.ahlawisnu.clippo.data.model.ClipboardItem?>(null) }

    Scaffold(
        topBar = {
            if (selectionMode) {
                TopAppBar(
                    title = { Text("${selectedIds.size} dipilih") },
                    navigationIcon = {
                        IconButton(onClick = {
                            selectionMode = false
                            selectedIds.clear()
                        }) {
                            Icon(Icons.Default.Close, null)
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { if (selectedIds.size >= 2) showMergeDialog = true },
                            enabled = selectedIds.size >= 2
                        ) {
                            Icon(Icons.Default.Merge, "Merge")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                )
            } else {
                TopAppBar(
                    title = { Text("Clippo") },
                    actions = {
                        IconButton(onClick = { showAddDialog = true }) {
                            Icon(Icons.Default.Add, "Add")
                        }
                        IconButton(onClick = {
                            val i = Intent(ctx, FloatingClipboardService::class.java)
                            ctx.startForegroundService(i)
                        }) {
                            Icon(Icons.Default.Layers, "Floating")
                        }
                        IconButton(onClick = {
                            val i = Intent(ctx, SyncServerService::class.java)
                            ctx.startForegroundService(i)
                        }) {
                            Icon(Icons.Default.Sync, "Sync Server")
                        }
                        IconButton(onClick = { vm.clearUnlocked() }) {
                            Icon(Icons.Default.DeleteSweep, "Clear")
                        }
                    }
                )
            }
        }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            OutlinedTextField(
                value = filter.query,
                onValueChange = { vm.updateFilter { f -> f.copy(query = it) } },
                placeholder = { Text("Cari clipboard\u2026") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                singleLine = true
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = filter.onlyPinned,
                    onClick = { vm.updateFilter { f -> f.copy(onlyPinned = !f.onlyPinned) } },
                    label = { Text("Pinned") },
                    leadingIcon = { Icon(Icons.Default.PushPin, null, Modifier.size(16.dp)) }
                )
                FilterChip(
                    selected = filter.onlyLocked,
                    onClick = { vm.updateFilter { f -> f.copy(onlyLocked = !f.onlyLocked) } },
                    label = { Text("Locked") },
                    leadingIcon = { Icon(Icons.Default.Lock, null, Modifier.size(16.dp)) }
                )
                FilterChip(
                    selected = filter.sort == SortOrder.TIME_ASC,
                    onClick = {
                        vm.updateFilter { f ->
                            f.copy(
                                sort = if (f.sort == SortOrder.TIME_DESC)
                                    SortOrder.TIME_ASC else SortOrder.TIME_DESC
                            )
                        }
                    },
                    label = {
                        Text(if (filter.sort == SortOrder.TIME_DESC) "Terbaru" else "Terlama")
                    }
                )
            }

            LazyColumn(Modifier.fillMaxSize()) {
                items(items, key = { it.id }) { item ->
                    val isSelected = item.id in selectedIds
                    ClipboardCard(
                        item = item,
                        selected = isSelected,
                        selectionMode = selectionMode,
                        onClick = {
                            if (selectionMode) {
                                if (isSelected) selectedIds.remove(item.id)
                                else selectedIds.add(item.id)
                            } else {
                                ClipboardHelper.copyText(ctx, item.content)
                            }
                        },
                        onLongClick = {
                            if (!selectionMode) {
                                selectionMode = true
                                selectedIds.clear()
                                selectedIds.add(item.id)
                            } else {
                                if (isSelected) selectedIds.remove(item.id)
                                else selectedIds.add(item.id)
                            }
                        },
                        onTogglePin = { vm.togglePin(item) },
                        onToggleLock = { vm.toggleLock(item) },
                        onEdit = { editingItem = item },
                        onDelete = { vm.delete(item) }
                    )
                }
            }
        }

        if (showMergeDialog) {
            val selected = items.filter { it.id in selectedIds }
            MergeDialog(
                selected = selected,
                onDismiss = { showMergeDialog = false },
                onConfirm = { sep ->
                    vm.merge(selected, sep)
                    showMergeDialog = false
                    selectionMode = false
                    selectedIds.clear()
                }
            )
        }

        editingItem?.let { item ->
            EditDialog(
                item = item,
                onDismiss = { editingItem = null },
                onConfirm = { newContent ->
                    vm.editItem(item, newContent)
                    editingItem = null
                }
            )
        }

        if (showAddDialog) {
            var value by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { showAddDialog = false },
                title = { Text("Tambah clipboard") },
                text = {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        label = { Text("Konten") },
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        vm.addManual(value)
                        showAddDialog = false
                    }) { Text("Simpan") }
                },
                dismissButton = {
                    TextButton(onClick = { showAddDialog = false }) { Text("Batal") }
                }
            )
        }
    }
}