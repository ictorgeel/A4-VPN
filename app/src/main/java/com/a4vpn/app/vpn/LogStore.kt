package com.a4vpn.app.vpn
import android.content.Context
import com.a4vpn.app.Constants
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
object LogStore { private lateinit var context:Context; private val _lines=MutableStateFlow<List<String>>(emptyList()); val lines=_lines.asStateFlow(); fun init(c:Context){context=c; _lines.value=c.getSharedPreferences(Constants.PREFS,0).getStringSet(Constants.LOGS,emptySet())?.toList().orEmpty()} fun add(message:String){ val line="${System.currentTimeMillis()} $message"; _lines.value=(_lines.value+line).takeLast(300); context.getSharedPreferences(Constants.PREFS,0).edit().putStringSet(Constants.LOGS,_lines.value.toSet()).apply() } fun clear(){_lines.value=emptyList()} }
