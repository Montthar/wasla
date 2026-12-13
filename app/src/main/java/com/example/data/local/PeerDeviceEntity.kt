package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "peer_devices")
data class PeerDeviceEntity(
  @PrimaryKey val address: String,
  val hardwareName: String,
  val customAlias: String? = null,
  val lastMessagePreview: String = "",
  val lastMessageTimestamp: Long = System.currentTimeMillis(),
  val unreadCount: Int = 0,
  val avatarColorIndex: Int = kotlin.math.abs(address.hashCode()) % 6,
) {
  val displayName: String
    get() = customAlias?.takeIf { it.isNotBlank() } ?: hardwareName.ifBlank { address }
}
