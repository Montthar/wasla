package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.net.Uri
import com.example.R
import com.example.bluetooth.ConnectionState
import com.example.data.local.PeerDeviceEntity
import com.example.firebase.FriendRecord
import com.example.firebase.OnlineChat
import com.example.firebase.SavedWaslaBot
import com.example.firebase.WaslaBot
import com.example.firebase.WaslaDirectoryEntry
import com.example.firebase.WaslaStatus
import com.example.ui.CloudSyncUiState
import com.example.ui.CloudUiState
import com.example.ui.FriendSearchState
import com.example.ui.MainUiState
import com.example.ui.components.BluetoothStatusBanner
import com.example.ui.components.CloudSyncStatusBanner
import com.example.ui.components.CreateStatusDialog
import com.example.ui.components.PeerAvatar
import com.example.ui.components.PermissionRequestCard
import com.example.ui.components.StatusesStrip
import com.example.ui.components.formatTimestamp
import com.example.ui.components.groupStatusesByAuthor
import kotlin.math.abs

private data class HomeCloudContact(
  val peerUid: String,
  val chatId: String,
  val displayName: String,
  val originalNetworkName: String,
  val waslaId: String,
  val avatarColorIndex: Int,
  val lastMessage: String,
  val timestampMs: Long,
  val isSavedFriend: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsScreen(
  uiState: MainUiState,
  currentUserId: String,
  cloudChatsState: CloudUiState<List<OnlineChat>>,
  friendsState: CloudUiState<List<FriendRecord>>,
  savedBotsState: CloudUiState<List<SavedWaslaBot>>,
  statusesState: CloudUiState<List<WaslaStatus>>,
  friendSearchState: FriendSearchState,
  syncState: CloudSyncUiState,
  onSyncNow: () -> Unit,
  onPublishTextStatus: (text: String, bgIndex: Long) -> Unit,
  onPublishImageStatus: (uri: Uri, caption: String) -> Unit,
  onOpenStatusViewer: (authorUid: String) -> Unit,
  onSearchNetwork: (String) -> Unit,
  onResetSearch: () -> Unit,
  onAddFriendAndOpenChat: (WaslaDirectoryEntry, String) -> Unit,
  onSaveFriendToHome: (WaslaDirectoryEntry, String) -> Unit,
  onUpdateFriendAlias: (friendUid: String, alias: String) -> Unit,
  onRemoveFriend: (friendUid: String) -> Unit,
  onOpenBotChat: (WaslaBot) -> Unit,
  onRemoveSavedBot: (botId: String) -> Unit,
  onRequestPermissions: () -> Unit,
  onEnableBluetooth: () -> Unit,
  onToggleListening: () -> Unit,
  onNavigateToDiscover: () -> Unit,
  onNavigateToAi: () -> Unit,
  onOpenOnlineChat: (chatId: String, peerName: String) -> Unit,
  onOpenPeerProfile: (peerUid: String, peerName: String, waslaId: String) -> Unit,
  onOpenBluetoothChat: (address: String, name: String) -> Unit,
  onRenamePeer: (address: String, alias: String?) -> Unit,
  onDeletePeer: (address: String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var renameBtTarget by remember { mutableStateOf<PeerDeviceEntity?>(null) }
  var aliasCloudTarget by remember { mutableStateOf<HomeCloudContact?>(null) }
  var showQuickAddDialog by remember { mutableStateOf(false) }
  var showCreateStatusDialog by remember { mutableStateOf(false) }

  val onlineChats = (cloudChatsState as? CloudUiState.Success)?.data ?: emptyList()
  val savedFriends = (friendsState as? CloudUiState.Success)?.data ?: emptyList()
  val savedBots = (savedBotsState as? CloudUiState.Success)?.data ?: emptyList()
  val allStatuses = (statusesState as? CloudUiState.Success)?.data ?: emptyList()
  val (myStatuses, friendStatusGroups) =
    remember(allStatuses, currentUserId) { groupStatusesByAuthor(allStatuses, currentUserId) }

  val homeContacts =
    remember(onlineChats, savedFriends, currentUserId) {
      val chatByPeerUid = onlineChats.associateBy { it.peerIdFor(currentUserId) }
      val friendByUid = savedFriends.associateBy { it.friendUid }
      val merged = linkedMapOf<String, HomeCloudContact>()

      for (friend in savedFriends) {
        val chat = chatByPeerUid[friend.friendUid]
        val ts =
          (chat?.updatedAt ?: chat?.createdAt ?: friend.updatedAt ?: friend.createdAt)
            ?.toDate()
            ?.time ?: System.currentTimeMillis()
        merged[friend.friendUid] =
          HomeCloudContact(
            peerUid = friend.friendUid,
            chatId = chat?.id ?: friend.chatId,
            displayName = friend.effectiveDisplayName(),
            originalNetworkName = friend.friendName.ifBlank { friend.friendWaslaId },
            waslaId = friend.friendWaslaId,
            avatarColorIndex = friend.avatarColorIndex.toInt().coerceIn(0, 5),
            lastMessage = chat?.lastMessage.orEmpty(),
            timestampMs = ts,
            isSavedFriend = true,
          )
      }

      for (chat in onlineChats) {
        val peerUid = chat.peerIdFor(currentUserId)
        if (peerUid.isNotBlank() && peerUid !in friendByUid) {
          val ts = (chat.updatedAt ?: chat.createdAt)?.toDate()?.time ?: System.currentTimeMillis()
          val name = chat.peerNameFor(currentUserId)
          merged[peerUid] =
            HomeCloudContact(
              peerUid = peerUid,
              chatId = chat.id,
              displayName = name,
              originalNetworkName = name,
              waslaId = "",
              avatarColorIndex = abs(peerUid.hashCode()) % 6,
              lastMessage = chat.lastMessage,
              timestampMs = ts,
              isSavedFriend = false,
            )
        }
      }

      merged.values.sortedByDescending { it.timestampMs }
    }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = stringResource(R.string.chats_title),
            style = MaterialTheme.typography.titleLarge,
          )
        },
        actions = {
          IconButton(
            onClick = {
              onResetSearch()
              showQuickAddDialog = true
            },
            modifier = Modifier.testTag("home_quick_add_btn"),
          ) {
            Icon(
              imageVector = Icons.Default.PersonAdd,
              contentDescription = stringResource(R.string.quick_add_wasla_id),
              tint = MaterialTheme.colorScheme.primary,
            )
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background
          ),
      )
    },
    floatingActionButton = {
      FloatingActionButton(
        onClick = {
          onResetSearch()
          showQuickAddDialog = true
        },
        modifier = Modifier.testTag("fab_discover"),
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
      ) {
        Icon(
          imageVector = Icons.Default.PersonAdd,
          contentDescription = stringResource(R.string.chats_empty_cta),
        )
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item {
          CloudSyncStatusBanner(syncState = syncState, onSyncNow = onSyncNow)
        }

        item {
          BluetoothStatusBanner(
            engineState = uiState.engineState,
            onEnableBluetooth = onEnableBluetooth,
            onOpenActiveChat = onOpenBluetoothChat,
            onToggleListening = onToggleListening,
          )
        }

        if (!uiState.engineState.permissions.allGranted) {
          item { PermissionRequestCard(onRequestPermissions = onRequestPermissions) }
        }

        item {
          StatusesStrip(
            myStatuses = myStatuses,
            friendGroups = friendStatusGroups,
            onAddStatusClick = { showCreateStatusDialog = true },
            onOpenAuthorStatuses = onOpenStatusViewer,
          )
        }

        item { AiAssistantQuickCard(onClick = onNavigateToAi) }

        if (savedBots.isNotEmpty()) {
          item {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.SmartToy,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = stringResource(R.string.saved_bots_home_section),
                  style = MaterialTheme.typography.titleMedium,
                )
              }
              TextButton(onClick = onNavigateToAi) {
                Text(stringResource(R.string.ai_tab_bots_search))
              }
            }
          }

          items(savedBots, key = { "saved_bot_${it.botId.ifBlank { it.id }}" }) { savedBot ->
            HomeSavedBotCard(
              bot = savedBot,
              onClick = { onOpenBotChat(savedBot.toWaslaBot()) },
              onRemoveClick = { onRemoveSavedBot(savedBot.botId.ifBlank { savedBot.id }) },
            )
          }
        }

        // Cloud Contacts & Chats Section
        if (cloudChatsState is CloudUiState.Loading && friendsState is CloudUiState.Loading) {
          item {
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
              horizontalArrangement = Arrangement.Center,
            ) {
              CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
          }
        } else if (cloudChatsState is CloudUiState.Error && homeContacts.isEmpty()) {
          item {
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = cloudChatsState.message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(12.dp),
              )
            }
          }
        } else if (homeContacts.isNotEmpty()) {
          item {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.CloudQueue,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = stringResource(R.string.cloud_chats_section),
                  style = MaterialTheme.typography.titleMedium,
                )
              }
              TextButton(onClick = onNavigateToDiscover) {
                Text(stringResource(R.string.nav_discover))
              }
            }
          }

          items(homeContacts, key = { "cloud_contact_${it.peerUid}" }) { contact ->
            HomeCloudContactCard(
              contact = contact,
              onClick = { onOpenOnlineChat(contact.chatId, contact.displayName) },
              onOpenProfile = {
                onOpenPeerProfile(contact.peerUid, contact.displayName, contact.waslaId)
              },
              onRenameClick = { aliasCloudTarget = contact },
              onRemoveClick = { onRemoveFriend(contact.peerUid) },
            )
          }
        }

        // Bluetooth Chats Section
        if (uiState.conversations.isNotEmpty()) {
          item {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.padding(top = 4.dp),
            ) {
              Icon(
                imageVector = Icons.Default.Bluetooth,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = stringResource(R.string.bluetooth_chats_section),
                style = MaterialTheme.typography.titleMedium,
              )
            }
          }

          items(uiState.conversations, key = { "bt_${it.address}" }) { peer ->
            val isConnected =
              uiState.engineState.connectionState.let {
                it is ConnectionState.Connected && it.address == peer.address
              }
            ConversationRowCard(
              peer = peer,
              isConnected = isConnected,
              onClick = { onOpenBluetoothChat(peer.address, peer.displayName) },
              onRenameClick = { renameBtTarget = peer },
              onDeleteClick = { onDeletePeer(peer.address) },
            )
          }
        }

        if (homeContacts.isEmpty() && savedBots.isEmpty() && uiState.conversations.isEmpty()) {
          item {
            EmptyChatsState(
              onQuickAdd = {
                onResetSearch()
                showQuickAddDialog = true
              },
              onNavigateToDiscover = onNavigateToDiscover,
            )
          }
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
      }
    }
  }

  renameBtTarget?.let { target ->
    RenamePeerDialog(
      initialValue = target.customAlias ?: target.hardwareName,
      onDismiss = { renameBtTarget = null },
      onConfirm = { newAlias ->
        onRenamePeer(target.address, newAlias)
        renameBtTarget = null
      },
    )
  }

  aliasCloudTarget?.let { target ->
    CustomAliasDialog(
      initialValue = target.displayName,
      originalName = target.originalNetworkName,
      onDismiss = { aliasCloudTarget = null },
      onConfirm = { newAlias ->
        onUpdateFriendAlias(target.peerUid, newAlias)
        aliasCloudTarget = null
      },
    )
  }

  if (showQuickAddDialog) {
    QuickAddWaslaFriendDialog(
      searchState = friendSearchState,
      onSearch = onSearchNetwork,
      onSaveToHome = { entry, alias ->
        onSaveFriendToHome(entry, alias)
        showQuickAddDialog = false
      },
      onAddAndChat = { entry, alias ->
        showQuickAddDialog = false
        onAddFriendAndOpenChat(entry, alias)
      },
      onOpenProfile = { entry ->
        showQuickAddDialog = false
        onOpenPeerProfile(entry.uid, entry.displayName, entry.waslaId)
      },
      onDismiss = { showQuickAddDialog = false },
    )
  }

  if (showCreateStatusDialog) {
    CreateStatusDialog(
      onPublishText = { text, bgIdx ->
        onPublishTextStatus(text, bgIdx)
        showCreateStatusDialog = false
      },
      onPublishImage = { uri, caption ->
        onPublishImageStatus(uri, caption)
        showCreateStatusDialog = false
      },
      onDismiss = { showCreateStatusDialog = false },
    )
  }
}

