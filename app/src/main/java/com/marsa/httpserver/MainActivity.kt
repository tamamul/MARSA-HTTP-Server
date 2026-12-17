package com.marsa.httpserver

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.documentfile.provider.DocumentFile

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        ServerStateHolder.update {
            it.copy(ipAddress = NetworkUtils.getLocalIpAddress())
        }

        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Color(0xFF2563EB),
                    secondary = Color(0xFF16A34A),
                    background = Color(0xFFF8FAFC),
                    surface = Color.White
                )
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    DashboardScreen()
                }
            }
        }
    }
}

@Composable
fun DashboardScreen() {
    val context = LocalContext.current
    val state by ServerStateHolder.state.collectAsState()

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            val doc = DocumentFile.fromTreeUri(context, uri)
            val count = SafStorageManager(context, uri).countFilesRecursive()
            ServerStateHolder.update {
                it.copy(
                    rootFolderUri = uri,
                    rootFolderName = doc?.name ?: uri.lastPathSegment ?: "Folder Terpilih",
                    fileCount = count,
                    errorMessage = null
                )
            }
        }
    }

    val qrBitmap = remember(state.serverUrl, state.isRunning) {
        if (state.isRunning) QrCodeUtils.generateQrBitmap(state.serverUrl, 480) else null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("MARSA HTTP Server", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                Text("Wi-Fi Local File Server", fontSize = 13.sp, color = Color(0xFF64748B))
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = if (state.isRunning) Color(0xFFDCFCE7) else Color(0xFFF1F5F9)
            ) {
                Text(
                    text = if (state.isRunning) "ON" else "OFF",
                    color = if (state.isRunning) Color(0xFF15803D) else Color(0xFF475569),
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        // Info Alamat Server
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Informasi Jaringan", fontWeight = FontWeight.SemiBold, color = Color(0xFF0F172A))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("IP Address", color = Color(0xFF64748B))
                    Text(state.ipAddress, fontWeight = FontWeight.Medium)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Port", color = Color(0xFF64748B))
                    Text(state.port.toString(), fontWeight = FontWeight.Medium)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Jumlah File", color = Color(0xFF64748B))
                    Text("${state.fileCount} file", fontWeight = FontWeight.Medium)
                }

                Divider(color = Color(0xFFE2E8F0))

                Text("Alamat Akses", fontSize = 12.sp, color = Color(0xFF64748B))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF8FAFC), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = state.serverUrl,
                        fontSize = 12.sp,
                        color = Color(0xFF2563EB),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(ClipData.newPlainText("MARSA Server URL", state.serverUrl))
                        Toast.makeText(context, "Alamat disalin!", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = Color(0xFF2563EB))
                    }
                }
            }
        }

        // Folder Picker
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Folder Dibagikan", fontWeight = FontWeight.SemiBold, color = Color(0xFF0F172A))
                    Text(state.rootFolderName, fontSize = 13.sp, color = Color(0xFF64748B))
                }
                OutlinedButton(
                    onClick = { folderPicker.launch(null) },
                    enabled = !state.isRunning
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pilih")
                }
            }
        }

        // Error Message
        state.errorMessage?.let { msg ->
            Text(msg, color = Color(0xFFDC2626), fontSize = 13.sp)
        }

        // Tombol START & STOP
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = {
                    val uri = state.rootFolderUri
                    if (uri == null) {
                        ServerStateHolder.update { it.copy(errorMessage = "Pilih folder yang ingin dibagikan terlebih dahulu.") }
                        return@Button
                    }
                    val intent = Intent(context, ServerService::class.java).apply {
                        action = ServerService.ACTION_START
                        putExtra(ServerService.EXTRA_FOLDER_URI, uri.toString())
                        putExtra(ServerService.EXTRA_PORT, state.port)
                        putExtra(ServerService.EXTRA_TOKEN, state.token)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startForegroundService(intent)
                    } else {
                        context.startService(intent)
                    }
                },
                enabled = !state.isRunning,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                modifier = Modifier.weight(1f).height(50.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("START")
            }

            Button(
                onClick = {
                    val intent = Intent(context, ServerService::class.java).apply {
                        action = ServerService.ACTION_STOP
                    }
                    context.startService(intent)
                },
                enabled = state.isRunning,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                modifier = Modifier.weight(1f).height(50.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.Stop, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("STOP")
            }
        }

        // QR Code
        if (qrBitmap != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Scan QR untuk membuka di browser", fontWeight = FontWeight.Medium, fontSize = 14.sp)
                    Image(
                        bitmap = qrBitmap.asImageBitmap(),
                        contentDescription = "QR Code Server",
                        modifier = Modifier.size(210.dp)
                    )
                }
            }
        }
    }
}