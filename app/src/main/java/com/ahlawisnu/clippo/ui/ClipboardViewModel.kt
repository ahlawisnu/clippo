package com.ahlawisnu.clippo.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ahlawisnu.clippo.data.model.ClipboardItem
import com.ahlawisnu.clippo.data.repository.ClipboardRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SortOrder { TIME_DESC, TIME_ASC }

data class FilterState(
    val query: String = "",
    val sort: SortOrder = SortOrder.TIME_DESC,
    val onlyPinned: Boolean = false,
    val onlyLocked: Boolean = false
)

class ClipboardViewModel(private val repo: ClipboardRepository) : ViewModel() {

    private val filter = MutableStateFlow(FilterState())

    val filterState: StateFlow<FilterState> = filter

    val items: StateFlow<List<ClipboardItem>> = combine(
        repo.observeAll(),
        filter
    ) { list, f ->
        list.asSequence()
            .filter { it.content.contains(f.query, ignoreCase = true) }
            .filter { !f.onlyPinned || it.pinned }
            .filter { !f.onlyLocked || it.locked }
            .sortedWith(
                compareBy<ClipboardItem> { if (it.pinned) 0 else 1 }
                    .then(
                        when (f.sort) {
                            SortOrder.TIME_DESC -> compareByDescending { it.timestamp }
                            SortOrder.TIME_ASC -> compareBy { it.timestamp }
                        }
                    )
            )
            .toList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun updateFilter(change: (FilterState) -> FilterState) {
        filter.value = change(filter.value)
    }

    fun togglePin(item: ClipboardItem) = launchIO { repo.togglePin(item) }
    fun toggleLock(item: ClipboardItem) = launchIO { repo.toggleLock(item) }
    fun delete(item: ClipboardItem) = launchIO { repo.delete(item) }
    fun deleteByIds(ids: List<String>) = launchIO { repo.deleteByIds(ids) }
    fun clearUnlocked() = launchIO { repo.clearUnlocked() }
    fun merge(selected: List<ClipboardItem>, separator: String = "\n") =
        launchIO { repo.merge(selected, separator) }
    fun addManual(content: String) = launchIO { repo.addClip(content, "manual") }
    fun editItem(item: ClipboardItem, newContent: String) =
        launchIO { repo.editContent(item, newContent) }

    private fun launchIO(block: suspend () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) { block() }
    }
}