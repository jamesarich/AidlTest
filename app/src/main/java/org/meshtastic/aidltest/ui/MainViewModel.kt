package org.meshtastic.aidltest.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.meshtastic.aidltest.service.MeshtasticServiceManager
import org.meshtastic.proto.MeshPacket

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val serviceManager = MeshtasticServiceManager(application)
    
    val connectionStatus = serviceManager.connectionStatus
    val nodes = serviceManager.nodes
    val myId = serviceManager.myId
    
    private val _packetLog = MutableStateFlow<List<MeshPacket>>(emptyList())
    val packetLog: StateFlow<List<MeshPacket>> = _packetLog.asStateFlow()

    init {
        Log.d("MainViewModel", "Initializing MainViewModel and starting packet collection")
        viewModelScope.launch {
            serviceManager.packets.collect { packet ->
                Log.d("MainViewModel", "Got packet in ViewModel: ${packet.id}")
                // Keep only last 50 packets
                _packetLog.value = (listOf(packet) + _packetLog.value).take(50)
            }
        }
    }

    fun bind() {
        Log.d("MainViewModel", "Binding to service...")
        serviceManager.bind()
    }
    
    fun unbind() {
        Log.d("MainViewModel", "Unbinding from service...")
        serviceManager.unbind()
    }

    override fun onCleared() {
        super.onCleared()
        Log.d("MainViewModel", "onCleared - unbinding")
        serviceManager.unbind()
    }
}
