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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Merge
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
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
import com.ahlawisnu.clippo.data.model.ClipboardItem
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
    var editingItem by remember { mutableStateOf<ClipboardItem?>(null) }
    var deletingItem by remember { mutableStateOf<ClipboardItem?>(null) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }

    // Item paling baru (hanya menampilkan highlight jika tidak sedang di-search/filter)
    // Kita pakai timestamp terbesar di antara item yang tampil.
    val newestId = remember(items) {
        val list = items
        if (list.isEmpty()) null
        else list.maxByOrNull { it.timestamp }?.id
    }

    // Bisa pilih yang belum locked saja
    val selectableIds = remember(items) {
        items.filter { !it.locked }.map { it.id }
    }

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
                        // Pilih semua yang bisa dipilih (unlocked)
                        IconButton(
                            onClick = {
                                if (selectedIds.size >= selectableIds.size) {
                                    selectedIds.clear()
                                } else {
                                    selectedIds.clear()
                                    selectedIds.addAll(selectableIds)
                                }
                            }
                        ) {
                            Icon(Icons.Default.SelectAll, "Pilih semua")
                        }
                        // Merge butuh >=2
                        IconButton(
                            onClick = { if (selectedIds.size >= 2) showMergeDialog = true },
                            enabled = selectedIds.size >= 2
                        ) {
                            Icon(Icons.Default.Merge, "Merge")
                        }
                        // Hapus bulk
                        IconButton(
                            onClick = { showBulkDeleteConfirm = true },
                            enabled = selectedIds.isNotEmpty()
                        ) {
                            Icon(Icons.Default.Delete, "Hapus")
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
                    val isNewest = item.id == newestId && !selectionMode
                    ClipboardCard(
                        item = item,
                        selected = isSelected,
                        selectionMode = selectionMode,
                        isNewest = isNewest,
                        onClick = {
                            if (selectionMode) {
                                if (item.locked) return@ClipboardCard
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
                                if (!item.locked) selectedIds.add(item.id)
                            } else {
                                if (item.locked) return@ClipboardCard
                                if (isSelected) selectedIds.remove(item.id)
                                else selectedIds.add(item.id)
                            }
                        },
                        onTogglePin = { vm.togglePin(item) },
                        onToggleLock = { vm.toggleLock(item) },
                        onEdit = { editingItem = item },
                        onDelete = { deletingItem = item }
                    )
                }
            }
        }

        // --- Dialog konfirmasi hapus 1 item ---
        deletingItem?.let { item ->
            AlertDialog(
                onDismissRequest = { deletingItem = null },
                title = { Text("Hapus clipboard?") },
                text = {
                    Text(
                        text = if (item.content.length > 100)
                            item.content.take(100) + "\u2026"
                        else item.content
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        vm.delete(item)
                        deletingItem = null
                    }) { Text("Hapus") }
                },
                dismissButton = {
                    TextButton(onClick = { deletingItem = null }) { Text("Batal") }
                }
            )
        }

        // --- Dialog konfirmasi hapus bulk ---
        if (showBulkDeleteConfirm) {
            val selectedItems = items.filter { it.id in selectedIds }
            val lockedCount = selectedItems.count { it.locked }
            val deletableCount = selectedItems.count { !it.locked }
            AlertDialog(
                onDismissRequest = { showBulkDeleteConfirm = false },
                title = { Text("Hapus ${deletableCount} clipboard?") },
                text = {
                    Column {
                        Text("Clip yang dipilih akan dihapus permanen.")
                        if (lockedCount > 0) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "$lockedCount clip terkunci tidak akan dihapus.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        vm.deleteByIds(selectedIds.toList())
                        showBulkDeleteConfirm = false
                        selectionMode = false
                        selectedIds.clear()
                    }) { Text("Hapus") }
                },
                dismissButton = {
                    TextButton(onClick = { showBulkDeleteConfirm = false }) { Text("Batal") }
                }
            )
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