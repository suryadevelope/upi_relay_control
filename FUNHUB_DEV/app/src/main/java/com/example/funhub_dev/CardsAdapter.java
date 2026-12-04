package com.example.funhub_dev;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.List;

public class CardsAdapter extends RecyclerView.Adapter<CardsAdapter.Holder> {
    public interface Listener {
        void onCardSelected(int position);
    }

    private final Context context;
    private final Listener listener;
    private final List<PaymentCard> items = new ArrayList<>();
    private int selected = -1;

    public CardsAdapter(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void submit(List<PaymentCard> cards, int selectedPosition) {
        items.clear();
        items.addAll(cards);
        selected = selectedPosition;
        notifyDataSetChanged();
    }

    public int getSelected() {
        return selected;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_card, parent, false);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        PaymentCard card = items.get(position);
        holder.amount.setText(PaymentCard.money(card.amount));
        holder.mode.setText(PaymentCard.modeLabel(card.mode));
        holder.details.setText(card.details());

        if (position == selected) {
            holder.card.setStrokeColor(ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.brand_primary)));
            holder.card.setStrokeWidth(dp(2));
        } else {
            holder.card.setStrokeColor(ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.app_outline_variant)));
            holder.card.setStrokeWidth(dp(1));
        }

        holder.itemView.setOnClickListener(v -> {
            int current = holder.getBindingAdapterPosition();
            if (current == RecyclerView.NO_POSITION) {
                return;
            }
            selected = current;
            notifyDataSetChanged();
            listener.onCardSelected(current);
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static class Holder extends RecyclerView.ViewHolder {
        final MaterialCardView card;
        final TextView amount;
        final TextView mode;
        final TextView details;

        Holder(@NonNull View itemView) {
            super(itemView);
            card = (MaterialCardView) itemView;
            amount = itemView.findViewById(R.id.tvAmount);
            mode = itemView.findViewById(R.id.tvMode);
            details = itemView.findViewById(R.id.tvDetails);
        }
    }
}
