package com.example.funhub_dev;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public class TransactionsAdapter extends RecyclerView.Adapter<TransactionsAdapter.Holder> {
    private final Context context;
    private final List<Transaction> items = new ArrayList<>();

    public TransactionsAdapter(Context context) {
        this.context = context;
    }

    public void submit(List<Transaction> transactions) {
        items.clear();
        items.addAll(transactions);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_transaction, parent, false);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        Transaction tx = items.get(position);
        holder.amount.setText(PaymentCard.money(tx.amount));
        holder.time.setText("Uptime " + tx.uptime());
        holder.ids.setText("QR " + (tx.qrId.isEmpty() ? "—" : tx.qrId)
                + (tx.paymentId.isEmpty() ? "" : " · PAY " + tx.paymentId));
        holder.result.setText(tx.success ? "OK" : "FAILED");
        ViewCompat.setBackgroundTintList(holder.result, ColorStateList.valueOf(
                ContextCompat.getColor(context, tx.success ? R.color.success_chip : R.color.danger_chip)));
        holder.duration.setText(tx.duration + " s relay");
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final TextView amount;
        final TextView time;
        final TextView ids;
        final TextView result;
        final TextView duration;

        Holder(@NonNull View itemView) {
            super(itemView);
            amount = itemView.findViewById(R.id.tvTxAmount);
            time = itemView.findViewById(R.id.tvTxTime);
            ids = itemView.findViewById(R.id.tvTxIds);
            result = itemView.findViewById(R.id.tvTxResult);
            duration = itemView.findViewById(R.id.tvTxDuration);
        }
    }
}
