package com.stilo.launcher.data.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.hardware.usb.UsbManager
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

interface ObdTransport {
    val isConnected: Boolean
    @Throws(IOException::class)
    fun connect()
    @Throws(IOException::class)
    fun sendCommand(command: String, timeoutMs: Long = 1800L): String
    fun close()
}

class BluetoothObdTransport(
    private val adapter: BluetoothAdapter,
    private val deviceAddress: String
) : ObdTransport {

    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private var socket: BluetoothSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null

    override val isConnected: Boolean
        get() = socket?.isConnected == true

    @SuppressLint("MissingPermission")
    override fun connect() {
        close()
        val device: BluetoothDevice = adapter.getRemoteDevice(deviceAddress)
        adapter.cancelDiscovery()

        val btSocket = try {
            device.createRfcommSocketToServiceRecord(sppUuid)
        } catch (_: Exception) {
            device.createInsecureRfcommSocketToServiceRecord(sppUuid)
        }

        btSocket.connect()
        socket = btSocket
        input = btSocket.inputStream
        output = btSocket.outputStream
    }

    override fun sendCommand(command: String, timeoutMs: Long): String {
        val outStream = output ?: throw IOException("Bluetooth desconectado")
        val inStream = input ?: throw IOException("Bluetooth desconectado")

        // Limpa bytes pendentes no buffer
        while (inStream.available() > 0) {
            inStream.read()
        }

        outStream.write((command.trim() + "\r").toByteArray(Charsets.US_ASCII))
        outStream.flush()

        val sb = StringBuilder()
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (inStream.available() > 0) {
                val b = inStream.read()
                if (b == -1) break
                val ch = b.toChar()
                if (ch == '>') break
                sb.append(ch)
            } else {
                Thread.sleep(15L)
            }
        }
        return sb.toString().replace("\r", " ").replace("\n", " ").trim()
    }

    override fun close() {
        runCatching { input?.close() }
        runCatching { output?.close() }
        runCatching { socket?.close() }
        input = null
        output = null
        socket = null
    }
}

class UsbObdTransport(
    private val context: Context,
    private val baudRate: Int = 38400
) : ObdTransport {

    private var port: UsbSerialPort? = null

    override val isConnected: Boolean
        get() = port?.isOpen == true

    override fun connect() {
        close()
        val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
        val drivers = UsbSerialProber.getDefaultProber().findAllDrivers(usbManager)
        if (drivers.isEmpty()) {
            throw IOException("Nenhum adaptador ELM327 USB encontrado")
        }
        val driver = drivers.first()
        val device = driver.device
        if (!usbManager.hasPermission(device)) {
            throw SecurityException("USB_PERMISSION_REQUIRED:${device.deviceName}")
        }
        val connection = usbManager.openDevice(device)
            ?: throw IOException("Falha ao abrir porta USB")

        val serialPort = driver.ports.first()
        serialPort.open(connection)
        serialPort.setParameters(baudRate, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
        serialPort.setDTR(true)
        serialPort.setRTS(true)
        port = serialPort
    }

    override fun sendCommand(command: String, timeoutMs: Long): String {
        val serialPort = port ?: throw IOException("USB desconectado")
        val payload = (command.trim() + "\r").toByteArray(Charsets.US_ASCII)
        serialPort.write(payload, 500)

        val sb = StringBuilder()
        val buffer = ByteArray(128)
        val deadline = System.currentTimeMillis() + timeoutMs

        while (System.currentTimeMillis() < deadline) {
            val len = serialPort.read(buffer, 120)
            if (len > 0) {
                val chunk = String(buffer, 0, len, Charsets.US_ASCII)
                val promptIdx = chunk.indexOf('>')
                if (promptIdx >= 0) {
                    sb.append(chunk.substring(0, promptIdx))
                    break
                } else {
                    sb.append(chunk)
                }
            }
        }
        return sb.toString().replace("\r", " ").replace("\n", " ").trim()
    }

    override fun close() {
        runCatching { port?.close() }
        port = null
    }
}
