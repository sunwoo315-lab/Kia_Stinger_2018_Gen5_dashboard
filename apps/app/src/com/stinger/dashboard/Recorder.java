package com.stinger.dashboard;

import android.content.Context;
import android.os.Environment;
import android.os.Handler;
import android.os.StatFs;
import android.util.Log;
import android.util.SparseArray;

import com.stinger.dashboard.core.CsvName;
import com.stinger.dashboard.core.Items;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.Locale;

/**
 * 받은 신호 원본을 내비 안쪽 저장소에 남긴다. 지도가 든 SD카드에는 평소에 쓰지 않고, 단추를 눌렀을 때만 복사한다.
 * 연결 뒤 60초는 모두, 그다음은 신호마다 1초에 하나. 줄 형식은 "ms,메시지 번호,16진수".
 * 제어기 상태(0x8610)는 뒤쪽 전압·온도 값이 늘 흔들리므로, 앞의 네 바이트가 바뀌었거나 1분이 지났을 때만 남긴다.
 */
final class Recorder {
    private static final long FULL_MS = 60000, EACH_MS = 1000, SD_MS = 5000;
    /** 하루 파일(sig_yyyyMMdd.csv)이 이만큼 커지면 _2, _3 …으로 넘긴다. v3.3: 4MB → 8MB. */
    private static final int FILE_MAX = 8 << 20, TOTAL_MAX = 24 << 20;
    private static final char[] HEX = "0123456789ABCDEF".toCharArray();
    static final String FOLDER = "StingerDash";

    interface Done {
        void onDone(String message);
    }

    private final File dir;
    private final Handler io, main;
    private final SparseArray<long[]> last = new SparseArray<long[]>();
    private StringBuilder buf = new StringBuilder(8192);
    private long fullUntil;
    private File file;
    private volatile String sdState = "SD카드 기록 확인 중";
    private long sdAt;
    volatile long bytes;
    volatile int files;

    Recorder(Context c, Handler io, Handler main) {
        this.io = io;
        this.main = main;
        dir = folder(c, "log");
        io.post(new Runnable() {
            @Override public void run() {
                trim();
            }
        });
    }

