package com.a4vpn.app.data
import android.content.Context
import com.a4vpn.app.Constants
import com.a4vpn.app.model.Server
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
class ServerRepository(private val context:Context) {
    private val prefs=context.getSharedPreferences(Constants.PREFS,Context.MODE_PRIVATE)
    suspend fun load(refresh:Boolean=false):List<Server> = withContext(Dispatchers.IO) {
        val text=if(refresh) runCatching { URL(Constants.SERVER_JSON_URL).openConnection().let { c -> (c as HttpURLConnection).apply{connectTimeout=10000;readTimeout=10000}.inputStream.bufferedReader().use{it.readText()} } }.getOrNull() else null
        val json=text ?: prefs.getString(Constants.SERVER_CACHE,null) ?: FALLBACK
        if(text!=null) prefs.edit().putString(Constants.SERVER_CACHE,text).apply()
        val array=JSONArray(json); buildList { for(i in 0 until array.length()) add(Server.fromJson(array.getJSONObject(i))) }
    }
    companion object { const val FALLBACK="""[{"id":"demo-vless","name":"A4 စမ်းသပ် VLESS","category":"ဆာဗာအားလုံး","plan":"အခမဲ့","protocol":"VLESS","outbound":{"type":"vless","server":"example.com","server_port":443,"uuid":"00000000-0000-0000-0000-000000000000","tls":{"enabled":true,"server_name":"example.com"}}},{"id":"demo-trojan","name":"A4 စမ်းသပ် Trojan","category":"ဆာဗာအားလုံး","plan":"အခမဲ့","protocol":"Trojan","outbound":{"type":"trojan","server":"example.com","server_port":443,"password":"change-me","tls":{"enabled":true,"server_name":"example.com"}}}]""" }
}
