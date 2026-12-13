package com.example.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.local.ChatRepository
import com.example.data.local.MessageStatus
import com.example.data.local.UserPreferencesRepository
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class DeviceKind {
  PHONE,
  COMPUTER,
  WEARABLE,
  OTHER,
}

data class DiscoveredBluetoothDevice(
  val address: String,
  val name: String,
  val isPaired: Boolean,
  val rssi: Int? = null,
  val deviceKind: DeviceKind = DeviceKind.PHONE,
)

sealed interface ConnectionState {
  data object Disconnected : ConnectionState

  data class Connecting(val address: String, val name: String) : ConnectionState

  data class Connected(val address: String, val name: String) : ConnectionState
}

data class BluetoothEngineState(
  val isAdapterSupported: Boolean = true,
  val isBluetoothEnabled: Boolean = false,
  val localAdapterName: String = "",
  val permissions: PermissionStatusSummary =
    PermissionStatusSummary(canScan = false, canConnect = false, canAdvertise = false),
  val isListening: Boolean = false,
  val isScanning: Boolean = false,
  val connectionState: ConnectionState = ConnectionState.Disconnected,
  val pairedDevices: List<DiscoveredBluetoothDevice> = emptyList(),
  val discoveredDevices: List<DiscoveredBluetoothDevice> = emptyList(),
  val peerTyping: Boolean = false,
  val errorMessage: String? = null,
)

