package org.meshtastic.aidltest.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.meshtastic.core.model.DataPacket
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum

class MeshtasticPacketReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        val action = intent?.action ?: return
        Log.d(TAG, "🌟 Got broadcast: $action")

        when {
            action == ACTION_RECEIVED_MESH_PACKET -> {
                handleMeshPacket(intent)
            }

            action.startsWith("com.geeksville.mesh.RECEIVED.") -> {
                handleDataPacket(intent)
            }

            action == ACTION_NODE_CHANGE || action == ACTION_MESH_CONNECTED || action == ACTION_CONNECTION_CHANGED -> {
                Log.d(TAG, "Mesh state changed! 🔄")
                _statusUpdateFlow.tryEmit(Unit)
            }

            else -> {
                Log.v(TAG, "Unhandled action: $action")
            }
        }
    }

    private fun handleMeshPacket(intent: Intent) {
        val packetBytes = intent.getByteArrayExtra(EXTRA_PACKET)
        if (packetBytes != null) {
            try {
                val packet = MeshPacket.ADAPTER.decode(packetBytes)
                Log.v(TAG, "Decoded raw MeshPacket from 0x${Integer.toHexString(packet.from)}")
                _packetFlow.tryEmit(packet)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to decode MeshPacket bytes", e)
            }
        }
    }

    private fun parseNodeNum(id: String?): Int {
        if (id == null) return 0
        if (id == "^all") return -1 // Broadcast
        if (id.startsWith("!")) {
            return try {
                id.substring(1).toLong(16).toInt()
            } catch (e: Exception) {
                0
            }
        }
        return 0
    }

    private fun handleDataPacket(intent: Intent) {
        @Suppress("DEPRECATION")
        val dataPacket = intent.getParcelableExtra<DataPacket>(EXTRA_PAYLOAD)
        if (dataPacket != null) {
            // Try specific extras first, then fallback to parsing the ID strings
            val fromNodeNum = intent.getIntExtra("from", 0).let { if (it != 0) it else null }
                ?: intent.getIntExtra("com.geeksville.mesh.From", 0).let { if (it != 0) it else null }
                ?: parseNodeNum(dataPacket.from)

            val toNodeNum = intent.getIntExtra("to", 0).let { if (it != 0) it else null }
                ?: intent.getIntExtra("com.geeksville.mesh.To", 0).let { if (it != 0) it else null }
                ?: parseNodeNum(dataPacket.to)

            Log.d(TAG, "DataPacket ${dataPacket.id}: fromStr=${dataPacket.from} -> 0x${Integer.toHexString(fromNodeNum)}, toStr=${dataPacket.to} -> 0x${Integer.toHexString(toNodeNum)}")

            val portNum = PortNum.entries.find { it.value == dataPacket.dataType } ?: PortNum.UNKNOWN_APP
            val payloadBytes = dataPacket.bytes ?: okio.ByteString.EMPTY
            
            val meshPacket = MeshPacket(
                from = fromNodeNum,
                to = toNodeNum,
                id = dataPacket.id,
                decoded = org.meshtastic.proto.Data(
                    portnum = portNum,
                    payload = payloadBytes
                ),
                rx_snr = dataPacket.snr,
                rx_rssi = dataPacket.rssi
            )
            _packetFlow.tryEmit(meshPacket)
        }
    }

    companion object {
        private const val TAG = "SuzumeReceiver"

        const val ACTION_RECEIVED_MESH_PACKET = "com.geeksville.mesh.RECEIVED_MESH_PACKET"
        const val ACTION_NODE_CHANGE = "com.geeksville.mesh.NODE_CHANGE"
        const val ACTION_CONNECTION_CHANGED = "com.geeksville.mesh.CONNECTION_CHANGED"
        const val ACTION_MESH_CONNECTED = "com.geeksville.mesh.MESH_CONNECTED"

        private const val EXTRA_PACKET = "com.geeksville.mesh.MeshPacket"
        private const val EXTRA_PAYLOAD = "com.geeksville.mesh.Payload"

        private val _packetFlow = MutableSharedFlow<MeshPacket>(extraBufferCapacity = 64)
        val packetFlow = _packetFlow.asSharedFlow()

        private val _statusUpdateFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
        val statusUpdateFlow = _statusUpdateFlow.asSharedFlow()
    }
}
