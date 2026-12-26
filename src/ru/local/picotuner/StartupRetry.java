package ru.local.picotuner;

/** One retry budget per cold launch. Missing logs and menu scaling are never failures. */
final class StartupRetry {
    private boolean consumed;

    synchronized boolean claim(boolean enabled, boolean confirmedFailure, boolean sameLaunch,
            int expectedPid, int actualPid, long ageMillis) {
        if (consumed || !enabled || !confirmedFailure || !sameLaunch || expectedPid <= 0
                || expectedPid != actualPid || ageMillis < 0 || ageMillis > 6000) return false;
        consumed = true;
        return true;
    }
}
