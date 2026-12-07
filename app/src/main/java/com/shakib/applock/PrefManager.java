package com.shakib.applock;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HashSet;
import java.util.Set;

public class PrefManager {
    private static final String PREFS_NAME = "pixel_applock_prefs";
    private static final String KEY_PIN_HASH = "pin_hash";
    private static final String KEY_PIN_SALT = "pin_salt";
    private static final String KEY_LOCKED_APPS = "locked_apps";
    private static final String KEY_FINGERPRINT = "fingerprint_enabled";
    private static final String KEY_RELOCK_DELAY_MS = "relock_delay_ms";

    public static final long RELOCK_IMMEDIATE = 0L;
    public static final long RELOCK_SCREEN_OFF = -1L;

    private final SharedPreferences prefs;

    public PrefManager(Context context) {
        this.prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public boolean hasPin() {
        return prefs.contains(KEY_PIN_HASH) && prefs.contains(KEY_PIN_SALT);
    }

    public void setPin(String pin) {
        byte[] saltBytes = new byte[16];
        new SecureRandom().nextBytes(saltBytes);
        String salt = Base64.encodeToString(saltBytes, Base64.NO_WRAP);
        String hash = hashPin(pin, salt);
        prefs.edit()
                .putString(KEY_PIN_SALT, salt)
                .putString(KEY_PIN_HASH, hash)
                .apply();
    }

    public boolean verifyPin(String pin) {
        String salt = prefs.getString(KEY_PIN_SALT, null);
        String expectedHash = prefs.getString(KEY_PIN_HASH, null);
        if (salt == null || expectedHash == null || pin == null) {
            return false;
        }
        String actualHash = hashPin(pin, salt);
        return MessageDigest.isEqual(
                expectedHash.getBytes(StandardCharsets.UTF_8),
                actualHash.getBytes(StandardCharsets.UTF_8)
        );
    }

    private String hashPin(String pin, String salt) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(salt.getBytes(StandardCharsets.UTF_8));
            byte[] hashed = digest.digest(pin.getBytes(StandardCharsets.UTF_8));
            return Base64.encodeToString(hashed, Base64.NO_WRAP);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public Set<String> getLockedPackages() {
        Set<String> stored = prefs.getStringSet(KEY_LOCKED_APPS, null);
        return stored == null ? new HashSet<>() : new HashSet<>(stored);
    }

    public boolean isPackageLocked(String packageName) {
        if (packageName == null) return false;
        return getLockedPackages().contains(packageName);
    }

    public void setPackageLocked(String packageName, boolean locked) {
        Set<String> current = getLockedPackages();
        if (locked) {
            current.add(packageName);
        } else {
            current.remove(packageName);
        }
        prefs.edit().putStringSet(KEY_LOCKED_APPS, current).apply();
    }

    public boolean isFingerprintEnabled() {
        return prefs.getBoolean(KEY_FINGERPRINT, true);
    }

    public void setFingerprintEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_FINGERPRINT, enabled).apply();
    }

    public long getRelockDelayMs() {
        return prefs.getLong(KEY_RELOCK_DELAY_MS, RELOCK_IMMEDIATE);
    }

    public void setRelockDelayMs(long delayMs) {
        prefs.edit().putLong(KEY_RELOCK_DELAY_MS, delayMs).apply();
    }

    public String getRelockSummary() {
        long delayMs = getRelockDelayMs();
        if (delayMs < 0) {
            return "Until screen turns off";
        }
        if (delayMs == 0) {
            return "Immediately on exit";
        }
        long totalSeconds = delayMs / 1000L;
        if (totalSeconds % 60 == 0) {
            long mins = totalSeconds / 60;
            return mins == 1 ? "1 minute after exit" : mins + " minutes after exit";
        }
        return totalSeconds + " seconds after exit";
    }
}
