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

public class DevicesAdapter extends RecyclerView.Adapter<DevicesAdapter.Holder> {
    public interface Listener {
        void onDeviceClick(DeviceInfo info);

        void onDeviceLongClick(DeviceInfo info);
    }

    private final Context context;
    private final Listener listener;
    private final List<DeviceInfo> items = new ArrayList<>();

    public DevicesAdapter(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void submit(List<DeviceInfo> devices) {
        items.clear();
        items.addAll(devices);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_device, parent, false);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        DeviceInfo info = items.get(position);
        holder.name.setText(info.name);
        holder.avatar.setText(info.initial());

        String address = info.ip;
        if (info.port != SgwClient.API_PORT) {
            address += ":" + info.port;
        }
        if (!info.online) {
            address += " · saved";
        }
        holder.ip.setText(address);

        int chipColor = ContextCompat.getColor(context,
                info.serviceEnabled ? R.color.success_chip : R.color.danger_chip);
        holder.service.setText(info.serviceEnabled ? "SERVICE ON" : "STOPPED");
        ViewCompat.setBackgroundTintList(holder.service, ColorStateList.valueOf(chipColor));

        holder.wifi.setText(info.online ? info.wifiLabel() : "Not found");
        ViewCompat.setBackgroundTintList(holder.avatar, ColorStateList.valueOf(
                ContextCompat.getColor(context, R.color.brand_primary_container)));
        holder.avatar.setTextColor(ContextCompat.getColor(
                context, R.color.brand_on_primary_container));

        holder.itemView.setOnClickListener(v -> listener.onDeviceClick(info));
        holder.itemView.setOnLongClickListener(v -> {
            listener.onDeviceLongClick(info);
            return true;
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final TextView avatar;
        final TextView name;
        final TextView ip;
        final TextView service;
        final TextView wifi;

        Holder(@NonNull View itemView) {
            super(itemView);
            avatar = itemView.findViewById(R.id.tvAvatar);
            name = itemView.findViewById(R.id.tvDeviceName);
            ip = itemView.findViewById(R.id.tvDeviceIp);
            service = itemView.findViewById(R.id.tvServiceChip);
            wifi = itemView.findViewById(R.id.tvWifiState);
        }
    }
}
