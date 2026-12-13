package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.bluetooth.ConnectionState
import com.example.bluetooth.DeviceKind
import com.example.bluetooth.DiscoveredBluetoothDevice
import com.example.firebase.FriendRecord
import com.example.firebase.SavedWaslaBot
import com.example.firebase.UserProfile
import com.example.firebase.WaslaBot
import com.example.firebase.WaslaDirectoryEntry
import com.example.firebase.WaslaIdPolicy
import com.example.ui.BotSearchState
import com.example.ui.CloudUiState
import com.example.ui.FriendSearchState
import com.example.ui.MainUiState
import com.example.ui.components.BluetoothStatusBanner
import com.example.ui.components.BotsDirectoryPanel
import com.example.ui.components.PeerAvatar
import com.example.ui.components.PermissionRequestCard
import com.example.ui.components.RadarPulseGraphic
import com.example.ui.theme.SignalEmerald
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
  uiState: MainUiState,
  userProfileState: CloudUiState<UserProfile?>,
  friendsState: CloudUiState<List<FriendRecord>>,
  friendSearchState: FriendSearchState,
  savedBotsState: CloudUiState<List<SavedWaslaBot>>,
  botSearchState: BotSearchState,
  cloudError: String?,
  onSearchNetwork: (String) -> Unit,
  onAddFriendAndOpenChat: (WaslaDirectoryEntry, String) -> Unit,
  onSaveFriendToHome: (WaslaDirectoryEntry, String) -> Unit,
  onUpdateFriendAlias: (friendUid: String, alias: String) -> Unit,
  onOpenOnlineChat: (chatId: String, peerName: String) -> Unit,
  onOpenPeerProfile: (peerUid: String, peerName: String, waslaId: String) -> Unit,
  onSearchBots: (String) -> Unit,
  onBrowseLatestBots: () -> Unit,
  onSaveBotToHome: (WaslaBot) -> Unit,
  onRemoveSavedBot: (String) -> Unit,
  onOpenBotChat: (WaslaBot) -> Unit,
  onClearCloudError: () -> Unit,
  onRequestPermissions: () -> Unit,
  onEnableBluetooth: () -> Unit,
  onMakeDiscoverable: () -> Unit,
  onStartScan: () -> Unit,
  onStopScan: () -> Unit,
  onToggleListening: (Boolean) -> Unit,
  onConnectDevice: (address: String, name: String) -> Unit,
  onOpenBluetoothChat: (address: String, name: String) -> Unit,
  onClearBtError: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val snackbarHostState = remember { SnackbarHostState() }
  val clipboard = LocalClipboardManager.current
  val scope = rememberCoroutineScope()
  val engine = uiState.engineState
  var selectedMode by remember { mutableIntStateOf(0) } // 0 = Wasla Network, 1 = Bluetooth Radar
  var searchQuery by remember { mutableStateOf("") }
  var pendingAliasTarget by remember { mutableStateOf<FriendRecord?>(null) }

  LaunchedEffect(engine.errorMessage) {
    val msg = engine.errorMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      onClearBtError()
    }
  }

  LaunchedEffect(cloudError) {
    if (cloudError != null) {
      snackbarHostState.showSnackbar(cloudError)
      onClearCloudError()
    }
  }

  val copiedBotIdMsg = stringResource(R.string.bot_id_copied)
  val savedBotHomeMsg = stringResource(R.string.friend_saved_to_home)

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = stringResource(R.string.discover_title),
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
    Column(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      SingleChoiceSegmentedButtonRow(
        modifier = Modifier.fillMaxWidth().widthIn(max = 640.dp).padding(horizontal = 16.dp, vertical = 6.dp)
      ) {
        SegmentedButton(
          selected = selectedMode == 0,
          onClick = { selectedMode = 0 },
          shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
          modifier = Modifier.testTag("mode_tab_friends"),
        ) {
          Text("الأصدقاء و ID", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        SegmentedButton(
          selected = selectedMode == 1,
          onClick = { selectedMode = 1 },
          shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
          modifier = Modifier.testTag("mode_tab_bots"),
        ) {
          Text("بوتات وصلة", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        SegmentedButton(
          selected = selectedMode == 2,
          onClick = { selectedMode = 2 },
          shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
          modifier = Modifier.testTag("mode_tab_radar"),
        ) {
          Text("البلوتوث", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }

      if (selectedMode == 1) {
        BotsDirectoryPanel(
          botSearchState = botSearchState,
          savedBotsState = savedBotsState,
          onSearchBots = onSearchBots,
          onBrowseLatest = onBrowseLatestBots,
          onSaveBotToHome = { bot ->
            onSaveBotToHome(bot)
            scope.launch { snackbarHostState.showSnackbar(savedBotHomeMsg) }
          },
          onRemoveSavedBot = onRemoveSavedBot,
          onOpenBotChat = onOpenBotChat,
          onCopyBotId = { botIdText ->
            clipboard.setText(AnnotatedString(botIdText))
            scope.launch { snackbarHostState.showSnackbar(copiedBotIdMsg) }
          },
          modifier = Modifier.weight(1f).fillMaxWidth(),
        )
      } else {
        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth().widthIn(max = 640.dp),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          if (selectedMode == 0) {
          // My Wasla ID Card with 30-day rotation countdown
          item {
            val myProfile = (userProfileState as? CloudUiState.Success)?.data
            val copiedMsg = stringResource(R.string.wasla_id_copied)
            val daysLeft =
              WaslaIdPolicy.daysRemaining(
                (myProfile?.waslaIdUpdatedAt ?: myProfile?.createdAt)?.toDate()?.time
              )
            Card(
              shape = RoundedCornerShape(20.dp),
              colors =
                CardDefaults.cardColors(
                  containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                ),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = stringResource(R.string.your_wasla_id),
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                      text = myProfile?.waslaId ?: "…",
                      style = MaterialTheme.typography.titleLarge,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                  }
                  if (myProfile != null) {
                    IconButton(
                      onClick = {
                        clipboard.setText(AnnotatedString(myProfile.waslaId))
                        scope.launch { snackbarHostState.showSnackbar(copiedMsg) }
                      },
                      modifier = Modifier.testTag("copy_wasla_id_btn"),
                    ) {
                      Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = stringResource(R.string.copy_wasla_id),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                      )
                    }
                  }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(
                    imageVector = Icons.Default.Autorenew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(15.dp),
                  )
                  Text(
                    text = stringResource(R.string.wasla_id_rotation_days, daysLeft),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                  )
                }
              }
            }
          }

          // Search Network by Wasla ID or Name
          item {
            val savedMsg = stringResource(R.string.friend_saved_to_home)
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
                    imageVector = Icons.Default.PersonSearch,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                  Text(
                    text = stringResource(R.string.search_friend_title),
                    style = MaterialTheme.typography.titleMedium,
                  )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.search_friend_hint)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("wasla_id_search_input"),
                  )
                  Button(
                    onClick = { onSearchNetwork(searchQuery) },
                    enabled =
                      searchQuery.trim().length >= 2 &&
                        friendSearchState !is FriendSearchState.Searching,
                    modifier = Modifier.height(52.dp).testTag("wasla_id_search_btn"),
                    shape = RoundedCornerShape(14.dp),
                  ) {
                    Icon(Icons.Default.Search, contentDescription = null)
                  }
                }

                Spacer(modifier = Modifier.height(10.dp))
                when (friendSearchState) {
                  FriendSearchState.Idle -> Unit
                  FriendSearchState.Searching -> {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                  }
                  FriendSearchState.NotFound -> {
                    Text(
                      text = stringResource(R.string.friend_not_found),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      style = MaterialTheme.typography.bodyMedium,
                    )
                  }
                  is FriendSearchState.Error -> {
                    Text(
                      text = friendSearchState.message,
                      color = MaterialTheme.colorScheme.error,
                      style = MaterialTheme.typography.bodySmall,
                    )
                  }
                  is FriendSearchState.Results -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                      friendSearchState.entries.forEach { entry ->
                        Surface(
                          shape = RoundedCornerShape(14.dp),
                          color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                          modifier =
                            Modifier.fillMaxWidth()
                              .clip(RoundedCornerShape(14.dp))
                              .clickable {
                                onOpenPeerProfile(entry.uid, entry.displayName, entry.waslaId)
                              },
                        ) {
                          Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                          ) {
                            Row(
                              modifier = Modifier.fillMaxWidth(),
                              verticalAlignment = Alignment.CenterVertically,
                              horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                              PeerAvatar(
                                name = entry.displayName,
                                colorIndex = entry.avatarColorIndex.toInt().coerceIn(0, 5),
                                isConnected = true,
                                size = 44.dp,
                              )
                              Column(modifier = Modifier.weight(1f)) {
                                Text(
                                  text = entry.displayName,
                                  style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                  text = entry.waslaId,
                                  style = MaterialTheme.typography.labelSmall,
                                  color = MaterialTheme.colorScheme.primary,
                                )
                              }
                              IconButton(
                                onClick = {
                                  onOpenPeerProfile(entry.uid, entry.displayName, entry.waslaId)
                                }
                              ) {
                                Icon(
                                  imageVector = Icons.Default.Badge,
                                  contentDescription = stringResource(R.string.view_profile_action),
                                  tint = MaterialTheme.colorScheme.primary,
                                )
                              }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                              OutlinedButton(
                                onClick = {
                                  onSaveFriendToHome(entry, "")
                                  scope.launch { snackbarHostState.showSnackbar(savedMsg) }
                                },
                                modifier = Modifier.weight(1f).testTag("save_found_friend_btn_${entry.uid}"),
                              ) {
                                Icon(
                                  Icons.Default.BookmarkAdd,
                                  contentDescription = null,
                                  modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                  text = stringResource(R.string.save_to_home_action),
                                  maxLines = 1,
                                  overflow = TextOverflow.Ellipsis,
                                )
                              }
                              Button(
                                onClick = { onAddFriendAndOpenChat(entry, "") },
                                modifier = Modifier.weight(1f).testTag("add_found_friend_btn_${entry.uid}"),
                              ) {
                                Text(
                                  text = stringResource(R.string.add_and_chat),
                                  maxLines = 1,
                                  overflow = TextOverflow.Ellipsis,
                                )
                              }
                            }
                          }
                        }
                      }
                    }
                  }
                }
              }
            }
          }

          // Saved Friends List
          item {
            Text(
              text = stringResource(R.string.saved_friends_section),
              style = MaterialTheme.typography.titleMedium,
            )
          }

          when (friendsState) {
            CloudUiState.Loading -> {
              item {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
              }
            }
            is CloudUiState.Error -> {
              item {
                Text(
                  text = friendsState.message,
                  color = MaterialTheme.colorScheme.error,
                  style = MaterialTheme.typography.bodySmall,
                )
              }
            }
            is CloudUiState.Success -> {
              if (friendsState.data.isEmpty()) {
                item {
                  Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Text(
                      text = "ابحث عن أصدقائك بالمعرّف أو الاسم أعلاه لحفظهم في الشاشة الرئيسية وبدء المراسلة.",
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.padding(16.dp),
                    )
                  }
                }
              } else {
                items(friendsState.data, key = { it.friendUid }) { friend ->
                  val effectiveName = friend.effectiveDisplayName()
                  Card(
                    modifier =
                      Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onOpenOnlineChat(friend.chatId, effectiveName) },
                    shape = RoundedCornerShape(18.dp),
                    colors =
                      CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(14.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                      Box(
                        modifier =
                          Modifier.clip(RoundedCornerShape(24.dp)).clickable {
                            onOpenPeerProfile(friend.friendUid, effectiveName, friend.friendWaslaId)
                          }
                      ) {
                        PeerAvatar(
                          name = effectiveName,
                          colorIndex = friend.avatarColorIndex.toInt().coerceIn(0, 5),
                          isConnected = true,
                          size = 46.dp,
                        )
                      }
                      Column(modifier = Modifier.weight(1f)) {
                        Text(effectiveName, style = MaterialTheme.typography.titleMedium)
                        Text(
                          text =
                            if (friend.customAlias.isNotBlank() && friend.customAlias != friend.friendName) {
                              "${friend.friendWaslaId} • ${friend.friendName}"
                            } else {
                              friend.friendWaslaId
                            },
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                      IconButton(
                        onClick = { pendingAliasTarget = friend },
                      ) {
                        Icon(
                          imageVector = Icons.Default.Edit,
                          contentDescription = stringResource(R.string.custom_alias_action),
                          tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                      IconButton(
                        onClick = {
                          onOpenPeerProfile(friend.friendUid, effectiveName, friend.friendWaslaId)
                        }
                      ) {
                        Icon(
                          imageVector = Icons.Default.Badge,
                          contentDescription = stringResource(R.string.view_profile_action),
                          tint = MaterialTheme.colorScheme.primary,
                        )
                      }
                      IconButton(
                        onClick = { onOpenOnlineChat(friend.chatId, effectiveName) }
                      ) {
                        Icon(
                          imageVector = Icons.AutoMirrored.Filled.Chat,
                          contentDescription = stringResource(R.string.add_and_chat),
                          tint = MaterialTheme.colorScheme.primary,
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        } else {
          // Bluetooth Radar Mode
          item {
            BluetoothStatusBanner(
              engineState = engine,
              onEnableBluetooth = onEnableBluetooth,
              onOpenActiveChat = onOpenBluetoothChat,
              onToggleListening = { onToggleListening(!engine.isListening) },
            )
          }

          if (!engine.permissions.allGranted) {
            item { PermissionRequestCard(onRequestPermissions = onRequestPermissions) }
          }

          item {
            Card(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(24.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                RadarPulseGraphic(isScanning = engine.isScanning)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                  text =
                    if (engine.isScanning) stringResource(R.string.scanning_active)
                    else "رادار البلوتوث",
                  style = MaterialTheme.typography.titleMedium,
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Button(
                    onClick = { if (engine.isScanning) onStopScan() else onStartScan() },
                    enabled = engine.isAdapterSupported && engine.permissions.canScan,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("scan_toggle_button"),
                    shape = RoundedCornerShape(14.dp),
                  ) {
                    Icon(
                      imageVector =
                        if (engine.isScanning) Icons.Default.Stop
                        else Icons.Default.BluetoothSearching,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                      text =
                        if (engine.isScanning) stringResource(R.string.scan_stop)
                        else stringResource(R.string.scan_start),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  FilledTonalButton(
                    onClick = onMakeDiscoverable,
                    enabled = engine.isAdapterSupported && engine.permissions.canAdvertise,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("discoverable_button"),
                    shape = RoundedCornerShape(14.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Default.Visibility,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                      text = stringResource(R.string.bt_discoverable_btn),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text(
                      text = stringResource(R.string.listen_toggle_label),
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = FontWeight.Medium,
                    )
                    Switch(
                      checked = uiState.autoListen,
                      onCheckedChange = onToggleListening,
                      modifier = Modifier.testTag("listen_switch"),
                    )
                  }
                }
              }
            }
          }

          item {
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.Info,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.secondary,
                )
                Text(
                  text = stringResource(R.string.how_to_pair_hint),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
              }
            }
          }

          item {
            Text(
              text = stringResource(R.string.nearby_devices_section),
              style = MaterialTheme.typography.titleMedium,
            )
          }

          if (engine.discoveredDevices.isEmpty()) {
            item {
              Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = stringResource(R.string.no_nearby_devices),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(16.dp),
                )
              }
            }
          } else {
            items(engine.discoveredDevices, key = { "disc_${it.address}" }) { device ->
              DeviceRowCard(
                device = device,
                connectionState = engine.connectionState,
                onConnect = { onConnectDevice(device.address, device.name) },
                onOpenChat = { onOpenBluetoothChat(device.address, device.name) },
              )
            }
          }

          item {
            Text(
              text = stringResource(R.string.paired_devices_section),
              style = MaterialTheme.typography.titleMedium,
              modifier = Modifier.padding(top = 6.dp),
            )
          }

          if (engine.pairedDevices.isEmpty()) {
            item {
              Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = stringResource(R.string.no_paired_devices),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(16.dp),
                )
              }
            }
          } else {
            items(engine.pairedDevices, key = { "pair_${it.address}" }) { device ->
              DeviceRowCard(
                device = device,
                connectionState = engine.connectionState,
                onConnect = { onConnectDevice(device.address, device.name) },
                onOpenChat = { onOpenBluetoothChat(device.address, device.name) },
              )
            }
          }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
      }
      }
    }
  }

  pendingAliasTarget?.let { target ->
    CustomAliasDialog(
      initialValue = target.effectiveDisplayName(),
      originalName = target.friendName.ifBlank { target.friendWaslaId },
      onDismiss = { pendingAliasTarget = null },
      onConfirm = { newAlias ->
        onUpdateFriendAlias(target.friendUid, newAlias)
        pendingAliasTarget = null
      },
    )
  }
}

@Composable
private fun DeviceRowCard(
  device: DiscoveredBluetoothDevice,
  connectionState: ConnectionState,
  onConnect: () -> Unit,
  onOpenChat: () -> Unit,
) {
  val isConnected =
    connectionState is ConnectionState.Connected && connectionState.address == device.address
  val isConnecting =
    connectionState is ConnectionState.Connecting && connectionState.address == device.address

  Card(
    modifier = Modifier.fillMaxWidth().testTag("device_card_${device.address}"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier.size(46.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector =
            when (device.deviceKind) {
              DeviceKind.PHONE -> Icons.Default.Smartphone
              DeviceKind.COMPUTER -> Icons.Default.Computer
              DeviceKind.WEARABLE -> Icons.Default.Watch
              DeviceKind.OTHER -> Icons.Default.DevicesOther
            },
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onPrimaryContainer,
        )
      }

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = device.name,
          style = MaterialTheme.typography.titleMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = device.address,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (device.rssi != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Default.SignalCellularAlt,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(13.dp),
              )
              Spacer(modifier = Modifier.width(2.dp))
              Text(
                text = "${device.rssi} dBm",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
              )
            }
          }
        }
      }

      when {
        isConnected -> {
          FilledTonalButton(
            onClick = onOpenChat,
            modifier = Modifier.height(42.dp).testTag("open_connected_${device.address}"),
          ) {
            Icon(
              imageVector = Icons.Default.BluetoothConnected,
              contentDescription = null,
              tint = SignalEmerald,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(stringResource(R.string.connected_badge))
          }
        }
        isConnecting -> {
          CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp)
        }
        else -> {
          Button(
            onClick = onConnect,
            modifier = Modifier.height(42.dp).testTag("connect_device_${device.address}"),
            shape = RoundedCornerShape(12.dp),
          ) {
            Text(stringResource(R.string.connect_action))
          }
        }
      }
    }
  }
}
