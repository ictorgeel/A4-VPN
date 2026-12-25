package com.a4vpn.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.a4vpn.app.MainViewModel
import com.a4vpn.app.model.Server

private val HomeBackgroundTop = Color(0xFF090617)
private val HomeBackgroundMiddle = Color(0xFF140B2D)
private val HomeBackgroundBottom = Color(0xFF0B071C)
private val HomeCardFill = Color(0xFF1E1938)
private val HomeCardBorder = Color(0xFF3B3266)
private val HomeViolet = Color(0xFF9B5CFF)
private val HomeMagenta = Color(0xFFB64BFF)
private val HomeCyan = Color(0xFF2BD9FF)
private val HomeCyanLight = Color(0xFF46E5FF)
private val HomeMint = Color(0xFF6EE7B7)
private val HomeChart = Color(0xFF8B5CF6)
private val HomeLightBackgroundTop = Color(0xFFF0EEF5)
private val HomeLightBackgroundMiddle = Color(0xFFEBE9F1)
private val HomeLightBackgroundBottom = Color(0xFFE5E3ED)
private val HomeLightCardFill = Color(0xFFF8F7FC)
private val HomeLightCardBorder = Color(0xFFC9C5D8)
private val HomeLightText = Color(0xFF2C283B)
private val HomeLightMuted = Color(0xFF5F596F)
private val HomeLightViolet = Color(0xFF6547AA)

