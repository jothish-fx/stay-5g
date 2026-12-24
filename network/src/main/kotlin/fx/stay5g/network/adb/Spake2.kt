package fx.stay5g.network.adb

import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder.LITTLE_ENDIAN
import java.security.MessageDigest
import java.security.SecureRandom

private val M = Point.from("edwards25519 point generation seed (M)")
private val N = Point.from("edwards25519 point generation seed (N)")
private val CLIENT = "adb pair client\u0000".toByteArray()
private val SERVER = "adb pair server\u0000".toByteArray()

/** Every point times this is one that [Point.BASE] can reach, so a crafted message gives nothing away. */
private val COFACTOR = 8.toBigInteger()

/**
 * Turns the short code both sides know into a strong key, without ever sending the code.
 *
 * This is the client's side of SPAKE2 as BoringSSL has it, which is what Android's adb uses. It is the one part of
 * pairing that Android doesn't offer to apps. Use it once, and only within this phone.
 */
internal class Spake2(password: ByteArray, private val secret: BigInteger = randomSecret()) {
    private val hash = sha512(password)

    // Adding the order changes nothing for M and N, and gets it to a multiple of 8, as BoringSSL does.
    private val scalar = generateSequence(hash.toLittleEndianNumber().mod(ORDER)) { it + ORDER }
        .first { it.mod(COFACTOR) == BigInteger.ZERO }

    /** What the other side has to get. */
    val message = (Point.BASE * secret + M * scalar).encode()

    /** The same on both sides only when both had the same password. Null when [theirMessage] makes no sense. */
    fun key(theirMessage: ByteArray): ByteArray? {
        val theirs = Point.decode(theirMessage) ?: return null
        val shared = ((theirs - N * scalar) * secret).encode()
        return sha512(*listOf(CLIENT, SERVER, message, theirMessage, shared, hash).flatMap { listOf(it.size(), it) }.toTypedArray())
    }
}

private fun randomSecret() = ByteArray(64).also(SecureRandom()::nextBytes).toLittleEndianNumber().mod(ORDER) * COFACTOR

private fun ByteArray.size() = ByteBuffer.allocate(8).order(LITTLE_ENDIAN).putLong(size.toLong()).array()

private fun sha512(vararg parts: ByteArray) = MessageDigest.getInstance("SHA-512").run {
    parts.forEach(::update)
    digest()
}
