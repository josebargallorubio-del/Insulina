package com.jose.miglucosa

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

const val BASE_URL = "https://mi-glucosa-jose.netlify.app"

object Prefs {
    private fun p(ctx: Context) = ctx.getSharedPreferences("miglucosa", Context.MODE_PRIVATE)
    fun pin(ctx: Context): String = p(ctx).getString("pin", "") ?: ""
    fun setPin(ctx: Context, v: String) = p(ctx).edit().putString("pin", v).apply()
    fun last(ctx: Context): JSONObject? = p(ctx).getString("last", null)?.let { runCatching { JSONObject(it) }.getOrNull() }
    fun setLast(ctx: Context, j: JSONObject) = p(ctx).edit().putString("last", j.toString()).apply()
}

object Api {
    /** Returns the widget summary, or throws with a short Spanish message. */
    fun widget(ctx: Context): JSONObject {
        val c = URL("$BASE_URL/api/widget").openConnection() as HttpURLConnection
        c.connectTimeout = 10000
        c.readTimeout = 15000
        c.setRequestProperty("x-pin", Prefs.pin(ctx))
        try {
            val code = c.responseCode
            if (code == 401) throw IllegalStateException("PIN incorrecto")
            if (code != 200) throw IllegalStateException("Error $code")
            val body = c.inputStream.bufferedReader().use { it.readText() }
            return JSONObject(body)
        } finally {
            c.disconnect()
        }
    }
}
