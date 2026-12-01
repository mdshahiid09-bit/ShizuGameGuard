package dev.shizugameguard.app;

interface IShizuGuardService {
    void destroy() = 16777114;

    int getUid() = 1;
    String getAppOpMode(String packageName, String op) = 2;
    int setAppOpMode(String packageName, String op, String mode) = 3;
    boolean isBackgroundNetRestricted(int uid) = 4;
    int setBackgroundNetRestricted(int uid, boolean restricted) = 5;
    int forceStopPackage(String packageName) = 6;
    int grantUsageStatsPermission(String selfPackageName) = 7;
    String getForegroundPackage() = 8;
    int setStandbyBucket(String packageName, String bucket) = 9;
    String listUserPackages() = 10;
    int trimCaches() = 11;
    int compileGameSpeed(String packageName) = 12;
}
