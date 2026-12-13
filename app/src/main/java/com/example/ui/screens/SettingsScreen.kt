package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SettingsBluetooth
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.firebase.UserProfile
import com.example.firebase.WaslaThemeMode
import com.example.ui.CloudSyncUiState
import com.example.ui.CloudUiState
import com.example.ui.MainUiState
import com.example.ui.components.CloudSyncStatusBanner
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.WaslaThemeMeta
import com.example.ui.theme.WaslaThemesCatalog
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  uiState: MainUiState,
  userProfileState: CloudUiState<UserProfile?>,
  syncState: CloudSyncUiState,
  onSyncNow: () -> Unit,
  onSelectTheme: (WaslaThemeMode) -> Unit,
  onSaveNickname: (String) -> Unit,
  onToggleAutoListen: (Boolean) -> Unit,
  onRequestPermissions: () -> Unit,
  onClearAllChats: () -> Unit,
  onSignOut: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val clipboard = LocalClipboardManager.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()

  val profile = (userProfileState as? CloudUiState.Success)?.data
  val initialName = profile?.displayName ?: uiState.nickname
  var nicknameDraft by remember { mutableStateOf(initialName) }
  var showClearConfirm by remember { mutableStateOf(false) }

  LaunchedEffect(profile?.displayName, uiState.nickname) {
    val bestName = profile?.displayName ?: uiState.nickname
    if (nicknameDraft.isBlank() && bestName.isNotBlank()) {
      nicknameDraft = bestName
    }
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.titleLarge,
          )
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background
          ),
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // Profile & Wasla ID Card
        item {
          val copiedMsg = stringResource(R.string.wasla_id_copied)
          Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(16.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.Person,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                  text = stringResource(R.string.profile_section),
                  style = MaterialTheme.typography.titleMedium,
                )
              }

              if (profile != null) {
                val daysLeft =
                  com.example.firebase.WaslaIdPolicy.daysRemaining(
                    (profile.waslaIdUpdatedAt ?: profile.createdAt)?.toDate()?.time
                  )
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                      Column {
                        Text(
                          text = stringResource(R.string.your_wasla_id),
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                          text = profile.waslaId,
                          style = MaterialTheme.typography.titleMedium,
                          fontWeight = FontWeight.Bold,
                          color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                      }
                      IconButton(
                        onClick = {
                          clipboard.setText(AnnotatedString(profile.waslaId))
                          scope.launch { snackbarHostState.showSnackbar(copiedMsg) }
                        }
                      ) {
                        Icon(
                          imageVector = Icons.Default.ContentCopy,
                          contentDescription = stringResource(R.string.copy_wasla_id),
                        )
                      }
                    }
                    Text(
                      text = stringResource(R.string.wasla_id_rotation_days, daysLeft),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                  }
                }
              }

              Spacer(modifier = Modifier.height(12.dp))
              OutlinedTextField(
                value = nicknameDraft,
                onValueChange = { nicknameDraft = it },
                label = { Text(stringResource(R.string.nickname_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("nickname_input"),
              )
              Spacer(modifier = Modifier.height(10.dp))
              Button(
                onClick = { onSaveNickname(nicknameDraft) },
                enabled = nicknameDraft.isNotBlank(),
                modifier = Modifier.height(48.dp).testTag("save_nickname_button"),
                shape = RoundedCornerShape(12.dp),
              ) {
                Text(stringResource(R.string.save))
              }
            }
          }
        }

        // Theme Gallery (10 Curated Light & Dark Themes)
        item {
          Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(16.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.Palette,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Column {
                  Text(
                    text = stringResource(R.string.theme_section),
                    style = MaterialTheme.typography.titleMedium,
                  )
                  Text(
                    text = stringResource(R.string.theme_section_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              Spacer(modifier = Modifier.height(14.dp))
              Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                WaslaThemesCatalog.chunked(2).forEach { rowThemes ->
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    rowThemes.forEach { meta ->
                      ThemeSwatchCard(
                        meta = meta,
                        selected = uiState.themeMode == meta.mode,
                        onClick = { onSelectTheme(meta.mode) },
                        modifier = Modifier.weight(1f),
                      )
                    }
                    if (rowThemes.size == 1) {
                      Spacer(modifier = Modifier.weight(1f))
                    }
                  }
                }
              }
            }
          }
        }

        // Adapter & Listening Card
        item {
          val engine = uiState.engineState
          Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(16.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.Bluetooth,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                  text = stringResource(R.string.adapter_section),
                  style = MaterialTheme.typography.titleMedium,
                )
              }
              Spacer(modifier = Modifier.height(12.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = stringResource(R.string.listen_toggle_label),
                  style = MaterialTheme.typography.bodyMedium,
                  modifier = Modifier.weight(1f),
                )
                Switch(
                  checked = uiState.autoListen,
                  onCheckedChange = onToggleAutoListen,
                  modifier = Modifier.testTag("settings_listen_switch"),
                )
              }
              Spacer(modifier = Modifier.height(10.dp))
              FilledTonalButton(
                onClick = { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_bt_settings_btn"),
                shape = RoundedCornerShape(12.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.SettingsBluetooth,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.open_bt_settings))
              }
            }
          }
        }

        // Permissions Card
        item {
          val perms = uiState.engineState.permissions
          Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.Security,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                  text = stringResource(R.string.permissions_section),
                  style = MaterialTheme.typography.titleMedium,
                )
              }

              PermissionCheckRow(label = "البحث والاكتشاف (Scan)", granted = perms.canScan)
              PermissionCheckRow(label = "الاتصال والاستقبال (Connect)", granted = perms.canConnect)
              PermissionCheckRow(label = "الإعلان والظهور (Advertise)", granted = perms.canAdvertise)

              if (!perms.allGranted) {
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                  onClick = onRequestPermissions,
                  modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_grant_perms"),
                  shape = RoundedCornerShape(12.dp),
                ) {
                  Text(stringResource(R.string.permission_grant_btn))
                }
              }
            }
          }
        }

        // Protocol Info Card
        item {
          Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(16.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.Radio,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.secondary,
                )
                Text(
                  text = stringResource(R.string.protocol_info_title),
                  style = MaterialTheme.typography.titleMedium,
                )
              }
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                text = stringResource(R.string.protocol_info_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        // Cloud Save & Sync Card
        item {
          Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(
                text = stringResource(R.string.sync_section_title),
                style = MaterialTheme.typography.titleMedium,
              )
              Text(
                text = stringResource(R.string.sync_section_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              CloudSyncStatusBanner(syncState = syncState, onSyncNow = onSyncNow)
            }
          }
        }

        // Local Data & Sign Out
        item {
          Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(
                text = stringResource(R.string.data_section),
                style = MaterialTheme.typography.titleMedium,
              )
              OutlinedButton(
                onClick = { showClearConfirm = true },
                enabled = uiState.conversations.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("clear_all_chats_btn"),
                shape = RoundedCornerShape(12.dp),
                colors =
                  ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                  ),
              ) {
                Icon(
                  imageVector = Icons.Default.DeleteSweep,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.clear_all_chats))
              }

              Button(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sign_out_button"),
                shape = RoundedCornerShape(12.dp),
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error
                  ),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.Logout,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.auth_sign_out))
              }
            }
          }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
      }
    }
  }

  if (showClearConfirm) {
    AlertDialog(
      onDismissRequest = { showClearConfirm = false },
      title = { Text(stringResource(R.string.clear_all_confirm_title)) },
      text = { Text(stringResource(R.string.clear_all_confirm_body)) },
      confirmButton = {
        Button(
          onClick = {
            onClearAllChats()
            showClearConfirm = false
          },
          colors =
            ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.testTag("confirm_clear_all_btn"),
        ) {
          Text(stringResource(R.string.confirm_delete))
        }
      },
      dismissButton = {
        TextButton(onClick = { showClearConfirm = false }) { Text(stringResource(R.string.cancel)) }
      },
    )
  }
}

