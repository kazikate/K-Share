package com.kshare.core

import java.io.OutputStream
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.CopyOnWriteArrayList

internal class WebSseHub {
    private class Subscriber(
        val socket: Socket,
        val output: OutputStream,
    )

    private val subscribers = CopyOnWriteArrayList<Subscriber>()

    fun attachAndBlock(socket: Socket, output: OutputStream) {
        val header = "HTTP/1.1 200 OK\r\n" +
            "Content-Type: text/event-stream; charset=utf-8\r\n" +
            "Cache-Control: no-cache\r\n" +
            "Connection: keep-alive\r\n" +
            "X-Accel-Buffering: no\r\n\r\n" +
            "event: connected\ndata: {\"ok\":true}\n\n"
        output.write(header.toByteArray(StandardCharsets.UTF_8))
        output.flush()

        val sub = Subscriber(socket, output)
        subscribers.add(sub)
        try {
            socket.soTimeout = 25_000
            while (!socket.isClosed) {
                try {
                    Thread.sleep(20_000)
                } catch (_: InterruptedException) {
                    break
                }
                if (!writeRaw(sub, ": ping\n\n")) break
            }
        } finally {
            subscribers.remove(sub)
            runCatching { socket.close() }
        }
    }

    fun broadcast(event: String, jsonData: String) {
        if (subscribers.isEmpty()) return
        val payload = "event: $event\ndata: $jsonData\n\n"
        for (sub in subscribers) {
            if (!writeRaw(sub, payload)) {
                subscribers.remove(sub)
                runCatching { sub.socket.close() }
            }
        }
    }

    fun closeAll() {
        for (sub in subscribers) {
            runCatching { sub.socket.close() }
        }
        subscribers.clear()
    }

    private fun writeRaw(sub: Subscriber, text: String): Boolean =
        synchronized(sub.output) {
            runCatching {
                sub.output.write(text.toByteArray(StandardCharsets.UTF_8))
                sub.output.flush()
                true
            }.getOrDefault(false)
        }
}
