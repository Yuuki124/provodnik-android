package com.provodnik.app.data

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

data class ClipboardData(val paths: List<String>, val cut: Boolean)

class ClipboardStore {
    private val _state = MutableStateFlow<ClipboardData?>(null)
    val state: StateFlow<ClipboardData?> = _state.asStateFlow()

    fun copy(paths: List<String>) {
        if (paths.isNotEmpty()) _state.value = ClipboardData(paths, cut = false)
    }

    fun cut(paths: List<String>) {
        if (paths.isNotEmpty()) _state.value = ClipboardData(paths, cut = true)
    }

    fun clear() {
        _state.value = null
    }
}

class UiMessenger {
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    fun show(text: String) {
        _messages.tryEmit(text)
    }
}

class QrBus {
    private val _result = MutableStateFlow<String?>(null)
    val result: StateFlow<String?> = _result.asStateFlow()

    fun publish(value: String) {
        _result.value = value
    }

    fun consume(): String? {
        val value = _result.value
        if (value != null) _result.value = null
        return value
    }
}

data class TransferItem(
    val id: Long,
    val title: String,
    val detail: String = "",
    val progress: Float? = null,
    val done: Boolean = false,
    val failed: Boolean = false,
    val error: String? = null,
)

class TransferManager {
    private val _items = MutableStateFlow<List<TransferItem>>(emptyList())
    val items: StateFlow<List<TransferItem>> = _items.asStateFlow()
    private val nextId = AtomicLong(1)

    fun start(title: String, detail: String = "", progress: Float? = null): Long {
        val id = nextId.getAndIncrement()
        _items.update { current -> (listOf(TransferItem(id, title, detail, progress)) + current).take(40) }
        return id
    }

    fun progress(id: Long, done: Long, total: Long, detail: String? = null) {
        val fraction = if (total > 0) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else null
        update(id) { item ->
            val text = when {
                detail != null -> detail
                total > 0 -> "${formatBytes(done)} из ${formatBytes(total)}"
                else -> formatBytes(done)
            }
            item.copy(progress = fraction, detail = text)
        }
    }

    fun detail(id: Long, text: String) {
        update(id) { it.copy(detail = text) }
    }

    fun finish(id: Long, error: String? = null) {
        update(id) { item ->
            item.copy(
                done = true,
                failed = error != null,
                error = error,
                progress = if (error == null) 1f else item.progress,
                detail = error ?: item.detail,
            )
        }
    }

    fun clearFinished() {
        _items.update { list -> list.filter { !it.done } }
    }

    private fun update(id: Long, transform: (TransferItem) -> TransferItem) {
        _items.update { list -> list.map { if (it.id == id) transform(it) else it } }
    }
}
