package com.example.funhub_dev;

import org.json.JSONObject;

import java.util.Locale;

/** One payment record from /api/v1/transactions. */
public class Transaction {
    public String qrId = "";
    public String paymentId = "";
    public double amount;
    public int duration;
    public long timestampSec;
    public boolean success;

    public static Transaction fromJson(JSONObject object) {
        Transaction tx = new Transaction();
        tx.qrId = object.optString("qrId", "");
        tx.paymentId = object.optString("paymentId", "");
        tx.amount = object.optDouble("amount", 0);
        tx.duration = object.optInt("duration", 0);
        tx.timestampSec = object.optLong("timestampSec", 0);
        tx.success = object.optBoolean("success", false);
        return tx;
    }

    public String uptime() {
        long total = Math.max(0, timestampSec);
        long hours = total / 3600;
        long minutes = (total % 3600) / 60;
        long seconds = total % 60;
        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds);
    }
}
