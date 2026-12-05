package com.a4vpn.app.vpn
import android.app.*; import android.content.*; import android.net.VpnService; import android.os.*; import androidx.core.app.NotificationCompat; import com.a4vpn.app.*; import com.a4vpn.app.model.Server; import kotlinx.coroutines.*
class A4VpnService:VpnService(){ private var manager:SingBoxManager?=null; override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int { startForeground(7,NotificationCompat.Builder(this,Constants.NOTIFICATION_CHANNEL).setContentTitle("A4").setContentText("ချိတ်ဆက်နေပါသည်...").setSmallIcon(android.R.drawable.stat_sys_warning).setOngoing(true).build()); val s=ServerJsonHolder.server ?: return START_NOT_STICKY; CoroutineScope(Dispatchers.IO).launch{runCatching{manager=SingBoxManager(this@A4VpnService,this@A4VpnService);manager!!.start(s.outbound);LogStore.add("ချိတ်ဆက်ပြီးပါပြီ")}.onFailure{LogStore.add("အမှား: ${it.message}");stopSelf()}}; return START_NOT_STICKY }
 override fun onDestroy(){manager?.stop();ServerJsonHolder.server=null;super.onDestroy()}; override fun onRevoke(){stopSelf();super.onRevoke()}
 object ServerJsonHolder{var server:Server?=null}
}
