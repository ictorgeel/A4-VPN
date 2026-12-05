package com.a4vpn.app.vpn
import android.content.Context
import android.net.VpnService
import android.os.ParcelFileDescriptor
import com.a4vpn.app.A4Application
import com.a4vpn.app.Constants
import io.nekohasekai.libbox.*
import org.json.JSONObject
class SingBoxManager(private val context:Context, private val vpn:VpnService) : CommandServerHandler {
    private var pfd:ParcelFileDescriptor?=null; private var server:CommandServer?=null
    fun start(outbound:JSONObject){
        (context.applicationContext as A4Application).setupLibbox()
        val platform=PlatformBridge(vpn){fd->pfd=fd}
        val config = buildConfig(outbound)
        Libbox.checkConfig(config)
        LogStore.add("sing-box ဖွဲ့စည်းပုံ စစ်ဆေးပြီးပါပြီ")
        server=CommandServer(this,platform).also{it.start(); it.startOrReloadService(config,OverrideOptions())}
        LogStore.add("sing-box အင်ဂျင် စတင်ပါပြီ")
    }
    private fun buildConfig(outbound:JSONObject)=JSONObject().apply{
        if (!outbound.has("tag")) outbound.put("tag","proxy")
        put("log",JSONObject().put("level","info"))
        put("dns",JSONObject().put("servers",org.json.JSONArray()
            .put(JSONObject().put("type","udp").put("server","1.1.1.1"))
            .put(JSONObject().put("type","udp").put("server","8.8.8.8"))))
        put("inbounds",org.json.JSONArray().put(JSONObject().put("type","tun").put("interface_name","a4-tun").put("address",org.json.JSONArray().put("172.19.0.1/30")).put("mtu",Constants.DEFAULT_MTU).put("auto_route",true).put("strict_route",true)))
        put("outbounds",org.json.JSONArray().put(outbound).put(JSONObject().put("type","direct").put("tag","direct")))
        put("route",JSONObject().put("auto_detect_interface",true).put("final",outbound.optString("tag","proxy")))
    }.toString()
    fun stop(){runCatching{server?.closeService();server?.close();pfd?.close()};server=null;pfd=null;LogStore.add("sing-box အင်ဂျင် ရပ်တန့်ပါပြီ")}
    override fun serviceStop(){stop()}; override fun serviceReload(){}; override fun setSystemProxyEnabled(isEnabled:Boolean){}; override fun triggerNativeCrash(){}; override fun writeDebugMessage(message:String){LogStore.add(message)}; override fun connectSSHAgent()=-1; override fun getSystemProxyStatus():SystemProxyStatus?=SystemProxyStatus()
}
private class PlatformBridge(private val vpn:VpnService,private val saved:(ParcelFileDescriptor)->Unit):PlatformInterface {
    override fun openTun(o:TunOptions):Int { val b=vpn.Builder().setSession("A4").setMtu(Constants.DEFAULT_MTU).addAddress("172.19.0.1",30).addRoute("0.0.0.0",0).addDnsServer("1.1.1.1").addDnsServer("8.8.8.8"); runCatching{b.addDisallowedApplication(vpn.packageName)}; val p=b.establish()?:error("TUN ဖန်တီး၍ မရပါ");saved(p);return p.fd }
    override fun autoDetectInterfaceControl(fd:Int){vpn.protect(fd)}; override fun usePlatformAutoDetectInterfaceControl()=true; override fun includeAllNetworks()=false; override fun underNetworkExtension()=false; override fun usePlatformBridge()=false; override fun usePlatformShell()=false; override fun registerMyInterface(name:String){}; override fun clearDNSCache(){}; override fun tailscaleHostname()="A4"; override fun readWIFIState()=null; override fun lookupSFTPServer()=""; override fun readSystemSSHHostKey()=""; override fun checkPlatformShell()=error("မပံ့ပိုးပါ"); override fun localDNSTransport()=null; override fun startDefaultInterfaceMonitor(l:InterfaceUpdateListener){}; override fun closeDefaultInterfaceMonitor(l:InterfaceUpdateListener){}; override fun startNeighborMonitor(l:NeighborUpdateListener?){}; override fun closeNeighborMonitor(l:NeighborUpdateListener?){}; override fun getInterfaces():NetworkInterfaceIterator=error("မပံ့ပိုးပါ"); override fun findConnectionOwner(a:Int,b:String,c:Int,d:String,e:Int)=ConnectionOwner(); override fun createBridge(o:BridgeOptions?)=error("မပံ့ပိုးပါ"); override fun lookupUser(u:String?)=PlatformUser(); override fun openShellSession(u:PlatformUser?,c:String?,e:StringIterator?,t:String?,r:Int,col:Int)=error("မပံ့ပိုးပါ"); override fun sendNotification(n:Notification){}; override fun cancelNotification(i:String,t:Int){}
}
