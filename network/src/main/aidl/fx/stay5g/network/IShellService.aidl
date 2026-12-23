package fx.stay5g.network;

interface IShellService {
    /** Shizuku calls this to stop the service. The number is fixed by Shizuku. */
    void destroy() = 16777114;

    /** Returns the exit code, then what the command printed. */
    String[] run(String command) = 1;

    /** The network types left by the phone's own battery rule, or -1 when it can't be read. */
    long batteryRule(int subscriptionId) = 2;

    boolean setBatteryRule(int subscriptionId, long networkTypes) = 3;

    /** 1 when calls may use 5G, 0 when not, or -1 when it can't be read. */
    int callsOver5g(int subscriptionId) = 4;

    /** False when the phone has no such setting. */
    boolean setCallsOver5g(int subscriptionId, boolean on) = 5;
}
