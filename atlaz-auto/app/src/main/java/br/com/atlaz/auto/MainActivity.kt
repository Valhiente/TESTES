package br.com.atlaz.auto

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.widget.*
import java.io.IOException
import java.util.Timer
import java.util.TimerTask
import java.util.UUID
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var readings: TextView
    private lateinit var button: Button
    @Volatile private var activeSocket: BluetoothSocket? = null
    @Volatile private var destroyed = false
    private val spp = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 48, 32, 24) }
        layout.addView(TextView(this).apply { text = "ATLAZ Auto • Diagnóstico somente leitura"; textSize = 21f })
        layout.addView(TextView(this).apply {
            text = "Use apenas com o veículo estacionado em local seguro. Se houver falha grave, não ligue o motor para testar."
        })
        status = TextView(this).apply { text = "Selecione um dispositivo já pareado." }
        readings = TextView(this).apply { text = "Nenhuma leitura realizada."; textSize = 16f }
        button = Button(this).apply { text = "Conectar e capturar diagnóstico"; setOnClickListener { connect() } }
        layout.addView(status); layout.addView(button); layout.addView(readings)
        setContentView(ScrollView(this).apply { addView(layout) })
    }

    private fun connect() {
        if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 100); return
        }
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter == null || !adapter.isEnabled) { status.text = "Ative o Bluetooth."; return }
        val devices = adapter.bondedDevices.toList()
        if (devices.isEmpty()) { status.text = "Pareie primeiro o scanner nas configurações Bluetooth."; return }
        val names = devices.map { it.name ?: "Scanner sem nome" }.toTypedArray()
        android.app.AlertDialog.Builder(this).setTitle("Scanner pareado (SPP)").setItems(names) { _, which ->
            button.isEnabled = false
            status.text = "Conectando..."
            readings.text = "Captura em andamento."
            thread {
                var socket: BluetoothSocket? = null
                val watchdog = Timer(true)
                try {
                    val connected = devices[which].createRfcommSocketToServiceRecord(spp)
                    socket = connected
                    activeSocket = connected
                    if (destroyed) throw IOException("Sessão encerrada")
                    val deadline = object : TimerTask() {
                        override fun run() { try { connected.close() } catch (_: Exception) {} }
                    }
                    watchdog.schedule(deadline, 12000L)
                    connected.connect()
                    deadline.cancel()
                    val input = connected.inputStream
                    val output = connected.outputStream
                    fun command(value: String, timeoutMs: Long = 5000L): String {
                        if (destroyed) throw IOException("Sessão encerrada")
                        output.write((value + "\r").toByteArray(Charsets.US_ASCII)); output.flush()
                        val buffer = StringBuilder()
                        val limit = SystemClock.elapsedRealtime() + timeoutMs
                        while (SystemClock.elapsedRealtime() < limit) {
                            if (destroyed) throw IOException("Sessão encerrada")
                            if (input.available() > 0) {
                                val next = input.read()
                                if (next < 0) throw IOException("Conexão encerrada")
                                val ch = next.toChar()
                                buffer.append(ch)
                                if (ch == '>') return buffer.toString()
                                if (buffer.length > 4096) throw IOException("Resposta muito longa")
                            } else Thread.sleep(20)
                        }
                        // Abort rather than misattribute a delayed response to the next request.
                        throw IOException("Tempo limite em $value; captura interrompida")
                    }
                    command("ATZ") // reset of the adapter only, never the ECU
                    for (setting in listOf("ATE0", "ATL0", "ATS1", "ATH0", "ATSP0")) {
                        val reply = command(setting).uppercase().replace("\\s+".toRegex(), "").removeSuffix(">")
                        if (reply != "OK" && reply != setting + "OK") throw IOException("Adaptador não confirmou $setting")
                    }
                    val snapshot = LiveObd.Session(LiveObd.Transport { value ->
                        command(value, if (value == "0100") 15000L else 5000L)
                    }).snapshot()
                    val faults = FaultObd.capture(LiveObd.Transport { value -> command(value) })
                    val valid = snapshot.count { it.state == LiveObd.State.OK }
                    runOnUiThread {
                        if (!destroyed) {
                            status.text = "Captura OBD-II: $valid/${snapshot.size} parâmetros válidos."
                            readings.text = "Leituras sequenciais, sem identificação individual da ECU. Motor desligado ou transientes não permitem interpretar a mistura. Não constitui diagnóstico de peça.\n\n" + snapshot.joinToString("\n") { it.display() } + "\n\n" + faults.joinToString("\n")
                        }
                    }
                } catch (e: Exception) {
                    runOnUiThread { if (!destroyed) { status.text = "Captura interrompida: ${e.message ?: "erro"}"; readings.text = "Sem captura completa." } }
                } finally {
                    watchdog.cancel()
                    try { socket?.close() } catch (_: Exception) {}
                    activeSocket = null
                    runOnUiThread { if (!destroyed) button.isEnabled = true }
                }
            }
        }.show()
    }

    override fun onDestroy() {
        destroyed = true
        try { activeSocket?.close() } catch (_: Exception) {}
        super.onDestroy()
    }
}