    /** 기본 외부 저장소가 내비 안쪽이면 PC에서 꺼내기 쉬운 그쪽을, 빼는 카드이면 앱 폴더를 쓴다. */
    static File folder(Context c, String name) {
        File d = null;
        try {
            if (!Environment.isExternalStorageRemovable() && Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState())) d = c.getExternalFilesDir(name);
        } catch (RuntimeException e) {
            d = null;
        }
        if (d == null || !d.canWrite()) d = new File(c.getFilesDir(), name);
        d.mkdirs();
        return d;
    }

    void full(long now, long ms) {
        fullUntil = Math.max(fullUntil, now + ms);
    }

    void linked(long now, boolean up) {
        if (up) full(now, FULL_MS);
        line(now, up ? "link up" : "link down");
    }

    void message(int id, byte[] d, long t) {
        long[] l = last.get(id);
        if (l == null) last.put(id, l = new long[] {Long.MIN_VALUE / 2, 0});
        if (id == Items.AVN && d.length > 3) {
            long k = (d[0] & 255) << 16 | (d[1] & 255) << 8 | d[2] & 255;
            k = k << 8 | d[3] & 255;
            if (k == l[1] && t - l[0] < FULL_MS) return;
            l[1] = k;
        } else if (t > fullUntil && t - l[0] < EACH_MS) return;
        l[0] = t;
        write(t, Integer.toHexString(id), d);
    }

    /** 붙었을 때 읽은 마지막 값. 그때 온 신호가 아니므로 번호 앞에 "last "를 붙인다. */
    void last(int id, byte[] d, long t) {
        write(t, "last " + Integer.toHexString(id), d);
    }

    private void write(long t, String id, byte[] d) {
        buf.append(t).append(',').append(id).append(',');
        for (byte b : d) buf.append(HEX[b >> 4 & 15]).append(HEX[b & 15]);
        buf.append('\n');
    }

    void line(long t, String s) {
        buf.append(t).append(",,").append(s).append(" @").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date())).append('\n');
    }

    void events(StringBuilder e) {
        if (e.length() == 0) return;
        buf.append(e);
        e.setLength(0);
    }

    /** 5초마다 SD 복사 상태만 본다. 버퍼 저장은 Core.saveLogs()가 drive·dyno와 한꺼번에 부른다. */
    void tick(long now) {
        if (now - sdAt < SD_MS) return;
        sdAt = now;
        io.post(new Runnable() {
            @Override public void run() {
                sdState = sdCheck();
            }
        });
    }

    /** 연결 화면에 보여 줄 SD카드 복사 상태. 앱은 카드를 읽기만 한다. */
    String sdState() {
        return sdState;
    }

    /** SD카드에 새 기록이 언제까지 옮겨졌는지, 아직 내비에만 있는 기록이 있는지 본다. */
    private String sdCheck() {
        File card = new File("/storage/sdcard1");
        if (!new File(card, "LOG_COPY").exists() || !new File(card, "stinger_log.sh").exists()) {
            return "SD 복사 파일 없음 (LOG_COPY 등)";
        }
        File out = new File(card, FOLDER);
        long newest = 0;
        File[] subs = out.listFiles();
        if (subs != null) {
            for (File d : subs) {
                String n = d.getName();
                if (!d.isDirectory() || n.length() != 7 || n.charAt(4) != '-') continue;
                File[] fs = d.listFiles();
                if (fs == null) continue;
                for (File f : fs) {
                    if (f.getName().endsWith(".csv") && f.lastModified() > newest) newest = f.lastModified();
                }
            }
        }
        boolean pending = false;
        File driveDir = dir.getParentFile() == null ? null : new File(dir.getParentFile(), "drive");
        File[] mine = driveDir == null ? null : driveDir.listFiles();
        if (mine != null) {
            Arrays.sort(mine, new Comparator<File>() {
                @Override public int compare(File x, File y) {
                    return x.getName().compareTo(y.getName());
                }
            });
            for (File f : mine) {
                String n = f.getName();
                if (!n.startsWith("drive_") || n.length() < 18) continue;
                File t = new File(new File(out, n.substring(6, 10) + "-" + n.substring(10, 12)), n);
                if (f.length() > t.length()) pending = true;
            }
        }
        if (newest <= 0) return pending ? "SD 기록 없음 · 복사 대기" : "SD 기록 없음";
        String hm = new SimpleDateFormat("HH:mm", Locale.US).format(new Date(newest));
        return pending ? "SD 기록 " + hm + " · 새 기록 대기" : "SD 기록됨 " + hm;
    }

    /** 쌓인 기록을 io 스레드로 넘긴다. 종료 직전 Core가 바로 부른다. */
    void flush() {
        if (buf.length() == 0) return;
        final String s = buf.toString();
        buf.setLength(0);
        io.post(new Runnable() {
            @Override public void run() {
                append(s);
            }
        });
    }

    private void append(String s) {
        FileOutputStream o = null;
        try {
            boolean selected = false;
            String today = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
            // 날짜가 바뀌면 새 날짜 파일로 간다. 같은 날이면 재시작에도 이어 쓴다.
            if (file != null && CsvName.number(file.getName(), "sig_", today) == 0) {
                file = null;
                selected = true;
            }
            if (file == null) {
                file = pickSig(today);
                selected = true;
            } else if (file.length() > FILE_MAX) {
                file = nextSig(today, file);
                selected = true;
            }
            if (selected) trim();
            boolean first = !file.exists();
            o = new FileOutputStream(file, true);
            byte[] b = s.getBytes("UTF-8");
            o.write(b);
            bytes += b.length;
            if (first) files++;
        } catch (IOException e) {
            Log.w("StingerDash", "log failed", e);
        } finally {
            Store.close(o);
        }
    }

    /** 오늘의 sig_yyyyMMdd[_n].csv 중 가장 높은 번호를 고른다. 그 파일이 이미 8MB를 넘었으면 다음 번호. */
    private File pickSig(String day) {
        File[] a = dir.listFiles();
        int max = 0;
        if (a != null) {
            for (File f : a) {
                int k = CsvName.number(f.getName(), "sig_", day);
                if (k > max) max = k;
            }
        }
        if (max == 0) return new File(dir, CsvName.sig(day, 1));
        File f = new File(dir, CsvName.sig(day, max));
        if (f.length() <= FILE_MAX) return f;
        return nextSig(day, f);
    }

    private File nextSig(String day, File cur) {
        int k = CsvName.number(cur.getName(), "sig_", day);
        if (k < 1) k = 0;
        File f;
        do {
            k++;
            f = new File(dir, CsvName.sig(day, k));
        } while (f.exists() && f.length() > FILE_MAX);
        return f;
    }

    private File[] list() {
        File[] a = dir.listFiles();
        if (a == null) return new File[0];
        Arrays.sort(a, new Comparator<File>() {
            @Override public int compare(File x, File y) {
                return x.getName().compareTo(y.getName());
            }
        });
        return a;
    }

    /** 이 앱이 만든 신호 기록만, 오래된 것부터 지운다. */
    private void trim() {
        File[] a = list();
        long sum = 0;
        for (File f : a) sum += f.length();
        int n = a.length;
        for (File f : a) {
            if (sum <= TOTAL_MAX) break;
            if (!f.getName().startsWith("sig_") || f.equals(file)) continue;
            long l = f.length();
            if (f.delete()) {
                sum -= l;
                n--;
            }
        }
        bytes = sum;
        files = n;
    }

    /** 오류 내용을 바로 남긴다. 어느 스레드에서나 부를 수 있다. */
    void crash(Throwable e) {
        StringWriter w = new StringWriter();
        e.printStackTrace(new PrintWriter(w));
        FileOutputStream o = null;
        try {
            o = new FileOutputStream(new File(dir, "crash.txt"));
            o.write((new Date() + "\n" + w).getBytes("UTF-8"));
        } catch (IOException x) {
            // 남기지 못하면 그대로 끝낸다
        } finally {
            Store.close(o);
        }
    }

    /** 기록을 USB(있으면) 또는 SD카드의 StingerDash 폴더로 복사한다. 다른 파일은 건드리지 않는다. */
    void export(final Done done) {
        flush();
        io.post(new Runnable() {
            @Override public void run() {
                String m = "꽂힌 USB나 SD카드를 찾지 못했습니다";
                for (String root : new String[] {"/storage/usb0", "/storage/usb1", "/storage/sdcard1"}) {
                    if (!mounted(root)) continue;
                    String name = root.contains("usb") ? "USB" : "SD카드";
                    // 이 내비는 USB와 SD카드를 읽기 전용으로 연결하고, 쓰기로 바꾸는 것은 순정 앱만 할 수 있다
                    if (!new File(root).canWrite()) {
                        m = kept(dir.getParent(), new File("/storage/sdcard1"));
                        continue;
                    }
                    m = copy(new File(root), name);
                    break;
                }
                final String s = m;
                main.post(new Runnable() {
                    @Override public void run() {
                        done.onDone(s);
                    }
                });
            }
        });
    }

    /** 카드에 쓸 수 없어도 기록은 남는다는 것과, 카드로 옮겨지고 있는지를 알린다. 카드로 옮기는 것은 부팅할 때 도는 stinger_log.sh다. */
    static String kept(String where, File card) {
        boolean on = new File(card, "LOG_COPY").exists() && new File(card, "stinger_log.sh").exists();
        String s = !on ? "SD카드로 옮기려면 복사 파일 3개를 넣어야 합니다" : new File(card, FOLDER).isDirectory() ? "SD카드로 자동으로 옮겨지고 있습니다" : "SD카드로 자동으로 옮길 준비가 됐습니다";
        return "기록은 내비 안에 저장되어 있습니다. " + s + "\n" + where;
    }

    /** 빈 폴더만 있는 자리에 쓰지 않도록 실제로 연결된 것만. */
    private static boolean mounted(String root) {
        FileInputStream in = null;
        try {
            in = new FileInputStream("/proc/mounts");
            byte[] b = new byte[65536];
            int n = 0, r;
            while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) n += r;
            return new String(b, 0, n, "UTF-8").contains(" " + root + " ");
        } catch (IOException e) {
            return false;
        } finally {
            Store.close(in);
        }
    }

    private String copy(File root, String name) {
        File out = new File(root, FOLDER);
        StatFs st = new StatFs(root.getPath());
        long free = (long) st.getAvailableBlocks() * st.getBlockSize();
        if (free < TOTAL_MAX * 2L) return name + "에 남은 자리가 모자랍니다";
        if (!out.isDirectory() && !out.mkdirs()) return name + "에 쓸 수 없습니다";
        int n = 0;
        for (File f : list()) {
            FileInputStream in = null;
            FileOutputStream o = null;
            try {
                in = new FileInputStream(f);
                o = new FileOutputStream(new File(out, f.getName()));
                byte[] b = new byte[65536];
                int r;
                while ((r = in.read(b)) > 0) o.write(b, 0, r);
                o.getFD().sync();
                n++;
            } catch (IOException e) {
                Log.w("StingerDash", "copy failed", e);
                return name + "에 " + n + "개만 복사하고 멈췄습니다";
            } finally {
                Store.close(in);
                Store.close(o);
            }
        }
        return n == 0 ? "복사할 기록이 없습니다" : name + "의 " + FOLDER + " 폴더에 " + n + "개를 복사했습니다";
    }
}