@Composable
fun MainScreen(vm: MainViewModel, modifier: Modifier, onConnect: () -> Unit) {
    val language by vm.language.collectAsState()
    val t: (String) -> String = { AppStrings.text(it, language) }
    val connected by vm.connected.collectAsState()
    val connectedServer by vm.connectedServer.collectAsState()
    val selectedServer by vm.selected.collectAsState()
    val connecting by vm.connecting.collectAsState()
    val duration by vm.duration.collectAsState()
    val downloadSpeed by vm.downloadSpeed.collectAsState()
    val uploadSpeed by vm.uploadSpeed.collectAsState()
    val downloaded by vm.downloaded.collectAsState()
    val uploaded by vm.uploaded.collectAsState()
    val darkTheme by vm.darkTheme.collectAsState()
    val backgroundColors = if (darkTheme) {
        listOf(HomeBackgroundTop, HomeBackgroundMiddle, HomeBackgroundBottom)
    } else {
        listOf(HomeLightBackgroundTop, HomeLightBackgroundMiddle, HomeLightBackgroundBottom)
    }
    val cardFill = if (darkTheme) HomeCardFill else HomeLightCardFill
    val cardBorder = if (darkTheme) HomeCardBorder else HomeLightCardBorder
    val primaryText = if (darkTheme) Color(0xFFF2EEFF) else HomeLightText
    val mutedText = if (darkTheme) Color(0xFFBDB5DA) else HomeLightMuted

    val status = when {
        connected -> t("connected")
        connecting -> t("connecting")
        else -> t("disconnected")
    }
    val statusColor = when {
        connected -> if (darkTheme) HomeMint else Color(0xFF146A4E)
        connecting -> if (darkTheme) Color(0xFFF5C76A) else Color(0xFF7B510D)
        else -> if (darkTheme) Color(0xFFAAA3C5) else Color(0xFF5F596F)
    }
    val shownServer = if (connected) connectedServer ?: selectedServer else selectedServer

    Column(
        modifier.fillMaxSize()
            .background(Brush.verticalGradient(backgroundColors))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (shownServer != null) {
                ServerTierPill(shownServer, language, darkTheme, Modifier.weight(1f))
            } else {
                Spacer(Modifier.weight(1f))
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = if (connected) {
                    if (darkTheme) Color(0xFF12332B) else Color(0xFFDDF3EA)
                } else if (darkTheme) Color(0xFF211B36) else Color(0xFFE4E1EE),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (connected) {
                        if (darkTheme) Color(0xFF2B6E5B) else Color(0xFF8CB2A3)
                    } else cardBorder,
                ),
            ) {
                Text(
                    status,
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                    color = statusColor,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        // Together with the Column's 14dp spacing, this keeps 22dp clear above the neon ring.
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(236.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(224.dp)) {
                val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                val radius = size.minDimension / 2f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(HomeViolet.copy(alpha = 0.19f), HomeMagenta.copy(alpha = 0.08f), Color.Transparent),
                        center = center,
                        radius = radius,
                    ),
                    radius = radius,
                    center = center,
                )
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(HomeMagenta, HomeViolet, HomeViolet.copy(alpha = 0.8f), HomeCyan, HomeCyanLight, HomeMagenta),
                        center = center,
                    ),
                    radius = radius * 0.91f,
                    center = center,
                    style = Stroke(width = 5.dp.toPx()),
                )
                drawCircle(
                    color = HomeViolet.copy(alpha = 0.45f),
                    radius = radius * 0.98f,
                    center = center,
                    style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 7.dp.toPx()))),
                )
            }

            Box(
                modifier = Modifier.size(142.dp)
                    .background(
                        Brush.linearGradient(listOf(HomeMagenta, HomeViolet, HomeCyan)),
                        CircleShape,
                    )
                    .padding(4.dp)
                    .clip(CircleShape)
                    .background(if (darkTheme) Color(0xFF21183B) else Color(0xFFF8F7FC), CircleShape)
                    .clickable(enabled = !connecting, role = Role.Button, onClick = onConnect),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (connecting) {
                        CircularProgressIndicator(modifier = Modifier.size(34.dp), strokeWidth = 3.dp, color = Color.White)
                    } else {
                        Icon(
                            if (connected) Icons.Default.Lock else Icons.Default.LockOpen,
                            contentDescription = null,
                            modifier = Modifier.size(36.dp),
                            tint = Color.White,
                        )
                    }
                    Text(
                        when {
                            connecting -> t("wait")
                            connected -> t("disconnect")
                            else -> t("connect")
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = cardFill),
            border = androidx.compose.foundation.BorderStroke(1.dp, cardBorder),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(t("duration"), style = MaterialTheme.typography.labelMedium, color = mutedText)
                    Text(if (connected) duration else "00:00:00", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = primaryText)
                }
                when {
                    connected -> Surface(shape = CircleShape, color = Color(0xFF16A34A), modifier = Modifier.size(34.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Check, contentDescription = t("connected"), tint = Color.White, modifier = Modifier.size(21.dp))
                        }
                    }
                    !connecting -> Icon(Icons.Default.CloudOff, contentDescription = t("disconnected"), tint = if (darkTheme) Color(0xFFAAA3C5) else mutedText, modifier = Modifier.size(28.dp))
                    else -> CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = HomeViolet)
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricCard(t("download_speed"), downloadSpeed, "↓", darkTheme, Modifier.weight(1f))
            MetricCard(t("upload_speed"), uploadSpeed, "↑", darkTheme, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricCard(t("downloaded"), downloaded, null, darkTheme, Modifier.weight(1f))
            MetricCard(t("uploaded"), uploaded, null, darkTheme, Modifier.weight(1f))
        }
    }
}

