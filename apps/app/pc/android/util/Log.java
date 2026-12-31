package android.util;
public final class Log {
  public static int i(String t, String m) { System.out.println("LOG " + m); return 0; }
  public static int w(String t, String m) { System.out.println("LOG " + m); return 0; }
  public static int d(String t, String m) { return 0; }
  public static int v(String t, String m) { return 0; } public static int w(String t, String m, Throwable e) { System.out.println("LOG " + m + " " + e); return 0; } public static int e(String t, String m, Throwable e) { e.printStackTrace(); return 0; } }
