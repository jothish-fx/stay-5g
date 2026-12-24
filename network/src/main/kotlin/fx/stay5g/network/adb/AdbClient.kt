package fx.stay5g.network.adb

import fx.stay5g.network.ShellResult
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder.LITTLE_ENDIAN

private const val VERSION = 0x01000001
private const val TLS_VERSION = 0x01000000
private const val HEADER_BYTES = 24
private const val MAX_BYTES = 256 * 1024
private const val MY_STREAM = 1

/** The kinds of message in adb's protocol that running one command takes. */
private enum class Kind {
    CNXN, STLS, OPEN, OKAY, WRTE, CLSE;

    val number = ByteBuffer.wrap(name.toByteArray()).order(LITTLE_ENDIAN).getInt()
}

private class Message(val number: Int, val first: Int, val content: ByteArray)

/** Whether adb answers here. Other apps and the pairing dialog have open ports too. */
internal fun isAdb(port: Int) = try {
    connectToThisPhone(port).use {
        it.soTimeout = 700
        it.asksForTls()
    }
} catch (_: IOException) {
    false
}

/** Runs [command] as Android's shell user. An [IOException] when adb doesn't answer or doesn't know [key]. */
internal fun runOnAdb(port: Int, command: String, key: AdbKey): ShellResult = connectToThisPhone(port).use { plain ->
    if (!plain.asksForTls()) throw IOException("Not adb")
    plain.send(Kind.STLS, TLS_VERSION)
    val line = key.secure(plain)
    line.receive(Kind.CNXN)
    // This kind of shell doesn't tell the exit code by itself.
    line.send(Kind.OPEN, MY_STREAM, content = "shell:($command); echo \"|$?\"\u0000")
    val output = ByteArrayOutputStream()
    while (true) {
        val message = line.receive()
        when (message.number) {
            Kind.WRTE.number -> {
                output.write(message.content)
                if (output.size() > MAX_BYTES) throw IOException("Too much")
                line.send(Kind.OKAY, MY_STREAM, message.first)
            }
            Kind.CLSE.number -> break
        }
    }
    val text = output.toString()
    val exitCode = text.substringAfterLast('|').trim().toIntOrNull() ?: throw IOException("Cut off")
    ShellResult(exitCode, text.substringBeforeLast('|'))
}

private fun Socket.asksForTls(): Boolean {
    send(Kind.CNXN, VERSION, MAX_BYTES, "host::\u0000")
    return receive().number == Kind.STLS.number
}

private fun Socket.send(kind: Kind, first: Int, second: Int = 0, content: String = "") {
    val bytes = content.toByteArray()
    getOutputStream().write(
        ByteBuffer.allocate(HEADER_BYTES + bytes.size).order(LITTLE_ENDIAN)
            .putInt(kind.number).putInt(first).putInt(second)
            .putInt(bytes.size).putInt(bytes.sumOf { it.toInt() and 0xFF }).putInt(kind.number.inv())
            .put(bytes).array(),
    )
}

private fun Socket.receive(expected: Kind) = receive().also { if (it.number != expected.number) throw IOException("Not $expected") }

private fun Socket.receive(): Message {
    val input = DataInputStream(getInputStream())
    val header = ByteBuffer.wrap(ByteArray(HEADER_BYTES).also(input::readFully)).order(LITTLE_ENDIAN)
    val size = header.getInt(12)
    if (size !in 0..MAX_BYTES) throw IOException("Not a message")
    return Message(header.getInt(0), header.getInt(4), ByteArray(size).also(input::readFully))
}