@Composable
private fun ServerTierPill(server: Server, language: String, darkTheme: Boolean, modifier: Modifier = Modifier) {
    val isVip = server.isVip
    val country = server.localizedCountry(language) ?: server.name
    val flag = server.countryFlag().orEmpty()
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = if (darkTheme) Color(0xE6211938) else HomeLightCardFill,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (darkTheme) {
            if (isVip) Color(0xFF7C4DFF) else HomeCardBorder
        } else {
            if (isVip) Color(0xFFA188C4) else HomeLightCardBorder
        }),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (flag.isNotBlank()) Text(flag, style = MaterialTheme.typography.labelMedium)
            Text(
                country,
                modifier = Modifier.weight(1f),
                color = if (darkTheme) Color(0xFFF0EBFF) else HomeLightText,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Surface(
                shape = RoundedCornerShape(50),
                    color = if (darkTheme) {
                        if (isVip) Color(0xFF24183D) else Color(0xFF1A2132)
                    } else {
                        if (isVip) Color(0xFFE9E0FA) else Color(0xFFE2EEE9)
                    },
                    border = androidx.compose.foundation.BorderStroke(1.dp, if (darkTheme) {
                        if (isVip) Color(0xFF7C4DFF) else Color(0xFF3B5363)
                    } else {
                        if (isVip) Color(0xFFA188C4) else Color(0xFF8FB5A1)
                    }),
            ) {
                Text(
                    if (isVip) tTierVip() else tTierFree(language),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    color = if (darkTheme) {
                        if (isVip) Color(0xFFC4A7FF) else Color(0xFF9EE9D0)
                    } else {
                        if (isVip) Color(0xFF65439A) else Color(0xFF23654A)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

private fun tTierVip(): String = "VIP"
private fun tTierFree(language: String): String = AppStrings.text("free_badge", language)

@Composable
private fun MetricCard(label: String, value: String, arrow: String?, darkTheme: Boolean, modifier: Modifier = Modifier) {
    val history = remember { mutableStateListOf<Float>() }
    val cardFill = if (darkTheme) HomeCardFill else HomeLightCardFill
    val cardBorder = if (darkTheme) HomeCardBorder else HomeLightCardBorder
    val primaryText = if (darkTheme) Color(0xFFF2EEFF) else HomeLightText
    val mutedText = if (darkTheme) Color(0xFFBDB5DA) else HomeLightMuted
    LaunchedEffect(value) {
        parseTelemetryValue(value)?.let { sample ->
            history.add(sample)
            while (history.size > 18) history.removeAt(0)
        }
    }

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = cardFill),
            border = androidx.compose.foundation.BorderStroke(1.dp, cardBorder),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (arrow != null) Text(arrow, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = HomeChart)
                Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = mutedText, maxLines = 2, overflow = TextOverflow.Ellipsis, minLines = 2)
            }
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = primaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            TelemetrySparkline(history.toList(), Modifier.fillMaxWidth().height(28.dp))
        }
    }
}

private fun parseTelemetryValue(raw: String): Float? {
    val match = Regex("([0-9]+(?:\\.[0-9]+)?)\\s*(B|KB|MB|GB)(?:/s)?", RegexOption.IGNORE_CASE).find(raw) ?: return null
    val amount = match.groupValues[1].toFloatOrNull() ?: return null
    val scale = when (match.groupValues[2].uppercase()) {
        "KB" -> 1_024f
        "MB" -> 1_048_576f
        "GB" -> 1_073_741_824f
        else -> 1f
    }
    return amount * scale
}

@Composable
private fun TelemetrySparkline(samples: List<Float>, modifier: Modifier = Modifier) {
    if (samples.size < 2) return
    Canvas(modifier) {
        val low = samples.minOrNull() ?: return@Canvas
        val high = samples.maxOrNull() ?: return@Canvas
        val span = (high - low).takeIf { it > 0f } ?: 1f
        val points = samples.mapIndexed { index, sample ->
            androidx.compose.ui.geometry.Offset(
                x = size.width * index / (samples.lastIndex.coerceAtLeast(1)),
                y = size.height - ((sample - low) / span * size.height * 0.78f + size.height * 0.1f),
            )
        }
        val line = Path().apply {
            moveTo(points.first().x, points.first().y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
        }
        val area = Path().apply {
            moveTo(points.first().x, size.height)
            lineTo(points.first().x, points.first().y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
            lineTo(points.last().x, size.height)
            close()
        }
        drawPath(
            area,
            brush = Brush.verticalGradient(listOf(HomeChart.copy(alpha = 0.28f), HomeChart.copy(alpha = 0.01f))),
            style = Fill,
        )
        drawPath(line, color = HomeChart, style = Stroke(width = 1.7.dp.toPx()))
    }
}
