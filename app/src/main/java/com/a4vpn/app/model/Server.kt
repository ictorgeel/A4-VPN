package com.a4vpn.app.model
import org.json.JSONObject
data class Server(val id:String,val name:String,val category:String,val plan:String,val protocol:String,val outbound:JSONObject) {
    companion object { fun fromJson(o:JSONObject)=Server(o.getString("id"),o.getString("name"),o.optString("category","ဆာဗာအားလုံး"),o.optString("plan","အခမဲ့"),o.getString("protocol"),o.getJSONObject("outbound")) }
}
