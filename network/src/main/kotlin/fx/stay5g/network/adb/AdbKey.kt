package fx.stay5g.network.adb

import android.annotation.SuppressLint
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.math.BigInteger
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder.LITTLE_ENDIAN
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.util.Base64
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509TrustManager

private const val KEYSTORE = "AndroidKeyStore"
private const val ALIAS = "adb"
private const val MODULUS_BYTES = 256
private const val TIMEOUT_MILLIS = 5_000
private val THIS_PHONE = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))

/** Every connection this app ever makes starts here, and none can leave the phone. A test looks for others. */
internal fun connectToThisPhone(port: Int, waitMillis: Int = 200) = Socket().apply {
    try {
        soTimeout = TIMEOUT_MILLIS
        connect(InetSocketAddress(THIS_PHONE, port), waitMillis)
    } catch (e: Exception) {
        close()
        throw e
    }
}

/** What adb knows this app by. */
internal class AdbKey(private val certificate: X509Certificate, private val privateKey: PrivateKey, val forget: () -> Unit) {
    fun publicKey() = (certificate.publicKey as RSAPublicKey).toAdbFormat()

    /** Encrypts [plain] and shows this key to the other side. */
    fun secure(plain: Socket): SSLSocket {
        val context = SSLContext.getInstance("TLSv1.3")
        context.init(arrayOf(OnlyThisKey()), arrayOf(AnyServer), null)
        val line = context.socketFactory.createSocket(plain, "127.0.0.1", plain.port, true) as SSLSocket
        line.useClientMode = true
        line.startHandshake()
        return line
    }

    private inner class OnlyThisKey : X509ExtendedKeyManager() {
        override fun chooseClientAlias(keyTypes: Array<String>?, issuers: Array<Principal>?, socket: Socket?) = ALIAS
        override fun getClientAliases(keyType: String?, issuers: Array<Principal>?) = arrayOf(ALIAS)
        override fun getCertificateChain(alias: String?) = arrayOf(certificate)
        override fun getPrivateKey(alias: String?) = privateKey
        override fun chooseServerAlias(keyType: String?, issuers: Array<Principal>?, socket: Socket?) = null
        override fun getServerAliases(keyType: String?, issuers: Array<Principal>?) = null
    }

    /**
     * adb signs its own certificate, so there is nothing to check it against. While pairing, the code proves who is
     * there. After that the worst another app could do is to receive a command that isn't secret.
     */
    @SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
    private object AnyServer : X509TrustManager {
        override fun checkClientTrusted(chain: Array<X509Certificate>?, authType: String?) = Unit
        override fun checkServerTrusted(chain: Array<X509Certificate>?, authType: String?) = Unit
        override fun getAcceptedIssuers() = emptyArray<X509Certificate>()
    }

    companion object {
        /** Makes a new one, which can't be copied off the phone. */
        fun create(): AdbKey {
            val purposes = KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_DECRYPT
            val spec = KeyGenParameterSpec.Builder(ALIAS, purposes)
                .setKeySize(MODULUS_BYTES * 8)
                .setDigests(
                    KeyProperties.DIGEST_NONE,
                    KeyProperties.DIGEST_SHA256,
                    KeyProperties.DIGEST_SHA384,
                    KeyProperties.DIGEST_SHA512,
                )
                .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1, KeyProperties.SIGNATURE_PADDING_RSA_PSS)
                // Android's TLS signs with a bare decryption, for which these are needed.
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE, KeyProperties.ENCRYPTION_PADDING_RSA_PKCS1)
                .build()
            KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, KEYSTORE).run {
                initialize(spec)
                generateKeyPair()
            }
            return checkNotNull(load())
        }

        /** The one made before, or null if there is none. */
        fun load(): AdbKey? {
            val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
            if (!store.containsAlias(ALIAS)) return null
            val certificate = store.getCertificate(ALIAS) as? X509Certificate ?: return null
            val privateKey = store.getKey(ALIAS, null) as? PrivateKey ?: return null
            return AdbKey(certificate, privateKey) { store.deleteEntry(ALIAS) }
        }
    }
}

/** With two numbers worked out ahead, because adb was made for phones that were slow at it. */
internal fun RSAPublicKey.toAdbFormat(): String {
    val word = BigInteger.ONE.shiftLeft(32)
    val r = BigInteger.ONE.shiftLeft(MODULUS_BYTES * 8)
    val bytes = ByteBuffer.allocate(3 * Int.SIZE_BYTES + 2 * MODULUS_BYTES).order(LITTLE_ENDIAN)
        .putInt(MODULUS_BYTES / Int.SIZE_BYTES)
        .putInt((word - modulus.modInverse(word)).toInt())
        .put(modulus.toLittleEndian(MODULUS_BYTES))
        .put((r * r).mod(modulus).toLittleEndian(MODULUS_BYTES))
        .putInt(publicExponent.toInt())
    return Base64.getEncoder().encodeToString(bytes.array())
}
