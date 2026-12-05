package com.a4vpn.app
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.a4vpn.app.vpn.LogStore
class A4Application : Application() {
    override fun onCreate() { super.onCreate(); LogStore.init(this); if (Build.VERSION.SDK_INT >= 26) getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(Constants.NOTIFICATION_CHANNEL,"A4 VPN",NotificationManager.IMPORTANCE_LOW)) }
}
