package fx.stay5g.network.adb

import java.math.BigInteger
import java.security.MessageDigest

private val TWO = 2.toBigInteger()
private val P = TWO.pow(255) - 19.toBigInteger()
private val D = (-121665).toBigInteger() * 121666.toBigInteger().modInverse(P)

/** How many times [Point.BASE] can be added to itself before it starts again. */
internal val ORDER = TWO.pow(252) + BigInteger("27742317777372353535851937790883648493")

/** A point on the curve edwards25519. With a fourth coordinate, `t = xy / z`, adding needs no slow division. */
internal class Point private constructor(
    private val x: BigInteger,
    private val y: BigInteger,
    private val z: BigInteger,
    private val t: BigInteger,
) {
    operator fun plus(other: Point): Point {
        val a = (y - x) * (other.y - other.x)
        val b = (y + x) * (other.y + other.x)
        val c = TWO * D * t * other.t
        val d = TWO * z * other.z
        val e = b - a
        val f = d - c
        val g = d + c
        val h = b + a
        return Point((e * f).mod(P), (g * h).mod(P), (f * g).mod(P), (e * h).mod(P))
    }

    operator fun minus(other: Point) = this + Point((-other.x).mod(P), other.y, other.z, (-other.t).mod(P))

    // ponytail: takes longer for some numbers than for others. That is fine for a code used once, inside one phone.
    // Anything that sends this over a network needs a version that always takes the same time.
    operator fun times(times: BigInteger): Point =
        (times.bitLength() - 1 downTo 0).fold(ZERO) { sum, bit ->
            val doubled = sum + sum
            if (times.testBit(bit)) doubled + this else doubled
        }

    /** `y`, with the lowest bit of `x` in the last one. */
    fun encode(): ByteArray {
        val scale = z.modInverse(P)
        val flat = (y * scale).mod(P)
        return (if ((x * scale).mod(P).testBit(0)) flat.setBit(255) else flat).toLittleEndian(32)
    }

    companion object {
        private val ZERO = Point(BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO)
        val BASE = checkNotNull(decode((4.toBigInteger() * 5.toBigInteger().modInverse(P)).mod(P).toLittleEndian(32)))

        /** Null when the bytes are not a point on the curve. */
        fun decode(bytes: ByteArray): Point? {
            if (bytes.size != 32) return null
            val number = bytes.toLittleEndianNumber()
            val y = number.clearBit(255)
            if (y >= P) return null
            // From the curve's equation, -x² + y² = 1 + dx²y².
            val square = ((y * y - BigInteger.ONE) * (D * y * y + BigInteger.ONE).modInverse(P)).mod(P)
            val x = squareRoot(square) ?: return null
            val signed = if (x.testBit(0) == number.testBit(255)) x else (-x).mod(P)
            return Point(signed, y, BigInteger.ONE, (signed * y).mod(P))
        }

        /** A point nobody chose: [seed] is hashed until the result is one. */
        fun from(seed: String): Point =
            generateSequence(sha256(seed.toByteArray())) { sha256(it) }.firstNotNullOf(::decode)

        private fun squareRoot(square: BigInteger): BigInteger? {
            val root = square.modPow((P + 3.toBigInteger()) / 8.toBigInteger(), P)
            val other = (root * TWO.modPow((P - BigInteger.ONE) / 4.toBigInteger(), P)).mod(P)
            return listOf(root, other).firstOrNull { (it * it).mod(P) == square }
        }

        private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
    }
}

/** Lowest byte first, as both this curve and adb write their numbers. */
internal fun BigInteger.toLittleEndian(size: Int) = ByteArray(size) { (this shr (8 * it)).toByte() }

internal fun ByteArray.toLittleEndianNumber() = BigInteger(1, reversedArray())
