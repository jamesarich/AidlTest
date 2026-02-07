package org.meshtastic.aidltest

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.PowerOff
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import org.meshtastic.aidltest.service.ConnectionStatus
import org.meshtastic.aidltest.ui.MainViewModel
import org.meshtastic.aidltest.ui.theme.AidlTestTheme
import org.meshtastic.core.model.NodeInfo
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.Position
import org.meshtastic.proto.Telemetry
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AidlTestTheme {
                val viewModel: MainViewModel = viewModel()
                MainScreen(viewModel)
            }
        }
    }
}

@Composable
fun MainScreen(viewModel: MainViewModel) {
    val status by viewModel.connectionStatus.collectAsState()
    val nodes by viewModel.nodes.collectAsState()
    val packets by viewModel.packetLog.collectAsState()
    val myId by viewModel.myId.collectAsState()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 48.dp, bottom = 16.dp, start = 24.dp, end = 24.dp)
            ) {
                Text(
                    text = "Meshtastic Test App",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.5).sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            item {
                ConnectionDashboard(
                    status = status,
                    myId = myId,
                    onBind = { viewModel.bind() },
                    onUnbind = { viewModel.unbind() }
                )
            }
            
            item {
                Text(
                    text = "Nodes In Mesh (${nodes.size})",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
            
            if (nodes.isEmpty()) {
                item {
                    EmptyState(text = "No nodes discovered yet.")
                }
            } else {
                items(nodes) { node ->
                    NodeCard(node = node)
                }
            }
            
            item {
                Text(
                    text = "Live Packet Stream",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
            
            if (packets.isEmpty()) {
                item {
                    EmptyState(text = "Waiting for packets...")
                }
            } else {
                items(packets) { packet ->
                    PacketItem(packet = packet)
                }
            }
            
            item {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
fun ConnectionDashboard(
    status: ConnectionStatus,
    myId: String?,
    onBind: () -> Unit,
    onUnbind: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Connection Dashboard",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            StatusIndicator(status = status)
            
            if (myId != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Local Node ID: $myId",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            
            Spacer(modifier = Modifier.height(24.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onBind,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    enabled = status == ConnectionStatus.DISCONNECTED || status == ConnectionStatus.NOT_FOUND,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(Icons.Rounded.Power, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Bind", fontWeight = FontWeight.Bold)
                }
                
                OutlinedButton(
                    onClick = onUnbind,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    enabled = status == ConnectionStatus.CONNECTED || status == ConnectionStatus.CONNECTING,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(Icons.Rounded.PowerOff, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Unbind", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun NodeCard(node: NodeInfo) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.SettingsInputAntenna,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            
            Spacer(modifier = Modifier.width(16.dp))
            
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = node.user?.longName ?: "Unknown Node",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "ID: 0x${Integer.toUnsignedString(node.num, 16).uppercase()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.BatteryFull,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = if ((node.batteryLevel ?: 0) > 20) Color(0xFFC6FF00) else Color.Red
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${node.batteryLevel ?: 0}%",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
                Text(
                    text = node.user?.hwModelString ?: "Unknown HW",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

@Composable
fun PacketItem(packet: MeshPacket) {
    val decoded = packet.decoded
    val portNum = decoded?.portnum
    val portName = portNum?.name ?: "ENCRYPTED"
    
    val portColor = when (portNum) {
        PortNum.POSITION_APP -> Color(0xFF00B0FF) // Blue
        PortNum.TEXT_MESSAGE_APP -> Color(0xFFC6FF00) // Green
        PortNum.TELEMETRY_APP -> Color(0xFFFFD600) // Yellow
        else -> Color(0xFFC6FF00)
    }

    var messageText: String? = null
    
    if (decoded != null) {
        val payload = decoded.payload
        when (portNum) {
            PortNum.TEXT_MESSAGE_APP -> {
                messageText = payload.utf8()
            }
            PortNum.POSITION_APP -> {
                try {
                    val pos = Position.ADAPTER.decode(payload)
                    val lat = pos.latitude_i?.toDouble()?.div(1e7)
                    val lon = pos.longitude_i?.toDouble()?.div(1e7)
                    if (lat != null && lon != null) {
                        messageText = "📍 Lat: ${String.format(Locale.US, "%.5f", lat)}, Lon: ${String.format(Locale.US, "%.5f", lon)}"
                    }
                } catch (e: Exception) {
                    Log.e("PacketItem", "Error decoding position", e)
                    messageText = "Error decoding position"
                }
            }
            PortNum.TELEMETRY_APP -> {
                try {
                    val tel = Telemetry.ADAPTER.decode(payload)
                    tel.device_metrics?.let { dm ->
                        messageText = "🔋 Battery: ${dm.battery_level}%, Voltage: ${dm.voltage}V"
                    }
                    tel.environment_metrics?.let { em ->
                        val env = listOfNotNull(
                            em.temperature?.let { "Temp: ${String.format(Locale.US, "%.1f", it)}°C" },
                            em.relative_humidity?.let { "Hum: ${String.format(Locale.US, "%.1f", it)}%" }
                        ).joinToString(", ")
                        if (env.isNotEmpty()) {
                            messageText = if (messageText == null) env else "$messageText | $env"
                        }
                    }
                } catch (e: Exception) {
                    Log.e("PacketItem", "Error decoding telemetry", e)
                    messageText = "Error decoding telemetry"
                }
            }
            else -> {}
        }
    }
    
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(
                            if (decoded != null) portColor.copy(alpha = 0.2f) 
                            else MaterialTheme.colorScheme.errorContainer
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (decoded != null) Icons.AutoMirrored.Rounded.ArrowForward else Icons.Rounded.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = if (decoded != null) portColor else MaterialTheme.colorScheme.onErrorContainer
                    )
                }
                
                Spacer(modifier = Modifier.width(12.dp))
                
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "[$portName]",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = if (decoded != null) portColor else MaterialTheme.colorScheme.error
                            )
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "ID: ${Integer.toUnsignedString(packet.id)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val fromHex = "0x" + Integer.toUnsignedString(packet.from, 16).uppercase()
                    val toHex = if (packet.to == -1) "BROADCAST" else "0x" + Integer.toUnsignedString(packet.to, 16).uppercase()
                    Text(
                        text = "From $fromHex to $toHex",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                
                if (packet.rx_snr != 0f) {
                    Text(
                        text = "${String.format(Locale.US, "%.1f", packet.rx_snr)} SNR",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            if (messageText != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.5f))
                        .padding(8.dp)
                ) {
                    Text(
                        text = messageText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyState(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun StatusIndicator(status: ConnectionStatus) {
    val (color, label) = when (status) {
        ConnectionStatus.CONNECTED -> Color(0xFFC6FF00) to "Connected"
        ConnectionStatus.CONNECTING -> Color(0xFFFFD600) to "Connecting..."
        ConnectionStatus.DISCONNECTED -> Color(0xFFFF5252) to "Disconnected"
        ConnectionStatus.NOT_FOUND -> Color(0xFF9E9E9E) to "Service Not Found"
    }
    
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.1f))
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.5.sp
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Preview(showBackground = true, device = "spec:width=411dp,height=891dp,navigation=buttons")
@Composable
fun MainScreenPreview() {
    AidlTestTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp)
            ) {
                Text(
                    text = "Meshtastic Test App",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                    modifier = Modifier.padding(vertical = 24.dp)
                )
                ConnectionDashboard(
                    status = ConnectionStatus.CONNECTED,
                    myId = "0x12345678",
                    onBind = {},
                    onUnbind = {}
                )
            }
        }
    }
}