@Composable
private fun QuickAddWaslaFriendDialog(
  searchState: FriendSearchState,
  onSearch: (String) -> Unit,
  onSaveToHome: (WaslaDirectoryEntry, String) -> Unit,
  onAddAndChat: (WaslaDirectoryEntry, String) -> Unit,
  onOpenProfile: (WaslaDirectoryEntry) -> Unit,
  onDismiss: () -> Unit,
) {
  var query by remember { mutableStateOf("") }
  var customAlias by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.quick_add_wasla_id)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(R.string.search_friend_hint)) },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("quick_add_search_input"),
          )
          Button(
            onClick = { onSearch(query) },
            enabled = query.trim().length >= 2 && searchState !is FriendSearchState.Searching,
            modifier = Modifier.height(50.dp).testTag("quick_add_search_btn"),
          ) {
            Icon(Icons.Default.Search, contentDescription = stringResource(R.string.search_action))
          }
        }

        OutlinedTextField(
          value = customAlias,
          onValueChange = { customAlias = it },
          label = { Text(stringResource(R.string.custom_alias_action) + " (اختياري)") },
          placeholder = { Text(stringResource(R.string.custom_alias_hint)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("quick_add_alias_input"),
        )

        when (searchState) {
          FriendSearchState.Idle -> Unit
          FriendSearchState.Searching -> {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
          }
          FriendSearchState.NotFound -> {
            Text(
              text = stringResource(R.string.friend_not_found),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          is FriendSearchState.Error -> {
            Text(
              text = searchState.message,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.error,
            )
          }
          is FriendSearchState.Results -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              searchState.entries.take(4).forEach { entry ->
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                      modifier = Modifier.clickable { onOpenProfile(entry) },
                    ) {
                      PeerAvatar(
                        name = customAlias.ifBlank { entry.displayName },
                        colorIndex = entry.avatarColorIndex.toInt().coerceIn(0, 5),
                        isConnected = true,
                        size = 40.dp,
                      )
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = entry.displayName,
                          style = MaterialTheme.typography.titleSmall,
                          fontWeight = FontWeight.Bold,
                        )
                        Text(
                          text = entry.waslaId,
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.primary,
                        )
                      }
                      IconButton(onClick = { onOpenProfile(entry) }) {
                        Icon(
                          imageVector = Icons.Default.Badge,
                          contentDescription = stringResource(R.string.view_profile_action),
                          tint = MaterialTheme.colorScheme.primary,
                        )
                      }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      OutlinedButton(
                        onClick = { onSaveToHome(entry, customAlias) },
                        modifier = Modifier.weight(1f),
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
                        onClick = { onAddAndChat(entry, customAlias) },
                        modifier = Modifier.weight(1f),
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
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
    },
  )
}

@Composable
private fun AiAssistantQuickCard(onClick: () -> Unit) {
  Card(
    modifier =
      Modifier.fillMaxWidth()
        .testTag("home_ai_quick_card")
        .clip(RoundedCornerShape(18.dp))
        .clickable(onClick = onClick),
    shape = RoundedCornerShape(18.dp),
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
      ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(44.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Default.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(22.dp),
          )
        }
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.ai_home_banner_title),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = stringResource(R.string.ai_home_banner_desc),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
        contentDescription = stringResource(R.string.ai_home_banner_title),
        tint = MaterialTheme.colorScheme.primary,
      )
    }
  }
}

