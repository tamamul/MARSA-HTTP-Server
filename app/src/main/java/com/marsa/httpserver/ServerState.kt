package com.marsa.httpserver

import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class UiServerState(
    val isRunning: Boolean = false,
    val ipAddress: String = "0.0.0.0",
    val port: Int = 8080,
    val token: String = UUID.randomUUID().toString().substring(0, 6),
    val rootFolderUri: Uri? = null,
    val rootFolderName: String = "Belum dipilih",
    val fileCount: Int = 0,
    val errorMessage: String? = null
) {
    val serverUrl: String
        get() = "http://$ipAddress:$port/?token=$token"
}

object ServerStateHolder {
    private val _state = MutableStateFlow(UiServerState())
    val state: StateFlow<UiServerState> = _state.asStateFlow()

    fun update(transform: (UiServerState) -> UiServerState) {
        _state.value = transform(_state.value)
    }
}