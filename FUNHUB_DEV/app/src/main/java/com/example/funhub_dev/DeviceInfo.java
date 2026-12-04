package com.example.funhub_dev;

import org.json.JSONException;
import org.json.JSONObject;

/** One Smart Gateway device, from discovery, the info endpoint, or saved storage. */
public class DeviceInfo {
    public String ip = "";
    public int port = SgwClient.API_PORT;
    public String name = "Smart Gateway";
    public String mac = "";
    public String fw = "";
    public String staIP = "";
    public String apIP = "";
    public boolean serviceEnabled = true;
    public boolean online;

    public static DeviceInfo fromJson(JSONObject object, String ip) {
        DeviceInfo info = new DeviceInfo();
        info.ip = ip;
        info.port = object.optInt("port", SgwClient.API_PORT);
        info.name = object.optString("name", "Smart Gateway");
        info.mac = object.optString("mac", "");
        info.fw = object.optString("fw", "");
        info.staIP = object.optString("staIP", "");
        info.apIP = object.optString("apIP", "");
        info.serviceEnabled = object.optBoolean("serviceEnabled", true);
        info.online = true;
        return info;
    }

    public JSONObject toJson() {
        JSONObject object = new JSONObject();
        try {
            object.put("ip", ip);
            object.put("port", port);
            object.put("name", name);
            object.put("mac", mac);
            object.put("fw", fw);
            object.put("serviceEnabled", serviceEnabled);
        } catch (JSONException ignored) {
            // Values are primitives and strings.
        }
        return object;
    }

    public static DeviceInfo fromSaved(JSONObject object) {
        DeviceInfo info = new DeviceInfo();
        info.ip = object.optString("ip", "");
        info.port = object.optInt("port", SgwClient.API_PORT);
        info.name = object.optString("name", "Smart Gateway");
        info.mac = object.optString("mac", "");
        info.fw = object.optString("fw", "");
        info.serviceEnabled = object.optBoolean("serviceEnabled", true);
        info.online = false;
        return info;
    }

    public String wifiLabel() {
        if (!staIP.isEmpty()) {
            return staIP;
        }
        return online ? "Wi-Fi offline" : "Not scanned";
    }

    public String initial() {
        String value = name == null ? "" : name.trim();
        return value.isEmpty() ? "?" : value.substring(0, 1).toUpperCase();
    }
}