@Composable
private fun HomeSavedBotCard(
  bot: SavedWaslaBot,
  onClick: () -> Unit,
  onRemoveClick: () -> Unit,
) {
  Card(
    modifier =
      Modifier.fillMaxWidth()
        .testTag("home_saved_bot_${bot.botId.ifBlank { bot.id }}")
        .clip(RoundedCornerShape(18.dp))
        .clickable(onClick = onClick),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.size(48.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Default.SmartToy,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
          )
        }
      }

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = bot.botName,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
          ) {
            Text(
              text = bot.botWaslaId,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
          Text(
            text = bot.category,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
          )
        }
      }

      IconButton(onClick = onRemoveClick) {
        Icon(
          imageVector = Icons.Default.DeleteOutline,
          contentDescription = stringResource(R.string.remove_from_home),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun HomeCloudContactCard(
  contact: HomeCloudContact,
  onClick: () -> Unit,
  onOpenProfile: () -> Unit,
  onRenameClick: () -> Unit,
  onRemoveClick: () -> Unit,
) {
  var menuExpanded by remember { mutableStateOf(false) }

  Card(
    modifier =
      Modifier.fillMaxWidth()
        .testTag("online_chat_card_${contact.chatId}")
        .clip(RoundedCornerShape(18.dp))
        .clickable(onClick = onClick),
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
        modifier = Modifier.clip(RoundedCornerShape(26.dp)).clickable(onClick = onOpenProfile)
      ) {
        PeerAvatar(
          name = contact.displayName,
          colorIndex = contact.avatarColorIndex,
          isConnected = true,
          size = 52.dp,
        )
      }

      Column(modifier = Modifier.weight(1f)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = contact.displayName,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = formatTimestamp(contact.timestampMs),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (contact.waslaId.isNotBlank()) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
            ) {
              Text(
                text = contact.waslaId,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
          Text(
            text = contact.lastMessage.ifBlank { stringResource(R.string.no_messages_yet) },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
        }
      }

      Box {
        IconButton(
          onClick = { menuExpanded = true },
          modifier = Modifier.testTag("cloud_contact_menu_${contact.peerUid}"),
        ) {
          Icon(
            imageVector = Icons.Default.MoreVert,
            contentDescription = stringResource(R.string.view_profile_action),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
          DropdownMenuItem(
            text = { Text(stringResource(R.string.view_profile_action)) },
            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
            onClick = {
              menuExpanded = false
              onOpenProfile()
            },
          )
          DropdownMenuItem(
            text = { Text(stringResource(R.string.custom_alias_action)) },
            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
            onClick = {
              menuExpanded = false
              onRenameClick()
            },
          )
          if (contact.isSavedFriend) {
            DropdownMenuItem(
              text = {
                Text(
                  stringResource(R.string.remove_from_home),
                  color = MaterialTheme.colorScheme.error,
                )
              },
              leadingIcon = {
                Icon(
                  Icons.Default.DeleteOutline,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.error,
                )
              },
              onClick = {
                menuExpanded = false
                onRemoveClick()
              },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun EmptyChatsState(onQuickAdd: () -> Unit, onNavigateToDiscover: () -> Unit) {
  Card(
    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Image(
        painter = painterResource(id = R.drawable.img_radar_empty),
        contentDescription = stringResource(R.string.chats_empty_title),
        modifier = Modifier.fillMaxWidth().height(185.dp).clip(RoundedCornerShape(18.dp)),
        contentScale = ContentScale.Crop,
      )
      Spacer(modifier = Modifier.height(16.dp))
      Text(
        text = stringResource(R.string.chats_empty_title),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = stringResource(R.string.chats_empty_desc),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(16.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
          onClick = onQuickAdd,
          modifier = Modifier.weight(1f).height(48.dp).testTag("empty_discover_cta"),
          shape = RoundedCornerShape(14.dp),
        ) {
          Icon(
            imageVector = Icons.Default.PersonAdd,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = stringResource(R.string.quick_add_wasla_id),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        OutlinedButton(
          onClick = onNavigateToDiscover,
          modifier = Modifier.height(48.dp),
          shape = RoundedCornerShape(14.dp),
        ) {
          Text(stringResource(R.string.nav_discover), maxLines = 1)
        }
      }
    }
  }
}

@Composable
private fun ConversationRowCard(
  peer: PeerDeviceEntity,
  isConnected: Boolean,
  onClick: () -> Unit,
  onRenameClick: () -> Unit,
  onDeleteClick: () -> Unit,
) {
  var menuExpanded by remember { mutableStateOf(false) }

  Card(
    modifier =
      Modifier.fillMaxWidth()
        .testTag("conversation_card_${peer.address}")
        .clip(RoundedCornerShape(18.dp))
        .clickable(onClick = onClick),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      PeerAvatar(
        name = peer.displayName,
        colorIndex = peer.avatarColorIndex,
        isConnected = isConnected,
        size = 52.dp,
      )

      Column(modifier = Modifier.weight(1f)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = peer.displayName,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = formatTimestamp(peer.lastMessageTimestamp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text =
              peer.lastMessagePreview.ifBlank {
                if (isConnected) stringResource(R.string.connected_badge) else peer.address
              },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )

          if (peer.unreadCount > 0) {
            Spacer(modifier = Modifier.width(8.dp))
            Badge(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
              Text(
                text = peer.unreadCount.toString(),
                modifier = Modifier.padding(horizontal = 4.dp),
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }
      }

      Box {
        IconButton(
          onClick = { menuExpanded = true },
          modifier = Modifier.testTag("peer_menu_${peer.address}"),
        ) {
          Icon(
            imageVector = Icons.Default.MoreVert,
            contentDescription = stringResource(R.string.rename_peer),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
          DropdownMenuItem(
            text = { Text(stringResource(R.string.rename_peer)) },
            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
            onClick = {
              menuExpanded = false
              onRenameClick()
            },
          )
          DropdownMenuItem(
            text = {
              Text(stringResource(R.string.delete_chat), color = MaterialTheme.colorScheme.error)
            },
            leadingIcon = {
              Icon(
                Icons.Default.DeleteOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
              )
            },
            onClick = {
              menuExpanded = false
              onDeleteClick()
            },
          )
        }
      }
    }
  }
}

@Composable
fun RenamePeerDialog(
  initialValue: String,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  var text by remember(initialValue) { mutableStateOf(initialValue) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.rename_dialog_title)) },
    text = {
      OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text(stringResource(R.string.rename_dialog_hint)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("rename_peer_input"),
      )
    },
    confirmButton = {
      Button(onClick = { onConfirm(text) }, modifier = Modifier.testTag("rename_peer_confirm")) {
        Text(stringResource(R.string.save))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
    },
  )
}
