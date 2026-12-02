package com.aetherproxy.app.ui.home

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aetherproxy.app.data.model.ConnectionState
import com.aetherproxy.app.data.model.ProxyProfile
import com.aetherproxy.app.data.model.VpnStatus
import com.aetherproxy.app.ui.UiState
import com.aetherproxy.app.ui.components.EmptyState
import com.aetherproxy.app.ui.components.LatencyChip
import com.aetherproxy.app.ui.components.ProtocolBadge
import com.aetherproxy.app.ui.components.ScreenHeader
import com.aetherproxy.app.ui.components.SectionCard
import com.aetherproxy.app.ui.components.StatTile
import com.aetherproxy.app.ui.components.StatusPill
import com.aetherproxy.app.ui.components.protocolColor
import com.aetherproxy.app.ui.theme.ConnectedGreen
import com.aetherproxy.app.ui.theme.DangerRed
import com.aetherproxy.app.ui.theme.ElectricCyan
import com.aetherproxy.app.ui.theme.ElectricIndigo
import com.aetherproxy.app.util.Format
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: UiState,
    isBusy: Boolean,
    onDisconnect: () -> Unit,
    smartProgress: String?,
    refreshingIds: Set<String>,
    onSmartConnect: () -> Unit,
    onCountryChange: (String) -> Unit,
    findingProgress: String?,
    onAddSubscription: (String, String, String) -> Unit,
    onEditSubscription: (String, String, String, String) -> Unit,
    clipboardLink: String?,
    onImportClipboard: () -> Unit,
    onDismissClipboard: () -> Unit,
    onRefreshSubscription: (String) -> Unit,
    onRefreshAllSubscriptions: () -> Unit,
    onDeleteSubscription: (String) -> Unit,
    onImportLink: () -> Unit
) {
    val context = LocalContext.current
    val vpn = state.vpnStatus
    val connected = vpn.state == ConnectionState.CONNECTED
    val transitioning = vpn.isTransitioning
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(connected, vpn.connectedSince) {
        while (connected) {
            now = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    var afterPermission by remember { mutableStateOf<(() -> Unit)?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            afterPermission?.invoke()
        } else {
            Toast.makeText(context, "VPN permission is required", Toast.LENGTH_SHORT).show()
        }
        afterPermission = null
    }

    fun ensurePermissionThen(action: () -> Unit) {
        val prepareIntent = VpnService.prepare(context)
        com.aetherproxy.app.util.DiagLog.log(
            context,
            "VpnService.prepare -> ${if (prepareIntent == null) "granted" else "needs permission"}"
        )
        if (prepareIntent != null) {
            afterPermission = action
            permissionLauncher.launch(prepareIntent)
        } else {
            action()
        }
    }

    val smartBusy = smartProgress != null

    fun requestConnectionChange() {
        com.aetherproxy.app.util.DiagLog.log(context, "button tap: transitioning=$transitioning connected=$connected smart=$smartBusy")
        when {
            smartBusy -> onDisconnect()
            transitioning -> Unit
            connected -> onDisconnect()
            else -> ensurePermissionThen(onSmartConnect)
        }
    }

    Column(Modifier.fillMaxSize()) {
    ScreenHeader(
        title = "Aether",
        subtitle = "Private by design",
        actions = {
            StatusPill(
                label = when (vpn.state) {
                    ConnectionState.CONNECTED -> "Connected"
                    ConnectionState.CONNECTING -> "Connecting"
                    ConnectionState.DISCONNECTING -> "Stopping"
                    ConnectionState.ERROR -> "Error"
                    ConnectionState.DISCONNECTED -> "Offline"
                },
                color = when (vpn.state) {
                    ConnectionState.CONNECTED -> ConnectedGreen
                    ConnectionState.CONNECTING, ConnectionState.DISCONNECTING -> ElectricCyan
                    ConnectionState.ERROR -> DangerRed
                    ConnectionState.DISCONNECTED -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    )

    LazyColumn(
        modifier = Modifier.fillMaxWidth().weight(1f),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 0.dp,
            bottom = 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (state.profiles.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.Bolt,
                    title = "No profiles yet",
                    description = "Add a subscription below or import a single share link to get started. Aether supports VLESS, Trojan, Shadowsocks and Hysteria2.",
                )
            }
            item {
                Surface(
                    onClick = onImportLink,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text("Import a single share link", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        } else {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ConnectOrb(
                        state = vpn.state,
                        enabled = !isBusy,
                        onClick = ::requestConnectionChange
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = when {
                                smartProgress != null -> smartProgress
                                connected -> "Protected"
                                transitioning -> "Connecting…"
                                vpn.state == ConnectionState.ERROR -> "Tap to retry"
                                else -> "Tap to connect"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = when {
                                connected && vpn.connectedSince > 0L -> Format.duration(now - vpn.connectedSince)
                                connected -> "Traffic is tunneled"
                                else -> "Fastest server in the selected country"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (clipboardLink != null) {
                item {
                    SectionCard {
                        val uri = remember(clipboardLink) { android.net.Uri.parse(clipboardLink) }
                        Text("Server link in your clipboard", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${uri.scheme} • ${uri.host ?: "unknown host"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            androidx.compose.material3.TextButton(onClick = onImportClipboard) { Text("Import") }
                            androidx.compose.material3.TextButton(onClick = onDismissClipboard) { Text("Dismiss") }
                        }
                    }
                }
            }

            if (vpn.state == ConnectionState.ERROR) {
                item {
                    ErrorBanner(vpn.error ?: "The tunnel could not be established")
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile(
                        icon = Icons.Rounded.ArrowUpward,
                        label = "Upload",
                        value = Format.speed(vpn.uploadSpeed),
                        detail = Format.bytes(vpn.uploadBytes),
                        accent = ElectricIndigo,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        icon = Icons.Rounded.ArrowDownward,
                        label = "Download",
                        value = Format.speed(vpn.downloadSpeed),
                        detail = Format.bytes(vpn.downloadBytes),
                        accent = ElectricCyan,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (connected) {
                item {
                    SectionCard {
                        Text("Connection", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        val nodeCountry = state.selectedProfile?.let { p ->
                            com.aetherproxy.app.util.Countries.codeFor(p)?.let {
                                "${com.aetherproxy.app.util.Countries.flag(it)} ${com.aetherproxy.app.util.Countries.displayName(it)}"
                            }
                        }
                        Text(
                            vpn.profileName ?: "Active server",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            listOfNotNull(nodeCountry, vpn.server).joinToString("  •  "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        val exitCountry = vpn.exitCountry?.let {
                            "${com.aetherproxy.app.util.Countries.flag(it)} ${com.aetherproxy.app.util.Countries.displayName(it)}"
                        }
                        Text(
                            "Exit IP: " + (vpn.exitIp ?: "detecting…") +
                                (exitCountry?.let { "  •  $it" } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                SectionCard {
                    Text("Connect to", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Pick a country and Aether selects its fastest server for you.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    com.aetherproxy.app.ui.components.CountryPicker(
                        profiles = state.profiles,
                        country = state.settings.homeCountry,
                        onCountry = onCountryChange
                    )
                    if (findingProgress != null) {
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                findingProgress,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item {
            com.aetherproxy.app.ui.subscriptions.SubscriptionsSection(
                subscriptions = state.subscriptions,
                profiles = state.profiles,
                refreshingIds = refreshingIds,
                isBusy = isBusy,
                onAdd = onAddSubscription,
                onEdit = onEditSubscription,
                onRefresh = onRefreshSubscription,
                onRefreshAll = onRefreshAllSubscriptions,
                onDelete = onDeleteSubscription
            )
        }
    }
}
}

@Composable
private fun ConnectOrb(
    state: ConnectionState,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val connected = state == ConnectionState.CONNECTED
    val accent = when (state) {
        ConnectionState.CONNECTED -> ConnectedGreen
        ConnectionState.ERROR -> DangerRed
        ConnectionState.CONNECTING, ConnectionState.DISCONNECTING -> ElectricCyan
        ConnectionState.DISCONNECTED -> ElectricIndigo
    }

    Box(
        modifier = Modifier.size(96.dp),
        contentAlignment = Alignment.Center
    ) {
        if (connected) {
            Canvas(Modifier.size(96.dp)) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.22f), Color.Transparent),
                        center = center,
                        radius = size.minDimension / 2f
                    ),
                    radius = size.minDimension / 2f
                )
            }
        }
        Box(
            modifier = Modifier
                .size(72.dp)
                .border(1.dp, accent.copy(alpha = 0.28f), CircleShape)
        )
        Surface(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.size(56.dp),
            shape = CircleShape,
            color = Color.Transparent,
            contentColor = Color.White
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                accent.copy(alpha = 0.95f),
                                if (connected) ElectricCyan else Color(0xFF4F46E5)
                            ),
                            start = Offset.Zero,
                            end = Offset(400f, 400f)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.PowerSettingsNew,
                    contentDescription = if (connected) "Disconnect" else "Connect",
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}


@Composable
private fun MiniTag(label: String, color: Color) {
    Surface(color = color.copy(alpha = 0.10f), contentColor = color, shape = RoundedCornerShape(6.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun ErrorBanner(message: String) {
    AnimatedVisibility(visible = true) {
        Surface(
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f),
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Rounded.ErrorOutline, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text(message, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

