package fx.stay5g.network

class ShellResult(val exitCode: Int, val output: String)

/** Runs commands as Android's shell user. Null means the shell can't be reached. */
fun interface Shell {
    suspend fun run(command: String): ShellResult?
}
