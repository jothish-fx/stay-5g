package fx.stay5g.network.adb

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.math.BigInteger
import java.security.Key
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGeneratorSpi
import java.security.KeyStore
import java.security.KeyStoreSpi
import java.security.PrivateKey
import java.security.Provider
import java.security.SecureRandom
import java.security.Security
import java.security.cert.Certificate
import java.security.interfaces.RSAPublicKey
import java.security.spec.AlgorithmParameterSpec
import java.security.spec.RSAPublicKeySpec
import java.util.Collections
import java.util.Date
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)

class AdbKeyTest {
    @Before
    fun addKeystore() {
        Security.addProvider(FakeAndroidKeyStore())
    }

    @After
    fun removeKeystore() {
        Security.removeProvider("AndroidKeyStore")
        saved.clear()
        unreadable = false
    }

    @Test
    fun loadReturnsNullBeforeCreate() {
        assertNull(AdbKey.load())
    }

    @Test
    fun loadReopensCreatedKey() {
        val created = AdbKey.create()

        assertEquals(created.publicKey(), AdbKey.load()?.publicKey())
    }

    @Test
    fun forgetThenLoadReturnsNull() {
        AdbKey.create().forget()

        assertNull(AdbKey.load())
    }

    @Test
    fun loadReturnsNullWhenTheEntryIsGoneAfterTheCheck() {
        AdbKey.create()
        unreadable = true

        assertNull(AdbKey.load())
    }

    /** Both made with `adb keygen` and `adb pubkey`. */
    @Test
    fun writesThePublicKeyAsAdbDoes() {
        val spec = RSAPublicKeySpec(BigInteger(MODULUS, 16), BigInteger.valueOf(65537))
        val key = KeyFactory.getInstance("RSA").generatePublic(spec) as RSAPublicKey

        assertEquals(WRITTEN, key.toAdbFormat())
    }

    private companion object {
        const val MODULUS =
            "bad6a5bb300f1fd3f13977bd6b378b584c0a0d74829b6b1c21983eaf04f41999ba6e299cbb6c375fa349bf30732725b6f47e" +
            "a2f6367ce6b2440b22cd876a6d8537001bdca2e79a2d2b9ecc7fb57ddbb96646640c1bb4b6626da0cee104afbc6c036c2b51" +
            "dc16bc66dfeb464e3a400fef19d5ca014c283b271c4c6f04680fbbd38b9fe0f48e72c4f7ad58c97b85fceb0bc68992b12de2" +
            "ad97e958a2aa29dc4854e751c519331f1b31f7dd5f91c4638ff1e20f2cfb1ffb5c52c650e189ce12783ce803b8d1e4e081e2" +
            "c711e2bd8403c9366d29e3184ef05b23f419f3b202f97db9b56b37521b1905213cc0512cd71337959d0a23fa35a6fcadc451" +
            "628313e6438b"
        const val WRITTEN =
            "QAAAAN0zqZSLQ+YTg2JRxK38pjX6IwqdlTcT1yxRwDwhBRkbUjdrtbl9+QKy8xn0I1vwThjjKW02yQOEveIRx+KB4OTRuAPoPHgS" +
            "zonhUMZSXPsf+ywP4vGPY8SRX933MRsfMxnFUedUSNwpqqJY6Zet4i2xkonGC+v8hXvJWK33xHKO9OCfi9O7D2gEb0wcJzsoTAHK" +
            "1RnvD0A6Tkbr32a8FtxRK2wDbLyvBOHOoG1itrQbDGRGZrnbfbV/zJ4rLZrnotwbADeFbWqHzSILRLLmfDb2on70tiUnczC/SaNf" +
            "N2y7nCluupkZ9ASvPpghHGubgnQNCkxYizdrvXc58dMfDzC7pda61l1zrfkaefVPGfURHSvYjdWnkZIUctec9JlczS1ARbDeTVqg" +
            "/6KmZwtzwKdwUvMS6aVsIDlF9MRkU7qN0Ei/3xnr+vewRPKzdyyVLGlmvWB3hXnqkWifBph1GZWgkzfQvPB/sHZgg/rJM+/gGI1/" +
            "G9kBoCMi0JUm7JZQAnceR6EY3O/tC59Ps+qI6ySzHRL8x59ZjU3Ojqyp6+rwEUUJir1E8JI4jkAYIBbDr0kmRBCMZEIyyoJ2UaRq" +
            "q4ns1orYLLuuiIMK7t5t62OExeuWq0dw9pj4kDcADLWYNK5bRadR/GiQPsHDu+bifCHZ6D8YeoTmBx5IuEKe0kysn+P0FgEAAQA="
    }
}

