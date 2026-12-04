package com.example.funhub_dev;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Client for the Smart Gateway local admin API (port 8080).
 *
 * Login is challenge-response: the device sends a nonce, this client returns
 * HMAC-SHA256(password, "user:nonce"). The password is never sent.
 */
public class SgwClient {
    public static final int DISCOVERY_PORT = 4210;
    public static final int API_PORT = 8080;
    public static final String DISCOVER_PROBE = "SGW_DISCOVER";

    public static class DeviceException extends Exception {
        public final int status;

        public DeviceException(int status, String message) {
            super(message);
            this.status = status;
        }
    }

    public static class UnreachableException extends Exception {
        public UnreachableException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    private final String host;
    private final int port;
    private final int timeoutMs;
    private String token;
    private boolean defaultCredentials;

    public SgwClient(String host) {
        this(host, API_PORT, 6000);
    }

    public SgwClient(String host, int port) {
        this(host, port, 6000);
    }

    public SgwClient(String host, int port, int timeoutMs) {
        this.host = host;
        this.port = port;
        this.timeoutMs = timeoutMs;
    }

    public String getHost() {
        return host;
    }

    public boolean hasToken() {
        return token != null && !token.isEmpty();
    }

    public void clearToken() {
        token = null;
    }

    public boolean usesDefaultCredentials() {
        return defaultCredentials;
    }

    public static String computeProof(String user, String password, String nonce) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(password.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal((user + ":" + nonce).getBytes(StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                out.append(String.format("%02x", b & 0xff));
            }
            return out.toString();
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 is not available", e);
        }
    }

    // ----- low level -------------------------------------------------------

