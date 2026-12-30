package br.com.atlaz.auto

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.os.Build
import android.os.Bundle
import android.content.pm.PackageManager
import android.widget.*
import java.util.UUID
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var readings: TextView
    private val spp = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 48, 32, 24) }
        layout.addView(TextView(this).apply { text = "ATLAZ Auto • Diagnóstico somente leitura"; textSize = 21f })
        status = TextView(this).apply { text = "Selecione um dispositivo já pareado." }
        readings = TextView(this).apply { text = "Nenhuma leitura realizada." ; textSize = 18f }
        val button = Button(this).apply { text = "Conectar e ler sensores"; setOnClickListener { connect() } }
        layout.addView(status); layout.addView(button); layout.addView(readings)
        setContentView(layout)
    }
    private fun connect() {
        if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 100); return
        }
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter == null || !adapter.isEnabled) { status.text = "Ative o Bluetooth."; return }
        val devices = adapter.bondedDevices.toList()
        if (devices.isEmpty()) { status.text = "Pareie primeiro o scanner nas configurações Bluetooth."; return }
        val names = devices.map { "${it.name ?: "Sem nome"} (${it.address})" }.toTypedArray()
        android.app.AlertDialog.Builder(this).setTitle("Scanner pareado").setItems(names) { _, which ->
            status.text = "Conectando..."
            thread {
                var socket: BluetoothSocket? = null
                try {
                    socket = devices[which].createRfcommSocketToServiceRecord(spp)
                    socket.connect()
                    val input = socket.inputStream
                    val output = socket.outputStream
                    fun command(value: String): String {
                        output.write((value + "\r").toByteArray(Charsets.US_ASCII)); output.flush()
                        val buffer = StringBuilder()
                        val deadline = System.currentTimeMillis() + 3500
                        while (System.currentTimeMillis() < deadline) {
                            if (input.available() > 0) {
                                val ch = input.read().toChar()
                                if (ch == '>') break
                                buffer.append(ch)
                            } else Thread.sleep(30)
                        }
                        return buffer.toString()
                    }
                    command("ATZ"); command("ATE0"); command("ATL0"); command("ATS0"); command("ATSP0")
                    val rpm = ObdParser.rpm(command("010C"))
                    val speed = ObdParser.speedKmh(command("010D"))
                    val temp = ObdParser.coolantC(command("0105"))
                    val map = ObdParser.mapKpa(command("010B"))
                    runOnUiThread {
                        status.text = "Leitura concluída. Nenhum comando de escrita enviado."
                        readings.text = "RPM: ${rpm ?: "indisponível"}\nVelocidade: ${speed ?: "indisponível"} km/h\nTemperatura: ${temp ?: "indisponível"} °C\nPressão absoluta do coletor: ${map ?: "indisponível"} kPa"
                    }
                } catch (e: Exception) {
                    runOnUiThread { status.text = "Falha na conexão/leitura: ${e.message}" }
                } finally { try { socket?.close() } catch (_: Exception) {} }
            }
        }.show()
    }
}
