package ru.local.picotuner;

public class StartupRetryTest {
    private static void reject(boolean enabled, boolean failed, boolean same, int expected, int actual, long age) {
        if (new StartupRetry().claim(enabled, failed, same, expected, actual, age)) {
            throw new AssertionError("Unsafe retry accepted");
        }
    }

    public static void main(String[] args) {
        reject(false, true, true, 42, 42, 100);
        reject(true, false, true, 42, 42, 100); // No logs or menu scaling is not property failure.
        reject(true, true, false, 42, 42, 100);
        reject(true, true, true, 0, 0, 100);
        reject(true, true, true, 42, 43, 100);
        reject(true, true, true, 42, 42, -1);
        reject(true, true, true, 42, 42, 6001);
        StartupRetry budget = new StartupRetry();
        if (!budget.claim(true, true, true, 42, 42, 100)) throw new AssertionError("Valid retry rejected");
        if (budget.claim(true, true, true, 42, 42, 200)) throw new AssertionError("Second retry accepted");
        System.out.println("Startup retry: PASS (one shot, evidence, enabled, PID, generation, deadline)");
    }
}
