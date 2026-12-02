package com.example.bttyper

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.*
import kotlinx.coroutines.*

@SuppressLint("MissingPermission", "SetTextI18n")
class MainActivity : Activity() {
    private val scope = MainScope()
    private var job: Job? = null
    private var kb: HidKeyboard? = null
    private var typist: Typist? = null
    private var devices: List<BluetoothDevice> = emptyList()
    private val prefs by lazy { getSharedPreferences("bttyper", MODE_PRIVATE) }

    private lateinit var status: TextView
    private lateinit var spinner: Spinner
    private lateinit var input: EditText
    private lateinit var progress: ProgressBar
    private lateinit var progressText: TextView
    private var wpm = 60

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun btn(label: String, color: Int) = Button(this).apply {
        text = label; setTextColor(Color.WHITE); isAllCaps = false; textSize = 16f
        background = GradientDrawable().apply { setColor(color); cornerRadius = dp(12).toFloat() }
        layoutParams = LinearLayout.LayoutParams(0, dp(52), 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) }
    }

    private fun card(vararg views: android.view.View) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(16).toFloat() }
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(0, dp(6), 0, dp(6)) }
        views.forEach { addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }
    }

    private fun label(t: String) = TextView(this).apply {
        text = t; textSize = 14f; setTextColor(Color.parseColor("#555555")); setTypeface(null, Typeface.BOLD)
    }

    private fun row(vararg v: android.view.View) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        v.forEach { addView(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        wpm = prefs.getInt("wpm", 60)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(14), dp(14), dp(14))
            setBackgroundColor(Color.parseColor("#F0F2F5"))
        }
        val title = TextView(this).apply { text = "BT Typer"; textSize = 26f; setTypeface(null, Typeface.BOLD) }
        status = TextView(this).apply { text = "Starting..."; setTextColor(Color.parseColor("#1565C0")) }

        // 1. Connection
        spinner = Spinner(this)
        val connectBtn = btn("Connect", Color.parseColor("#1565C0"))
        val connRow = row(spinner.apply { layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 2f) }, connectBtn)
        connRow.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)

        // 2. Text
        input = EditText(this).apply {
            hint = "Paste your text here"; minLines = 6; maxLines = 10; gravity = Gravity.TOP
            setText(prefs.getString("text", ""))
        }
        val pasteBtn = btn("Paste", Color.parseColor("#2E7D32"))
        val clearBtn = btn("Clear", Color.parseColor("#757575"))

        // 3. Speed + options
        val wpmLabel = TextView(this).apply { textSize = 22f; setTypeface(null, Typeface.BOLD); text = "$wpm WPM" }
        val seek = SeekBar(this).apply {
            max = 290; progress = wpm - 10
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                    wpm = p + 10; wpmLabel.text = "$wpm WPM"; typist?.wpm = wpm
                    prefs.edit().putInt("wpm", wpm).apply()
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        val typoSwitch = Switch(this).apply {
            text = "Random typos (every 30–40 words)"; isChecked = prefs.getBoolean("typos", true)
            setOnCheckedChangeListener { _, c -> typist?.typos = c; prefs.edit().putBoolean("typos", c).apply() }
        }
        val specialSwitch = Switch(this).apply {
            text = "Pause on special characters"; isChecked = prefs.getBoolean("special", true)
            setOnCheckedChangeListener { _, c -> typist?.specialDelay = c; prefs.edit().putBoolean("special", c).apply() }
        }
        val delayBox = EditText(this).apply {
            hint = "Start delay (seconds)"; setText(prefs.getString("delay", "5"))
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }

        // 4. Run
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        progressText = TextView(this).apply { text = "" ; gravity = Gravity.CENTER }
        val startBtn = btn("▶  Start typing", Color.parseColor("#2E7D32"))
        val stopBtn = btn("■  Stop", Color.parseColor("#C62828"))

        root.addView(title)
        root.addView(status)
        root.addView(card(label("1. PC"), connRow))
        root.addView(card(label("2. Text"), input, row(pasteBtn, clearBtn).apply {
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT) }))
        root.addView(card(label("3. Speed"), wpmLabel, seek, typoSwitch, specialSwitch, delayBox))
        root.addView(card(progress, progressText, row(startBtn, stopBtn).apply {
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT) }))
        setContentView(ScrollView(this).apply { addView(root) })

        connectBtn.setOnClickListener { connectSelected() }
        pasteBtn.setOnClickListener {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val t = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
            if (t.isNotEmpty()) input.setText(t) else toast("Clipboard is empty")
        }
        clearBtn.setOnClickListener { input.setText("") }
        startBtn.setOnClickListener {
            prefs.edit().putString("text", input.text.toString()).putString("delay", delayBox.text.toString()).apply()
            startTyping(input.text.toString(), delayBox.text.toString().toIntOrNull() ?: 5)
        }
        stopBtn.setOnClickListener { stopTyping() }

        if (Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 1) else init()
    }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        if (res.firstOrNull() == PackageManager.PERMISSION_GRANTED) init()
        else status.text = "Bluetooth permission is required"
    }

    private fun connectSelected() {
        val d = devices.getOrNull(spinner.selectedItemPosition) ?: return
        prefs.edit().putString("device", d.address).apply()
        kb?.connect(d)
    }

    private fun init() {
        val adapter = (getSystemService(BLUETOOTH_SERVICE) as BluetoothManager).adapter
        devices = adapter.bondedDevices.toList()
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, devices.map { it.name ?: it.address })
        val last = devices.indexOfFirst { it.address == prefs.getString("device", null) }
        if (last >= 0) spinner.setSelection(last)

        val k = HidKeyboard(this) { msg -> runOnUiThread { status.text = msg } }
        k.onReady = { if (last >= 0) runOnUiThread { connectSelected() } }   // auto-connect to last PC
        kb = k
        typist = Typist(k).also {
            it.wpm = wpm
            it.typos = prefs.getBoolean("typos", true)
            it.specialDelay = prefs.getBoolean("special", true)
        }
        k.start()
    }

    private fun startTyping(text: String, startDelaySec: Int) {
        val k = kb ?: return
        val t = typist ?: return
        if (text.isBlank()) { toast("Paste some text first"); return }
        if (!k.connected) { status.text = "Not connected. Tap Connect first."; return }
        job?.cancel()
        progress.max = text.length; progress.progress = 0
        job = scope.launch(Dispatchers.Default) {
            try {
                for (s in startDelaySec downTo 1) {
                    withContext(Dispatchers.Main) { status.text = "Click the target field on your PC... starting in $s" }
                    delay(1000)
                }
                withContext(Dispatchers.Main) { status.text = "Typing..." }
                t.run(text) { done ->
                    runOnUiThread { progress.progress = done; progressText.text = "$done / ${text.length} characters" }
                }
                withContext(Dispatchers.Main) { status.text = "Done ✓" }
            } finally {
                k.release()    // never leave a key held, even on Stop
            }
        }
    }

    private fun stopTyping() {
        job?.cancel()
        kb?.release()
        status.text = "Stopped"
    }

    override fun onDestroy() {
        job?.cancel(); kb?.release(); kb?.stop(); scope.cancel()
        super.onDestroy()
    }
}
