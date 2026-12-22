package com.voicechanger.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.*
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : android.app.Activity() {
    private lateinit var engine: AudioEngine
    private lateinit var status: TextView
    private lateinit var pitch: SeekBar
    private lateinit var gain: SeekBar
    private lateinit var echo: SeekBar
    private lateinit var preset: Spinner

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        engine = AudioEngine(this)
        buildUi()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 10)
        }
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 40, 32, 24)
            setBackgroundColor(0xFFF5F4FA.toInt())
        }
        fun label(s: String, size: Float = 16f) = TextView(this).apply {
            text = s; textSize = size; setTextColor(0xFF202033.toInt())
            setPadding(0, 12, 0, 8)
        }
        root.addView(label("VOICE CHANGER", 24f))
        root.addView(label("Mikrofon sesini efektlerle işle ve kaydet."))
        status = label("Hazır")
        root.addView(status)

        preset = Spinner(this)
        val names = listOf("Normal", "Kalın ses", "İnce ses", "Robot", "Yankılı")
        preset.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, names)
        preset.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                when (position) {
                    0 -> { pitch.progress = 50; gain.progress = 50; echo.progress = 0 }
                    1 -> pitch.progress = 30
                    2 -> pitch.progress = 70
                    3 -> { pitch.progress = 65; echo.progress = 15 }
                    4 -> echo.progress = 65
                }
                applySettings()
            }
        }
        root.addView(label("Hazır ses profili"))
        root.addView(preset)

        pitch = seek("Ses kalınlığı / inceliği", root, 0, 100, 50)
        gain = seek("Ses seviyesi", root, 0, 100, 70)
        echo = seek("Yankı", root, 0, 100, 0)

        val start = Button(this).apply { text = "Canlı dinlemeyi başlat" }
        start.setOnClickListener {
            if (!hasMic()) return@setOnClickListener
            try {
                engine.start()
                applySettings()
                status.text = "Mikrofon açık — kulaklık kullanman önerilir."
                start.text = "Canlı dinlemeyi durdur"
                start.setOnClickListener {
                    engine.stop()
                    status.text = "Dinleme durduruldu"
                    start.text = "Canlı dinlemeyi başlat"
                    start.setOnClickListener { if (hasMic()) { engine.start(); applySettings(); status.text = "Mikrofon açık"; start.text = "Canlı dinlemeyi durdur"; start.setOnClickListener { engine.stop(); status.text = "Durduruldu"; start.text = "Canlı dinlemeyi başlat" } } }
                }
            } catch (e: Exception) { status.text = "Ses başlatılamadı: ${e.message}" }
        }
        root.addView(start)

        val record = Button(this).apply { text = "İşlenmiş sesi kaydet" }
        record.setOnClickListener {
            if (!hasMic()) return@setOnClickListener
            if (engine.isRecording()) {
                val path = engine.stopRecording()
                status.text = "Kayıt kaydedildi: $path"
                record.text = "İşlenmiş sesi kaydet"
            } else {
                try {
                    engine.startRecording()
                    record.text = "Kaydı bitir ve kaydet"
                    status.text = "Kayıt yapılıyor…"
                } catch (e: Exception) { status.text = "Kayıt başlatılamadı: ${e.message}" }
            }
        }
        root.addView(record)
        val note = label("Not: Bu sürüm uygulama içi mikrofon dinleme ve kayıt içindir. GSM/WhatsApp/Telegram görüşmelerinin karşı tarafa giden sesini değiştiremez; Android bunu üçüncü taraf uygulamalara genel olarak açmaz. Canlı dinleme için kulaklık kullan.", 13f)
        root.addView(note)
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun seek(title: String, root: LinearLayout, min: Int, max: Int, initial: Int): SeekBar {
        root.addView(TextView(this).apply { text = title; textSize = 15f; setTextColor(0xFF202033.toInt()); setPadding(0, 14, 0, 2) })
        val bar = SeekBar(this).apply { this.max = max; progress = initial }
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) = applySettings()
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        root.addView(bar)
        return bar
    }

    private fun applySettings() {
        if (!::pitch.isInitialized) return
        engine.update(pitch.progress / 50f, gain.progress / 50f, echo.progress / 100f)
    }
    private fun hasMic(): Boolean {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) return true
        ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 10)
        return false
    }
    override fun onDestroy() { engine.stop(); super.onDestroy() }
}
