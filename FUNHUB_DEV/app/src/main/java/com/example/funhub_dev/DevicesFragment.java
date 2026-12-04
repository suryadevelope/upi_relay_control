package com.example.funhub_dev;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class DevicesFragment extends Fragment {
    public interface Listener {
        void onDeviceSelected(DeviceInfo info);

        void onLogoutApp();
    }

    private Listener listener;
    private DevicesAdapter adapter;
    private RecyclerView recycler;
    private View emptyState;
    private TextView status;
    private ProgressBar progress;
    private MaterialButton scanButton;
    private MaterialButton addButton;
    private boolean scanning;
    private long lastScanMs;

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        if (context instanceof Listener) {
            listener = (Listener) context;
        } else {
            throw new IllegalStateException("MainActivity must implement DevicesFragment.Listener");
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_devices, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        MaterialToolbar toolbar = view.findViewById(R.id.toolbar);
        toolbar.inflateMenu(R.menu.menu_devices);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_logout) {
                confirmLogout();
                return true;
            }
            return false;
        });

        recycler = view.findViewById(R.id.devicesList);
        emptyState = view.findViewById(R.id.emptyState);
        status = view.findViewById(R.id.tvScanStatus);
        progress = view.findViewById(R.id.scanProgress);
        scanButton = view.findViewById(R.id.btnScan);
        addButton = view.findViewById(R.id.btnAddIp);

        adapter = new DevicesAdapter(requireContext(), new DevicesAdapter.Listener() {
            @Override
            public void onDeviceClick(DeviceInfo info) {
                listener.onDeviceSelected(info);
            }

            @Override
            public void onDeviceLongClick(DeviceInfo info) {
                confirmForget(info);
            }
        });
        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        recycler.setAdapter(adapter);

        scanButton.setOnClickListener(v -> startScan(true));
        addButton.setOnClickListener(v -> showAddDialog());
        render();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (System.currentTimeMillis() - lastScanMs > 5000) {
            startScan(false);
        }
    }

    public void startScan(boolean userInitiated) {
        if (!isAdded() || scanning) {
            return;
        }
        MainActivity activity = (MainActivity) requireActivity();
        activity.ensureLocalNetworkAccess(() -> startScanNow(userInitiated), e -> {
            status.setText(Errors.message(e));
        });
    }

    private void startScanNow(boolean userInitiated) {
        if (!isAdded() || scanning) {
            return;
        }
        scanning = true;
        lastScanMs = System.currentTimeMillis();
        status.setText(R.string.devices_scanning);
        progress.setVisibility(View.VISIBLE);
        scanButton.setEnabled(false);

        Context context = requireContext().getApplicationContext();
        AppExecutors.io(() -> {
            try {
                List<DeviceInfo> found = Discovery.scan(context, 2500);
                AppExecutors.main(() -> {
                    if (!isAdded()) {
                        return;
                    }
                    scanning = false;
                    progress.setVisibility(View.GONE);
                    scanButton.setEnabled(true);
                    applyScanResults(found);
                });
            } catch (Exception e) {
                AppExecutors.main(() -> {
                    if (!isAdded()) {
                        return;
                    }
                    scanning = false;
                    progress.setVisibility(View.GONE);
                    scanButton.setEnabled(true);
                    status.setText("Scan failed: " + Errors.message(e));
                    if (userInitiated) {
                        ((MainActivity) requireActivity()).showErrorDialog(e);
                    }
                });
            }
        });
    }

    private void applyScanResults(List<DeviceInfo> found) {
        MainActivity activity = (MainActivity) requireActivity();
        AppState state = activity.state();
        for (DeviceInfo saved : state.allDevices()) {
            saved.online = false;
        }
        for (DeviceInfo info : found) {
            state.devices.put(info.ip, info);
        }
        state.remember(requireContext());
        render();
        if (found.isEmpty()) {
            status.setText("No devices replied. Tap Scan network again or add one by IP.");
        } else {
            status.setText("Found " + found.size() + " device(s). Tap one to connect.");
        }
    }

    private void render() {
        if (!isAdded()) {
            return;
        }
        MainActivity activity = (MainActivity) requireActivity();
        List<DeviceInfo> devices = new ArrayList<>(activity.state().allDevices());
        devices.sort(Comparator
                .comparing((DeviceInfo info) -> !info.online)
                .thenComparing(info -> info.name == null ? "" : info.name.toLowerCase())
                .thenComparing(info -> info.ip));
        adapter.submit(devices);
        emptyState.setVisibility(devices.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void showAddDialog() {
        View view = getLayoutInflater().inflate(R.layout.dialog_add_device, null, false);
        TextInputLayout tilIp = view.findViewById(R.id.tilAddIp);
        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.add_device_title)
                .setView(view)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_connect, null)
                .create();
        dialog.setOnShowListener(d -> {
            Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            positive.setOnClickListener(v -> {
                String ip = tilIp.getEditText() == null ? ""
                        : tilIp.getEditText().getText().toString().trim();
                if (ip.isEmpty() || ip.contains(" ")) {
                    tilIp.setError("Enter a device IP address, for example 192.168.1.50.");
                    return;
                }
                tilIp.setError(null);
                positive.setEnabled(false);
                positive.setText("Connecting…");
                connectTo(ip, dialog, positive);
            });
        });
        dialog.show();
    }

    private void connectTo(String ip, AlertDialog dialog, Button positive) {
        MainActivity activity = (MainActivity) requireActivity();
        activity.ensureLocalNetworkAccess(() -> connectToNow(ip, dialog, positive), e -> {
            progress.setVisibility(View.GONE);
            positive.setEnabled(true);
            positive.setText(R.string.action_connect);
            TextInputLayout tilIp = dialog.findViewById(R.id.tilAddIp);
            if (tilIp != null) {
                tilIp.setError(Errors.message(e));
            }
        });
    }

    private void connectToNow(String ip, AlertDialog dialog, Button positive) {
        status.setText("Connecting to " + ip + "…");
        progress.setVisibility(View.VISIBLE);
        AppExecutors.io(() -> {
            try {
                SgwClient client = new SgwClient(ip);
                JSONObject info = client.info();
                DeviceInfo device = DeviceInfo.fromJson(info, ip);
                AppExecutors.main(() -> {
                    if (!isAdded()) {
                        return;
                    }
                    progress.setVisibility(View.GONE);
                    dialog.dismiss();
                    MainActivity activity = (MainActivity) requireActivity();
                    activity.state().devices.put(device.ip, device);
                    activity.state().remember(requireContext());
                    render();
                    status.setText("Added " + device.name + " (" + device.ip + ").");
                    Toast.makeText(requireContext(), "Found " + device.name,
                            Toast.LENGTH_SHORT).show();
                });
            } catch (Exception e) {
                AppExecutors.main(() -> {
                    if (!isAdded()) {
                        return;
                    }
                    progress.setVisibility(View.GONE);
                    positive.setEnabled(true);
                    positive.setText(R.string.action_connect);
                    status.setText("Could not connect to " + ip + ".");
                    TextInputLayout tilIp = dialog.findViewById(R.id.tilAddIp);
                    if (tilIp != null) {
                        tilIp.setError(Errors.message(e));
                    }
                });
            }
        });
    }

    private void confirmForget(DeviceInfo info) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Remove saved device?")
                .setMessage(info.name + " (" + info.ip + ") will be removed from this phone. "
                        + "The device itself is not changed.")
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton("Remove", (dialog, which) -> {
                    MainActivity activity = (MainActivity) requireActivity();
                    activity.state().forget(info.ip);
                    activity.state().remember(requireContext());
                    render();
                    status.setText("Removed " + info.name + ".");
                })
                .show();
    }

    private void confirmLogout() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Log out of the app?")
                .setMessage("The local admin account stays on this phone. You will need to sign in "
                        + "again to manage devices.")
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton("Log out", (dialog, which) -> listener.onLogoutApp())
                .show();
    }
}
