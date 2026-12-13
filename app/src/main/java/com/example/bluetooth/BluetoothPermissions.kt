package com.example.bluetooth

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

data class PermissionStatusSummary(
  val canScan: Boolean,
  val canConnect: Boolean,
  val canAdvertise: Boolean,
) {
  val allGranted: Boolean
    get() = canScan && canConnect && canAdvertise
}

object BluetoothPermissions {
  fun requiredPermissions(): Array<String> {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      arrayOf(
        Manifest.permission.BLUETOOTH_SCAN,
        Manifest.permission.BLUETOOTH_CONNECT,
        Manifest.permission.BLUETOOTH_ADVERTISE,
      )
    } else {
      arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    }
  }

  fun hasPermission(context: Context, permission: String): Boolean {
    return ContextCompat.checkSelfPermission(context, permission) ==
      PackageManager.PERMISSION_GRANTED
  }

  fun getStatusSummary(context: Context): PermissionStatusSummary {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      PermissionStatusSummary(
        canScan = hasPermission(context, Manifest.permission.BLUETOOTH_SCAN),
        canConnect = hasPermission(context, Manifest.permission.BLUETOOTH_CONNECT),
        canAdvertise = hasPermission(context, Manifest.permission.BLUETOOTH_ADVERTISE),
      )
    } else {
      val hasLocation =
        hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ||
          hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
      PermissionStatusSummary(
        canScan = hasLocation,
        canConnect = true,
        canAdvertise = true,
      )
    }
  }
}
