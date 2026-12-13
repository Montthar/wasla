package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.firebase.WaslaAiPersona
import com.example.firebase.WaslaBot
import com.example.firebase.WaslaIdPolicy
import com.example.ui.AiChatBubble
import com.example.ui.BotPublishState
import com.example.ui.BotStudioUiState
import com.example.ui.WaslaAiViewModel
import com.example.ui.WaslaCloudViewModel
import com.example.ui.components.BotsDirectoryPanel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAssistantScreen(
  viewModel: WaslaAiViewModel,
  cloudViewModel: WaslaCloudViewModel,
  onOpenBotChat: (WaslaBot) -> Unit,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val botStudioState by viewModel.botStudioState.collectAsStateWithLifecycle()
  val botSearchState by cloudViewModel.botSearchState.collectAsStateWithLifecycle()
  val botPublishState by cloudViewModel.botPublishState.collectAsStateWithLifecycle()
  val savedBotsState by cloudViewModel.savedBotsState.collectAsStateWithLifecycle()

  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  val clipboard = LocalClipboardManager.current
  val scope = rememberCoroutineScope()
  val listState = rememberLazyListState()
  var promptInput by remember { mutableStateOf("") }
  var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0=Chat, 1=Bot Studio, 2=Bots Search

  val imagePicker =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia(),
      onResult = { uri ->
        if (uri != null) {
          viewModel.attachImageFromUri(context, uri)
        }
      },
    )

  LaunchedEffect(uiState.messages.size) {
    if (uiState.messages.isNotEmpty() && selectedTab == 0) {
      listState.animateScrollToItem(uiState.messages.lastIndex)
    }
  }

  LaunchedEffect(uiState.errorMessage) {
    val err = uiState.errorMessage
    if (err != null) {
      snackbarHostState.showSnackbar(err)
      viewModel.clearError()
    }
  }

  val copiedBotIdMsg = stringResource(R.string.bot_id_copied)
  val savedHomeMsg = stringResource(R.string.friend_saved_to_home)

  Scaffold(
    modifier = modifier.fillMaxSize().imePadding(),
    containerColor = MaterialTheme.colorScheme.background,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        title = {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Default.AutoAwesome,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = stringResource(R.string.ai_title),
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
            )
          }
        },
        actions = {
          if (selectedTab == 0 && uiState.messages.isNotEmpty()) {
            IconButton(
              onClick = viewModel::clearChat,
              modifier = Modifier.testTag("ai_clear_chat_btn"),
            ) {
              Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = stringResource(R.string.ai_clear_chat),
              )
            }
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background
          ),
      )
    },
    bottomBar = {
      if (selectedTab == 0) {
        Surface(
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 3.dp,
          shadowElevation = 4.dp,
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .horizontalScroll(rememberScrollState())
                  .padding(horizontal = 12.dp, vertical = 6.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              uiState.selectedPersona.quickPrompts.forEach { suggestion ->
                AssistChip(
                  onClick = { viewModel.sendPrompt(suggestion) },
                  enabled = !uiState.isGenerating,
                  label = { Text(suggestion, style = MaterialTheme.typography.bodySmall) },
                )
              }
            }

            AnimatedVisibility(visible = uiState.pendingImage != null) {
              uiState.pendingImage?.let { bmp ->
                Row(
                  modifier =
                    Modifier.fillMaxWidth()
                      .padding(horizontal = 14.dp, vertical = 4.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Box {
                    Image(
                      bitmap = bmp.asImageBitmap(),
                      contentDescription = stringResource(R.string.ai_image_attached),
                      modifier =
                        Modifier.size(56.dp)
                          .clip(RoundedCornerShape(12.dp))
                          .border(
                            1.dp,
                            MaterialTheme.colorScheme.primary,
                            RoundedCornerShape(12.dp),
                          ),
                      contentScale = ContentScale.Crop,
                    )
                    IconButton(
                      onClick = viewModel::clearPendingImage,
                      modifier =
                        Modifier.align(Alignment.TopEnd)
                          .size(22.dp)
                          .background(MaterialTheme.colorScheme.surface, CircleShape),
                    ) {
                      Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.cancel),
                        modifier = Modifier.size(14.dp),
                      )
                    }
                  }
                  Text(
                    text = stringResource(R.string.ai_image_attached),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
              verticalAlignment = Alignment.Bottom,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              IconButton(
                onClick = {
                  imagePicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                  )
                },
                enabled = !uiState.isGenerating,
                modifier = Modifier.size(48.dp).testTag("ai_attach_image_btn"),
              ) {
                Icon(
                  imageVector = Icons.Default.Image,
                  contentDescription = stringResource(R.string.ai_attach_image),
                  tint = MaterialTheme.colorScheme.primary,
                )
              }

              OutlinedTextField(
                value = promptInput,
                onValueChange = { promptInput = it },
                placeholder = { Text(stringResource(R.string.ai_input_placeholder)) },
                maxLines = 4,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.weight(1f).testTag("ai_prompt_input"),
              )

              FilledIconButton(
                onClick = {
                  val text = promptInput.trim()
                  if (text.isNotEmpty() || uiState.pendingImage != null) {
                    viewModel.sendPrompt(text)
                    promptInput = ""
                  }
                },
                enabled =
                  (promptInput.isNotBlank() || uiState.pendingImage != null) && !uiState.isGenerating,
                modifier = Modifier.size(48.dp).testTag("ai_send_button"),
              ) {
                if (uiState.isGenerating) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp,
                  )
                } else {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = stringResource(R.string.send_message),
                  )
                }
              }
            }
          }
        }
      }
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      SingleChoiceSegmentedButtonRow(
        modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp).padding(horizontal = 14.dp, vertical = 4.dp)
      ) {
        SegmentedButton(
          selected = selectedTab == 0,
          onClick = { selectedTab = 0 },
          shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
          modifier = Modifier.testTag("ai_tab_chat"),
        ) {
          Text(
            text = stringResource(R.string.ai_tab_chat),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        SegmentedButton(
          selected = selectedTab == 1,
          onClick = { selectedTab = 1 },
          shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
          modifier = Modifier.testTag("ai_tab_builder"),
        ) {
          Text(
            text = stringResource(R.string.ai_tab_builder),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        SegmentedButton(
          selected = selectedTab == 2,
          onClick = { selectedTab = 2 },
          shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
          modifier = Modifier.testTag("ai_tab_bots_search"),
        ) {
          Text(
            text = stringResource(R.string.ai_tab_bots_search),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      when (selectedTab) {
        0 -> {
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .widthIn(max = 720.dp)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            WaslaAiPersona.entries.forEach { persona ->
              FilterChip(
                selected = uiState.selectedPersona == persona,
                onClick = { viewModel.selectPersona(persona) },
                label = { Text(persona.title, style = MaterialTheme.typography.labelLarge) },
                modifier = Modifier.testTag("ai_persona_${persona.name.lowercase()}"),
              )
            }
          }

          Box(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
          ) {
            if (uiState.messages.isEmpty()) {
              Card(
                modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp).padding(20.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(24.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  Box(
                    modifier =
                      Modifier.size(64.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      imageVector = Icons.Default.AutoAwesome,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(32.dp),
                    )
                  }
                  Spacer(modifier = Modifier.height(16.dp))
                  Text(
                    text = stringResource(R.string.ai_title),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                  )
                  Spacer(modifier = Modifier.height(8.dp))
                  Text(
                    text = stringResource(R.string.ai_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                  )
                  Spacer(modifier = Modifier.height(12.dp))
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                  ) {
                    Text(
                      text = "${uiState.selectedPersona.title}: ${uiState.selectedPersona.directive}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSecondaryContainer,
                      textAlign = TextAlign.Center,
                      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                  }
                  Spacer(modifier = Modifier.height(14.dp))
                  OutlinedButton(
                    onClick = { selectedTab = 1 },
                    modifier = Modifier.testTag("ai_empty_open_builder_btn"),
                  ) {
                    Icon(
                      imageVector = Icons.Default.SmartToy,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.ai_tab_builder))
                  }
                }
              }
            } else {
              LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                items(uiState.messages, key = { it.id }) { bubble ->
                  AiMessageRow(
                    bubble = bubble,
                    onCopy = {
                      clipboard.setText(AnnotatedString(bubble.text))
                      scope.launch { snackbarHostState.showSnackbar("تم نسخ الرد") }
                    },
                  )
                }
              }
            }
          }
        }

        1 -> {
          BotStudioSection(
            studioState = botStudioState,
            publishState = botPublishState,
            onGenerateBlueprint = viewModel::generateBotBlueprintWithAi,
            onPublishBot = { name, handle, cat, bio, prompt, welcome, starters ->
              cloudViewModel.publishBot(
                botName = name,
                customHandle = handle,
                category = cat,
                shortBio = bio,
                systemPrompt = prompt,
                welcomeMessage = welcome,
                starterPrompts = starters,
                onPublished = { cloudViewModel.browseLatestBots() },
              )
            },
            onOpenBotChat = onOpenBotChat,
            onOpenSearchTab = {
              cloudViewModel.browseLatestBots()
              selectedTab = 2
            },
            onResetStudio = {
              viewModel.resetBotStudio()
              cloudViewModel.resetBotPublishState()
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
          )
        }

        else -> {
          BotsDirectoryPanel(
            botSearchState = botSearchState,
            savedBotsState = savedBotsState,
            onSearchBots = cloudViewModel::searchBots,
            onBrowseLatest = cloudViewModel::browseLatestBots,
            onSaveBotToHome = { bot ->
              cloudViewModel.saveBotToHome(bot) {
                scope.launch { snackbarHostState.showSnackbar(savedHomeMsg) }
              }
            },
            onRemoveSavedBot = cloudViewModel::removeSavedBot,
            onOpenBotChat = onOpenBotChat,
            onCopyBotId = { botIdText ->
              clipboard.setText(AnnotatedString(botIdText))
              scope.launch { snackbarHostState.showSnackbar(copiedBotIdMsg) }
            },
            onOpenCreatorTab = { selectedTab = 1 },
            modifier = Modifier.weight(1f).fillMaxWidth(),
          )
        }
      }
    }
  }
}

@Composable
private fun BotStudioSection(
  studioState: BotStudioUiState,
  publishState: BotPublishState,
  onGenerateBlueprint: (idea: String, preferredName: String) -> Unit,
  onPublishBot:
    (
      botName: String,
      handle: String,
      category: String,
      shortBio: String,
      systemPrompt: String,
      welcomeMessage: String,
      starterPrompts: List<String>,
    ) -> Unit,
  onOpenBotChat: (WaslaBot) -> Unit,
  onOpenSearchTab: () -> Unit,
  onResetStudio: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var ideaInput by rememberSaveable { mutableStateOf("") }
  var preferredName by rememberSaveable { mutableStateOf("") }

  var editName by remember { mutableStateOf("") }
  var editHandle by remember { mutableStateOf("") }
  var editCategory by remember { mutableStateOf("") }
  var editBio by remember { mutableStateOf("") }
  var editPrompt by remember { mutableStateOf("") }
  var editWelcome by remember { mutableStateOf("") }
  var editStarters by remember { mutableStateOf<List<String>>(emptyList()) }

  val previewBlueprint = (studioState as? BotStudioUiState.Preview)?.blueprint
  LaunchedEffect(previewBlueprint) {
    if (previewBlueprint != null) {
      editName = previewBlueprint.botName
      editHandle = previewBlueprint.suggestedHandle
      editCategory = previewBlueprint.category
      editBio = previewBlueprint.shortBio
      editPrompt = previewBlueprint.systemPrompt
      editWelcome = previewBlueprint.welcomeMessage
      editStarters = previewBlueprint.starterPrompts
    }
  }

  val ideaSuggestions =
    remember {
      listOf(
        "بوت معلم لغة إنجليزية يصحح جملي ويشجعني",
        "بوت مساعد برمجة Kotlin و Jetpack Compose",
        "بوت طاهي عربي يقترح وصفات سريعة",
      )
    }

  Column(
    modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Card(
      shape = RoundedCornerShape(22.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Default.SmartToy,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = stringResource(R.string.bot_studio_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }

        Text(
          text = stringResource(R.string.bot_studio_desc),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ideaSuggestions.forEach { idea ->
            AssistChip(
              onClick = { ideaInput = idea },
              label = { Text(idea, style = MaterialTheme.typography.bodySmall) },
            )
          }
        }

        OutlinedTextField(
          value = ideaInput,
          onValueChange = { ideaInput = it },
          label = { Text(stringResource(R.string.bot_idea_label)) },
          placeholder = { Text(stringResource(R.string.bot_idea_hint)) },
          minLines = 2,
          maxLines = 4,
          modifier = Modifier.fillMaxWidth().testTag("bot_idea_input"),
        )

        OutlinedTextField(
          value = preferredName,
          onValueChange = { preferredName = it },
          label = { Text(stringResource(R.string.bot_preferred_name_label)) },
          placeholder = { Text(stringResource(R.string.bot_preferred_name_hint)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("bot_preferred_name_input"),
        )

        Button(
          onClick = { onGenerateBlueprint(ideaInput, preferredName) },
          enabled =
            ideaInput.isNotBlank() &&
              studioState !is BotStudioUiState.Generating &&
              publishState !is BotPublishState.Publishing,
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("bot_generate_btn"),
          shape = RoundedCornerShape(14.dp),
        ) {
          if (studioState is BotStudioUiState.Generating) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              color = MaterialTheme.colorScheme.onPrimary,
              strokeWidth = 2.dp,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.bot_generating))
          } else {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.bot_generate_action))
          }
        }

        if (studioState is BotStudioUiState.Error) {
          Text(
            text = studioState.message,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
          )
        }
      }
    }

    if (publishState is BotPublishState.Published) {
      val created = publishState.bot
      Card(
        shape = RoundedCornerShape(22.dp),
        colors =
          CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
          ),
        modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp).testTag("bot_published_card"),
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
              imageVector = Icons.Default.CheckCircle,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = stringResource(R.string.bot_published_success, created.botWaslaId),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
              onClick = { onOpenBotChat(created) },
              modifier = Modifier.weight(1f).testTag("bot_published_open_chat_btn"),
            ) {
              Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text(stringResource(R.string.bot_open_chat_action), maxLines = 1)
            }
            OutlinedButton(
              onClick = onOpenSearchTab,
              modifier = Modifier.weight(1f).testTag("bot_published_view_dir_btn"),
            ) {
              Text(stringResource(R.string.ai_tab_bots_search), maxLines = 1)
            }
          }
          OutlinedButton(
            onClick = {
              ideaInput = ""
              preferredName = ""
              onResetStudio()
            },
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text("صناعة بوت جديد آخر")
          }
        }
      }
    } else if (previewBlueprint != null) {
      val previewFinalId = remember(editHandle, editName) {
        WaslaIdPolicy.formatBotWaslaId(editHandle, fallbackSeed = editName)
      }
      Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp).testTag("bot_preview_card"),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = stringResource(R.string.bot_preview_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )

          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = stringResource(R.string.bot_id_preview_label, previewFinalId),
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
          }

          OutlinedTextField(
            value = editName,
            onValueChange = { editName = it },
            label = { Text(stringResource(R.string.bot_name_field)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("bot_edit_name_input"),
          )

          OutlinedTextField(
            value = editHandle,
            onValueChange = { editHandle = it },
            label = { Text(stringResource(R.string.bot_handle_field)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("bot_edit_handle_input"),
          )

          OutlinedTextField(
            value = editCategory,
            onValueChange = { editCategory = it },
            label = { Text(stringResource(R.string.bot_category_field)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )

          OutlinedTextField(
            value = editBio,
            onValueChange = { editBio = it },
            label = { Text(stringResource(R.string.bot_bio_field)) },
            maxLines = 2,
            modifier = Modifier.fillMaxWidth(),
          )

          OutlinedTextField(
            value = editPrompt,
            onValueChange = { editPrompt = it },
            label = { Text(stringResource(R.string.bot_prompt_field)) },
            minLines = 3,
            maxLines = 5,
            modifier = Modifier.fillMaxWidth(),
          )

          OutlinedTextField(
            value = editWelcome,
            onValueChange = { editWelcome = it },
            label = { Text(stringResource(R.string.bot_welcome_field)) },
            maxLines = 2,
            modifier = Modifier.fillMaxWidth(),
          )

          if (publishState is BotPublishState.Error) {
            Text(
              text = publishState.message,
              color = MaterialTheme.colorScheme.error,
              style = MaterialTheme.typography.bodySmall,
            )
          }

          Button(
            onClick = {
              onPublishBot(
                editName,
                editHandle,
                editCategory,
                editBio,
                editPrompt,
                editWelcome,
                editStarters,
              )
            },
            enabled = editName.isNotBlank() && publishState !is BotPublishState.Publishing,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("bot_publish_btn"),
            shape = RoundedCornerShape(14.dp),
          ) {
            if (publishState is BotPublishState.Publishing) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.dp,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(stringResource(R.string.bot_publishing))
            } else {
              Icon(Icons.Default.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text(stringResource(R.string.bot_publish_action))
            }
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(24.dp))
  }
}

@Composable
private fun AiMessageRow(
  bubble: AiChatBubble,
  onCopy: () -> Unit,
) {
  val shape =
    if (bubble.isUser) {
      RoundedCornerShape(topStart = 18.dp, topEnd = 4.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    } else {
      RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    }
  val bg =
    if (bubble.isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
  val fg =
    if (bubble.isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = if (bubble.isUser) Arrangement.Start else Arrangement.End,
  ) {
    Surface(
      shape = shape,
      color = bg,
      tonalElevation = if (bubble.isUser) 0.dp else 1.dp,
      modifier =
        Modifier.widthIn(max = 310.dp)
          .then(
            if (!bubble.isUser) {
              Modifier.border(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                shape,
              )
            } else Modifier
          ),
    ) {
      Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
        if (bubble.isUser && !bubble.personaTitle.isNullOrBlank()) {
          Text(
            text = bubble.personaTitle,
            style = MaterialTheme.typography.labelSmall,
            color = fg.copy(alpha = 0.8f),
          )
          Spacer(modifier = Modifier.height(4.dp))
        }

        bubble.attachedImage?.let { bmp ->
          Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = stringResource(R.string.ai_image_attached),
            modifier =
              Modifier.fillMaxWidth()
                .height(160.dp)
                .clip(RoundedCornerShape(12.dp)),
            contentScale = ContentScale.Crop,
          )
          Spacer(modifier = Modifier.height(6.dp))
        }

        if (bubble.text.isBlank() && bubble.isStreaming) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Text(
              text = stringResource(R.string.ai_thinking),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        } else {
          Text(text = bubble.text, style = MaterialTheme.typography.bodyLarge, color = fg)
          if (!bubble.isUser && !bubble.isStreaming) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
              IconButton(onClick = onCopy, modifier = Modifier.size(32.dp)) {
                Icon(
                  imageVector = Icons.Default.ContentCopy,
                  contentDescription = "نسخ",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}
