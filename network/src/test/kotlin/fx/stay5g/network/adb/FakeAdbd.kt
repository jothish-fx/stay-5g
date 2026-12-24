package fx.stay5g.network.adb

import java.io.Closeable
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder.LITTLE_ENDIAN
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.util.concurrent.CopyOnWriteArrayList
import javax.crypto.AEADBadTagException
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager
import kotlin.concurrent.thread
import org.conscrypt.Conscrypt

/** Android's side of wireless debugging, over real sockets and real encryption, as far as pairing needs it. */
internal class FakeAdbd(private val code: String = "123456") : Closeable {
    val commands = CopyOnWriteArrayList<String>()
    val pairedNames = CopyOnWriteArrayList<String>()
    var answer: (String) -> String = { "" }

    /** The real one saves a new key a moment after it says that pairing worked. */
    var refusesFirst = 0
    private val pairedKeys = CopyOnWriteArrayList<String>()
    private val pairing = listen(::pair)
    private val connect = listen(::serve)

    val pairingPort get() = pairing.localPort
    val connectPort get() = connect.localPort

    fun closeDialog() = pairing.close()

    override fun close() {
        pairing.close()
        connect.close()
    }

    private fun pair(plain: Socket) {
        val line = plain.secured { }
        val input = DataInputStream(line.inputStream)
        fun send(type: Int, bytes: ByteArray) =
            line.outputStream.write(ByteBuffer.allocate(6 + bytes.size).put(1).put(type.toByte()).putInt(bytes.size).put(bytes).array())
        fun receive(type: Int): ByteArray {
            check(input.readByte().toInt() == 1 && input.readByte().toInt() == type)
            return ByteArray(input.readInt()).also(input::readFully)
        }

        val spake = ServerSpake2(code.toByteArray() + exportTestKey(line))
        val theirs = receive(0)
        send(0, spake.message)
        val cipher = PairingCipher(spake.key(theirs))
        send(1, cipher.encrypt(ByteArray(8192)))
        val info = try {
            cipher.decrypt(receive(1))
        } catch (_: AEADBadTagException) {
            return
        }
        check(info.size == 8192 && info[0].toInt() == 0)
        val (key, name) = String(info, 1, info.size - 1).substringBefore('\u0000').split(' ', limit = 2)
        pairedKeys += key
        pairedNames += name
    }

    private fun serve(plain: Socket) {
        val hello = plain.receive()
        check(hello.command == "CNXN")
        plain.send("STLS", 0x01000000, 0)
        check(plain.receive().command == "STLS")
        val line = plain.secured { key -> if (key !in pairedKeys || refusesFirst-- > 0) throw CertificateException("not paired") }
        line.send("CNXN", 0x01000001, 4096, "device::")
        val open = line.receive()
        check(open.command == "OPEN")
        val command = open.text.removePrefix("shell:").trimEnd('\u0000')
        commands += command
        line.send("OKAY", 7, open.first)
        // In two pieces, as long answers come.
        answer(command).chunked(3).forEach {
            line.send("WRTE", 7, open.first, it)
            check(line.receive().command == "OKAY")
        }
        line.send("CLSE", 7, open.first)
    }

    private fun listen(serve: (Socket) -> Unit) = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")).also { server ->
        thread(isDaemon = true) {
            while (!server.isClosed) {
                try {
                    val socket = server.accept()
                    thread(isDaemon = true) {
                        try {
                            socket.use(serve)
                        } catch (_: IOException) {
                            // The app hung up, such as after looking which port this is.
                        }
                    }
                } catch (_: IOException) {
                    return@thread
                }
            }
        }
    }

    private fun Socket.secured(admit: (String) -> Unit): SSLSocket {
        val context = SSLContext.getInstance("TLSv1.3")
        val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(store, PASSWORD) }
        val trust = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
                admit((chain[0].publicKey as RSAPublicKey).toAdbFormat())

            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = error("this is the server")
            override fun getAcceptedIssuers() = emptyArray<X509Certificate>()
        }
        context.init(keys.keyManagers, arrayOf(trust), null)
        return (context.socketFactory.createSocket(this, "127.0.0.1", port, true) as SSLSocket).apply {
            useClientMode = false
            needClientAuth = true
            startHandshake()
        }
    }

    private class Received(val command: String, val first: Int, val text: String)

    private fun Socket.receive(): Received {
        val input = DataInputStream(getInputStream())
        val head = ByteArray(24).also(input::readFully)
        val numbers = ByteBuffer.wrap(head).order(LITTLE_ENDIAN)
        return Received(String(head, 0, 4), numbers.getInt(4), String(ByteArray(numbers.getInt(12)).also(input::readFully)))
    }

    private fun Socket.send(command: String, first: Int, second: Int, text: String = "") {
        val number = ByteBuffer.wrap(command.toByteArray()).order(LITTLE_ENDIAN).getInt()
        val bytes = text.toByteArray()
        getOutputStream().write(
            ByteBuffer.allocate(24 + bytes.size).order(LITTLE_ENDIAN)
                .putInt(number).putInt(first).putInt(second).putInt(bytes.size).putInt(0).putInt(number.inv()).put(bytes).array(),
        )
    }
}

/** The other side of [Spake2], with the two fixed points the other way round. */
private class ServerSpake2(password: ByteArray) {
    private val hash = sha512(password)
    private val scalar = generateSequence(hash.toLittleEndianNumber().mod(ORDER)) { it + ORDER }.first { it.toInt() and 7 == 0 }
    private val secret = 123456789.toBigInteger() * 8.toBigInteger()
    val message = (Point.BASE * secret + Point.from("edwards25519 point generation seed (N)") * scalar).encode()

    fun key(theirMessage: ByteArray): ByteArray {
        val mask = Point.from("edwards25519 point generation seed (M)") * scalar
        val shared = ((checkNotNull(Point.decode(theirMessage)) - mask) * secret).encode()
        val parts = listOf("adb pair client\u0000".toByteArray(), "adb pair server\u0000".toByteArray(), theirMessage, message, shared, hash)
        return sha512(*parts.flatMap { listOf(ByteBuffer.allocate(8).order(LITTLE_ENDIAN).putLong(it.size.toLong()).array(), it) }.toTypedArray())
    }

    private fun sha512(vararg parts: ByteArray) = MessageDigest.getInstance("SHA-512").run {
        parts.forEach(::update)
        digest()
    }
}

/** Android's own way to do this needs a real Android. */
internal fun exportTestKey(line: SSLSocket): ByteArray = Conscrypt.exportKeyingMaterial(line, "adb-label\u0000", null, 64)

private val PASSWORD = "password".toCharArray()

/** Made anew for each run, so that no private key is kept in the repository. */
private val store: KeyStore by lazy {
    val file = File.createTempFile("adb", ".p12").apply { delete() }
    val made = ProcessBuilder(
        "${System.getProperty("java.home")}/bin/keytool", "-genkeypair", "-keystore", file.path, "-storepass", String(PASSWORD),
        "-alias", "adb", "-keyalg", "RSA", "-keysize", "2048", "-dname", "CN=adb",
    ).redirectErrorStream(true).start()
    check(made.waitFor() == 0) { made.inputStream.bufferedReader().readText() }
    KeyStore.getInstance(file, PASSWORD).also { file.delete() }
}

internal fun testKey(onForget: () -> Unit) =
    AdbKey(store.getCertificate("adb") as X509Certificate, store.getKey("adb", PASSWORD) as PrivateKey, onForget)
