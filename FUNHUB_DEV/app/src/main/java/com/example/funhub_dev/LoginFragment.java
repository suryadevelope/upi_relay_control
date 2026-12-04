package com.example.funhub_dev;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;

public class LoginFragment extends Fragment {
    public interface Listener {
        void onAuthenticated();
    }

    private Listener listener;
    private AppAuth auth;
    private boolean createMode;

    private TextInputLayout tilUser;
    private TextInputLayout tilPassword;
    private TextInputLayout tilConfirm;
    private TextView tvError;
    private TextView tvNote;
    private TextView title;
    private TextView subtitle;
    private MaterialButton button;
    private ProgressBar progress;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable lockTick;

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        if (context instanceof Listener) {
            listener = (Listener) context;
        } else {
            throw new IllegalStateException("MainActivity must implement LoginFragment.Listener");
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_login, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        auth = ((MainActivity) requireActivity()).auth();
        createMode = !auth.hasAccount();

        title = view.findViewById(R.id.loginTitle);
        subtitle = view.findViewById(R.id.loginSubtitle);
        tilUser = view.findViewById(R.id.tilUser);
        tilPassword = view.findViewById(R.id.tilPassword);
        tilConfirm = view.findViewById(R.id.tilConfirm);
        tvError = view.findViewById(R.id.tvLoginError);
        tvNote = view.findViewById(R.id.tvLoginNote);
        button = view.findViewById(R.id.btnLogin);
        progress = view.findViewById(R.id.loginProgress);

        title.setText(createMode ? R.string.login_create_title : R.string.login_signin_title);
        subtitle.setText(createMode ? R.string.login_create_subtitle : R.string.login_signin_subtitle);
        button.setText(createMode ? R.string.login_create_button : R.string.login_signin_button);
        tvNote.setText(createMode ? R.string.login_note_create : R.string.login_note_signin);
        tilConfirm.setVisibility(createMode ? View.VISIBLE : View.GONE);

        button.setOnClickListener(v -> submit());
        if (tilPassword.getEditText() != null) {
            tilPassword.getEditText().setOnEditorActionListener((v, actionId, event) -> {
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    submit();
                    return true;
                }
                return false;
            });
        }
        if (tilConfirm.getEditText() != null) {
            tilConfirm.getEditText().setOnEditorActionListener((v, actionId, event) -> {
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    submit();
                    return true;
                }
                return false;
            });
        }

        if (!createMode) {
            int locked = auth.secondsLocked();
            if (locked > 0) {
                startLockCountdown(locked);
            }
        }
    }

    @Override
    public void onDestroyView() {
        if (lockTick != null) {
            handler.removeCallbacks(lockTick);
            lockTick = null;
        }
        super.onDestroyView();
    }

    private void submit() {
        if (!isAdded() || button == null) {
            return;
        }
        hideKeyboard();
        tilUser.setError(null);
        tilPassword.setError(null);
        tilConfirm.setError(null);
        tvError.setVisibility(View.GONE);

        String user = textOf(tilUser);
        String password = textOf(tilPassword);
        if (user.isEmpty()) {
            tilUser.setError("Enter a username.");
            return;
        }
        if (password.isEmpty()) {
            tilPassword.setError("Enter a password.");
            return;
        }

        if (createMode) {
            String confirm = textOf(tilConfirm);
            if (password.length() < 8) {
                tilPassword.setError("Use at least 8 characters.");
                return;
            }
            if (!password.equals(confirm)) {
                tilConfirm.setError("Passwords do not match.");
                return;
            }
            setBusy(true);
            AppExecutors.io(() -> {
                try {
                    auth.createAccount(user, password);
                    AppExecutors.main(() -> {
                        if (!isAdded()) {
                            return;
                        }
                        setBusy(false);
                        listener.onAuthenticated();
                    });
                } catch (IllegalArgumentException e) {
                    AppExecutors.main(() -> {
                        if (!isAdded()) {
                            return;
                        }
                        setBusy(false);
                        showError(e.getMessage());
                    });
                }
            });
            return;
        }

        int locked = auth.secondsLocked();
        if (locked > 0) {
            showError("Too many attempts. Wait " + locked + " s.");
            startLockCountdown(locked);
            return;
        }

        setBusy(true);
        AppExecutors.io(() -> {
            boolean ok = auth.verify(user, password);
            int lockedNow = auth.secondsLocked();
            AppExecutors.main(() -> {
                if (!isAdded()) {
                    return;
                }
                setBusy(false);
                if (ok) {
                    listener.onAuthenticated();
                } else if (lockedNow > 0) {
                    showError("Too many attempts. Wait " + lockedNow + " s.");
                    startLockCountdown(lockedNow);
                } else {
                    showError("Wrong username or password.");
                }
            });
        });
    }

    private void setBusy(boolean busy) {
        if (button == null) {
            return;
        }
        button.setEnabled(!busy);
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        if (busy) {
            button.setText("Please wait…");
        } else {
            button.setText(createMode ? R.string.login_create_button : R.string.login_signin_button);
        }
    }

    private void startLockCountdown(int seconds) {
        if (lockTick != null) {
            handler.removeCallbacks(lockTick);
        }
        final int[] remaining = {seconds};
        lockTick = new Runnable() {
            @Override
            public void run() {
                if (!isAdded() || button == null) {
                    return;
                }
                if (remaining[0] <= 0) {
                    button.setEnabled(true);
                    button.setText(R.string.login_signin_button);
                    return;
                }
                button.setEnabled(false);
                button.setText("Try again in " + remaining[0] + "s");
                remaining[0]--;
                handler.postDelayed(this, 1000);
            }
        };
        handler.post(lockTick);
    }

    private void showError(String message) {
        if (tvError == null) {
            return;
        }
        tvError.setText(message);
        tvError.setVisibility(View.VISIBLE);
    }

    private static String textOf(TextInputLayout layout) {
        if (layout.getEditText() == null || layout.getEditText().getText() == null) {
            return "";
        }
        return layout.getEditText().getText().toString().trim();
    }

    private void hideKeyboard() {
        View view = getView();
        if (view == null) {
            return;
        }
        InputMethodManager manager = (InputMethodManager)
                requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (manager != null) {
            manager.hideSoftInputFromWindow(view.getWindowToken(), 0);
        }
    }
}
