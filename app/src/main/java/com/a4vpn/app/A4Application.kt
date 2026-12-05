package com.a4vpn.app
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.a4vpn.app.vpn.LogStore
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.SetupOptions
import java.io.File
class A4Application : Application() {
    @Volatile private var libboxReady = false

    override fun onCreate() { super.onCreate(); LogStore.init(this); if (Build.VERSION.SDK_INT >= 26) getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(Constants.NOTIFICATION_CHANNEL,"A4 VPN",NotificationManager.IMPORTANCE_LOW)) }

    @Synchronized
    fun setupLibbox() {
        if (libboxReady) return
        val workingDir = File(filesDir, "sing-box-working").apply { mkdirs() }
        val tempDir = File(cacheDir, "sing-box-temp").apply { mkdirs() }
        check(workingDir.isDirectory && workingDir.canWrite()) { "sing-box working directory is not writable" }
        check(tempDir.isDirectory && tempDir.canWrite()) { "sing-box temp directory is not writable" }
        Libbox.setup(SetupOptions().also {
            it.basePath = filesDir.path
            it.workingPath = workingDir.path
            it.tempPath = tempDir.path
            it.fixAndroidStack = true
            it.logMaxLines = 3000
            it.debug = BuildConfig.DEBUG
            it.appVersion = BuildConfig.VERSION_CODE.toString()
            it.appMarketingVersion = BuildConfig.VERSION_NAME
        })
        libboxReady = true
        LogStore.add("libbox သိမ်းဆည်းရာလမ်းကြောင်း သတ်မှတ်ပြီးပါပြီ")
    }
}
