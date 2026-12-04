package com.example.funhub_dev;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public class WifiAdapter extends RecyclerView.Adapter<WifiAdapter.Holder> {
    public interface Listener {
        void onNetworkSelected(WifiNetwork network);
    }

    private final Context context;
    private final Listener listener;
    private final List<WifiNetwork> items = new ArrayList<>();

    public WifiAdapter(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void submit(List<WifiNetwork> networks) {
        items.clear();
        items.addAll(networks);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_wifi, parent, false);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        WifiNetwork network = items.get(position);
        holder.ssid.setText(network.ssid.isEmpty() ? "(hidden network)" : network.ssid);
        holder.security.setText((network.secured ? "Secured" : "Open")
                + " · " + network.signalLabel() + " (" + network.rssi + " dBm)");
        holder.rssi.setText(network.secured ? "🔒" : "");

        int tint = network.rssi >= -70 ? R.color.brand_primary
                : network.rssi >= -80 ? R.color.warning : R.color.danger;
        holder.icon.setColorFilter(ContextCompat.getColor(context, tint));
        holder.itemView.setOnClickListener(v -> listener.onNetworkSelected(network));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ImageView icon;
        final TextView ssid;
        final TextView security;
        final TextView rssi;

        Holder(@NonNull View itemView) {
            super(itemView);
            icon = itemView.findViewById(R.id.ivWifi);
            ssid = itemView.findViewById(R.id.tvSsid);
            security = itemView.findViewById(R.id.tvSecurity);
            rssi = itemView.findViewById(R.id.tvRssi);
        }
    }
}
