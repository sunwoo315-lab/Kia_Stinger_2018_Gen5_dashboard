package android.app;
import java.util.*;
public class ActivityManager {
    public static class RunningTaskInfo { public int id; public android.content.ComponentName topActivity; }
    public static String top = "com.lge.navi/.Main";
    public List<RunningTaskInfo> getRunningTasks(int n) { RunningTaskInfo t = new RunningTaskInfo(); t.topActivity = new android.content.ComponentName(top); return Arrays.asList(t); }
    public void moveTaskToFront(int id, int flags) {}
}
