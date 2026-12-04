package com.example.funhub_dev;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class TransactionsFragment extends Fragment {
    private static final String ARG_IP = "ip";

    private String ip;
    private MainActivity activity;
    private TransactionsAdapter adapter;
    private RecyclerView recycler;
    private View emptyState;
    private TextView summary;
    private TextView message;
    private ProgressBar progress;

    private boolean loading;

    public static TransactionsFragment newInstance(String ip) {
        TransactionsFragment fragment = new TransactionsFragment();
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
        return inflater.inflate(R.layout.fragment_transactions, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        activity = (MainActivity) requireActivity();

        recycler = view.findViewById(R.id.transactionsList);
        emptyState = view.findViewById(R.id.transactionsEmpty);
        summary = view.findViewById(R.id.tvTxSummary);
        message = view.findViewById(R.id.tvTxMessage);
        progress = view.findViewById(R.id.transactionsProgress);

        adapter = new TransactionsAdapter(requireContext());
        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        recycler.setAdapter(adapter);

        view.findViewById(R.id.btnRefreshHistory).setOnClickListener(v -> loadHistory());
    }

    @Override
    public void onResume() {
        super.onResume();
        loadHistory();
    }

    private void loadHistory() {
        if (loading || !isAdded()) {
            return;
        }
        loading = true;
        progress.setVisibility(View.VISIBLE);
        message.setVisibility(View.GONE);

        activity.runDeviceTask(ip, client -> {
            JSONArray array = client.transactions();
            List<Transaction> rows = new ArrayList<>();
            for (int i = 0; i < array.length(); i++) {
                JSONObject object = array.optJSONObject(i);
                if (object != null) {
                    rows.add(Transaction.fromJson(object));
                }
            }
            return rows;
        }, rows -> {
            loading = false;
            if (!isAdded()) {
                return;
            }
            progress.setVisibility(View.GONE);
            adapter.submit(rows);
            emptyState.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
            recycler.setVisibility(rows.isEmpty() ? View.GONE : View.VISIBLE);

            int success = 0;
            double total = 0;
            for (Transaction tx : rows) {
                if (tx.success) {
                    success++;
                    total += tx.amount;
                }
            }
            if (rows.isEmpty()) {
                summary.setText(R.string.transactions_subtitle);
            } else {
                summary.setText(rows.size() + " payment(s) · " + success + " successful · "
                        + PaymentCard.money(total) + " collected");
            }
        }, e -> {
            loading = false;
            if (!isAdded()) {
                return;
            }
            progress.setVisibility(View.GONE);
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
}
