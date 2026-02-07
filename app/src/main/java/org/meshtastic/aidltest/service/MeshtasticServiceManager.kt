package org.meshtastic.aidltest.service

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.meshtastic.core.model.NodeInfo
import org.meshtastic.core.service.IMeshService
import org.meshtastic.proto.MeshPacket

class MeshtasticServiceManager(private val context: Context) {

    private val _connectionStatus = MutableStateFlow(ConnectionStatus.DISCONNECTED)
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus.asStateFlow()

    private val _nodes = MutableStateFlow<List<NodeInfo>>(emptyList())
    val nodes: StateFlow<List<NodeInfo>> = _nodes.asStateFlow()

    private val _packets = MutableSharedFlow<MeshPacket>(extraBufferCapacity = 64)
    val packets: SharedFlow<MeshPacket> = _packets.asSharedFlow()

    private val _myId = MutableStateFlow<String?>(null)
    val myId: StateFlow<String?> = _myId.asStateFlow()

    private var meshService: IMeshService? = null
    
    private val scope = CoroutineScope(Dispatchers.Main)
    private var eventCollectionJob: Job? = null

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            Log.i(TAG, "Successfully connected to service: $name")
            val binder = IMeshService.Stub.asInterface(service)
            meshService = binder
            _connectionStatus.value = ConnectionStatus.CONNECTED

            updateData()
            
            // Listen for packets and status updates from the receiver
            eventCollectionJob?.cancel()
            eventCollectionJob = scope.launch {
                launch {
                    MeshtasticPacketReceiver.packetFlow.collect { packet ->
                        Log.d(TAG, "Relaying packet from receiver to app: ${packet.id}")
                        _packets.emit(packet)
                    }
                }
                launch {
                    MeshtasticPacketReceiver.statusUpdateFlow.collect {
                        Log.d(TAG, "Received status update trigger from receiver")
                        updateData()
                    }
                }
            }
            
            try {
                // Some versions of the AIDL require explicit subscription for the receiver
                val receiverClass = MeshtasticPacketReceiver::class.java.name
                val method = binder.javaClass.methods.find { it.name == "subscribeReceiver" }
                if (method != null) {
                    binder.subscribeReceiver(context.packageName, receiverClass)
                    Log.d(TAG, "Subscribed receiver via subscribeReceiver: $receiverClass")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Optional subscribeReceiver failed", e)
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            Log.w(TAG, "Service Disconnected")
            meshService = null
            _connectionStatus.value = ConnectionStatus.DISCONNECTED
            _nodes.value = emptyList()
            _myId.value = null
            eventCollectionJob?.cancel()
        }

        override fun onBindingDied(name: ComponentName?) {
            Log.e(TAG, "Binding Died for $name")
            meshService = null
            _connectionStatus.value = ConnectionStatus.DISCONNECTED
            eventCollectionJob?.cancel()
        }
    }

    fun updateData() {
        meshService?.let { service ->
            try {
                val nodeList = service.nodes ?: emptyList()
                _nodes.value = nodeList
                _myId.value = service.myId
                Log.d(TAG, "Updated data: ${nodeList.size} nodes, My ID: ${_myId.value}")
            } catch (e: Exception) {
                Log.e(TAG, "Error fetching service data", e)
            }
        }
    }

    fun bind() {
        if (_connectionStatus.value == ConnectionStatus.CONNECTED || _connectionStatus.value == ConnectionStatus.CONNECTING) {
            Log.d(TAG, "Already connecting or connected")
            return
        }

        _connectionStatus.value = ConnectionStatus.CONNECTING
        
        // Recommended action for binding
        val action = "com.geeksville.mesh.Service"
        val intent = Intent(action)
        val resolveInfo = context.packageManager.queryIntentServices(intent, PackageManager.MATCH_ALL)
        
        var bindIntent: Intent? = null
        if (resolveInfo.isNotEmpty()) {
            val serviceInfo = resolveInfo[0].serviceInfo
            Log.d(TAG, "Found service via action: ${serviceInfo.packageName}/${serviceInfo.name}")
            bindIntent = Intent(action)
            bindIntent.setClassName(serviceInfo.packageName, serviceInfo.name)
        } else {
            // Fallback to searching other common packages
            val packages = listOf(
                "com.geeksville.mesh.google.debug",
                "com.geeksville.mesh",
                "com.geeksville.mesh.debug",
                "org.meshtastic.android",
                "org.meshtastic.android.debug"
            )
            for (pkg in packages) {
                val cn = ComponentName(pkg, "com.geeksville.mesh.service.MeshService")
                try {
                    context.packageManager.getServiceInfo(cn, 0)
                    bindIntent = Intent().setComponent(cn)
                    Log.d(TAG, "Found service via fallback component: $cn")
                    break
                } catch (ignored: Exception) {}
            }
        }

        if (bindIntent != null) {
            Log.d(TAG, "Attempting to bind to: ${bindIntent.component}")
            try {
                val success = context.bindService(bindIntent, serviceConnection, Context.BIND_AUTO_CREATE)
                if (!success) {
                    Log.e(TAG, "bindService returned false")
                    _connectionStatus.value = ConnectionStatus.NOT_FOUND
                }
            } catch (e: Exception) {
                Log.e(TAG, "Exception during bindService", e)
                _connectionStatus.value = ConnectionStatus.NOT_FOUND
            }
        } else {
            Log.e(TAG, "Could not find Meshtastic service.")
            _connectionStatus.value = ConnectionStatus.NOT_FOUND
        }
    }

    fun unbind() {
        if (_connectionStatus.value != ConnectionStatus.DISCONNECTED) {
            try {
                context.unbindService(serviceConnection)
            } catch (e: Exception) {
                Log.e(TAG, "Error unbinding", e)
            }
            meshService = null
            _connectionStatus.value = ConnectionStatus.DISCONNECTED
            _nodes.value = emptyList()
            _myId.value = null
            eventCollectionJob?.cancel()
        }
    }

    companion object {
        private const val TAG = "MeshServiceManager"
    }
}
