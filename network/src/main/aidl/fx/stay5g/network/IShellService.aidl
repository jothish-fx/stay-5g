package fx.stay5g.network;

interface IShellService {
    /** Shizuku calls this to stop the service. The number is fixed by Shizuku. */
    void destroy() = 16777114;

    /** Returns the exit code, then what the command printed. */
    String[] run(String command) = 1;
}