    private String requestText(String method, String path, JSONObject body, boolean auth)
            throws DeviceException, UnreachableException {
        HttpURLConnection connection = null;
        try {
            URL url = new URL("http://" + host + ":" + port + path);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod(method);
            connection.setConnectTimeout(timeoutMs);
            connection.setReadTimeout(timeoutMs);
            connection.setUseCaches(false);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Connection", "close");

            if (auth) {
                if (!hasToken()) {
                    throw new DeviceException(401, "Not logged in");
                }
                connection.setRequestProperty("Authorization", "Bearer " + token);
            }

            if (body != null) {
                byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                connection.setFixedLengthStreamingMode(payload.length);
                try (OutputStream out = connection.getOutputStream()) {
                    out.write(payload);
                }
            }

            int code = connection.getResponseCode();
            InputStream stream = code >= 400 ? connection.getErrorStream() : connection.getInputStream();
            String text = readAll(stream);

            if (code >= 400) {
                String message = "HTTP " + code;
                try {
                    JSONObject error = new JSONObject(text);
                    if (error.has("error")) {
                        message = error.optString("error", message);
                    }
                } catch (JSONException ignored) {
                    // Keep the HTTP status message.
                }
                throw new DeviceException(code, message);
            }
            return text;
        } catch (DeviceException e) {
            throw e;
        } catch (IOException e) {
            throw new UnreachableException("Cannot reach " + host + ":" + port, e);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private JSONObject requestObject(String method, String path, JSONObject body, boolean auth)
            throws DeviceException, UnreachableException {
        String text = requestText(method, path, body, auth);
        try {
            return text == null || text.isEmpty() ? new JSONObject() : new JSONObject(text);
        } catch (JSONException e) {
            throw new DeviceException(-1, "The device returned an unexpected response.");
        }
    }

    private JSONArray requestArray(String method, String path, boolean auth)
            throws DeviceException, UnreachableException {
        String text = requestText(method, path, null, auth);
        try {
            return text == null || text.isEmpty() ? new JSONArray() : new JSONArray(text);
        } catch (JSONException e) {
            throw new DeviceException(-1, "The device returned an unexpected response.");
        }
    }

    private static String readAll(InputStream stream) throws IOException {
        if (stream == null) {
            return "";
        }
        try (InputStream in = stream; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    // ----- session ---------------------------------------------------------

    public JSONObject info() throws DeviceException, UnreachableException {
        return requestObject("GET", "/api/v1/info", null, false);
    }

    public JSONObject login(String user, String password)
            throws DeviceException, UnreachableException {
        JSONObject challenge = requestObject("GET", "/api/v1/auth/challenge", null, false);
        String nonce = challenge.optString("nonce", "");
        if (nonce.isEmpty()) {
            throw new DeviceException(-1, "The device did not return a login challenge.");
        }

        JSONObject body = new JSONObject();
        try {
            body.put("user", user);
            body.put("proof", computeProof(user, password, nonce));
        } catch (JSONException e) {
            throw new DeviceException(-1, "Could not build the login request.");
        }

        JSONObject reply = requestObject("POST", "/api/v1/auth/login", body, false);
        String newToken = reply.optString("token", "");
        if (newToken.isEmpty()) {
            throw new DeviceException(-1, "The device did not return a session token.");
        }
        token = newToken;
        defaultCredentials = reply.optBoolean("defaultCredentials", false);
        return reply;
    }

    public void logout() {
        if (!hasToken()) {
            return;
        }
        try {
            requestObject("POST", "/api/v1/auth/logout", new JSONObject(), true);
        } catch (Exception ignored) {
            // Best effort only.
        } finally {
            token = null;
        }
    }

    // ----- status and configuration ---------------------------------------

    public JSONObject status() throws DeviceException, UnreachableException {
        return requestObject("GET", "/api/v1/status", null, true);
    }

    public JSONObject getConfig() throws DeviceException, UnreachableException {
        JSONObject config = requestObject("GET", "/api/v1/config", null, true);
        defaultCredentials = config.optBoolean("defaultCredentials", defaultCredentials);
        return config;
    }

    public JSONObject setConfig(JSONObject fields) throws DeviceException, UnreachableException {
        return requestObject("POST", "/api/v1/config", fields, true);
    }

    public JSONObject setService(boolean enabled) throws DeviceException, UnreachableException {
        JSONObject body = new JSONObject();
        try {
            body.put("enabled", enabled);
        } catch (JSONException ignored) {
            // Cannot happen with a boolean value.
        }
        return requestObject("POST", "/api/v1/service", body, true);
    }

    public JSONObject relayTest(int seconds) throws DeviceException, UnreachableException {
        JSONObject body = new JSONObject();
        try {
            body.put("seconds", seconds);
        } catch (JSONException ignored) {
            // Cannot happen with an int value.
        }
        return requestObject("POST", "/api/v1/relay/test", body, true);
    }

    public JSONObject relayOff() throws DeviceException, UnreachableException {
        return requestObject("POST", "/api/v1/relay/off", new JSONObject(), true);
    }

    public JSONObject cancelPayment() throws DeviceException, UnreachableException {
        return requestObject("POST", "/api/v1/payment/cancel", new JSONObject(), true);
    }

    public JSONObject restart() throws DeviceException, UnreachableException {
        return requestObject("POST", "/api/v1/restart", new JSONObject(), true);
    }

    public JSONArray transactions() throws DeviceException, UnreachableException {
        return requestArray("GET", "/api/v1/transactions", true);
    }

    // ----- hotspot-only Wi-Fi settings ------------------------------------

    public JSONArray wifiScan() throws DeviceException, UnreachableException {
        return requestArray("GET", "/api/v1/wifi/scan", true);
    }

    public JSONObject setWifi(String ssid, String password)
            throws DeviceException, UnreachableException {
        JSONObject body = new JSONObject();
        try {
            body.put("ssid", ssid);
            body.put("pass", password);
        } catch (JSONException ignored) {
            // Cannot happen with string values.
        }
        return requestObject("POST", "/api/v1/wifi", body, true);
    }
}
