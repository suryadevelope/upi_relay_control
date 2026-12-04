package com.example.funhub_dev;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.spec.KeySpec;
import java.util.Arrays;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Local admin account for the app itself. Mirrors desktop_app/app_auth.py:
 * a salted PBKDF2-SHA256 hash, 5 failures, 60-second lockout.
 */
public class AppAuth {
    private static final String PREFS = "funhub_app_auth";
    private static final String KEY_USERNAME = "username";
    private static final String KEY_SALT = "salt";
    private static final String KEY_HASH = "hash";
    private static final String KEY_ITERATIONS = "iterations";
    private static final String KEY_ALGORITHM = "algorithm";

    private static final int ITERATIONS = 310_000;
    private static final int MAX_FAILURES = 5;
    private static final int LOCK_SECONDS = 60;
    private static final String ALGO_SHA256 = "PBKDF2WithHmacSHA256";
    private static final String ALGO_SHA1 = "PBKDF2WithHmacSHA1";

    private final SharedPreferences prefs;
    private int failures;
    private long lockedUntilMs;

    public AppAuth(Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public boolean hasAccount() {
        return prefs.contains(KEY_HASH) && prefs.contains(KEY_USERNAME);
    }

    public String username() {
        return prefs.getString(KEY_USERNAME, null);
    }

    public synchronized void createAccount(String username, String password) {
        if (username == null || username.trim().isEmpty()) {
            throw new IllegalArgumentException("Username is required.");
        }
        if (password == null || password.length() < 8) {
            throw new IllegalArgumentException("Password must be at least 8 characters.");
        }

        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        String algorithm = pickAlgorithm();
        byte[] hash = derive(password, salt, ITERATIONS, algorithm);

        prefs.edit()
                .putString(KEY_USERNAME, username.trim())
                .putString(KEY_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
                .putString(KEY_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
                .putInt(KEY_ITERATIONS, ITERATIONS)
                .putString(KEY_ALGORITHM, algorithm)
                .apply();
    }

    /** True when the credentials match. Short lockout after repeated failures. */
    public synchronized boolean verify(String username, String password) {
        long now = System.currentTimeMillis();
        if (now < lockedUntilMs) {
            return false;
        }
        if (!hasAccount() || password == null) {
            return false;
        }

        byte[] salt;
        byte[] expected;
        String algorithm;
        int iterations;
        try {
            salt = Base64.decode(prefs.getString(KEY_SALT, ""), Base64.NO_WRAP);
            expected = Base64.decode(prefs.getString(KEY_HASH, ""), Base64.NO_WRAP);
            algorithm = prefs.getString(KEY_ALGORITHM, ALGO_SHA256);
            iterations = prefs.getInt(KEY_ITERATIONS, ITERATIONS);
        } catch (IllegalArgumentException e) {
            return false;
        }

        byte[] actual = derive(password, salt, iterations, algorithm);
        boolean ok = MessageDigest.isEqual(actual, expected)
                && username != null
                && username.trim().equals(prefs.getString(KEY_USERNAME, ""));

        Arrays.fill(actual, (byte) 0);
        if (ok) {
            failures = 0;
            return true;
        }

        failures++;
        if (failures >= MAX_FAILURES) {
            lockedUntilMs = now + LOCK_SECONDS * 1000L;
            failures = 0;
        }
        return false;
    }

    public synchronized int secondsLocked() {
        long remaining = lockedUntilMs - System.currentTimeMillis();
        return remaining <= 0 ? 0 : (int) Math.ceil(remaining / 1000.0);
    }

    private static String pickAlgorithm() {
        try {
            SecretKeyFactory.getInstance(ALGO_SHA256);
            return ALGO_SHA256;
        } catch (Exception ignored) {
            return ALGO_SHA1;
        }
    }

    private static byte[] derive(String password, byte[] salt, int iterations, String algorithm) {
        KeySpec spec = new PBEKeySpec(password.toCharArray(), salt, iterations, 256);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(algorithm);
            return factory.generateSecret(spec).getEncoded();
        } catch (Exception e) {
            throw new IllegalStateException("This device cannot derive a password hash.", e);
        }
    }
}
