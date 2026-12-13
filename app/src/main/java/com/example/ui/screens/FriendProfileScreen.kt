package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkRemove
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.firebase.FriendRecord
import com.example.firebase.WaslaDirectoryEntry
import com.example.firebase.WaslaIdPolicy
import com.example.ui.CloudUiState
import com.example.ui.PeerProfileUiState
import com.example.ui.WaslaCloudViewModel
import com.example.ui.components.PeerAvatar
import kotlin.math.abs
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendProfileScreen(
  friendUid: String,
  initialName: String,
  initialWaslaId: String,
  viewModel: WaslaCloudViewModel,
  onNavigateBack: () -> Unit,
  onOpenChat: (chatId: String, displayName: String) -> Unit,
  onStartCall: (peerUid: String, peerName: String, callType: String) -> Unit = { _, _, _ -> },
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)

  LaunchedEffect(friendUid) {
    viewModel.loadPeerProfile(friendUid)
  }

  val peerProfileState by viewModel.peerProfileState.collectAsStateWithLifecycle()
  val friendsState by viewModel.friendsState.collectAsStateWithLifecycle()

  val savedFriend: FriendRecord? =
    (friendsState as? CloudUiState.Success)?.data?.firstOrNull { it.friendUid == friendUid }
  val liveCard = (peerProfileState as? PeerProfileUiState.Ready)?.card

  val networkName =
    liveCard?.displayName?.ifBlank { null }
      ?: savedFriend?.friendName?.ifBlank { null }
      ?: initialName.ifBlank { "مستخدم وصلة" }
  val customAlias = savedFriend?.customAlias.orEmpty()
  val effectiveName = customAlias.ifBlank { networkName }
  val liveWaslaId =
    liveCard?.waslaId?.ifBlank { null }
      ?: savedFriend?.friendWaslaId?.ifBlank { null }
      ?: initialWaslaId.ifBlank { "—" }
  val avatarColorIndex =
    (liveCard?.avatarColorIndex ?: savedFriend?.avatarColorIndex ?: abs(friendUid.hashCode()).toLong())
      .toInt()
      .coerceIn(0, 5)
  val lastRotatedMs = liveCard?.waslaIdUpdatedAt?.toDate()?.time
  val daysLeft = WaslaIdPolicy.daysRemaining(lastRotatedMs)

  val snackbarHostState = remember { SnackbarHostState() }
  val clipboard = LocalClipboardManager.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var showAliasDialog by remember { mutableStateOf(false) }
  var pendingCallType by remember { mutableStateOf<String?>(null) }
  val callPermNeededMsg = stringResource(R.string.call_permissions_needed)

  val callPermLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestMultiplePermissions(),
      onResult = { grants ->
        val callType = pendingCallType ?: return@rememberLauncherForActivityResult
        pendingCallType = null
        val micOk = grants[Manifest.permission.RECORD_AUDIO] == true ||
          ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val camOk = callType != "VIDEO" || grants[Manifest.permission.CAMERA] == true ||
          ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (micOk && camOk) {
          onStartCall(friendUid, effectiveName, callType)
        } else {
          scope.launch { snackbarHostState.showSnackbar(callPermNeededMsg) }
        }
      },
    )

  fun launchCallWithPermissions(callType: String) {
    val needed =
      if (callType == "VIDEO") {
        arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
      } else {
        arrayOf(Manifest.permission.RECORD_AUDIO)
      }
    val allGranted =
      needed.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
      }
    if (allGranted) {
      onStartCall(friendUid, effectiveName, callType)
    } else {
      pendingCallType = callType
      callPermLauncher.launch(needed)
    }
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        navigationIcon = {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.testTag("friend_profile_back"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = stringResource(R.string.back_cd),
            )
          }
        },
        title = {
          Text(
            text = stringResource(R.string.friend_profile_title),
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
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // Profile Header Card
        item {
          Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(22.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              PeerAvatar(
                name = effectiveName,
                colorIndex = avatarColorIndex,
                isConnected = true,
                size = 84.dp,
              )
              Spacer(modifier = Modifier.height(14.dp))
              Text(
                text = effectiveName,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
              )
              if (customAlias.isNotBlank() && customAlias != networkName) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = stringResource(R.string.custom_alias_original, networkName),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Spacer(modifier = Modifier.height(12.dp))
              FilledTonalButton(
                onClick = { showAliasDialog = true },
                modifier = Modifier.height(48.dp).testTag("profile_edit_alias_btn"),
                shape = RoundedCornerShape(14.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.Edit,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.custom_alias_action))
              }
            }
          }
        }

        // Live Wasla ID Card
        item {
          val copiedMsg = stringResource(R.string.wasla_id_copied)
          Card(
            shape = RoundedCornerShape(22.dp),
            colors =
              CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
              ),
            modifier = Modifier.fillMaxWidth().testTag("friend_profile_wasla_id_card"),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.Badge,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                  text = stringResource(R.string.friend_wasla_id_label),
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
              }

              if (peerProfileState is PeerProfileUiState.Loading) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                  Text(
                    text = liveWaslaId,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                  )
                }
              } else {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = liveWaslaId,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.testTag("friend_profile_wasla_id_value"),
                  )
                  IconButton(
                    onClick = {
                      if (liveWaslaId != "—") {
                        clipboard.setText(AnnotatedString(liveWaslaId))
                        scope.launch { snackbarHostState.showSnackbar(copiedMsg) }
                      }
                    },
                    modifier = Modifier.testTag("friend_profile_copy_id_btn"),
                  ) {
                    Icon(
                      imageVector = Icons.Default.ContentCopy,
                      contentDescription = stringResource(R.string.copy_wasla_id),
                      tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                  }
                }
              }

              Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = Icons.Default.Autorenew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                  )
                  Text(
                    text =
                      if (lastRotatedMs != null) {
                        stringResource(R.string.wasla_id_rotation_days, daysLeft)
                      } else {
                        stringResource(R.string.wasla_id_live_badge)
                      },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
              }
            }
          }
        }

        // Actions Card (Chat + Save/Remove on Home)
        item {
          val savedMsg = stringResource(R.string.friend_saved_to_home)
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
              onClick = {
                val entry =
                  WaslaDirectoryEntry(
                    uid = friendUid,
                    waslaId = if (liveWaslaId == "—") "WSL-000000" else liveWaslaId,
                    displayName = networkName,
                    avatarColorIndex = avatarColorIndex.toLong(),
                  )
                viewModel.addFriendAndOpenChat(entry, customAlias) { chatId, display ->
                  onOpenChat(chatId, display)
                }
              },
              modifier = Modifier.fillMaxWidth().height(52.dp).testTag("profile_open_chat_btn"),
              shape = RoundedCornerShape(16.dp),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.Chat,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(stringResource(R.string.open_chat_action))
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              FilledTonalButton(
                onClick = { launchCallWithPermissions("AUDIO") },
                modifier = Modifier.weight(1f).height(48.dp).testTag("profile_voice_call_btn"),
                shape = RoundedCornerShape(16.dp),
              ) {
                Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.call_voice_action))
              }
              FilledTonalButton(
                onClick = { launchCallWithPermissions("VIDEO") },
                modifier = Modifier.weight(1f).height(48.dp).testTag("profile_video_call_btn"),
                shape = RoundedCornerShape(16.dp),
              ) {
                Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.call_video_action))
              }
            }

            if (savedFriend == null) {
              FilledTonalButton(
                onClick = {
                  val entry =
                    WaslaDirectoryEntry(
                      uid = friendUid,
                      waslaId = if (liveWaslaId == "—") "WSL-000000" else liveWaslaId,
                      displayName = networkName,
                      avatarColorIndex = avatarColorIndex.toLong(),
                    )
                  viewModel.saveFriendToHome(entry) {
                    scope.launch { snackbarHostState.showSnackbar(savedMsg) }
                  }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("profile_save_home_btn"),
                shape = RoundedCornerShape(16.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.BookmarkAdd,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.save_to_home_action))
              }
            } else {
              OutlinedButton(
                onClick = {
                  viewModel.removeFriend(friendUid)
                  onNavigateBack()
                },
                modifier =
                  Modifier.fillMaxWidth().height(48.dp).testTag("profile_remove_home_btn"),
                shape = RoundedCornerShape(16.dp),
                colors =
                  ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
              ) {
                Icon(
                  imageVector = Icons.Default.BookmarkRemove,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.remove_from_home))
              }
            }
          }
        }
      }
    }
  }

  if (showAliasDialog) {
    val updatedMsg = stringResource(R.string.custom_alias_updated)
    CustomAliasDialog(
      initialValue = customAlias.ifBlank { networkName },
      originalName = networkName,
      onDismiss = { showAliasDialog = false },
      onConfirm = { newAlias ->
        viewModel.updateFriendAlias(friendUid, newAlias)
        showAliasDialog = false
        scope.launch { snackbarHostState.showSnackbar(updatedMsg) }
      },
    )
  }
}

@Composable
fun CustomAliasDialog(
  initialValue: String,
  originalName: String,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  var draft by remember(initialValue) { mutableStateOf(initialValue) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.custom_alias_dialog_title)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = stringResource(R.string.custom_alias_original, originalName),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = draft,
          onValueChange = { draft = it },
          label = { Text(stringResource(R.string.custom_alias_hint)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("custom_alias_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(draft) },
        modifier = Modifier.testTag("custom_alias_confirm"),
      ) {
        Text(stringResource(R.string.save))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
    },
  )
}
