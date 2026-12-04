package com.example.funhub_dev;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputLayout;

import org.json.JSONObject;

public class SettingsFragment extends Fragment {
    private static final String ARG_IP = "ip";

    private String ip;
    private MainActivity activity;

    private MaterialCardView warning;
    private TextInputLayout tilName;
    private TextInputLayout tilBackendUrl;
    private TextInputLayout tilDeviceKey;
    private TextInputLayout tilAdminUser;
    private TextInputLayout tilAdminPass;
    private TextInputLayout tilAdminPass2;
    private TextView keyState;
    private TextView message;
    private MaterialButton saveButton;

    private boolean loading;

    public static SettingsFragment newInstance(String ip) {
        SettingsFragment fragment = new SettingsFragment();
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
        return inflater.inflate(R.layout.fragment_settings, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        activity = (MainActivity) requireActivity();

        warning = view.findViewById(R.id.cardDefaultWarning);
        tilName = view.findViewById(R.id.tilName);
        tilBackendUrl = view.findViewById(R.id.tilBackendUrl);
        tilDeviceKey = view.findViewById(R.id.tilDeviceKey);
        tilAdminUser = view.findViewById(R.id.tilAdminUser);
        tilAdminPass = view.findViewById(R.id.tilAdminPass);
        tilAdminPass2 = view.findViewById(R.id.tilAdminPass2);
        keyState = view.findViewById(R.id.tvKeyState);
        message = view.findViewById(R.id.tvSettingsMessage);
        saveButton = view.findViewById(R.id.btnSaveSettings);

        saveButton.setOnClickListener(v -> saveSettings());

        loadConfig();
    }

    private void loadConfig() {
        if (loading) {
            return;
        }
        loading = true;
        activity.runDeviceTask(ip, SgwClient::getConfig, config -> {
            loading = false;
            if (!isAdded()) {
                return;
            }
            render(config);
        }, e -> {
            loading = false;
            if (isAdded()) {
                showMessage(Errors.message(e));
            }
        });
    }

    private void render(JSONObject config) {
        setText(tilName, config.optString("name", ""));
        setText(tilBackendUrl, config.optString("backendUrl", ""));
        setText(tilDeviceKey, "");
        setText(tilAdminUser, config.optString("adminUser", "admin"));
        setText(tilAdminPass, "");
        setText(tilAdminPass2, "");

        warning.setVisibility(config.optBoolean("defaultCredentials", false)
                ? View.VISIBLE : View.GONE);
        keyState.setText(config.optBoolean("deviceKeySet", false)
                ? "A backend device key is set on this device."
                : "No backend device key is set yet.");
    }

    private void saveSettings() {
        if (!isAdded()) {
            return;
        }
        clearErrors();

        String name = textOf(tilName).trim();
        String backendUrl = textOf(tilBackendUrl).trim();
        String deviceKey = textOf(tilDeviceKey).trim();
        String adminUser = textOf(tilAdminUser).trim();
        String adminPass = passwordOf(tilAdminPass);
        String adminPass2 = passwordOf(tilAdminPass2);

        if (!name.isEmpty() && name.length() > 32) {
            tilName.setError("Device name must be at most 32 characters.");
            return;
        }
        if (!backendUrl.isEmpty()
                && !(backendUrl.startsWith("http://") || backendUrl.startsWith("https://"))) {
            tilBackendUrl.setError("Backend URL must start with http:// or https://.");
            return;
        }
        if (backendUrl.length() > 127) {
            tilBackendUrl.setError("Backend URL must be at most 127 characters.");
            return;
        }
        if (!deviceKey.isEmpty() && deviceKey.length() > 64) {
            tilDeviceKey.setError("Device key must be at most 64 characters.");
            return;
        }
        if (!adminUser.isEmpty() && adminUser.length() > 32) {
            tilAdminUser.setError("Admin username must be at most 32 characters.");
            return;
        }

        boolean changingPassword = !adminPass.isEmpty() || !adminPass2.isEmpty();
        if (changingPassword) {
            if (!adminPass.equals(adminPass2)) {
                tilAdminPass2.setError("The new admin passwords do not match.");
                return;
            }
            if (adminPass.length() < 6 || adminPass.length() > 32) {
                tilAdminPass.setError("Admin password must be 6–32 characters.");
                return;
            }
        }

        JSONObject fields = new JSONObject();
        try {
            if (!name.isEmpty()) {
                fields.put("name", name);
            }
            if (!backendUrl.isEmpty()) {
                fields.put("backendUrl", backendUrl);
            }
            if (!deviceKey.isEmpty()) {
                fields.put("deviceKey", deviceKey);
            }
            if (!adminUser.isEmpty()) {
                fields.put("adminUser", adminUser);
            }
            if (changingPassword) {
                fields.put("adminPass", adminPass);
            }
        } catch (Exception e) {
            showMessage("Could not build the settings request.");
            return;
        }

        if (fields.length() == 0) {
            showMessage("Nothing to save.");
            return;
        }

        saveButton.setEnabled(false);
        showMessage("Saving device settings…");
        final boolean passwordChanged = changingPassword;
        final String savedName = name;

        activity.runDeviceTask(ip, client -> client.setConfig(fields), result -> {
            if (!isAdded()) {
                return;
            }
            saveButton.setEnabled(true);
            setText(tilDeviceKey, "");
            setText(tilAdminPass, "");
            setText(tilAdminPass2, "");
            if (passwordChanged) {
                showMessage("Saved. Use the new admin password next time you connect to this device.");
            } else {
                showMessage("Device settings saved.");
            }
            Toast.makeText(requireContext(), "Device settings saved", Toast.LENGTH_SHORT).show();
            if (!savedName.isEmpty()) {
                activity.onDeviceInfoUpdated(ip, savedName);
            }
            loadConfig();
        }, e -> {
            if (!isAdded()) {
                return;
            }
            saveButton.setEnabled(true);
            showMessage(Errors.message(e));
        });
    }

    private void clearErrors() {
        tilName.setError(null);
        tilBackendUrl.setError(null);
        tilDeviceKey.setError(null);
        tilAdminUser.setError(null);
        tilAdminPass.setError(null);
        tilAdminPass2.setError(null);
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

    private static void setText(TextInputLayout layout, String value) {
        if (layout.getEditText() != null) {
            layout.getEditText().setText(value);
        }
    }
}