/** Robolectric has no AndroidKeyStore. This one keeps what is in it for as long as the test runs. */
private val saved = mutableMapOf<String, Pair<PrivateKey, Certificate>>()

/** The alias is there, but nothing can be read under it. */
private var unreadable = false

private val PASSWORD = "password".toCharArray()

private val made: Pair<PrivateKey, Certificate> by lazy {
    val file = File.createTempFile("adb", ".p12").apply { delete() }
    val keytool = ProcessBuilder(
        "${System.getProperty("java.home")}/bin/keytool", "-genkeypair", "-keystore", file.path, "-storepass", String(PASSWORD),
        "-alias", "adb", "-keyalg", "RSA", "-keysize", "2048", "-dname", "CN=adb",
    ).redirectErrorStream(true).start()
    check(keytool.waitFor() == 0) { keytool.inputStream.bufferedReader().readText() }
    val store = KeyStore.getInstance(file, PASSWORD).also { file.delete() }
    (store.getKey("adb", PASSWORD) as PrivateKey) to store.getCertificate("adb")
}

private class FakeAndroidKeyStore : Provider("AndroidKeyStore", 1.0, "for tests") {
    init {
        put("KeyStore.AndroidKeyStore", FakeStore::class.java.name)
        put("KeyPairGenerator.RSA", FakeGenerator::class.java.name)
    }
}

internal class FakeGenerator : KeyPairGeneratorSpi() {
    override fun initialize(keysize: Int, random: SecureRandom?) = Unit
    override fun initialize(params: AlgorithmParameterSpec?, random: SecureRandom?) = Unit
    override fun generateKeyPair(): KeyPair {
        saved["adb"] = made
        return KeyPair(made.second.publicKey, made.first)
    }
}

internal class FakeStore : KeyStoreSpi() {
    override fun engineLoad(stream: InputStream?, password: CharArray?) = Unit
    override fun engineContainsAlias(alias: String) = alias in saved
    override fun engineGetKey(alias: String, password: CharArray?): Key? = saved[alias]?.first.takeUnless { unreadable }
    override fun engineGetCertificate(alias: String) = saved[alias]?.second.takeUnless { unreadable }
    override fun engineDeleteEntry(alias: String) {
        saved.remove(alias)
    }

    override fun engineGetCertificateChain(alias: String) = saved[alias]?.let { arrayOf(it.second) }
    override fun engineGetCreationDate(alias: String): Date? = null
    override fun engineSetKeyEntry(alias: String, key: Key, password: CharArray?, chain: Array<out Certificate>?) = Unit
    override fun engineSetKeyEntry(alias: String, key: ByteArray, chain: Array<out Certificate>?) = Unit
    override fun engineSetCertificateEntry(alias: String, cert: Certificate) = Unit
    override fun engineAliases() = Collections.enumeration(saved.keys)
    override fun engineSize() = saved.size
    override fun engineIsKeyEntry(alias: String) = alias in saved
    override fun engineIsCertificateEntry(alias: String) = false
    override fun engineGetCertificateAlias(cert: Certificate): String? = null
    override fun engineStore(stream: OutputStream?, password: CharArray?) = Unit
}
