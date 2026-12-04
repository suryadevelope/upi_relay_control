package com.example.funhub_dev;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputLayout;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class OverviewFragment extends Fragment {
    private static final String ARG_IP = "ip";

    private String ip;
    private MainActivity activity;

    private TextView relayState;
    private TextView serviceChip;
    private TextView payment;
    private TextView wifi;
    private TextView remaining;
    private TextView state;
    private TextView deviceMeta;
    private TextView lastUpdated;
    private TextView message;
    private MaterialSwitch mode2;
    private TextInputLayout testSeconds;

    private boolean suppressMode2;
    private boolean polling;
    private boolean loadedOnce;
    private int pollFailures;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable pollRunnable = new Runnable() {
        @Override
        public void run() {
            pollStatus();
        }
    };

    public static OverviewFragment newInstance(String ip) {
        OverviewFragment fragment = new OverviewFragment();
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
        return inflater.inflate(R.layout.fragment_overview, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        activity = (MainActivity) requireActivity();

        relayState = view.findViewById(R.id.tvRelayState);
        serviceChip = view.findViewById(R.id.tvServiceChip);
        payment = view.findViewById(R.id.tvPayment);
        wifi = view.findViewById(R.id.tvWifi);
        remaining = view.findViewById(R.id.tvRemaining);
        state = view.findViewById(R.id.tvState);
        deviceMeta = view.findViewById(R.id.tvDeviceMeta);
        lastUpdated = view.findViewById(R.id.tvLastUpdated);
        message = view.findViewById(R.id.tvOverviewMessage);
        mode2 = view.findViewById(R.id.switchMode2);
        testSeconds = view.findViewById(R.id.tilTestSeconds);

        view.findViewById(R.id.btnRefreshStatus).setOnClickListener(v -> loadAll(true));
        view.findViewById(R.id.btnEnableService).setOnClickListener(v -> setService(true));
        view.findViewById(R.id.btnStopService).setOnClickListener(v -> confirmStop());
        view.findViewById(R.id.btnCancelPayment).setOnClickListener(v -> cancelPayment());
        view.findViewById(R.id.btnRestart).setOnClickListener(v -> confirmRestart());
        view.findViewById(R.id.btnRelayOff).setOnClickListener(v -> relayOff());
        view.findViewById(R.id.btnTestRelay).setOnClickListener(v -> runRelayTest());

        mode2.setOnCheckedChangeListener((buttonView, checked) -> {
            if (suppressMode2) {
                return;
            }
            setMode2(checked);
        });

        loadAll(true);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (loadedOnce) {
            schedulePoll(1500);
        }
    }

    @Override
    public void onPause() {
        stopPolling();
        super.onPause();
    }

    @Override
    public void onDestroyView() {
        stopPolling();
        super.onDestroyView();
    }

    private void loadAll(boolean showBusy) {
        if (!isAdded()) {
            return;
        }
        if (showBusy) {
            showMessage("Loading device…");
        }
        activity.runDeviceTask(ip, client -> {
            JSONObject status = client.status();
            JSONObject config = client.getConfig();
            return new Object[]{status, config};
        }, result -> {
            if (!isAdded()) {
                return;
            }
            Object[] values = (Object[]) result;
            renderStatus((JSONObject) values[0]);
            renderConfig((JSONObject) values[1]);
            if (showBusy) {
                hideMessage();
            }
            loadedOnce = true;
            pollFailures = 0;
            schedulePoll(2500);
        }, e -> {
            if (!isAdded()) {
                return;
            }
            showMessage(Errors.message(e));
            stopPolling();
        });
    }

    private void pollStatus() {
        if (!isAdded() || !isResumed() || polling) {
            return;
        }
        polling = true;
        activity.runDeviceTask(ip, SgwClient::status, status -> {
            polling = false;
            if (!isAdded()) {
                return;
            }
            renderStatus(status);
            pollFailures = 0;
            schedulePoll(2500);
        }, e -> {
            polling = false;
            if (!isAdded()) {
                return;
            }
            pollFailures++;
            showMessage(Errors.message(e));
            if (pollFailures < 3) {
                schedulePoll(4000);
            } else {
                showMessage(Errors.message(e) + " Auto-refresh stopped.");
            }
        });
    }

    private void schedulePoll(long delayMs) {
        handler.removeCallbacks(pollRunnable);
        if (isResumed()) {
            handler.postDelayed(pollRunnable, delayMs);
        }
    }

    private void stopPolling() {
        handler.removeCallbacks(pollRunnable);
        polling = false;
    }

    private void renderStatus(JSONObject status) {
        boolean relayOn = status.optBoolean("relayOn", false);
        relayState.setText(relayOn ? R.string.overview_relay_on : R.string.overview_relay_off);
        tint(relayState, relayOn ? R.color.success_chip : R.color.danger_chip);

        boolean serviceEnabled = status.optBoolean("serviceEnabled", true);
        serviceChip.setText(serviceEnabled
                ? R.string.overview_service_on : R.string.overview_service_off);
        tint(serviceChip, serviceEnabled ? R.color.success_chip : R.color.danger_chip);

        if (status.optBoolean("paymentActive", false)) {
            double amount = status.optDouble("amount", 0);
            payment.setText(PaymentCard.money(amount) + " · QR active");
        } else {
            payment.setText(R.string.overview_no_payment);
        }

        if (status.optBoolean("staConnected", false)) {
            String staIP = status.optString("staIP", "");
            wifi.setText(staIP.isEmpty() ? "Connected" : "Connected · " + staIP);
        } else {
            wifi.setText("Offline");
        }

        long relayRemaining = status.optLong("relayRemainingSec", 0);
        remaining.setText(relayOn ? relayRemaining + " s" : "—");
        state.setText(status.optString("state", "—"));

        lastUpdated.setText("Updated "
                + new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date()));
    }

    private void renderConfig(JSONObject config) {
        String name = config.optString("name", "Smart Gateway");
        String mac = config.optString("mac", "");
        String fw = config.optString("fw", "");
        String backend = config.optString("backendUrl", "");
        deviceMeta.setText(name + (mac.isEmpty() ? "" : " · " + mac)
                + (fw.isEmpty() ? "" : " · FW " + fw)
                + "\nIP " + ip + (backend.isEmpty() ? "" : " · " + backend));

        suppressMode2 = true;
        mode2.setChecked(config.optBoolean("mode2Enabled", false));
        suppressMode2 = false;
    }

    private void setService(boolean enabled) {
        showMessage(enabled ? "Enabling service…" : "Stopping service…");
        activity.runDeviceTask(ip, client -> client.setService(enabled), result -> {
            if (!isAdded()) {
                return;
            }
            showMessage(enabled ? "Service enabled." : "Service stopped.");
            loadAll(false);
        }, e -> showMessage(Errors.message(e)));
    }

    private void confirmStop() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Stop the service?")
                .setMessage("No new payments will be accepted. A pending QR is cancelled and the "
                        + "relay is switched OFF. The device stays stopped after a reboot.")
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton("Stop service", (dialog, which) -> setService(false))
                .show();
    }

    private void cancelPayment() {
        showMessage("Cancelling payment…");
        activity.runDeviceTask(ip, client -> client.cancelPayment(), result -> {
            if (!isAdded()) {
                return;
            }
            showMessage("Payment cancelled. The QR session is closed.");
            loadAll(false);
        }, e -> showMessage(Errors.message(e)));
    }

    private void confirmRestart() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Restart this device?")
                .setMessage("The relay turns OFF during the reboot and any active payment session "
                        + "is lost. The device will be back in about 20 seconds.")
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton("Restart", (dialog, which) -> {
                    showMessage("Restarting device…");
                    activity.runDeviceTask(ip, client -> client.restart(), result -> {
                        if (isAdded()) {
                            activity.onDeviceRestarting(ip);
                        }
                    }, e -> showMessage(Errors.message(e)));
                })
                .show();
    }

    private void runRelayTest() {
        String raw = testSeconds.getEditText() == null ? ""
                : testSeconds.getEditText().getText().toString().trim();
        int seconds;
        try {
            seconds = Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            testSeconds.setError("Enter a whole number from 1 to 60.");
            return;
        }
        if (seconds < 1 || seconds > 60) {
            testSeconds.setError("Relay test must be between 1 and 60 seconds.");
            return;
        }
        testSeconds.setError(null);
        showMessage("Starting relay test…");
        final int value = seconds;
        activity.runDeviceTask(ip, client -> client.relayTest(value), result -> {
            if (!isAdded()) {
                return;
            }
            showMessage("Relay test started: ON for " + value + " seconds.");
            schedulePoll(500);
        }, e -> showMessage(Errors.message(e)));
    }

    private void relayOff() {
        showMessage("Sending relay OFF…");
        activity.runDeviceTask(ip, client -> client.relayOff(), result -> {
            if (!isAdded()) {
                return;
            }
            showMessage("Relay OFF command sent.");
            schedulePoll(500);
        }, e -> showMessage(Errors.message(e)));
    }

    private void setMode2(boolean enabled) {
        showMessage(enabled ? "Turning Mode 2 on…" : "Turning Mode 2 off…");
        activity.runDeviceTask(ip, client -> {
            JSONObject fields = new JSONObject();
            fields.put("mode2Enabled", enabled);
            return client.setConfig(fields);
        }, result -> {
            if (!isAdded()) {
                return;
            }
            showMessage(enabled
                    ? "Mode 2 ON — every payment runs the relay for 5 seconds."
                    : "Mode 2 OFF — each card uses its own relay behaviour.");
        }, e -> {
            if (!isAdded()) {
                return;
            }
            showMessage(Errors.message(e));
            suppressMode2 = true;
            mode2.setChecked(!enabled);
            suppressMode2 = false;
        });
    }

    private void showMessage(String text) {
        if (message == null) {
            return;
        }
        message.setText(text);
        message.setVisibility(View.VISIBLE);
    }

    private void hideMessage() {
        if (message != null) {
            message.setVisibility(View.GONE);
        }
    }

    private void tint(TextView view, int colorRes) {
        ViewCompat.setBackgroundTintList(view, ColorStateList.valueOf(
                ContextCompat.getColor(requireContext(), colorRes)));
    }
}
