package com.example.funhub_dev;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

/** One amount card and the relay action that runs after its payment. */
public class PaymentCard {
    public static final int MODE_TIMER = 0;
    public static final int MODE_PULSE_MESSAGE = 1;
    public static final int MODE_PULSE_COUNT = 2;

    public static final int MAX_CARDS = 10;
    public static final int MAX_PULSE_COUNT = 200;
    public static final int MAX_RELAY_SECONDS = 86400;
    public static final String DEFAULT_MESSAGE = "Best of luck for the game";

    public double amount;
    public int duration;
    public int mode = MODE_TIMER;
    public int pulseCount = 1;
    public int pulseOnSec = 2;
    public int pulseOffSec = 1;
    public int pulseWaitSec = 60;
    public String pulseMessage = DEFAULT_MESSAGE;

    public static String modeLabel(int mode) {
        switch (mode) {
            case MODE_PULSE_MESSAGE:
                return "Pulse — ON → message → wait → home";
            case MODE_PULSE_COUNT:
                return "Pulse count — ON/OFF × N";
            case MODE_TIMER:
            default:
                return "Timer — ON for set seconds";
        }
    }

    public static String[] modeLabels() {
        return new String[]{
                modeLabel(MODE_TIMER),
                modeLabel(MODE_PULSE_MESSAGE),
                modeLabel(MODE_PULSE_COUNT)
        };
    }

    public String details() {
        switch (mode) {
            case MODE_PULSE_MESSAGE:
                String message = pulseMessage == null || pulseMessage.trim().isEmpty()
                        ? DEFAULT_MESSAGE : pulseMessage.trim();
                return "ON " + duration + "s, then a " + pulseWaitSec + "s message wait"
                        + " · \"" + message + "\"";
            case MODE_PULSE_COUNT:
                return pulseCount + " pulses · ON " + pulseOnSec + "s / OFF " + pulseOffSec + "s";
            case MODE_TIMER:
            default:
                return "Relay ON once for " + duration + " seconds";
        }
    }

    public JSONObject toJson() {
        JSONObject object = new JSONObject();
        try {
            object.put("amount", amount);
            object.put("duration", duration);
            object.put("mode", mode);
            object.put("pulseCount", pulseCount);
            object.put("pulseOnSec", pulseOnSec);
            object.put("pulseOffSec", pulseOffSec);
            object.put("pulseWaitSec", pulseWaitSec);
            object.put("pulseMessage", pulseMessage == null ? DEFAULT_MESSAGE : pulseMessage);
        } catch (JSONException ignored) {
            // Values are primitives and strings.
        }
        return object;
    }

    public static PaymentCard fromJson(JSONObject object) {
        PaymentCard card = new PaymentCard();
        card.amount = object.optDouble("amount", 0);
        card.duration = object.optInt("duration", 0);
        card.mode = object.optInt("mode", MODE_TIMER);
        card.pulseCount = object.optInt("pulseCount", 1);
        card.pulseOnSec = object.optInt("pulseOnSec", 2);
        card.pulseOffSec = object.optInt("pulseOffSec", 1);
        card.pulseWaitSec = object.optInt("pulseWaitSec", 60);
        card.pulseMessage = object.optString("pulseMessage", DEFAULT_MESSAGE);
        return card;
    }

    public static String money(double value) {
        if (value == Math.rint(value)) {
            return "₹" + (long) value;
        }
        return "₹" + String.format(Locale.US, "%.2f", value);
    }
}