class BluetoothChatEngine(
  private val context: Context,
  private val chatRepository: ChatRepository,
  private val preferencesRepository: UserPreferencesRepository,
) {
  companion object {
    val SERVICE_UUID: UUID = UUID.fromString("8ce255c0-200a-11e0-ac64-0800200c9a66")
    const val SERVICE_NAME = "BlueChatRFCOMM"
  }

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val bluetoothManager: BluetoothManager? =
    context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
  private val adapter: BluetoothAdapter? = bluetoothManager?.adapter

  private val _state = MutableStateFlow(BluetoothEngineState())
  val state: StateFlow<BluetoothEngineState> = _state.asStateFlow()

  @Volatile var activeViewingPeerAddress: String? = null

  private val writeLock = Any()
  private var activeSocket: BluetoothSocket? = null
  private var serverSocket: BluetoothServerSocket? = null
  private var acceptJob: Job? = null
  private var connectJob: Job? = null
  private var readJob: Job? = null
  private var typingClearJob: Job? = null

  private val receiver =
    object : BroadcastReceiver() {
      @SuppressLint("MissingPermission")
      override fun onReceive(ctx: Context?, intent: Intent?) {
        when (intent?.action) {
          BluetoothAdapter.ACTION_STATE_CHANGED -> {
            val btState =
              intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
            val enabled = btState == BluetoothAdapter.STATE_ON
            _state.update { it.copy(isBluetoothEnabled = enabled) }
            if (enabled) {
              refreshAdapterAndPairedDevices()
              scope.launch {
                if (preferencesRepository.autoListen.first()) {
                  startListening()
                }
              }
            } else {
              stopListening()
              disconnect(notifySystem = false)
              _state.update {
                it.copy(
                  isScanning = false,
                  pairedDevices = emptyList(),
                  discoveredDevices = emptyList(),
                )
              }
            }
          }
          BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {
            _state.update { it.copy(isScanning = true, errorMessage = null) }
          }
          BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
            _state.update { it.copy(isScanning = false) }
          }
          BluetoothDevice.ACTION_FOUND -> {
            if (!BluetoothPermissions.getStatusSummary(context).canScan) return
            val device: BluetoothDevice? =
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(
                  BluetoothDevice.EXTRA_DEVICE,
                  BluetoothDevice::class.java,
                )
              } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
              }
            if (device != null) {
              val rssiShort =
                intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
              val rssi = if (rssiShort != Short.MIN_VALUE) rssiShort.toInt() else null
              val mapped = mapDevice(device, rssi)
              _state.update { current ->
                val updated =
                  current.discoveredDevices
                    .filterNot { it.address == mapped.address }
                    .plus(mapped)
                    .sortedByDescending { it.rssi ?: Int.MIN_VALUE }
                current.copy(discoveredDevices = updated)
              }
            }
          }
          BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
            refreshAdapterAndPairedDevices()
          }
        }
      }
    }

  private var receiverRegistered = false

  init {
    registerReceiver()
    refreshState()
  }

  private fun registerReceiver() {
    if (receiverRegistered) return
    val filter =
      IntentFilter().apply {
        addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
        addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        addAction(BluetoothDevice.ACTION_FOUND)
        addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
      }
    ContextCompat.registerReceiver(
      context,
      receiver,
      filter,
      ContextCompat.RECEIVER_EXPORTED,
    )
    receiverRegistered = true
  }

  fun refreshState() {
    val perms = BluetoothPermissions.getStatusSummary(context)
    val supported = adapter != null
    val enabled = adapter?.isEnabled == true
    _state.update {
      it.copy(
        isAdapterSupported = supported,
        isBluetoothEnabled = enabled,
        permissions = perms,
      )
    }
    if (supported && enabled && perms.canConnect) {
      refreshAdapterAndPairedDevices()
      scope.launch {
        if (preferencesRepository.autoListen.first() && !_state.value.isListening) {
          startListening()
        }
      }
    }
  }

  @SuppressLint("MissingPermission")
  fun refreshAdapterAndPairedDevices() {
    val btAdapter = adapter ?: return
    val perms = BluetoothPermissions.getStatusSummary(context)
    if (!perms.canConnect || !btAdapter.isEnabled) return

    val localName =
      try {
        btAdapter.name ?: Build.MODEL ?: ""
      } catch (_: SecurityException) {
        ""
      }

    val paired =
      try {
        btAdapter.bondedDevices?.map { mapDevice(it, rssi = null) }?.sortedBy { it.name }
          ?: emptyList()
      } catch (_: SecurityException) {
        emptyList()
      }

    _state.update {
      it.copy(
        localAdapterName = localName,
        pairedDevices = paired,
        permissions = perms,
      )
    }
  }

  @SuppressLint("MissingPermission")
  private fun mapDevice(device: BluetoothDevice, rssi: Int?): DiscoveredBluetoothDevice {
    val safeName =
      try {
        device.name?.takeIf { it.isNotBlank() } ?: device.address
      } catch (_: SecurityException) {
        device.address
      }
    val paired =
      try {
        device.bondState == BluetoothDevice.BOND_BONDED
      } catch (_: SecurityException) {
        false
      }
    val kind =
      try {
        when (device.bluetoothClass?.majorDeviceClass) {
          BluetoothClass.Device.Major.PHONE -> DeviceKind.PHONE
          BluetoothClass.Device.Major.COMPUTER -> DeviceKind.COMPUTER
          BluetoothClass.Device.Major.WEARABLE -> DeviceKind.WEARABLE
          else -> DeviceKind.OTHER
        }
      } catch (_: SecurityException) {
        DeviceKind.OTHER
      }
    return DiscoveredBluetoothDevice(
      address = device.address,
      name = safeName,
      isPaired = paired,
      rssi = rssi,
      deviceKind = kind,
    )
  }

  @SuppressLint("MissingPermission")
  fun startScan() {
    val btAdapter = adapter
    if (btAdapter == null) {
      _state.update { it.copy(errorMessage = "الجهاز لا يدعم البلوتوث") }
      return
    }
    val perms = BluetoothPermissions.getStatusSummary(context)
    if (!perms.canScan || !perms.canConnect) {
      _state.update { it.copy(errorMessage = "يرجى منح أذونات البحث عن البلوتوث أولاً") }
      return
    }
    if (!btAdapter.isEnabled) {
      _state.update { it.copy(errorMessage = "يرجى تشغيل البلوتوث أولاً") }
      return
    }

    refreshAdapterAndPairedDevices()
    _state.update { it.copy(discoveredDevices = emptyList(), errorMessage = null) }
    try {
      if (btAdapter.isDiscovering) {
        btAdapter.cancelDiscovery()
      }
      val started = btAdapter.startDiscovery()
      _state.update { it.copy(isScanning = started) }
      if (!started) {
        _state.update { it.copy(errorMessage = "تعذّر بدء البحث عن الأجهزة القريبة") }
      }
    } catch (e: SecurityException) {
      _state.update {
        it.copy(isScanning = false, errorMessage = "صلاحيات البلوتوث غير مكتملة: ${e.message}")
      }
    }
  }

  @SuppressLint("MissingPermission")
  fun stopScan() {
    val btAdapter = adapter ?: return
    if (!BluetoothPermissions.getStatusSummary(context).canScan) return
    try {
      if (btAdapter.isDiscovering) {
        btAdapter.cancelDiscovery()
      }
    } catch (_: SecurityException) {}
    _state.update { it.copy(isScanning = false) }
  }

  @SuppressLint("MissingPermission")
  fun startListening() {
    val btAdapter = adapter ?: return
    val perms = BluetoothPermissions.getStatusSummary(context)
    if (!perms.canConnect || !btAdapter.isEnabled) return
    if (acceptJob?.isActive == true) return

    acceptJob =
      scope.launch {
        try {
          val srv =
            try {
              btAdapter.listenUsingInsecureRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
            } catch (_: IOException) {
              btAdapter.listenUsingRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
            }
          serverSocket = srv
          _state.update { it.copy(isListening = true) }

          while (true) {
            val socket =
              try {
                srv.accept()
              } catch (_: IOException) {
                break
              }
            if (socket != null) {
              handleConnectedSocket(socket)
            }
          }
        } catch (e: SecurityException) {
          _state.update {
            it.copy(isListening = false, errorMessage = "تعذّر تفعيل وضع الاستقبال")
          }
        } catch (_: IOException) {
          // Server socket closed or unavailable
        } finally {
          closeQuietly(serverSocket)
          serverSocket = null
          _state.update { it.copy(isListening = false) }
        }
      }
  }

  fun stopListening() {
    acceptJob?.cancel()
    acceptJob = null
    closeQuietly(serverSocket)
    serverSocket = null
    _state.update { it.copy(isListening = false) }
  }

  @SuppressLint("MissingPermission")
  fun connectToDevice(address: String, fallbackName: String? = null) {
    val btAdapter = adapter
    if (btAdapter == null || !btAdapter.isEnabled) {
      _state.update { it.copy(errorMessage = "يرجى تشغيل البلوتوث قبل الاتصال") }
      return
    }
    val perms = BluetoothPermissions.getStatusSummary(context)
    if (!perms.canConnect) {
      _state.update { it.copy(errorMessage = "يرجى منح إذن الاتصال بالبلوتوث") }
      return
    }

    val current = _state.value.connectionState
    if (current is ConnectionState.Connected && current.address == address) {
      return
    }

    connectJob?.cancel()
    connectJob =
      scope.launch {
        stopScan()
        disconnect(notifySystem = false)

        val device =
          try {
            btAdapter.getRemoteDevice(address)
          } catch (_: IllegalArgumentException) {
            _state.update { it.copy(errorMessage = "عنوان البلوتوث غير صالح") }
            return@launch
          }

        val resolvedName =
          try {
            device.name?.takeIf { it.isNotBlank() } ?: fallbackName ?: address
          } catch (_: SecurityException) {
            fallbackName ?: address
          }

        _state.update {
          it.copy(
            connectionState = ConnectionState.Connecting(address, resolvedName),
            errorMessage = null,
          )
        }

        val socket =
          try {
            try {
              val insecure = device.createInsecureRfcommSocketToServiceRecord(SERVICE_UUID)
              insecure.connect()
              insecure
            } catch (_: IOException) {
              val secure = device.createRfcommSocketToServiceRecord(SERVICE_UUID)
              secure.connect()
              secure
            }
          } catch (_: IOException) {
            _state.update {
              it.copy(
                connectionState = ConnectionState.Disconnected,
                errorMessage =
                  "تعذّر الاتصال بـ $resolvedName. تأكد أن التطبيق مفتوح على الجهاز الآخر ووضع الاستقبال مفعّل.",
              )
            }
            return@launch
          } catch (_: SecurityException) {
            _state.update {
              it.copy(
                connectionState = ConnectionState.Disconnected,
                errorMessage = "صلاحية الاتصال بالبلوتوث غير مفعّلة",
              )
            }
            return@launch
          }

        handleConnectedSocket(socket)
      }
  }

  @SuppressLint("MissingPermission")
  private suspend fun handleConnectedSocket(socket: BluetoothSocket) {
    readJob?.cancel()
    closeQuietly(activeSocket)
    activeSocket = socket

    val device = socket.remoteDevice
    val address = device.address
    val initialName =
      try {
        device.name?.takeIf { it.isNotBlank() } ?: address
      } catch (_: SecurityException) {
        address
      }

    chatRepository.ensurePeer(address, initialName)
    chatRepository.saveSystemEvent(address, initialName, "تم الاتصال المباشر عبر بلوتوث")

    _state.update {
      it.copy(
        connectionState = ConnectionState.Connected(address, initialName),
        peerTyping = false,
        errorMessage = null,
      )
    }

    // Send HELLO handshake with our local nickname
    val myName = preferencesRepository.nickname.first()
    sendPacketInternal(WirePacket.Hello(senderName = myName))

    readJob =
      scope.launch {
        try {
          val input = socket.inputStream
          while (true) {
            val packet = WireCodec.readPacket(input) ?: break
            handleIncomingPacket(address, initialName, packet)
          }
        } catch (_: IOException) {
          // Socket closed or peer disconnected
        } finally {
          val stillThisSocket = activeSocket === socket
          if (stillThisSocket) {
            closeQuietly(socket)
            activeSocket = null
            _state.update {
              it.copy(
                connectionState = ConnectionState.Disconnected,
                peerTyping = false,
              )
            }
            chatRepository.saveSystemEvent(address, initialName, "انقطع اتصال البلوتوث")
          }
        }
      }
  }

  private suspend fun handleIncomingPacket(
    peerAddress: String,
    fallbackPeerName: String,
    packet: WirePacket,
  ) {
    when (packet) {
      is WirePacket.Hello -> {
        val remoteName = packet.senderName.trim().ifBlank { fallbackPeerName }
        chatRepository.ensurePeer(peerAddress, remoteName)
        _state.update { current ->
          val conn = current.connectionState
          if (conn is ConnectionState.Connected && conn.address == peerAddress) {
            current.copy(connectionState = conn.copy(name = remoteName))
          } else {
            current
          }
        }
      }
      is WirePacket.Message -> {
        val currentName =
          (_state.value.connectionState as? ConnectionState.Connected)?.name ?: fallbackPeerName
        chatRepository.saveIncomingMessage(
          messageId = packet.id,
          peerAddress = peerAddress,
          peerName = currentName,
          text = packet.text,
          imageBase64 = packet.imageBase64,
          timestamp = packet.timestamp,
          isCurrentlyViewing = activeViewingPeerAddress == peerAddress,
          replyToId = packet.replyToId,
          replyToSender = packet.replyToSender,
          replyToText = packet.replyToText,
          messageType = packet.messageType,
          fileName = packet.fileName,
          fileMimeType = packet.fileMimeType,
          fileSizeBytes = packet.fileSizeBytes,
          mediaBase64 = packet.mediaBase64,
          audioDurationMs = packet.audioDurationMs,
        )
        _state.update { it.copy(peerTyping = false) }
        sendPacketInternal(WirePacket.Ack(id = packet.id))
      }
      is WirePacket.Ack -> {
        chatRepository.updateMessageStatus(packet.id, MessageStatus.DELIVERED)
      }
      is WirePacket.Typing -> {
        _state.update { it.copy(peerTyping = packet.isTyping) }
        typingClearJob?.cancel()
        if (packet.isTyping) {
          typingClearJob =
            scope.launch {
              delay(4000)
              _state.update { it.copy(peerTyping = false) }
            }
        }
      }
      is WirePacket.DeleteMessage -> {
        chatRepository.markMessageDeletedForEveryone(packet.id, peerAddress)
      }
      is WirePacket.Reaction -> {
        chatRepository.updateMessageReaction(packet.id, packet.emoji)
      }
    }
  }

  suspend fun sendMessage(
    peerAddress: String,
    peerName: String,
    text: String,
    imageBase64: String? = null,
    replyToId: String? = null,
    replyToSender: String? = null,
    replyToText: String? = null,
    messageType: String = if (imageBase64 != null) "IMAGE" else "TEXT",
    fileName: String? = null,
    fileMimeType: String? = null,
    fileSizeBytes: Long = 0L,
    mediaBase64: String? = null,
    audioDurationMs: Long = 0L,
  ): Boolean {
    val cleanText = text.trim()
    if (cleanText.isEmpty() && imageBase64 == null && mediaBase64 == null) return false

    val messageId = UUID.randomUUID().toString()
    val now = System.currentTimeMillis()
    chatRepository.saveOutgoingMessage(
      messageId = messageId,
      peerAddress = peerAddress,
      peerName = peerName,
      text = cleanText,
      imageBase64 = imageBase64,
      status = MessageStatus.SENDING,
      replyToId = replyToId,
      replyToSender = replyToSender,
      replyToText = replyToText,
      messageType = messageType,
      fileName = fileName,
      fileMimeType = fileMimeType,
      fileSizeBytes = fileSizeBytes,
      mediaBase64 = mediaBase64,
      audioDurationMs = audioDurationMs,
    )

    val sent =
      sendPacketInternal(
        WirePacket.Message(
          id = messageId,
          text = cleanText,
          imageBase64 = imageBase64,
          timestamp = now,
          replyToId = replyToId,
          replyToSender = replyToSender,
          replyToText = replyToText,
          messageType = messageType,
          fileName = fileName,
          fileMimeType = fileMimeType,
          fileSizeBytes = fileSizeBytes,
          mediaBase64 = mediaBase64,
          audioDurationMs = audioDurationMs,
        )
      )

    chatRepository.updateMessageStatus(
      messageId = messageId,
      status = if (sent) MessageStatus.SENT else MessageStatus.FAILED,
    )
    return sent
  }

  suspend fun retryMessage(messageId: String): Boolean {
    val msg = chatRepository.getMessageById(messageId) ?: return false
    chatRepository.updateMessageStatus(messageId, MessageStatus.SENDING)
    val sent =
      sendPacketInternal(
        WirePacket.Message(
          id = msg.messageId,
          text = msg.text,
          imageBase64 = msg.imageBase64,
          timestamp = msg.timestamp,
          replyToId = msg.replyToId,
          replyToSender = msg.replyToSender,
          replyToText = msg.replyToText,
          messageType = msg.messageType,
          fileName = msg.fileName,
          fileMimeType = msg.fileMimeType,
          fileSizeBytes = msg.fileSizeBytes,
          mediaBase64 = msg.mediaBase64,
          audioDurationMs = msg.audioDurationMs,
        )
      )
    chatRepository.updateMessageStatus(
      messageId = messageId,
      status = if (sent) MessageStatus.SENT else MessageStatus.FAILED,
    )
    return sent
  }

  suspend fun deleteMessageForEveryone(messageId: String, peerAddress: String) {
    chatRepository.markMessageDeletedForEveryone(messageId, peerAddress)
    sendPacketInternal(WirePacket.DeleteMessage(id = messageId))
  }

  suspend fun sendReaction(messageId: String, emoji: String?) {
    chatRepository.updateMessageReaction(messageId, emoji)
    sendPacketInternal(WirePacket.Reaction(id = messageId, emoji = emoji.orEmpty()))
  }

  fun sendTyping(isTyping: Boolean) {
    if (_state.value.connectionState !is ConnectionState.Connected) return
    scope.launch { sendPacketInternal(WirePacket.Typing(isTyping = isTyping)) }
  }

  private suspend fun sendPacketInternal(packet: WirePacket): Boolean =
    withContext(Dispatchers.IO) {
      val socket = activeSocket ?: return@withContext false
      if (!socket.isConnected) return@withContext false
      try {
        synchronized(writeLock) { WireCodec.writePacket(socket.outputStream, packet) }
        true
      } catch (_: IOException) {
        false
      }
    }

  fun disconnect(notifySystem: Boolean = true) {
    readJob?.cancel()
    readJob = null
    val prev = _state.value.connectionState
    closeQuietly(activeSocket)
    activeSocket = null
    _state.update {
      it.copy(connectionState = ConnectionState.Disconnected, peerTyping = false)
    }
    if (notifySystem && prev is ConnectionState.Connected) {
      scope.launch { chatRepository.saveSystemEvent(prev.address, prev.name, "تم إنهاء الاتصال") }
    }
  }

  fun clearError() {
    _state.update { it.copy(errorMessage = null) }
  }

  fun release() {
    if (receiverRegistered) {
      try {
        context.unregisterReceiver(receiver)
      } catch (_: IllegalArgumentException) {}
      receiverRegistered = false
    }
    stopScan()
    stopListening()
    disconnect(notifySystem = false)
    scope.cancel()
  }

  private fun closeQuietly(socket: BluetoothSocket?) {
    try {
      socket?.close()
    } catch (_: IOException) {}
  }

  private fun closeQuietly(server: BluetoothServerSocket?) {
    try {
      server?.close()
    } catch (_: IOException) {}
  }
}
