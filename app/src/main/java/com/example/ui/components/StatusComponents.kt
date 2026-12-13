package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.bluetooth.ImageCompressor
import com.example.firebase.WaslaStatus
import com.example.ui.theme.SignalEmerald

val STATUS_GRADIENT_PALETTE: List<Pair<Color, Color>> =
  listOf(
    Color(0xFF0F766E) to Color(0xFF10B981),
    Color(0xFF1E3A8A) to Color(0xFF3B82F6),
    Color(0xFF6D28D9) to Color(0xFFEC4899),
    Color(0xFFB45309) to Color(0xFFF59E0B),
    Color(0xFF9F1239) to Color(0xFFF43F5E),
    Color(0xFF1E293B) to Color(0xFF475569),
  )

data class StatusAuthorGroup(
  val authorUid: String,
  val authorName: String,
  val avatarColorIndex: Int,
  val statuses: List<WaslaStatus>,
  val hasUnseen: Boolean,
)

fun groupStatusesByAuthor(
  statuses: List<WaslaStatus>,
  currentUserId: String,
): Pair<List<WaslaStatus>, List<StatusAuthorGroup>> {
  val mine = statuses.filter { it.authorUid == currentUserId }
  val others =
    statuses
      .filter { it.authorUid != currentUserId }
      .groupBy { it.authorUid }
      .map { (uid, list) ->
        val latest = list.last()
        val hasUnseen = list.any { currentUserId !in it.viewedBy }
        StatusAuthorGroup(
          authorUid = uid,
          authorName = latest.authorName.ifBlank { "مستخدم وصلة" },
          avatarColorIndex = latest.avatarColorIndex.toInt().coerceIn(0, 5),
          statuses = list,
          hasUnseen = hasUnseen,
        )
      }
      .sortedWith(
        compareByDescending<StatusAuthorGroup> { it.hasUnseen }
          .thenByDescending { it.statuses.lastOrNull()?.createdAt?.toDate()?.time ?: 0L }
      )
  return mine to others
}

@Composable
fun StatusesStrip(
  myStatuses: List<WaslaStatus>,
  friendGroups: List<StatusAuthorGroup>,
  onAddStatusClick: () -> Unit,
  onOpenAuthorStatuses: (authorUid: String) -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 1.dp,
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Default.AutoAwesome,
            contentDescription = null,
            tint = SignalEmerald,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = stringResource(R.string.statuses_section_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }
        TextButton(
          onClick = onAddStatusClick,
          modifier = Modifier.testTag("add_status_header_btn"),
        ) {
          Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text(stringResource(R.string.status_add_cta), style = MaterialTheme.typography.labelLarge)
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      LazyRow(
        contentPadding = PaddingValues(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item(key = "my_status_ring") {
          StatusRingItem(
            title = stringResource(R.string.status_my_status),
            avatarName = stringResource(R.string.status_my_status),
            colorIndex = 2,
            hasRing = myStatuses.isNotEmpty(),
            isUnseen = myStatuses.isNotEmpty(),
            showAddBadge = true,
            previewImageBase64 = myStatuses.lastOrNull()?.imageBase64.orEmpty(),
            onClick = {
              if (myStatuses.isNotEmpty()) {
                onOpenAuthorStatuses(myStatuses.first().authorUid)
              } else {
                onAddStatusClick()
              }
            },
            onAddBadgeClick = onAddStatusClick,
            testTag = "my_status_ring",
          )
        }

        items(friendGroups, key = { "status_group_${it.authorUid}" }) { group ->
          StatusRingItem(
            title = group.authorName,
            avatarName = group.authorName,
            colorIndex = group.avatarColorIndex,
            hasRing = true,
            isUnseen = group.hasUnseen,
            showAddBadge = false,
            previewImageBase64 = group.statuses.lastOrNull()?.imageBase64.orEmpty(),
            onClick = { onOpenAuthorStatuses(group.authorUid) },
            onAddBadgeClick = {},
            testTag = "status_ring_${group.authorUid}",
          )
        }
      }
    }
  }
}

