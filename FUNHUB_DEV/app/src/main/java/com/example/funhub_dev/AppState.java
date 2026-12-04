package com.example.funhub_dev;

import android.content.Context;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Process-wide device list and logged-in API clients. */
public final class AppState {
    private static AppState instance;

    public final Map<String, DeviceInfo> devices = new LinkedHashMap<>();
    public final Map<String, SgwClient> clients = new LinkedHashMap<>();

    private AppState() {
    }

    public static synchronized AppState get(Context context) {
        if (instance == null) {
            instance = new AppState();
            List<DeviceInfo> saved = DeviceStore.load(context);
            for (DeviceInfo info : saved) {
                instance.devices.put(info.ip, info);
            }
        }
        return instance;
    }

    public SgwClient client(DeviceInfo info) {
        SgwClient client = clients.get(info.ip);
        if (client == null) {
            client = new SgwClient(info.ip, info.port);
            clients.put(info.ip, client);
        }
        return client;
    }

    public void remember(Context context) {
        DeviceStore.save(context, devices.values());
    }

    public void forget(String ip) {
        devices.remove(ip);
        clients.remove(ip);
    }

    public void clearSessions() {
        clients.clear();
    }

    public Collection<DeviceInfo> allDevices() {
        return devices.values();
    }
}
