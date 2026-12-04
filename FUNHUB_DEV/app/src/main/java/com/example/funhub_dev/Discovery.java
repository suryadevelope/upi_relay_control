package com.example.funhub_dev;

import android.content.Context;
import android.net.wifi.WifiManager;

import org.json.JSONObject;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * UDP discovery on port 4210. Broadcasts "SGW_DISCOVER"; each device replies
 * with a small JSON object (sgw, name, mac, fw, serviceEnabled, staIP, apIP).
 */
public final class Discovery {
    private Discovery() {
    }

    public static List<DeviceInfo> scan(Context context, long timeoutMs) throws Exception {
        WifiManager wifi = (WifiManager) context.getApplicationContext()
                .getSystemService(Context.WIFI_SERVICE);
        WifiManager.MulticastLock lock = null;
        if (wifi != null) {
            try {
                lock = wifi.createMulticastLock("funhub-discovery");
                lock.setReferenceCounted(false);
                lock.acquire();
            } catch (Exception ignored) {
                lock = null;
            }
        }

        DatagramSocket socket = null;
        try {
            socket = new DatagramSocket();
            socket.setBroadcast(true);
            socket.setSoTimeout(200);

            List<InetAddress> targets = broadcastTargets();
            byte[] probe = SgwClient.DISCOVER_PROBE.getBytes(StandardCharsets.UTF_8);
            Map<String, DeviceInfo> found = new LinkedHashMap<>();

            long deadline = System.currentTimeMillis() + timeoutMs;
            long nextProbe = 0;
            byte[] buffer = new byte[2048];

            while (System.currentTimeMillis() < deadline) {
                long now = System.currentTimeMillis();
                if (now >= nextProbe) {
                    for (InetAddress target : targets) {
                        try {
                            socket.send(new DatagramPacket(probe, probe.length,
                                    target, SgwClient.DISCOVERY_PORT));
                        } catch (Exception ignored) {
                            // Try the remaining targets.
                        }
                    }
                    nextProbe = now + 800;
                }

                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                try {
                    socket.receive(packet);
                } catch (SocketTimeoutException e) {
                    continue;
                } catch (Exception e) {
                    break;
                }

                String ip = packet.getAddress().getHostAddress();
                try {
                    String text = new String(packet.getData(), 0, packet.getLength(),
                            StandardCharsets.UTF_8);
                    JSONObject object = new JSONObject(text);
                    if (object.optInt("sgw", 0) != 1) {
                        continue;
                    }
                    DeviceInfo info = DeviceInfo.fromJson(object, ip);
                    String key = info.mac == null || info.mac.isEmpty() ? ip : info.mac;
                    found.put(key, info);
                } catch (Exception ignored) {
                    // Ignore unrelated UDP traffic.
                }
            }

            List<DeviceInfo> devices = new ArrayList<>(found.values());
            Collections.sort(devices, (a, b) -> {
                int byName = a.name.toLowerCase(Locale.US)
                        .compareTo(b.name.toLowerCase(Locale.US));
                return byName != 0 ? byName : a.ip.compareTo(b.ip);
            });
            return devices;
        } finally {
            if (socket != null) {
                socket.close();
            }
            if (lock != null) {
                try {
                    lock.release();
                } catch (Exception ignored) {
                    // Already released.
                }
            }
        }
    }

    private static List<InetAddress> broadcastTargets() {
        List<InetAddress> targets = new ArrayList<>();
        try {
            targets.add(InetAddress.getByName("255.255.255.255"));
        } catch (Exception ignored) {
            // No global broadcast available.
        }

        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface network = interfaces.nextElement();
                if (!network.isUp() || network.isLoopback()) {
                    continue;
                }
                for (InterfaceAddress address : network.getInterfaceAddresses()) {
                    if (address.getAddress() instanceof Inet4Address
                            && address.getBroadcast() != null) {
                        InetAddress broadcast = address.getBroadcast();
                        boolean exists = false;
                        for (InetAddress target : targets) {
                            if (target.equals(broadcast)) {
                                exists = true;
                                break;
                            }
                        }
                        if (!exists) {
                            targets.add(broadcast);
                        }
                    }
                }
            }
        } catch (Exception ignored) {
            // The global broadcast is still attempted.
        }
        return targets;
    }
}
