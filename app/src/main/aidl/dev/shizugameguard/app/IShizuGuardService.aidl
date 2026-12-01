package dev.shizugameguard.app;

interface IShizuGuardService {
    void destroy() = 16777114;

    int getUid();
    String getAppOpMode(String packageName, String op);
    int setAppOpMode(String packageName, String op, String mode);
    boolean isBackgroundNetRestricted(int uid);
    int setBackgroundNetRestricted(int uid, boolean restricted);
    int forceStopPackage(String packageName);
    int grantUsageStatsPermission(String selfPackageName);
}
