package fx.stay5g.network

import java.io.File
import kotlin.system.exitProcess

/** Shizuku runs this in a separate process, as Android's shell user. */
class ShellService : IShellService.Stub() {
    override fun run(command: String): Array<String> {
        val process = ProcessBuilder("sh", "-c", command).redirectError(File("/dev/null")).start()
        process.outputStream.close()
        val output = process.inputStream.bufferedReader().readText()
        return arrayOf(process.waitFor().toString(), output)
    }

    override fun destroy(): Unit = exitProcess(0)
}
