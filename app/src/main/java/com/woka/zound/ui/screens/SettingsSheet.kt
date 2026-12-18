package com.woka.zound.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.woka.zound.BuildConfig
import com.woka.zound.data.local.LibraryState
import com.woka.zound.data.model.AccountInfo
import com.woka.zound.data.model.AudioQuality
import com.woka.zound.ui.theme.*

private val RegionOptions = listOf(
    "ID" to "Indonesia",
    "US" to "United States",
    "JP" to "Japan",
    "KR" to "South Korea",
    "GB" to "United Kingdom",
    "ZZ" to "Global"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    library: LibraryState,
    account: AccountInfo,
    isSyncing: Boolean,
    cachedStreamCount: Int,
    onDismiss: () -> Unit,
    onSignInClick: () -> Unit,
    onSyncNowClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onQualitySelect: (AudioQuality) -> Unit,
    onCountrySelect: (String) -> Unit,
    onToggleAutoplay: (Boolean) -> Unit,
    onClearStreamCache: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ZoundSurface,
        contentColor = ZoundTextPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = ZoundTextTertiary) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Text(
                text = "Account & Settings",
                style = MaterialTheme.typography.headlineSmall,
                color = ZoundTextPrimary
            )

            // YouTube Music Account Sync Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (account.loggedIn) Brush.horizontalGradient(listOf(Color(0xFF192720), ZoundSurfaceElevated))
                        else Brush.horizontalGradient(listOf(Color(0xFF2E0B15), ZoundSurfaceElevated))
                    )
                    .border(
                        1.dp,
                        if (account.loggedIn) Color(0xFF00E676).copy(alpha = 0.35f)
                        else ZoundCrimson.copy(alpha = 0.35f),
                        RoundedCornerShape(14.dp)
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (account.loggedIn) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (account.accountPhotoUrl.isNotBlank()) {
                            AsyncImage(
                                model = account.accountPhotoUrl,
                                contentDescription = account.accountName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .border(1.5.dp, Color(0xFF00E676), CircleShape)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(ZoundCrimson),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = account.accountName.firstOrNull()?.uppercase() ?: "Z",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = account.accountName,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = account.channelHandle.ifBlank { "Connected to YouTube Music" },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF69F0AE)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onSyncNowClick,
                            enabled = !isSyncing,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = ZoundBlack
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    color = ZoundBlack,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Icon(Icons.Rounded.Sync, null, modifier = Modifier.size(17.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(if (isSyncing) "Syncing..." else "Sync Now", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onLogoutClick,
                            shape = CircleShape,
                            border = androidx.compose.foundation.BorderStroke(1.dp, ZoundChipBorder),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.Logout,
                                null,
                                tint = Color.White,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Sign out", color = Color.White)
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AccountCircle,
                            contentDescription = null,
                            tint = ZoundCrimsonSoft,
                            modifier = Modifier.size(38.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "YouTube Music Account",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            Text(
                                text = "Sign in to sync your personalized Home, Liked Music, Playlists, History & Subscriptions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ZoundTextSecondary
                            )
                        }
                    }
                    Button(
                        onClick = {
                            onDismiss()
                            onSignInClick()
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = ZoundBlack
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Login, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sign in with YouTube Music", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Audio Quality
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Audio Quality",
                    style = MaterialTheme.typography.titleMedium,
                    color = ZoundTextPrimary
                )
                AudioQuality.entries.forEach { q ->
                    val selected = library.audioQuality == q
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) ZoundSurfaceHigh else ZoundSurfaceElevated)
                            .clickable { onQualitySelect(q) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onQualitySelect(q) },
                            colors = RadioButtonDefaults.colors(selectedColor = ZoundCrimson)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(q.label, style = MaterialTheme.typography.titleSmall, color = ZoundTextPrimary)
                            Text(q.description, style = MaterialTheme.typography.bodySmall, color = ZoundTextSecondary)
                        }
                    }
                }
            }

            // Autoplay Radio Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ZoundSurfaceElevated)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Autoplay Radio", style = MaterialTheme.typography.titleSmall, color = ZoundTextPrimary)
                    Text(
                        "Automatically queue similar songs when playing a track",
                        style = MaterialTheme.typography.bodySmall,
                        color = ZoundTextSecondary
                    )
                }
                Switch(
                    checked = library.autoplayRadio,
                    onCheckedChange = onToggleAutoplay,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = ZoundCrimson
                    )
                )
            }

            // Content Region / Charts Country
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Charts & Content Region",
                    style = MaterialTheme.typography.titleMedium,
                    color = ZoundTextPrimary
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    RegionOptions.chunked(3).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            row.forEach { (code, label) ->
                                val selected = library.countryCode.equals(code, ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) Color.White else ZoundSurfaceElevated)
                                        .clickable { onCountrySelect(code) }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "$code • ${label.substringBefore(" ")}",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) ZoundBlack else ZoundTextPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Clean Storage & Audio URL Cache Section (zero internal engine details exposed)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ZoundSurfaceElevated)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Audio URL Cache",
                            style = MaterialTheme.typography.titleSmall,
                            color = ZoundTextPrimary
                        )
                        Text(
                            text = if (cachedStreamCount > 0)
                                "$cachedStreamCount temporary stream URLs cached"
                            else "Refresh temporary stream links if playback stalls",
                            style = MaterialTheme.typography.bodySmall,
                            color = ZoundTextSecondary
                        )
                    }
                }
                OutlinedButton(
                    onClick = onClearStreamCache,
                    shape = CircleShape,
                    border = androidx.compose.foundation.BorderStroke(1.dp, ZoundChipBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.CleaningServices, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Clear Audio URL Cache", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }

            Text(
                text = "Zound v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodySmall,
                color = ZoundTextTertiary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            )
        }
    }
}
