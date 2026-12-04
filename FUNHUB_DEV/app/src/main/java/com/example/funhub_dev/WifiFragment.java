package com.example.funhub_dev;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class WifiFragment extends Fragment {
    private static final String ARG_IP = "ip";

    private String ip;
    private MainActivity activity;
    private WifiAdapter adapter;
    private RecyclerView recycler;
    private TextView current;
    private TextView noNetworks;
    private TextView message;
    private TextInputLayout tilSsid;
    private TextInputLayout tilPassword;
    private MaterialButton scanButton;
    private MaterialButton saveButton;
    private ProgressBar progress;

    private boolean scanning;
    private boolean loadingCurrent;
    private boolean loadedOnce;

    public static WifiFragment newInstance(String ip) {
        WifiFragment fragment = new WifiFragment();
        Bundle args = new Bundle();
        args.putString(ARG_IP, ip);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ip = requireArguments().getString(ARG_IP, "");
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_wifi, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        activity = (MainActivity) requireActivity();

        current = view.findViewById(R.id.tvCurrentWifi);
        noNetworks = view.findViewById(R.id.tvNoNetworks);
        message = view.findViewById(R.id.tvWifiMessage);
        tilSsid = view.findViewById(R.id.tilSsid);
        tilPassword = view.findViewById(R.id.tilWifiPassword);
        scanButton = view.findViewById(R.id.btnScanWifi);
        saveButton = view.findViewById(R.id.btnSaveWifi);
        progress = view.findViewById(R.id.wifiScanProgress);

        adapter = new WifiAdapter(requireContext(), network -> {
            if (tilSsid.getEditText() != null) {
                tilSsid.getEditText().setText(network.ssid);
            }
            tilSsid.setError(null);
            tilPassword.setError(null);
            if (network.secured && tilPassword.getEditText() != null) {
                tilPassword.getEditText().requestFocus();
            }
        });
        recycler = view.findViewById(R.id.networksList);
        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        recycler.setAdapter(adapter);

        scanButton.setOnClickListener(v -> scanNetworks());
        saveButton.setOnClickListener(v -> saveWifi());

        loadCurrent();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (loadedOnce) {
            loadCurrent();
        }
    }

    private void loadCurrent() {
        if (loadingCurrent) {
            return;
        }
        loadingCurrent = true;
        activity.runDeviceTask(ip, SgwClient::getConfig, config -> {
            loadingCurrent = false;
            if (!isAdded()) {
                return;
            }
            loadedOnce = true;
            renderCurrent(config);
        }, e -> {
            loadingCurrent = false;
            if (isAdded()) {
                showMessage(Errors.message(e));
            }
        });
    }

    private void renderCurrent(JSONObject config) {
        String ssid = config.optString("wifiSsid", "");
        boolean connected = config.optBoolean("wifiConnected", false);
        String wifiIp = config.optString("wifiIP", "");
        String hotspot = config.optString("hotspotSsid", "");

        StringBuilder text = new StringBuilder();
        if (ssid.isEmpty()) {
            text.append("Not configured");
        } else {
            text.append(ssid);
            text.append(connected ? " · connected" : " · offline");
            if (!wifiIp.isEmpty()) {
                text.append(" · ").append(wifiIp);
            }
        }
        if (!hotspot.isEmpty()) {
            text.append("\nHotspot: ").append(hotspot);
        }
        current.setText(text.toString());
    }

    private void scanNetworks() {
        if (scanning || !isAdded()) {
            return;
        }
        scanning = true;
        scanButton.setEnabled(false);
        progress.setVisibility(View.VISIBLE);
        noNetworks.setVisibility(View.GONE);

        activity.runDeviceTask(ip, client -> {
            JSONArray array = client.wifiScan();
            List<WifiNetwork> networks = new ArrayList<>();
            for (int i = 0; i < array.length(); i++) {
                JSONObject object = array.optJSONObject(i);
                if (object != null) {
                    networks.add(WifiNetwork.fromJson(object));
                }
            }
            networks.sort((a, b) -> Integer.compare(b.rssi, a.rssi));
            return networks;
        }, networks -> {
            scanning = false;
            if (!isAdded()) {
                return;
            }
            scanButton.setEnabled(true);
            progress.setVisibility(View.GONE);
            adapter.submit(networks);
            boolean empty = networks.isEmpty();
            noNetworks.setVisibility(empty ? View.VISIBLE : View.GONE);
            noNetworks.setText("No networks found. Tap Scan networks again.");
            recycler.setVisibility(empty ? View.GONE : View.VISIBLE);
            if (!empty) {
                showMessage("Found " + networks.size()
                        + " network(s). Tap one to fill the Wi-Fi name.");
            }
        }, e -> {
            scanning = false;
            if (!isAdded()) {
                return;
            }
            scanButton.setEnabled(true);
            progress.setVisibility(View.GONE);
            noNetworks.setVisibility(View.VISIBLE);
            noNetworks.setText("Scan failed.");
            showMessage(Errors.message(e));
        });
    }

    private void saveWifi() {
        if (!isAdded()) {
            return;
        }
        String ssid = textOf(tilSsid).trim();
        String password = passwordOf(tilPassword);
        if (ssid.isEmpty()) {
            tilSsid.setError("Enter the Wi-Fi name, or tap Scan networks and pick one.");
            return;
        }
        if (ssid.length() > 32) {
            tilSsid.setError("Wi-Fi name must be at most 32 characters.");
            return;
        }
        if (password.length() > 64) {
            tilPassword.setError("Wi-Fi password must be at most 64 characters.");
            return;
        }
        tilSsid.setError(null);
        tilPassword.setError(null);
        saveButton.setEnabled(false);
        showMessage("Saving Wi-Fi and asking the device to connect…");

        activity.runDeviceTask(ip, client -> client.setWifi(ssid, password), result -> {
            if (!isAdded()) {
                return;
            }
            saveButton.setEnabled(true);
            if (tilPassword.getEditText() != null) {
                tilPassword.getEditText().setText("");
            }
            showMessage("Wi-Fi saved. The device is connecting to \"" + ssid + "\". "
                    + "If you were using its hotspot, this connection will drop.");
            Toast.makeText(requireContext(), "Wi-Fi saved", Toast.LENGTH_SHORT).show();
        }, e -> {
            if (!isAdded()) {
                return;
            }
            saveButton.setEnabled(true);
            showMessage(Errors.message(e));
        });
    }

    private void showMessage(String text) {
        if (message == null) {
            return;
        }
        message.setText(text);
        message.setVisibility(View.VISIBLE);
    }

    private static String textOf(TextInputLayout layout) {
        if (layout.getEditText() == null || layout.getEditText().getText() == null) {
            return "";
        }
        return layout.getEditText().getText().toString();
    }

    private static String passwordOf(TextInputLayout layout) {
        if (layout.getEditText() == null || layout.getEditText().getText() == null) {
            return "";
        }
        return layout.getEditText().getText().toString();
    }
}
