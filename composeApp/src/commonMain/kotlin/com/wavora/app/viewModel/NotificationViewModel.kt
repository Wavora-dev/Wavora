package com.wavora.app.viewModel

import androidx.lifecycle.viewModelScope
import com.wavora.domain.model.entities.NotificationEntity
import com.wavora.domain.repository.CommonRepository
import com.wavora.app.viewModel.base.BaseViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class NotificationViewModel(
    private val commonRepository: CommonRepository,
) : BaseViewModel() {
    private var _listNotification: MutableStateFlow<List<NotificationEntity>?> =
        MutableStateFlow(null)
    val listNotification: StateFlow<List<NotificationEntity>?> = _listNotification

    // La base entrega la lista una sola vez: hay que volver a leerla después de borrar.
    private fun reload() {
        viewModelScope.launch {
            commonRepository.getAllNotifications().collect { notificationEntities ->
                _listNotification.value = notificationEntities?.sortedByDescending { it.time }
            }
        }
    }

    fun clearAll() {
        viewModelScope.launch {
            _listNotification.value?.forEach { commonRepository.deleteNotification(it.id) }
            _listNotification.value = emptyList()
            reload()
        }
    }

    init {
        viewModelScope.launch {
            commonRepository.getAllNotifications().collect { notificationEntities ->
                _listNotification.value =
                    notificationEntities?.sortedByDescending {
                        it.time
                    }
            }
        }
    }
}