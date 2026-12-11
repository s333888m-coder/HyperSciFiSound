package com.hyperscifi.sound

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class MainActivity : AppCompatActivity() {

    private lateinit var logView: TextView
    private var pendingEventForPicker: SoundEvent? = null

    private val soundNameViews = mutableMapOf<SoundEvent, TextView>()
    private val volumeLabelViews = mutableMapOf<SoundEvent, TextView>()
    private val volumeSliders = mutableMapOf<SoundEvent, SeekBar>()

    private val audioPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val event = pendingEventForPicker ?: return@registerForActivityResult
        if (uri == null) return@registerForActivityResult

        val fileName = resolveFileName(uri)
        val saved = SoundManager.setCustomSound(this, event, uri, fileName)
        if (saved) {
            soundNameViews[event]?.text = "साउंड: $fileName"
            Toast.makeText(this, "कस्टम साउंड सेट हो गया: $fileName", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "साउंड फाइल लोड नहीं हो सकी", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SoundManager.init(this)

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0B0F17"))
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(28))
        }

        ViewCompat.setOnApplyWindowInsetsListener(scroll) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        val title = TextView(this).apply {
            text = "HYPER SCI-FI SOUND"
            textSize = 24f
            setTextColor(Color.parseColor("#38BDF8"))
            setPadding(0, 0, 0, dp(4))
        }
        root.addView(title)

        val sub = TextView(this).apply {
            text = "हर एक्शन के लिए अपना कस्टम साउंड और अलग वॉल्यूम सेट करें"
            textSize = 13f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 0, 0, dp(16))
        }
        root.addView(sub)

        root.addView(makeActionButton("1. Accessibility Service चालू करें") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })

        root.addView(makeActionButton("2. Notification Access चालू करें") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })

        val labelMap = mapOf(
            SoundEvent.BACK to "Back / Swipe Back",
            SoundEvent.RECENTS to "Recent Apps",
            SoundEvent.CONTROL_CENTER to "Control Center (Right Swipe)",
            SoundEvent.NOTIF_SHADE to "Notification Shade (Left Swipe)",
            SoundEvent.APP_DRAWER to "App Drawer Open",
            SoundEvent.SCROLL to "Settings / List Scroll",
            SoundEvent.NOTIF_POPUP to "Notification Pop-up"
        )

        SoundEvent.entries.forEach { event ->
            val card = buildSoundCard(event, labelMap[event] ?: event.name)
            root.addView(card)
        }

        val logHeader = TextView(this).apply {
            text = "HyperOS Live Event Inspector (Debug)"
            textSize = 15f
            setTextColor(Color.parseColor("#38BDF8"))
            setPadding(0, dp(16), 0, dp(6))
        }
        root.addView(logHeader)

        logView = TextView(this).apply {
            text = "इवेंट देखने के लिए ऊपर सर्विस ऑन करें..."
            textSize = 11f
            setTextColor(Color.parseColor("#CBD5E1"))
            setBackgroundColor(Color.parseColor("#111827"))
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        root.addView(logView)

        root.addView(makeActionButton("Logs रिफ्रेश करें") {
            refreshLogs()
        })

        scroll.addView(root)
        setContentView(scroll)
    }

    private fun buildSoundCard(event: SoundEvent, titleText: String): LinearLayout {
        val cardBg = GradientDrawable().apply {
            setColor(Color.parseColor("#131C2E"))
            cornerRadius = dp(14).toFloat()
            setStroke(dp(1), Color.parseColor("#1E293B"))
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
            }
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val toggle = SwitchCompat(this).apply {
            text = titleText
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = SoundManager.isEnabled(this@MainActivity, event)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnCheckedChangeListener { _, checked ->
                SoundManager.setEnabled(this@MainActivity, event, checked)
            }
        }
        topRow.addView(toggle)
        card.addView(topRow)

        val currentFileText = TextView(this).apply {
            text = "साउंड: ${SoundManager.getCustomSoundLabel(this@MainActivity, event)}"
            textSize = 12f
            setTextColor(Color.parseColor("#38BDF8"))
            setPadding(0, dp(4), 0, dp(8))
        }
        soundNameViews[event] = currentFileText
        card.addView(currentFileText)

        val savedVol = SoundManager.getVolumePercent(this, event)
        val volLabel = TextView(this).apply {
            text = "वॉल्यूम: $savedVol%"
            textSize = 12f
            setTextColor(Color.parseColor("#CBD5E1"))
        }
        volumeLabelViews[event] = volLabel
        card.addView(volLabel)

        val seekBar = SeekBar(this).apply {
            max = 100
            progress = savedVol
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    volLabel.text = "वॉल्यूम: $progress%"
                    if (fromUser) {
                        SoundManager.setVolumePercent(this@MainActivity, event, progress)
                    }
                }

                override fun onStartTrackingTouch(sb: SeekBar?) {}

                override fun onStopTrackingTouch(sb: SeekBar?) {
                    SoundManager.play(this@MainActivity, event, forcePlay = true)
                }
            })
        }
        volumeSliders[event] = seekBar
        card.addView(seekBar)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
        }

        val testBtn = Button(this).apply {
            text = "Test"
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                SoundManager.play(this@MainActivity, event, forcePlay = true)
            }
        }

        val pickBtn = Button(this).apply {
            text = "फ़ाइल चुनें"
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f).apply {
                marginStart = dp(6)
                marginEnd = dp(6)
            }
            setOnClickListener {
                pendingEventForPicker = event
                audioPickerLauncher.launch(arrayOf("audio/*"))
            }
        }

        val resetBtn = Button(this).apply {
            text = "Reset"
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                SoundManager.resetCustomSound(this@MainActivity, event)
                soundNameViews[event]?.text = "साउंड: ${SoundManager.getCustomSoundLabel(this@MainActivity, event)}"
                val defaultVol = SoundManager.getVolumePercent(this@MainActivity, event)
                volumeSliders[event]?.progress = defaultVol
                volumeLabelViews[event]?.text = "वॉल्यूम: $defaultVol%"
                Toast.makeText(this@MainActivity, "डिफ़ॉल्ट साउंड वापस सेट हो गया", Toast.LENGTH_SHORT).show()
            }
        }

        btnRow.addView(testBtn)
        btnRow.addView(pickBtn)
        btnRow.addView(resetBtn)
        card.addView(btnRow)

        return card
    }

    private fun resolveFileName(uri: Uri): String {
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIdx >= 0 && cursor.moveToFirst()) {
                return cursor.getString(nameIdx) ?: "custom_sound.wav"
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "custom_sound.wav"
    }

    override fun onResume() {
        super.onResume()
        refreshLogs()
    }

    private fun refreshLogs() {
        val logs = FuturisticAccessibilityService.getLogsSnapshot()
        logView.text = if (logs.isEmpty()) {
            "अभी कोई इवेंट रिकॉर्ड नहीं हुआ है।"
        } else {
            logs.reversed().joinToString("\n")
        }
    }

    private fun makeActionButton(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }
}
