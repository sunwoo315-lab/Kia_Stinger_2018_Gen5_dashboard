package android.content;
public class Intent {
    public static final String ACTION_SHUTDOWN = "android.intent.action.ACTION_SHUTDOWN", ACTION_BOOT_COMPLETED = "android.intent.action.BOOT_COMPLETED", ACTION_MY_PACKAGE_REPLACED = "android.intent.action.MY_PACKAGE_REPLACED";
    public static final int FLAG_ACTIVITY_NEW_TASK = 0x10000000, FLAG_ACTIVITY_RESET_TASK_IF_NEEDED = 0x00200000;
    public Class<?> c; public String a;
    public Intent(String a) { this.a = a; }
    public Intent(Context x, Class<?> c) { this.c = c; }
    public Intent addFlags(int f) { return this; }
    public String getAction() { return a; }
    public Intent setPackage(String p) { return this; } public String getPackageExtra() { return null; } public int getIntExtra(String k, int d) { return d; } public Object getParcelableExtra(String k) { return null; } public boolean getBooleanExtra(String k, boolean d) { return d; } public String getStringExtra(String k) { return null; }
}
