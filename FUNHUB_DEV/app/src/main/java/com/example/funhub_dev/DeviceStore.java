package com.example.funhub_dev;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Remembers devices the admin has found or added, so the list survives restarts. */
public final class DeviceStore {
    private static final String PREFS = "funhub_devices";
    private static final String KEY_DEVICES = "devices";

    private DeviceStore() {
    }

    public static List<DeviceInfo> load(Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_DEVICES, "[]");
        List<DeviceInfo> devices = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject object = array.optJSONObject(i);
                if (object == null) {
                    continue;
                }
                DeviceInfo info = DeviceInfo.fromSaved(object);
                if (!info.ip.isEmpty()) {
                    devices.add(info);
                }
            }
        } catch (Exception ignored) {
            // A damaged store should never stop the app from starting.
        }
        return devices;
    }

    public static void save(Context context, Collection<DeviceInfo> devices) {
        JSONArray array = new JSONArray();
        for (DeviceInfo info : devices) {
            if (info != null && info.ip != null && !info.ip.isEmpty()) {
                array.put(info.toJson());
            }
        }
        context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_DEVICES, array.toString())
                .apply();
    }
}
