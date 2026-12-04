package com.example.funhub_dev;

/** Turns exceptions from the device API into short messages for the UI. */
public final class Errors {
    private Errors() {
    }

    public static String message(Exception e) {
        if (e == null) {
            return "Something went wrong.";
        }
        if (e instanceof SgwClient.UnreachableException) {
            return "Cannot reach the device. Check that this phone is on the same Wi-Fi as the "
                    + "Smart Gateway, and that the device IP address is correct.";
        }
        if (e instanceof SgwClient.DeviceException) {
            SgwClient.DeviceException device = (SgwClient.DeviceException) e;
            if (device.status == 401) {
                return "Your session expired. Sign in to the device again.";
            }
            if (device.status == 403) {
                return device.getMessage();
            }
            if (device.status == 429) {
                return "Too many failed logins. Wait a moment and try again.";
            }
            String message = device.getMessage();
            if (message != null && !message.isEmpty()) {
                return message;
            }
            return "The device rejected the request.";
        }
        String message = e.getMessage();
        return message == null || message.isEmpty() ? "Something went wrong." : message;
    }

    /**
     * Message for the device login dialog. A 401 here means wrong credentials,
     * not an expired session, so the device's own text is kept.
     */
    public static String loginMessage(Exception e) {
        if (e instanceof SgwClient.DeviceException) {
            String message = e.getMessage();
            if (message != null && !message.isEmpty()) {
                return message;
            }
        }
        return message(e);
    }
}
