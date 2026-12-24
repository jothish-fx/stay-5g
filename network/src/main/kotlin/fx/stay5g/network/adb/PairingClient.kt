package fx.stay5g.network.adb

import java.io.DataInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.SSLSocket

private const val VERSION: Byte = 1
private const val INFO_BYTES = 8192

/** What a pairing packet holds. */
private enum class Packet { Spake2, PeerInfo }

/** Makes adb trust [key]. False when the code is wrong, and an [IOException] when nothing there does pairing. */
internal fun pair(port: Int, code: String, key: AdbKey, exportKey: (SSLSocket) -> ByteArray): Boolean =
    connectToThisPhone(port).use { plain ->
        val line = key.secure(plain)
        // The code alone could be tried out by someone in between. This ties it to the one connection.
        val spake = Spake2(code.toByteArray() + exportKey(line))
        line.send(Packet.Spake2, spake.message)
        val shared = spake.key(line.receive(Packet.Spake2)) ?: throw IOException("Not a point")
        val cipher = PairingCipher(shared)
        val myself = "${0.toChar()}${key.publicKey()} $NAME".toByteArray().copyOf(INFO_BYTES)
        line.send(Packet.PeerInfo, cipher.encrypt(myself))
        try {
            cipher.decrypt(line.receive(Packet.PeerInfo))
            true
        } catch (_: GeneralSecurityException) {
            false
        }
    }

/** Shown in Android's list of paired devices, which would cut it off at a space. */
private const val NAME = "Stay-5G"

private fun SSLSocket.send(type: Packet, content: ByteArray) = outputStream.write(
    ByteBuffer.allocate(6 + content.size).put(VERSION).put(type.ordinal.toByte()).putInt(content.size).put(content).array(),
)

private fun SSLSocket.receive(type: Packet): ByteArray {
    val input = DataInputStream(inputStream)
    val version = input.readByte()
    val actual = input.readByte().toInt()
    val size = input.readInt()
    if (version != VERSION || actual != type.ordinal || size !in 1..2 * INFO_BYTES) throw IOException("Not a pairing packet")
    return ByteArray(size).also(input::readFully)
}

/** Good for one message each way, because a second one would need another nonce. */
internal class PairingCipher(shared: ByteArray) {
    private val key = SecretKeySpec(hkdf(shared), "AES")

    fun encrypt(content: ByteArray) = run(Cipher.ENCRYPT_MODE, content)

    fun decrypt(content: ByteArray) = run(Cipher.DECRYPT_MODE, content)

    private fun run(mode: Int, content: ByteArray) = Cipher.getInstance("AES/GCM/NoPadding").run {
        init(mode, key, GCMParameterSpec(128, ByteArray(12)))
        doFinal(content)
    }

    /** HKDF-SHA256 without salt. One round is enough for 16 bytes. */
    private fun hkdf(secret: ByteArray): ByteArray =
        hmac(hmac(ByteArray(32), secret), "adb pairing_auth aes-128-gcm key".toByteArray() + 1).copyOf(16)

    private fun hmac(key: ByteArray, content: ByteArray) = Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(key, algorithm))
        doFinal(content)
    }
}
