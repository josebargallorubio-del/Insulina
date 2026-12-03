package com.jose.miglucosa

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.concurrent.thread

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (20 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 3, pad, pad)
            setBackgroundColor(Color.parseColor("#0E1116"))
        }
        fun label(t: String, size: Float = 16f, bold: Boolean = false) = TextView(this).apply {
            text = t; textSize = size; setTextColor(Color.parseColor(if (bold) "#EEF1F5" else "#8B93A1"))
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, pad / 3, 0, pad / 3)
        }
        root.addView(label("Mi Glucosa", 26f, true))
        root.addView(label("Pon el PIN de tu app para que el widget pueda leer tus datos. Luego añade el widget: mantén pulsada la pantalla de inicio → Widgets → Mi Glucosa."))
        val pin = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = "PIN"; setText(Prefs.pin(this@MainActivity))
            setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
        }
        root.addView(pin)
        val status = label("")
        val save = Button(this).apply { text = "Guardar y probar" }
        save.setOnClickListener {
            Prefs.setPin(this, pin.text.toString().trim())
            status.text = "Comprobando…"
            thread {
                val msg = try {
                    val j = Api.widget(this)
                    Prefs.setLast(this, j)
                    GlucoseWidget.render(this, j, null)
                    GlucoseWidget.schedule(this)
                    "Correcto ✓ Glucosa: ${if (j.isNull("v")) "—" else j.getInt("v")}"
                } catch (e: Exception) { "No funciona: ${e.message}" }
                runOnUiThread { status.text = msg }
            }
        }
        root.addView(save)
        root.addView(status)
        val open = Button(this).apply { text = "Abrir Mi Glucosa" }
        open.setOnClickListener { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BASE_URL))) }
        root.addView(open)
        root.gravity = Gravity.TOP
        setContentView(root)
    }
}