@Composable
private fun StatusRingItem(
  title: String,
  avatarName: String,
  colorIndex: Int,
  hasRing: Boolean,
  isUnseen: Boolean,
  showAddBadge: Boolean,
  previewImageBase64: String,
  onClick: () -> Unit,
  onAddBadgeClick: () -> Unit,
  testTag: String,
) {
  val ringColor =
    when {
      !hasRing -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
      isUnseen -> SignalEmerald
      else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    }

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier =
      Modifier.width(68.dp)
        .clip(RoundedCornerShape(14.dp))
        .clickable(onClick = onClick)
        .padding(vertical = 4.dp)
        .testTag(testTag),
  ) {
    Box(modifier = Modifier.size(60.dp), contentAlignment = Alignment.Center) {
      Box(
        modifier =
          Modifier.size(58.dp)
            .border(width = if (hasRing) 2.5.dp else 1.5.dp, color = ringColor, shape = CircleShape)
            .padding(4.dp)
            .clip(CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        val bmp =
          remember(previewImageBase64) {
            if (previewImageBase64.isNotBlank()) ImageCompressor.decodeBase64ToBitmap(previewImageBase64)
            else null
          }
        if (bmp != null) {
          Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = title,
            modifier = Modifier.fillMaxSize().clip(CircleShape),
            contentScale = ContentScale.Crop,
          )
        } else {
          PeerAvatar(
            name = avatarName,
            colorIndex = colorIndex,
            isConnected = false,
            size = 48.dp,
          )
        }
      }

      if (showAddBadge) {
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.primary,
          modifier =
            Modifier.align(Alignment.BottomEnd)
              .size(22.dp)
              .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
              .clip(CircleShape)
              .clickable(onClick = onAddBadgeClick)
              .testTag("my_status_add_badge"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Default.Add,
              contentDescription = stringResource(R.string.status_add_cta),
              tint = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier.size(14.dp),
            )
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = title,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = TextAlign.Center,
    )
  }
}

@Composable
fun CreateStatusDialog(
  onPublishText: (text: String, bgIndex: Long) -> Unit,
  onPublishImage: (uri: Uri, caption: String) -> Unit,
  onDismiss: () -> Unit,
) {
  var isPhotoMode by remember { mutableStateOf(false) }
  var textDraft by remember { mutableStateOf("") }
  var captionDraft by remember { mutableStateOf("") }
  var selectedBgIndex by remember { mutableIntStateOf(0) }
  var selectedPhotoUri by remember { mutableStateOf<Uri?>(null) }
  val context = LocalContext.current

  val photoPicker =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia(),
      onResult = { uri -> if (uri != null) selectedPhotoUri = uri },
    )

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.status_create_title)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = !isPhotoMode,
            onClick = { isPhotoMode = false },
            label = { Text(stringResource(R.string.status_type_text)) },
            leadingIcon = { Icon(Icons.Default.TextFields, contentDescription = null, modifier = Modifier.size(16.dp)) },
            modifier = Modifier.testTag("status_mode_text"),
          )
          FilterChip(
            selected = isPhotoMode,
            onClick = { isPhotoMode = true },
            label = { Text(stringResource(R.string.status_type_photo)) },
            leadingIcon = { Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp)) },
            modifier = Modifier.testTag("status_mode_photo"),
          )
        }

        if (!isPhotoMode) {
          val grad = STATUS_GRADIENT_PALETTE[selectedBgIndex.coerceIn(0, STATUS_GRADIENT_PALETTE.lastIndex)]
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .height(140.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.linearGradient(listOf(grad.first, grad.second)))
                .padding(16.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = textDraft.ifBlank { stringResource(R.string.status_text_hint) },
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = Color.White.copy(alpha = if (textDraft.isBlank()) 0.65f else 1f),
              textAlign = TextAlign.Center,
              maxLines = 4,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
          ) {
            STATUS_GRADIENT_PALETTE.forEachIndexed { idx, pair ->
              val selected = idx == selectedBgIndex
              Box(
                modifier =
                  Modifier.size(32.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(pair.first, pair.second)))
                    .then(
                      if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                      else Modifier
                    )
                    .clickable { selectedBgIndex = idx }
                    .testTag("status_color_$idx")
              )
            }
          }

          OutlinedTextField(
            value = textDraft,
            onValueChange = { if (it.length <= 400) textDraft = it },
            placeholder = { Text(stringResource(R.string.status_text_hint)) },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth().testTag("status_text_input"),
          )
        } else {
          OutlinedButton(
            onClick = {
              photoPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            },
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("status_pick_photo_btn"),
          ) {
            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.status_pick_photo))
          }

          var previewBmp by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
          LaunchedEffect(selectedPhotoUri) {
            previewBmp =
              selectedPhotoUri?.let { uri ->
                val b64 = ImageCompressor.uriToCompressedBase64(context, uri)
                b64?.let { ImageCompressor.decodeBase64ToBitmap(it) }
              }
          }
          previewBmp?.let { bmp ->
            Image(
              bitmap = bmp.asImageBitmap(),
              contentDescription = stringResource(R.string.status_type_photo),
              modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(14.dp)),
              contentScale = ContentScale.Crop,
            )
          }

          OutlinedTextField(
            value = captionDraft,
            onValueChange = { if (it.length <= 400) captionDraft = it },
            placeholder = { Text(stringResource(R.string.status_caption_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("status_caption_input"),
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (!isPhotoMode) {
            onPublishText(textDraft, selectedBgIndex.toLong())
          } else {
            selectedPhotoUri?.let { uri -> onPublishImage(uri, captionDraft) }
          }
        },
        enabled =
          if (!isPhotoMode) textDraft.isNotBlank() else selectedPhotoUri != null,
        modifier = Modifier.testTag("status_publish_confirm"),
      ) {
        Text(stringResource(R.string.status_publish_btn))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
    },
  )
}
