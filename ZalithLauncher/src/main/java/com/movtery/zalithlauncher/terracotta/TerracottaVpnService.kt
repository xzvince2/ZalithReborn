package com.movtery.zalithlauncher.terracotta

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import android.widget.Toast
import com.movtery.zalithlauncher.R
import net.burningtnt.terracotta.TerracottaAndroidAPI

@SuppressLint("VpnServicePolicy")
class TerracottaVpnService : VpnService() {
    private var tunnel: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        val request = runCatching { TerracottaAndroidAPI.getPendingVpnServiceRequest() }.getOrNull()
        try {
            showNotification()
            if (request == null) {
                stopSelf()
                return START_NOT_STICKY
            }
            val builder = Builder().setSession("Terracotta Connection")
            builder.addDisallowedApplication(packageName)
            tunnel?.close()
            tunnel = request.startVpnService(builder)
        } catch (e: Exception) {
            Log.w("TerracottaVpnService", "Cannot establish the VPN connection", e)
            Toast.makeText(this, R.string.terracotta_vpn_failed, Toast.LENGTH_SHORT).show()
            runCatching { request?.reject() }
            Terracotta.setWaiting()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun showNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.terracotta_title), NotificationManager.IMPORTANCE_LOW)
        )
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.terracotta_title))
            .setContentText(getString(R.string.terracotta_notification))
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else startForeground(NOTIFICATION_ID, notification)
    }

    private fun close() {
        runCatching { tunnel?.close() }
        tunnel = null
    }

    override fun onRevoke() {
        Terracotta.setWaiting()
        close()
        stopSelf()
    }

    override fun onDestroy() {
        close()
        super.onDestroy()
    }

    private companion object {
        const val CHANNEL = "terracotta_vpn"
        const val NOTIFICATION_ID = 7421
    }
}
