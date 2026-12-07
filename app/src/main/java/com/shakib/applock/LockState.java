package com.shakib.applock;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class LockState {
    private static final long RELAUNCH_GRACE_MS = 1200L;

    private static final Set<String> unlockedSessionPackages = ConcurrentHashMap.newKeySet();
    private static final Map<String, Long> leftAppTimestampMs = new ConcurrentHashMap<>();
    private static volatile String lastUnlockedPackage = null;
    private static volatile long lastUnlockedTimeMs = 0L;
    private static volatile boolean lockScreenActive = false;
    private static volatile boolean mainUnlocked = false;

    private LockState() {
    }

    public static void setLockScreenActive(boolean active) {
        lockScreenActive = active;
    }

    public static boolean isLockScreenActive() {
        return lockScreenActive;
    }

    public static boolean isMainUnlocked() {
        return mainUnlocked;
    }

    public static void setMainUnlocked(boolean unlocked) {
        mainUnlocked = unlocked;
    }

    public static void markPackageUnlocked(String packageName) {
        if (packageName == null) return;
        lastUnlockedPackage = packageName;
        lastUnlockedTimeMs = System.currentTimeMillis();
        unlockedSessionPackages.add(packageName);
        leftAppTimestampMs.remove(packageName);
    }

    public static void onForegroundAppChanged(String packageName, PrefManager prefs) {
        if (packageName == null || lockScreenActive) return;

        if (lastUnlockedPackage != null && !packageName.equals(lastUnlockedPackage)) {
            long elapsed = System.currentTimeMillis() - lastUnlockedTimeMs;
            if (elapsed > 250L) {
                long delayMs = prefs.getRelockDelayMs();
                if (delayMs == PrefManager.RELOCK_IMMEDIATE) {
                    unlockedSessionPackages.remove(lastUnlockedPackage);
                    leftAppTimestampMs.remove(lastUnlockedPackage);
                } else if (unlockedSessionPackages.contains(lastUnlockedPackage)) {
                    leftAppTimestampMs.put(lastUnlockedPackage, System.currentTimeMillis());
                }
                lastUnlockedPackage = null;
            }
        }
    }

    public static boolean shouldLock(String packageName, PrefManager prefs) {
        if (packageName == null || lockScreenActive) {
            return false;
        }
        if (packageName.equals(lastUnlockedPackage)) {
            if ((System.currentTimeMillis() - lastUnlockedTimeMs) < RELAUNCH_GRACE_MS
                    || unlockedSessionPackages.contains(packageName)) {
                return false;
            }
        }
        if (!unlockedSessionPackages.contains(packageName)) {
            return true;
        }

        long delayMs = prefs.getRelockDelayMs();
        if (delayMs < 0) {
            lastUnlockedPackage = packageName;
            leftAppTimestampMs.remove(packageName);
            return false;
        }
        if (delayMs == 0) {
            unlockedSessionPackages.remove(packageName);
            leftAppTimestampMs.remove(packageName);
            return true;
        }

        Long leftAt = leftAppTimestampMs.get(packageName);
        if (leftAt != null && (System.currentTimeMillis() - leftAt) >= delayMs) {
            unlockedSessionPackages.remove(packageName);
            leftAppTimestampMs.remove(packageName);
            return true;
        }

        leftAppTimestampMs.remove(packageName);
        lastUnlockedPackage = packageName;
        return false;
    }

    public static void clearAllOnScreenOff() {
        unlockedSessionPackages.clear();
        leftAppTimestampMs.clear();
        lastUnlockedPackage = null;
        lastUnlockedTimeMs = 0L;
        mainUnlocked = false;
    }

    public static void clearSessionOnSettingChange() {
        unlockedSessionPackages.clear();
        leftAppTimestampMs.clear();
        lastUnlockedPackage = null;
        lastUnlockedTimeMs = 0L;
    }
}
