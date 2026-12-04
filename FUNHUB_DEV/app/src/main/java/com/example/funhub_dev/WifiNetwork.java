package com.example.funhub_dev;

import org.json.JSONObject;

/** One Wi-Fi network from the device's hotspot-only scan. */
public class WifiNetwork {
    public String ssid = "";
    public int rssi = -100;
    public boolean secured;

    public static WifiNetwork fromJson(JSONObject object) {
        WifiNetwork network = new WifiNetwork();
        network.ssid = object.optString("ssid", "");
        network.rssi = object.optInt("rssi", -100);
        network.secured = object.optBoolean("secured", false);
        return network;
    }

    public String signalLabel() {
        if (rssi >= -55) {
            return "Excellent";
        }
        if (rssi >= -70) {
            return "Good";
        }
        if (rssi >= -80) {
            return "Fair";
        }
        return "Weak";
    }
}