@Composable
private fun ThemeSwatchCard(
  meta: WaslaThemeMeta,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val borderColor =
    if (selected) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
  val borderWidth = if (selected) 2.dp else 1.dp

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
    modifier =
      modifier
        .clip(RoundedCornerShape(16.dp))
        .border(borderWidth, borderColor, RoundedCornerShape(16.dp))
        .clickable(onClick = onClick)
        .testTag("theme_option_${meta.mode.name.lowercase()}"),
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      // Mini chat preview box
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(meta.backgroundColor)
            .padding(6.dp)
      ) {
        // Incoming bubble
        Box(
          modifier =
            Modifier.align(Alignment.TopEnd)
              .fillMaxWidth(0.58f)
              .height(16.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(meta.surfaceColor)
        )
        // Outgoing bubble
        Box(
          modifier =
            Modifier.align(Alignment.BottomStart)
              .fillMaxWidth(0.62f)
              .height(18.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(meta.primaryColor)
        )
        // Accent dot
        Box(
          modifier =
            Modifier.align(Alignment.TopStart)
              .size(10.dp)
              .clip(CircleShape)
              .background(meta.secondaryColor)
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(meta.labelRes),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text =
              stringResource(
                if (meta.isDark) R.string.theme_badge_dark else R.string.theme_badge_light
              ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (selected) {
          Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = stringResource(meta.labelRes),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
        } else {
          Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(meta.primaryColor))
            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(meta.secondaryColor))
          }
        }
      }
    }
  }
}

@Composable
private fun PermissionCheckRow(label: String, granted: Boolean) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(text = label, style = MaterialTheme.typography.bodyMedium)
    Icon(
      imageVector = if (granted) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
      contentDescription = null,
      tint = if (granted) SignalEmerald else SignalAmber,
      modifier = Modifier.size(20.dp),
    )
  }
}
