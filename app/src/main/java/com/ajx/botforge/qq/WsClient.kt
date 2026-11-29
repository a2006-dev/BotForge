package com.ajx.botforge.qq

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

class WsClient(
    private val host: String,
    private val port: Int = 443,
    private val path: String = "/websocket",
    private val onLog: (String) -> Unit = {}
) {

    private var socket: Socket? = null
    private var input: BufferedInputStream? = null
    private var output: OutputStream? = null
    private val writeLock = Any()

    @Volatile
    private var closed = false

    @Volatile
    private var hardTimeoutMs = 120_000

    fun connect(
        connectTimeoutMs: Int = 15_000,
        handshakeTimeoutMs: Int = 20_000,
        readIdleTimeoutMs: Int = 60_000
    ) {
        hardTimeoutMs = (readIdleTimeoutMs * 3).coerceAtLeast(90_000)

        val raw = Socket()
        try {

            raw.tcpNoDelay = true
            raw.connect(InetSocketAddress(host, port), connectTimeoutMs)

            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val ssl = factory.createSocket(raw, host, port, true) as SSLSocket
            ssl.soTimeout = handshakeTimeoutMs

            ssl.startHandshake()

            socket = ssl
            doHttpUpgrade(ssl, handshakeTimeoutMs)

            ssl.soTimeout = readIdleTimeoutMs
            output = ssl.outputStream
            closed = false
            onLog("握手成功")
        } catch (e: Exception) {

            runCatching { raw.close() }
            runCatching { socket?.close() }
            socket = null
            input = null
            output = null
            throw e
        }
    }

    private fun doHttpUpgrade(s: SSLSocket, timeoutMs: Int) {
        s.soTimeout = timeoutMs
        val keyBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val keyB64 = Base64.getEncoder().encodeToString(keyBytes)

        val req = buildString {
            append("GET $path HTTP/1.1\r\n")
            append("Host: $host\r\n")
            append("Upgrade: websocket\r\n")
            append("Connection: Upgrade\r\n")
            append("Sec-WebSocket-Key: $keyB64\r\n")
            append("Sec-WebSocket-Version: 13\r\n")
            append("User-Agent: BotForge/1.0\r\n")
            append("\r\n")
        }
        s.outputStream.write(req.toByteArray())
        s.outputStream.flush()

        val bin = BufferedInputStream(s.inputStream)
        val sb = StringBuilder()
        while (true) {
            val b = bin.read()
            if (b == -1) throw IllegalStateException("握手时连接关闭")
            sb.append(b.toChar())
            if (sb.length >= 4 && sb.endsWith("\r\n\r\n")) break
            if (sb.length > 16384) throw IllegalStateException("响应头过长")
        }

        val lines = sb.toString().split("\r\n")
        val status = lines.firstOrNull() ?: ""
        if (!status.contains(" 101")) {
            throw IllegalStateException("握手失败: $status")
        }

        val expected = Base64.getEncoder().encodeToString(
            MessageDigest.getInstance("SHA-1")
                .digest((keyB64 + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray())
        )
        val got = lines.firstOrNull { it.startsWith("Sec-WebSocket-Accept:", ignoreCase = true) }
            ?.substringAfter(':')?.trim()
        if (got != null && got != expected) {
            throw IllegalStateException("Sec-WebSocket-Accept 校验失败")
        }

        input = bin
    }

    fun send(text: String) {
        val payload = text.toByteArray(Charsets.UTF_8)
        writeFrame(0x1, payload)
    }

    private fun writeFrame(opcode: Int, payload: ByteArray) {
        val os = output ?: throw IllegalStateException("未连接")
        val mask = ByteArray(4).also { SecureRandom().nextBytes(it) }
        val len = payload.size

        val header = ArrayList<Byte>(14)
        header.add((0x80 or opcode).toByte())
        when {
            len < 126 -> header.add((0x80 or len).toByte())
            len < 65536 -> {
                header.add((0x80 or 126).toByte())
                header.add(((len shr 8) and 0xFF).toByte())
                header.add((len and 0xFF).toByte())
            }
            else -> {
                header.add((0x80 or 127).toByte())
                for (i in 7 downTo 0) header.add(((len.toLong() shr (8 * i)) and 0xFF).toByte())
            }
        }
        mask.forEach { header.add(it) }

        val masked = ByteArray(len)
        for (i in 0 until len) {
            masked[i] = (payload[i].toInt() xor mask[i % 4].toInt()).toByte()
        }

        val head = ByteArray(header.size)
        for (i in header.indices) head[i] = header[i]

        synchronized(writeLock) {
            os.write(head)
            os.write(masked)
            os.flush()
        }
    }

    sealed class ReadResult {

        data class Message(val text: String) : ReadResult()

        object Idle : ReadResult()

        object Closed : ReadResult()
    }

    fun readMessage(idleTimeoutMs: Int): ReadResult {
        val ins = input ?: return ReadResult.Closed
        val so = socket ?: return ReadResult.Closed
        val chunks = ByteArrayOutputStream()
        var fragOpcode = -1

        while (!closed) {

            so.soTimeout = idleTimeoutMs
            val b0 = try {
                ins.read()
            } catch (e: SocketTimeoutException) {

                return ReadResult.Idle
            } catch (e: java.io.IOException) {
                return ReadResult.Closed
            }
            if (b0 == -1) return ReadResult.Closed

            val b1 = ins.read()
            if (b1 == -1) return ReadResult.Closed

            val fin = (b0 and 0x80) != 0
            val opcode = b0 and 0x0F
            val masked = (b1 and 0x80) != 0
            var len = (b1 and 0x7F).toLong()

            so.soTimeout = hardTimeoutMs

            try {
                if (len == 126L) {
                    val x1 = ins.read(); val x2 = ins.read()
                    if (x1 == -1 || x2 == -1) return ReadResult.Closed
                    len = ((x1 shl 8) or x2).toLong()
                } else if (len == 127L) {
                    len = 0
                    repeat(8) {
                        val x = ins.read()
                        if (x == -1) return ReadResult.Closed
                        len = (len shl 8) or x.toLong()
                    }
                }
                if (len < 0 || len > 16L * 1024 * 1024) {
                    throw IllegalStateException("帧过大: $len")
                }

                val maskKey = if (masked) ByteArray(4).also { readExact(ins, it) } else null
                val data = ByteArray(len.toInt())
                readExact(ins, data)
                if (maskKey != null) {
                    for (i in data.indices) {
                        data[i] = (data[i].toInt() xor maskKey[i % 4].toInt()).toByte()
                    }
                }

                when (opcode) {
                    0x8 -> {
                        onLog("收到 close 帧")
                        close()
                        return ReadResult.Closed
                    }
                    0x9 -> {

                        val body = if (data.size > 125) data.copyOf(125) else data
                        runCatching { writeFrame(0xA, body) }
                        continue
                    }
                    0xA -> continue
                    0x1, 0x2 -> {
                        if (fin) {
                            if (opcode == 0x1) return ReadResult.Message(String(data, Charsets.UTF_8))
                            continue
                        }
                        fragOpcode = opcode
                        chunks.reset()
                        chunks.write(data)
                    }
                    0x0 -> {
                        if (fragOpcode == -1) continue
                        chunks.write(data)
                        if (fin) {
                            val all = chunks.toByteArray()
                            chunks.reset()
                            val op = fragOpcode
                            fragOpcode = -1
                            if (op == 0x1) return ReadResult.Message(String(all, Charsets.UTF_8))
                        }
                    }
                    else -> {  }
                }
            } catch (e: SocketTimeoutException) {

                onLog("帧读取中途超时，连接判定失效")
                return ReadResult.Closed
            } catch (e: java.io.IOException) {
                return ReadResult.Closed
            }
        }
        return ReadResult.Closed
    }

    private fun readExact(ins: InputStream, buf: ByteArray) {
        var off = 0
        while (off < buf.size) {
            val n = ins.read(buf, off, buf.size - off)
            if (n <= 0) throw java.io.EOFException("连接提前结束")
            off += n
        }
    }

    fun close() {
        if (closed) return
        closed = true

        val s = socket

        runCatching { s?.close() }

        input = null
        output = null
        socket = null
    }

    fun isAlive(): Boolean = !closed && socket != null
}
