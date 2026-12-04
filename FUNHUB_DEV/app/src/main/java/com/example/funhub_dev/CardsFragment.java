package com.example.funhub_dev;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class CardsFragment extends Fragment {
    private static final String ARG_IP = "ip";

    private String ip;
    private MainActivity activity;
    private CardsAdapter adapter;
    private RecyclerView recycler;
    private View emptyState;
    private TextView summary;
    private TextView message;

    private final List<PaymentCard> cards = new ArrayList<>();
    private int selected = -1;
    private boolean dirty;

    public static CardsFragment newInstance(String ip) {
        CardsFragment fragment = new CardsFragment();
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
        return inflater.inflate(R.layout.fragment_cards, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        activity = (MainActivity) requireActivity();

        recycler = view.findViewById(R.id.cardsList);
        emptyState = view.findViewById(R.id.cardsEmpty);
        summary = view.findViewById(R.id.tvCardsSummary);
        message = view.findViewById(R.id.tvCardsMessage);

        adapter = new CardsAdapter(requireContext(), position -> {
            selected = position;
            render();
        });
        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        recycler.setAdapter(adapter);

        view.findViewById(R.id.btnAddCard).setOnClickListener(v -> addCard());
        view.findViewById(R.id.btnEditCard).setOnClickListener(v -> editCard());
        view.findViewById(R.id.btnDeleteCard).setOnClickListener(v -> deleteCard());
        view.findViewById(R.id.btnMoveUp).setOnClickListener(v -> moveCard(-1));
        view.findViewById(R.id.btnMoveDown).setOnClickListener(v -> moveCard(1));
        view.findViewById(R.id.btnSaveCards).setOnClickListener(v -> saveCards());
        view.findViewById(R.id.btnReloadCards).setOnClickListener(v -> reloadCards());

        loadCards(true);
    }

    private void loadCards(boolean showBusy) {
        if (showBusy) {
            showMessage("Loading payment cards…");
        }
        activity.runDeviceTask(ip, client -> client.getConfig(), config -> {
            if (!isAdded()) {
                return;
            }
            cards.clear();
            JSONArray rules = config.optJSONArray("rules");
            if (rules != null) {
                for (int i = 0; i < rules.length(); i++) {
                    JSONObject rule = rules.optJSONObject(i);
                    if (rule != null) {
                        cards.add(PaymentCard.fromJson(rule));
                    }
                }
            }
            selected = -1;
            dirty = false;
            render();
            if (showBusy) {
                hideMessage();
            }
        }, e -> showMessage(Errors.message(e)));
    }

    private void render() {
        if (!isAdded()) {
            return;
        }
        if (selected >= cards.size()) {
            selected = cards.size() - 1;
        }
        adapter.submit(cards, selected);
        emptyState.setVisibility(cards.isEmpty() ? View.VISIBLE : View.GONE);
        summary.setText(cards.size() + " of " + PaymentCard.MAX_CARDS + " cards · "
                + (dirty ? "unsaved changes" : "saved on device"));

        boolean hasSelection = selected >= 0 && selected < cards.size();
        View edit = requireView().findViewById(R.id.btnEditCard);
        View delete = requireView().findViewById(R.id.btnDeleteCard);
        View up = requireView().findViewById(R.id.btnMoveUp);
        View down = requireView().findViewById(R.id.btnMoveDown);
        edit.setEnabled(hasSelection);
        delete.setEnabled(hasSelection);
        up.setEnabled(hasSelection && selected > 0);
        down.setEnabled(hasSelection && selected < cards.size() - 1);
    }

    private void addCard() {
        if (cards.size() >= PaymentCard.MAX_CARDS) {
            showMessage("A device supports at most " + PaymentCard.MAX_CARDS + " payment cards.");
            return;
        }
        showEditor(null);
    }

    private void editCard() {
        if (selected < 0 || selected >= cards.size()) {
            showMessage("Select a card first.");
            return;
        }
        showEditor(cards.get(selected));
    }

    private void deleteCard() {
        if (selected < 0 || selected >= cards.size()) {
            showMessage("Select a card first.");
            return;
        }
        PaymentCard card = cards.get(selected);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Delete this card?")
                .setMessage(PaymentCard.money(card.amount) + " · "
                        + PaymentCard.modeLabel(card.mode)
                        + "\n\nThe device is not changed until you tap Save to device.")
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton("Delete", (dialog, which) -> {
                    cards.remove(selected);
                    selected = -1;
                    dirty = true;
                    render();
                })
                .show();
    }

    private void moveCard(int step) {
        if (selected < 0 || selected >= cards.size()) {
            showMessage("Select a card first.");
            return;
        }
        int target = selected + step;
        if (target < 0 || target >= cards.size()) {
            return;
        }
        PaymentCard current = cards.get(selected);
        cards.set(selected, cards.get(target));
        cards.set(target, current);
        selected = target;
        dirty = true;
        render();
    }

    private void saveCards() {
        if (cards.isEmpty()) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Save with no cards?")
                    .setMessage("The device menu will show no game cards and payments will be "
                            + "refused until you add a card.")
                    .setNegativeButton(R.string.action_cancel, null)
                    .setPositiveButton("Save empty list", (dialog, which) -> pushCards())
                    .show();
            return;
        }
        pushCards();
    }

    private void pushCards() {
        JSONArray rules = new JSONArray();
        for (PaymentCard card : cards) {
            rules.put(card.toJson());
        }
        showMessage("Saving payment cards…");
        activity.runDeviceTask(ip, client -> {
            JSONObject fields = new JSONObject();
            fields.put("rules", rules);
            return client.setConfig(fields);
        }, result -> {
            if (!isAdded()) {
                return;
            }
            dirty = false;
            render();
            showMessage("Payment cards saved to the device.");
            Toast.makeText(requireContext(), "Payment cards saved", Toast.LENGTH_SHORT).show();
        }, e -> showMessage(Errors.message(e)));
    }

    private void reloadCards() {
        if (dirty) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Discard unsaved changes?")
                    .setMessage("Reload the card list from the device and lose the changes on "
                            + "this screen.")
                    .setNegativeButton(R.string.action_cancel, null)
                    .setPositiveButton("Reload", (dialog, which) -> loadCards(true))
                    .show();
            return;
        }
        loadCards(true);
    }

    private void showEditor(@Nullable PaymentCard existing) {
        View view = getLayoutInflater().inflate(R.layout.dialog_card_edit, null, false);
        TextInputLayout tilAmount = view.findViewById(R.id.tilCardAmount);
        TextInputLayout tilMode = view.findViewById(R.id.tilCardMode);
        TextInputLayout tilOn = view.findViewById(R.id.tilCardOn);
        TextInputLayout tilCount = view.findViewById(R.id.tilCardCount);
        TextInputLayout tilOff = view.findViewById(R.id.tilCardOff);
        TextInputLayout tilWait = view.findViewById(R.id.tilCardWait);
        TextInputLayout tilMessage = view.findViewById(R.id.tilCardMessage);
        MaterialAutoCompleteTextView inputMode = view.findViewById(R.id.inputCardMode);

        String[] labels = PaymentCard.modeLabels();
        ArrayAdapter<String> modeAdapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_list_item_1, labels);
        inputMode.setAdapter(modeAdapter);
        inputMode.setOnClickListener(v -> inputMode.showDropDown());
        inputMode.setOnItemClickListener((parent, itemView, position, id) -> {
            applyVisibility(position, tilCount, tilOff, tilWait, tilMessage);
            applyDefaults(position, tilOn, tilCount, tilOff, tilWait, tilMessage);
        });

        if (existing == null) {
            inputMode.setText(labels[PaymentCard.MODE_TIMER]);
            setText(tilAmount, "");
            setText(tilOn, "30");
            setText(tilCount, "5");
            setText(tilOff, "1");
            setText(tilWait, "60");
            setText(tilMessage, PaymentCard.DEFAULT_MESSAGE);
            applyVisibility(PaymentCard.MODE_TIMER, tilCount, tilOff, tilWait, tilMessage);
        } else {
            inputMode.setText(PaymentCard.modeLabel(existing.mode));
            setText(tilAmount, trimNumber(existing.amount));
            setText(tilOn, String.valueOf(existing.duration));
            setText(tilCount, String.valueOf(existing.pulseCount));
            setText(tilOff, String.valueOf(existing.pulseOffSec));
            setText(tilWait, String.valueOf(existing.pulseWaitSec));
            setText(tilMessage, existing.pulseMessage);
            applyVisibility(existing.mode, tilCount, tilOff, tilWait, tilMessage);
        }

        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(existing == null ? R.string.card_add_title : R.string.card_edit_title)
                .setView(view)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.card_save, null)
                .create();

        dialog.setOnShowListener(d -> {
            Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            positive.setOnClickListener(v -> {
                clearErrors(tilAmount, tilMode, tilOn, tilCount, tilOff, tilWait, tilMessage);

                Double amount = parseDouble(tilAmount, "Enter a numeric amount.", 1, 100000);
                if (amount == null) {
                    return;
                }
                Integer on = parseInt(tilOn, "ON seconds must be 1–86400.", 1,
                        PaymentCard.MAX_RELAY_SECONDS);
                if (on == null) {
                    return;
                }

                int mode = modeFromLabel(inputMode.getText().toString());
                int count = 1;
                int off = 1;
                int wait = 60;
                String text = PaymentCard.DEFAULT_MESSAGE;

                if (mode == PaymentCard.MODE_PULSE_MESSAGE) {
                    Integer waitValue = parseInt(tilWait, "Wait seconds must be 1–86400.", 1,
                            PaymentCard.MAX_RELAY_SECONDS);
                    if (waitValue == null) {
                        return;
                    }
                    wait = waitValue;
                    text = textOf(tilMessage).trim();
                    if (text.isEmpty()) {
                        text = PaymentCard.DEFAULT_MESSAGE;
                    }
                    if (text.length() > 31) {
                        tilMessage.setError("Message must be at most 31 characters.");
                        return;
                    }
                } else if (mode == PaymentCard.MODE_PULSE_COUNT) {
                    Integer countValue = parseInt(tilCount, "Pulse count must be 1–200.", 1,
                            PaymentCard.MAX_PULSE_COUNT);
                    if (countValue == null) {
                        return;
                    }
                    Integer offValue = parseInt(tilOff, "OFF seconds must be 1–86400.", 1,
                            PaymentCard.MAX_RELAY_SECONDS);
                    if (offValue == null) {
                        return;
                    }
                    count = countValue;
                    off = offValue;
                }

                PaymentCard card = new PaymentCard();
                card.amount = amount;
                card.duration = on;
                card.mode = mode;
                card.pulseCount = count;
                card.pulseOnSec = on;
                card.pulseOffSec = off;
                card.pulseWaitSec = wait;
                card.pulseMessage = text;

                if (existing == null) {
                    cards.add(card);
                    selected = cards.size() - 1;
                } else {
                    int index = cards.indexOf(existing);
                    if (index < 0) {
                        index = selected;
                    }
                    if (index >= 0 && index < cards.size()) {
                        cards.set(index, card);
                        selected = index;
                    }
                }
                dirty = true;
                render();
                dialog.dismiss();
            });
        });
        dialog.show();
    }

    private void applyVisibility(int mode, TextInputLayout count, TextInputLayout off,
                                 TextInputLayout wait, TextInputLayout message) {
        boolean pulseCount = mode == PaymentCard.MODE_PULSE_COUNT;
        boolean pulseMessage = mode == PaymentCard.MODE_PULSE_MESSAGE;
        count.setVisibility(pulseCount ? View.VISIBLE : View.GONE);
        off.setVisibility(pulseCount ? View.VISIBLE : View.GONE);
        wait.setVisibility(pulseMessage ? View.VISIBLE : View.GONE);
        message.setVisibility(pulseMessage ? View.VISIBLE : View.GONE);
    }

    private void applyDefaults(int mode, TextInputLayout on, TextInputLayout count,
                               TextInputLayout off, TextInputLayout wait, TextInputLayout message) {
        if (mode == PaymentCard.MODE_TIMER) {
            if (textOf(on).isEmpty()) {
                setText(on, "30");
            }
        } else if (mode == PaymentCard.MODE_PULSE_MESSAGE) {
            if (textOf(on).isEmpty()) {
                setText(on, "3");
            }
            if (textOf(wait).isEmpty()) {
                setText(wait, "60");
            }
            if (textOf(message).isEmpty()) {
                setText(message, PaymentCard.DEFAULT_MESSAGE);
            }
        } else {
            if (textOf(on).isEmpty()) {
                setText(on, "2");
            }
            if (textOf(off).isEmpty()) {
                setText(off, "1");
            }
            if (textOf(count).isEmpty()) {
                setText(count, "5");
            }
        }
    }

    private static int modeFromLabel(String label) {
        String[] labels = PaymentCard.modeLabels();
        for (int i = 0; i < labels.length; i++) {
            if (labels[i].equals(label)) {
                return i;
            }
        }
        return PaymentCard.MODE_TIMER;
    }

    private static Double parseDouble(TextInputLayout layout, String error, double min, double max) {
        try {
            double value = Double.parseDouble(textOf(layout).trim());
            if (Double.isNaN(value) || Double.isInfinite(value) || value < min || value > max) {
                layout.setError(error);
                return null;
            }
            return value;
        } catch (NumberFormatException e) {
            layout.setError(error);
            return null;
        }
    }

    private static Integer parseInt(TextInputLayout layout, String error, int min, int max) {
        try {
            int value = Integer.parseInt(textOf(layout).trim());
            if (value < min || value > max) {
                layout.setError(error);
                return null;
            }
            return value;
        } catch (NumberFormatException e) {
            layout.setError(error);
            return null;
        }
    }

    private static void clearErrors(TextInputLayout... layouts) {
        for (TextInputLayout layout : layouts) {
            layout.setError(null);
        }
    }

    private static String textOf(TextInputLayout layout) {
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

    private static String trimNumber(double value) {
        if (value == Math.rint(value)) {
            return String.valueOf((long) value);
        }
        return String.format(Locale.US, "%.2f", value);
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
}
