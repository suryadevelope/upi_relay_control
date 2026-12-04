package com.example.funhub_dev;

import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayDeque;
import java.util.Queue;
import java.util.function.Consumer;

public class MainActivity extends AppCompatActivity
        implements LoginFragment.Listener, DevicesFragment.Listener {

    public interface DeviceTask<T> {
        T run(SgwClient client) throws Exception;
    }

    private static final String STATE_CURRENT_IP = "current_ip";
    private static final String LOCAL_NETWORK_PERMISSION =
            "android.permission.ACCESS_LOCAL_NETWORK";
    private static final int LOCAL_NETWORK_API = 37;

    private AppAuth auth;
    private AppState state;
    private String currentIp;
    private boolean loginDialogShowing;
    private AlertDialog loginDialog;
    private final Queue<Runnable> pendingAfterLogin = new ArrayDeque<>();

    private ActivityResultLauncher<String> localNetworkLauncher;
    private final Queue<Runnable> localNetworkGranted = new ArrayDeque<>();
    private final Queue<java.util.function.Consumer<Exception>> localNetworkDenied =
            new ArrayDeque<>();
    private boolean localNetworkRequestInFlight;
    private boolean localNetworkDeniedForSession;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        applySystemBarInsets();

        localNetworkLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                this::onLocalNetworkPermissionResult);

        auth = new AppAuth(this);
        state = AppState.get(this);

        getSupportFragmentManager().addOnBackStackChangedListener(() -> {
            if (getSupportFragmentManager().getBackStackEntryCount() == 0) {
                currentIp = null;
            }
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (getSupportFragmentManager().getBackStackEntryCount() > 0) {
                    getSupportFragmentManager().popBackStack();
                } else {
                    finish();
                }
            }
        });

        if (savedInstanceState == null) {
            showLogin();
        } else {
            currentIp = savedInstanceState.getString(STATE_CURRENT_IP);
        }
    }

    @Override
    protected void onSaveInstanceState(@Nullable Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_CURRENT_IP, currentIp);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Build.VERSION.SDK_INT >= LOCAL_NETWORK_API
                && ContextCompat.checkSelfPermission(this, LOCAL_NETWORK_PERMISSION)
                == PackageManager.PERMISSION_GRANTED) {
            localNetworkDeniedForSession = false;
        }
    }

    @Override
    protected void onDestroy() {
        if (loginDialog != null && loginDialog.isShowing()) {
            loginDialog.dismiss();
        }
        super.onDestroy();
    }

    // ------------------------------------------------------------------
    // Android 17 local-network permission
    // ------------------------------------------------------------------

    /**
     * Android 17 (API 37) requires a runtime permission before an app may reach
     * other devices on the LAN. Discovery and every HTTP call go through here.
     */
    public void ensureLocalNetworkAccess(Runnable onGranted, Consumer<Exception> onDenied) {
        if (Build.VERSION.SDK_INT < LOCAL_NETWORK_API) {
            onGranted.run();
            return;
        }
        if (ContextCompat.checkSelfPermission(this, LOCAL_NETWORK_PERMISSION)
                == PackageManager.PERMISSION_GRANTED) {
            localNetworkDeniedForSession = false;
            onGranted.run();
            return;
        }
        if (localNetworkDeniedForSession) {
            onDenied.accept(new Exception(
                    "Local network access is blocked. Allow nearby-device access for "
                            + "FunHub Admin in Android Settings, then try again."));
            return;
        }
        if (isFinishing() || isDestroyed()) {
            onDenied.accept(new Exception(
                    "Local network access is required to reach Smart Gateway devices."));
            return;
        }
        localNetworkGranted.add(onGranted);
        localNetworkDenied.add(onDenied);
        if (!localNetworkRequestInFlight) {
            localNetworkRequestInFlight = true;
            localNetworkLauncher.launch(LOCAL_NETWORK_PERMISSION);
        }
    }

    private void onLocalNetworkPermissionResult(boolean granted) {
        localNetworkRequestInFlight = false;
        if (granted) {
            localNetworkDeniedForSession = false;
            Runnable action;
            while ((action = localNetworkGranted.poll()) != null) {
                action.run();
            }
            localNetworkDenied.clear();
            return;
        }

        localNetworkDeniedForSession = true;
        localNetworkGranted.clear();
        Exception error = new Exception(
                "Local network access was denied. Android 17 needs it to reach Smart "
                        + "Gateway devices on your Wi-Fi.");
        Consumer<Exception> handler;
        while ((handler = localNetworkDenied.poll()) != null) {
            handler.accept(error);
        }
        showLocalNetworkSettingsDialog();
    }

    private void showLocalNetworkSettingsDialog() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle("Local network access needed")
                .setMessage("Allow FunHub Admin to find and control devices on your Wi-Fi. "
                        + "Open Android Settings, choose Permissions, and allow nearby "
                        + "devices / local network access.")
                .setNegativeButton("Not now", null)
                .setPositiveButton("Open settings", (dialog, which) -> {
                    Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + getPackageName()));
                    startActivity(intent);
                })
                .show();
    }

    private void applySystemBarInsets() {
        View root = findViewById(R.id.main);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, ime.bottom));
            return insets;
        });
        ViewCompat.requestApplyInsets(root);
    }

    public AppAuth auth() {
        return auth;
    }

    public AppState state() {
        return state;
    }

    public String currentIp() {
        return currentIp;
    }

    // ------------------------------------------------------------------
    // Screen navigation
    // ------------------------------------------------------------------

    public void showLogin() {
        currentIp = null;
        getSupportFragmentManager().popBackStackImmediate(
                null, FragmentManager.POP_BACK_STACK_INCLUSIVE);
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.main, new LoginFragment(), "login")
                .commit();
    }

    public void showDevices() {
        currentIp = null;
        getSupportFragmentManager().popBackStackImmediate(
                null, FragmentManager.POP_BACK_STACK_INCLUSIVE);
        Fragment existing = getSupportFragmentManager().findFragmentById(R.id.main);
        if (existing instanceof DevicesFragment) {
            return;
        }
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.main, new DevicesFragment(), "devices")
                .commit();
    }

    public void showDevice(DeviceInfo info) {
        if (info == null) {
            return;
        }
        Fragment existing = getSupportFragmentManager().findFragmentById(R.id.main);
        if (existing instanceof DeviceFragment) {
            return;
        }
        currentIp = info.ip;
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.main, DeviceFragment.newInstance(info.ip), "device")
                .addToBackStack("device")
                .commit();
    }

    public void disconnectDevice() {
        String ip = currentIp;
        if (ip != null) {
            SgwClient client = state.clients.remove(ip);
            if (client != null) {
                AppExecutors.io(client::logout);
            }
        }
        currentIp = null;
        boolean popped = getSupportFragmentManager().popBackStackImmediate();
        if (!popped) {
            showDevices();
        }
    }

    public void onDeviceRestarting(String ip) {
        SgwClient client = state.clients.get(ip);
        if (client != null) {
            client.clearToken();
        }
        currentIp = null;
        boolean popped = getSupportFragmentManager().popBackStackImmediate();
        if (!popped) {
            showDevices();
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle("Device restarting")
                .setMessage("The Smart Gateway is restarting and will be back in about 20 seconds. "
                        + "Scan the network again after that.")
                .setNegativeButton("Later", null)
                .setPositiveButton("Scan now", (dialog, which) -> {
                    Fragment fragment = getSupportFragmentManager()
                            .findFragmentByTag("devices");
                    if (fragment instanceof DevicesFragment) {
                        ((DevicesFragment) fragment).startScan(false);
                    }
                })
                .show();
    }

    public void onDeviceInfoUpdated(String ip, String name) {
        DeviceInfo info = state.devices.get(ip);
        if (info != null && name != null && !name.trim().isEmpty()) {
            info.name = name.trim();
            state.remember(this);
        }
        Fragment fragment = getSupportFragmentManager().findFragmentById(R.id.main);
        if (fragment instanceof DeviceFragment) {
            ((DeviceFragment) fragment).refreshHeader();
        }
    }

    @Override
    public void onAuthenticated() {
        showDevices();
    }

    @Override
    public void onDeviceSelected(DeviceInfo info) {
        if (info == null) {
            return;
        }
        SgwClient client = state.client(info);
        if (client.hasToken()) {
            showDevice(info);
        } else {
            requestDeviceLogin(info, () -> showDevice(info));
        }
    }

    @Override
    public void onLogoutApp() {
        for (SgwClient client : state.clients.values()) {
            AppExecutors.io(client::logout);
        }
        state.clearSessions();
        currentIp = null;
        getSupportFragmentManager().popBackStackImmediate(
                null, FragmentManager.POP_BACK_STACK_INCLUSIVE);
        showLogin();
    }

    // ------------------------------------------------------------------
    // Device login (challenge-response, per device)
    // ------------------------------------------------------------------

    public void requestDeviceLogin(DeviceInfo info, Runnable onSuccess) {
        if (info == null) {
            return;
        }
        ensureLocalNetworkAccess(() -> requestDeviceLoginNow(info, onSuccess),
                e -> Toast.makeText(this, Errors.message(e), Toast.LENGTH_LONG).show());
    }

    private void requestDeviceLoginNow(DeviceInfo info, Runnable onSuccess) {
        SgwClient client = state.client(info);
        if (client.hasToken()) {
            onSuccess.run();
            return;
        }
        if (loginDialogShowing) {
            pendingAfterLogin.add(onSuccess);
            return;
        }

        View view = getLayoutInflater().inflate(R.layout.dialog_device_login, null, false);
        TextInputLayout tilUser = view.findViewById(R.id.tilDeviceUser);
        TextInputLayout tilPassword = view.findViewById(R.id.tilDevicePassword);
        TextView error = view.findViewById(R.id.tvDeviceLoginError);
        ProgressBar progress = view.findViewById(R.id.deviceLoginProgress);
        tilUser.getEditText().setText("admin");
        tilPassword.requestFocus();

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Device login · " + info.name)
                .setView(view)
                .setNegativeButton(R.string.action_cancel, (d, which) -> {
                    loginDialogShowing = false;
                    pendingAfterLogin.clear();
                })
                .setPositiveButton(R.string.action_sign_in, null)
                .create();

        dialog.setOnShowListener(d -> {
            Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            positive.setOnClickListener(v -> {
                String user = textOf(tilUser);
                String password = textOf(tilPassword);
                if (user.isEmpty()) {
                    tilUser.setError("Enter the device admin username.");
                    return;
                }
                if (password.isEmpty()) {
                    tilPassword.setError("Enter the device admin password.");
                    return;
                }
                tilUser.setError(null);
                tilPassword.setError(null);
                error.setVisibility(View.GONE);
                progress.setVisibility(View.VISIBLE);
                positive.setEnabled(false);
                hideKeyboard(tilPassword);

                AppExecutors.io(() -> {
                    try {
                        client.login(user, password);
                        AppExecutors.main(() -> {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            loginDialogShowing = false;
                            loginDialog = null;
                            dialog.dismiss();
                            Toast.makeText(this, "Connected to " + info.name,
                                    Toast.LENGTH_SHORT).show();
                            Runnable pending;
                            while ((pending = pendingAfterLogin.poll()) != null) {
                                pending.run();
                            }
                            onSuccess.run();
                        });
                    } catch (Exception e) {
                        AppExecutors.main(() -> {
                            if (!dialog.isShowing()) {
                                return;
                            }
                            progress.setVisibility(View.GONE);
                            positive.setEnabled(true);
                            error.setText(Errors.loginMessage(e));
                            error.setVisibility(View.VISIBLE);
                        });
                    }
                });
            });
        });
        dialog.setOnCancelListener(d -> {
            loginDialogShowing = false;
            pendingAfterLogin.clear();
        });
        dialog.setOnDismissListener(d -> loginDialogShowing = false);

        loginDialogShowing = true;
        loginDialog = dialog;
        dialog.show();
    }

    // ------------------------------------------------------------------
    // Device API calls
    // ------------------------------------------------------------------

    public <T> void runDeviceTask(String ip, DeviceTask<T> task,
                                  Consumer<T> onSuccess, Consumer<Exception> onError) {
        ensureLocalNetworkAccess(
                () -> runDeviceTaskNow(ip, task, onSuccess, onError),
                onError);
    }

    private <T> void runDeviceTaskNow(String ip, DeviceTask<T> task,
                                      Consumer<T> onSuccess, Consumer<Exception> onError) {
        DeviceInfo info = state.devices.get(ip);
        if (info == null) {
            onError.accept(new Exception("Device not found."));
            return;
        }
        SgwClient client = state.client(info);
        if (!client.hasToken()) {
            requestDeviceLogin(info, () -> executeTask(ip, info, client, task,
                    onSuccess, onError, true));
        } else {
            executeTask(ip, info, client, task, onSuccess, onError, true);
        }
    }

    private <T> void executeTask(String ip, DeviceInfo info, SgwClient client,
                                 DeviceTask<T> task, Consumer<T> onSuccess,
                                 Consumer<Exception> onError, boolean mayRetryAuth) {
        AppExecutors.io(() -> {
            try {
                T result = task.run(client);
                AppExecutors.main(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        onSuccess.accept(result);
                    }
                });
            } catch (Exception e) {
                if (e instanceof SgwClient.DeviceException
                        && ((SgwClient.DeviceException) e).status == 401
                        && mayRetryAuth) {
                    client.clearToken();
                    AppExecutors.main(() -> {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        if (currentIp != null && currentIp.equals(ip)) {
                            requestDeviceLogin(info, () -> executeTask(ip, info, client,
                                    task, onSuccess, onError, false));
                        } else {
                            onError.accept(e);
                        }
                    });
                } else {
                    AppExecutors.main(() -> {
                        if (!isFinishing() && !isDestroyed()) {
                            onError.accept(e);
                        }
                    });
                }
            }
        });
    }

    public void showErrorDialog(Exception e) {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Something went wrong")
                .setMessage(Errors.message(e))
                .setPositiveButton(R.string.action_ok, null)
                .show();
    }

    private static String textOf(TextInputLayout layout) {
        if (layout.getEditText() == null || layout.getEditText().getText() == null) {
            return "";
        }
        return layout.getEditText().getText().toString().trim();
    }

    private void hideKeyboard(View view) {
        InputMethodManager manager = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (manager != null) {
            manager.hideSoftInputFromWindow(view.getWindowToken(), 0);
        }
    }
}
