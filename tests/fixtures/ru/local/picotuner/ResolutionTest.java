package ru.local.picotuner;

import java.util.Arrays;
import org.json.JSONObject;

public class ResolutionTest {
    private interface Operation { void run() throws Exception; }

    private static void fails(Operation operation) throws Exception {
        try {
            operation.run();
        } catch (Exception expected) {
            return;
        }
        throw new AssertionError("Expected failure");
    }

    private static void expect(String... values) throws Exception {
        if (!Arrays.equals(ResolutionSettings.read(), values)) {
            throw new AssertionError("Unexpected properties: " + Arrays.toString(ResolutionSettings.read()));
        }
    }

    public static void main(String[] args) throws Exception {
        Shell.reset("1504", "1600", "", "");
        JSONObject original = ResolutionSettings.snapshot();
        ResolutionSettings.apply(original, 1920);
        expect("1920", "1920", "1920", "1920");
        ResolutionSettings.apply(original, 0);
        expect("1504", "1600", "", "");

        Shell.failAfter = 2;
        fails(() -> ResolutionSettings.apply(original, 2048));
        expect("1504", "1600", "", "");

        Shell.ignoreNextWrite = true;
        fails(() -> ResolutionSettings.apply(original, 2048));
        expect("1504", "1600", "", "");

        JSONObject invalid = new JSONObject().put("width", "1920; bad")
                .put("height", "1920").put("ovr_width", "").put("ovr_height", "");
        fails(() -> ResolutionSettings.apply(invalid, 0));
        // A rollback is allowed, but the injected invalid value must never reach the service.
        expect("1504", "1600", "", "");
        fails(() -> ResolutionSettings.apply(original, 9999));
        Shell.incompleteRead = true;
        fails(() -> ResolutionSettings.snapshot());
        Shell.incompleteRead = false;
        expect("1504", "1600", "", "");
        System.out.println("Resolution transactions: PASS (write, empty/non-square restore, partial failure, verification, validation, incomplete read)");
    }
}
