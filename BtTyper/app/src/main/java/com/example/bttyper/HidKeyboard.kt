package com.example.bttyper

import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import java.util.concurrent.Executors

@SuppressLint("MissingPermission")
class HidKeyboard(private val ctx: Context, private val onStatus: (String) -> Unit) {
    private var hid: BluetoothHidDevice? = null
    private val executor = Executors.newSingleThreadExecutor()
    @Volatile var host: BluetoothDevice? = null
    @Volatile var connected = false
    var onReady: (() -> Unit)? = null

    private val callback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            onStatus(if (registered) "Ready. Choose your PC and tap Connect." else "Keyboard not registered")
            if (registered) onReady?.invoke()
        }
        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            connected = state == BluetoothProfile.STATE_CONNECTED
            if (connected) host = device
            onStatus(
                when (state) {
                    BluetoothProfile.STATE_CONNECTED -> "Connected to ${device.name}"
                    BluetoothProfile.STATE_CONNECTING -> "Connecting..."
                    else -> "Disconnected"
                }
            )
        }
    }

    fun start() {
        val adapter = (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
        adapter.getProfileProxy(ctx, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                val h = proxy as BluetoothHidDevice
                hid = h
                val sdp = BluetoothHidDeviceAppSdpSettings(
                    "BT Typer", "Keyboard", "Local",
                    BluetoothHidDevice.SUBCLASS1_KEYBOARD, DESCRIPTOR
                )
                h.registerApp(sdp, null, null, executor, callback)
            }
            override fun onServiceDisconnected(profile: Int) { hid = null }
        }, BluetoothProfile.HID_DEVICE)
    }

    fun connect(device: BluetoothDevice) {
        host = device
        hid?.connect(device)
    }

    fun send(modifier: Int, key: Int): Boolean {
        val h = hid ?: return false
        val d = host ?: return false
        return h.sendReport(d, 0, byteArrayOf(modifier.toByte(), 0, key.toByte(), 0, 0, 0, 0, 0))
    }

    /** All keys up. Called after every keystroke and on stop, so no key can stay "held". */
    fun release() { send(0, 0) }

    fun stop() { hid?.unregisterApp() }

    companion object {
        // Standard boot keyboard report descriptor (8-byte report, no report ID)
        private val DESCRIPTOR = intArrayOf(
            0x05, 0x01, 0x09, 0x06, 0xA1, 0x01, 0x05, 0x07, 0x19, 0xE0, 0x29, 0xE7,
            0x15, 0x00, 0x25, 0x01, 0x75, 0x01, 0x95, 0x08, 0x81, 0x02, 0x95, 0x01,
            0x75, 0x08, 0x81, 0x01, 0x95, 0x05, 0x75, 0x01, 0x05, 0x08, 0x19, 0x01,
            0x29, 0x05, 0x91, 0x02, 0x95, 0x01, 0x75, 0x03, 0x91, 0x01, 0x95, 0x06,
            0x75, 0x08, 0x15, 0x00, 0x25, 0x65, 0x05, 0x07, 0x19, 0x00, 0x29, 0x65,
            0x81, 0x00, 0xC0
        ).map { it.toByte() }.toByteArray()
    }
}
