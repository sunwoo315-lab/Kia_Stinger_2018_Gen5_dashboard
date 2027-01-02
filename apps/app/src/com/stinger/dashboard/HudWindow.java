package com.stinger.dashboard;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

import com.stinger.dashboard.core.Hud;
import com.stinger.dashboard.core.State;

import java.util.List;
import java.util.Locale;

/**
 * HW301 브리지가 보낸 CarPlay 경로 안내(회전 아이콘·거리·도로명)를 내비/CarPlay/대시보드 위에 띄우는 작은 창.
 * 누르면 대시보드를 열고, 끌면 옮긴다. 내비와 CarPlay 화면의 위치는 따로 기억한다.
 */
final class HudWindow extends View {
    /** 중앙 그래프와 같은 좌우 폭(248px)으로 줄인 HUD. */
    static final int W = 248, H = 100;
    private static final int TOP_BAR = 48, EDGE = 4, SLOP = 12, ICON = 80;
    private static final long DOUBLE_TAP_MS = 320, HIDE_HOLD_MS = 2000, DISMISS_FORGET_MS = 3000;

    private final Core core;
    private final WindowManager wm;
    private final ActivityManager am;
    private final WindowManager.LayoutParams lp;
    private final Gx g = new Gx();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF oval = new RectF();
    private Hud.Snap snap;
    private boolean added, projection, drag, down;
    private float downX, downY;
    private int fromX, fromY;
    private String drawn = "";
    /** 더블 탭으로 닫은 목적지. 새 목적지 검색/경로 종료 전까지 이 목적지에서는 다시 띄우지 않는다. */
    private String dismissedDest = "";
    private Hud.Snap lastSnap;
    private long lastActiveAt, lastTapAt, absentSince, failAt = -1;
    /** 한 번 탭: 더블 탭 여부를 320ms 기다린 뒤 카플레이 화면으로 돌아간다. */
    private final Runnable singleTap = new Runnable() {
        @Override public void run() {
            lastTapAt = 0;
            openCarPlay();
        }
    };

    HudWindow(Context c) {
        super(c);
        core = Core.get(c);
        wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        lp = new WindowManager.LayoutParams(W, H, WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        setContentDescription("경로 안내");
    }

    void update() {
        long now = SystemClock.elapsedRealtime();
        Hud.Snap s = core.hud.snap(now);
        boolean live = s.active && hasDestination(s);
        // 더블 탭으로 닫은 목적지는 새 목적지를 검색하거나 경로가 완전히 끝날 때까지(3초 이상 없음) 다시 띄우지 않는다.
        if (dismissedDest.length() > 0) {
            if (live) {
                if (!dismissedDest.equals(destOf(s))) {
                    dismissedDest = ""; // 다른 목적지 검색 → 새 안내로 표시
                    absentSince = 0;
                } else {
                    absentSince = 0;
                    snap = null;
                    if (added) hide();
                    return;
                }
            } else {
                if (absentSince == 0) absentSince = now;
                if (now - absentSince < DISMISS_FORGET_MS) {
                    snap = null;
                    if (added) hide();
                    return;
                }
                dismissedDest = ""; // 경로가 끝난 뒤 새 검색으로 간주
                absentSince = 0;
            }
        }
        if (!s.active) {
            // 경로 재계산 때 0/3 상태가 잠깐 오가도 2초 동안은 마지막 안내를 유지해 깜빡이지 않게 한다.
            if (lastSnap != null && now - lastActiveAt < HIDE_HOLD_MS) {
                s = lastSnap;
            } else {
                snap = null;
                lastSnap = null;
                if (added) hide();
                return;
            }
        } else if (live) {
            lastActiveAt = now;
            lastSnap = s;
        }
        // 목적지가 있는 카플레이 길안내일 때만 위젯을 표시한다.
        if (!hasDestination(s)) {
            snap = null;
            lastSnap = null;
            if (added) hide();
            return;
        }
        // 대시보드가 화면에 없을 때(카플레이/내비/다른 앱이 앞에 있을 때)는 HUD를 띄우지 않는다.
        // 카플레이가 포커스를 잃고 대시보드로 돌아오면(그리고 닫지 않았으면) 다시 표시된다.
        if (!MainActivity.front) {
            snap = null;
            if (added) hide();
            return;
        }
        snap = s;
        boolean p = isProjection();
        if (p != projection) {
            projection = p;
            drag = down = false;
            place();
            if (added) wm.updateViewLayout(this, lp);
        }
        if (!added) {
            if (failAt >= 0 && now - failAt < 10000) return;
            place();
            try {
                wm.addView(this, lp);
                added = true;
            } catch (RuntimeException e) {
                failAt = now;
                Log.w("StingerDash", "hud window", e);
                return;
            }
        }
        String k = content(s);
        if (!k.equals(drawn)) invalidate();
    }

    void hide() {
        removeCallbacks(singleTap);
        snap = null;
        drawn = "";
        if (!added) return;
        added = false;
        down = drag = false;
        wm.removeView(this);
    }

    /** 전체 화면을 쓰는 폰 화면(CarPlay/미러링)이 앞에 있는지. */
    @SuppressWarnings("deprecation")
    private boolean isProjection() {
        try {
            List<ActivityManager.RunningTaskInfo> t = am.getRunningTasks(1);
            if (t == null || t.isEmpty() || t.get(0).topActivity == null) return false;
            String n = t.get(0).topActivity.flattenToString().toLowerCase(Locale.US);
            return n.contains("carplay") || n.startsWith("com.lge.auto.app/");
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void place() {
        State s = core.model.s;
        move(projection ? s.hudCpX : s.hudNaviX, projection ? s.hudCpY : s.hudNaviY);
    }

    /** 카플레이 화면으로 돌아간다. 이미 실행 중인 카플레이 작업이 있으면 앞으로 가져오고, 없으면 앱을 실행한다. */
    private void openCarPlay() {
        try {
            List<ActivityManager.RunningTaskInfo> tasks = am.getRunningTasks(30);
            if (tasks != null) {
                for (ActivityManager.RunningTaskInfo t : tasks) {
                    if (t == null || t.topActivity == null) continue;
                    String n = t.topActivity.flattenToString().toLowerCase(Locale.US);
                    if (n.contains("carplay") || n.startsWith("com.lge.auto.app/")) {
                        am.moveTaskToFront(t.id, 0);
                        return;
                    }
                }
            }
        } catch (RuntimeException e) {
            Log.w("StingerDash", "carplay task", e);
        }
        try {
            Context c = getContext();
            Intent i = c.getPackageManager().getLaunchIntentForPackage("com.lge.auto.app");
            if (i != null) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                c.startActivity(i);
            } else {
                Log.w("StingerDash", "carplay launch intent missing");
            }
        } catch (RuntimeException e) {
            Log.w("StingerDash", "carplay launch", e);
        }
    }

    private void move(int x, int y) {
        int w = getResources().getDisplayMetrics().widthPixels, h = getResources().getDisplayMetrics().heightPixels;
        lp.x = Math.max(EDGE, Math.min(w - EDGE - lp.width, x));
        lp.y = Math.max((projection ? 0 : TOP_BAR) + EDGE, Math.min(h - EDGE - lp.height, y));
        if (added) wm.updateViewLayout(this, lp);
    }

    private static String content(Hud.Snap s) {
        return s.type + "|" + s.routeState + "|" + s.distance + "|" + s.road + "|" + s.nextRoad;
    }

    private static String destOf(Hud.Snap s) {
        return s != null && s.destination != null ? s.destination.trim() : "";
    }

    private static boolean hasDestination(Hud.Snap s) {
        String d = destOf(s);
        return d.length() > 0 && !"-".equals(d);
    }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(W, H);
    }

    @Override protected void onDraw(Canvas c) {
        Hud.Snap s = snap;
        if (s == null) return;
        drawn = content(s);
        g.c = c;
        // F1 배경 위에서도 바로 눈에 띄게: 밝은 청록 바탕 + 밝은 시안 3px 테두리 + 노란 거리 글자
        g.rect(0, 0, W, H, 12, 0xf00e3d57);
        g.frame(0, 0, W, H, 12, 0xff9bfbff);
        g.frame(1, 1, W - 2, H - 2, 11, 0xff2ee6ff);
        g.frame(2, 2, W - 4, H - 4, 10, 0xff2ee6ff);
        g.rect(10, 10, ICON, ICON, 10, 0xff0f86ad);
        arrow(c, s.type, 10, 10, ICON, 0xffffffff);
        int tx = 100, max = W - tx - 12;
        String dist = s.distance.length() > 0 ? s.distance : typeLabel(s.type);
        if (dist.length() > 0) g.text(dist, tx, 46, 32, 0xffffe14d, true, Gx.LEFT, max);
        String road = s.road.length() > 0 ? s.road : s.desc;
        if (road.length() > 0) {
            if (s.nextRoad) road = "→ " + road;
            g.text(road, tx, 80, 17, 0xffd9f7ff, false, Gx.LEFT, max);
        }
    }

    /** 회전 종류를 아이콘 모양으로: 0 직진, 1 좌회전, 2 우회전, 3 좌측, 4 우측, 5 유턴, 6 회전교차로, 7 도착. */
    private static int iconKind(int t) {
        switch (t) {
            case 1: case 13: case 20: case 22: case 47: case 52: return 1;
            case 2: case 14: case 21: case 23: case 48: case 53: return 2;
            case 9: case 49: return 3;
            case 8: case 50: return 4;
            case 4: case 18: case 19: case 26: return 5;
            case 6: case 7:
            case 28: case 29: case 30: case 31: case 32: case 33: case 34: case 35: case 36: case 37:
            case 38: case 39: case 40: case 41: case 42: case 43: case 44: case 45: case 46: return 6;
            case 10: case 12: case 24: case 25: case 27: return 7;
            default: return 0;
        }
    }

    private static String typeLabel(int t) {
        switch (iconKind(t)) {
            case 1: return "좌회전";
            case 2: return "우회전";
            case 3: return "좌측";
            case 4: return "우측";
            case 5: return "유턴";
            case 6: return "회전교차로";
            case 7: return "목적지";
            default: return t == Hud.TYPE_NOT_SET ? "" : "직진";
        }
    }

    /** 아이콘 칸(80px) 안에 회전 화살표를 그린다. 좌표는 0..100으로 맞춘 뒤 칸 크기에 맞춰 늘린다. */
    private void arrow(Canvas c, int type, float x, float y, float size, int col) {
        int kind = iconKind(type);
        Paint p = paint;
        p.setColor(col);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(12);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        c.save();
        c.translate(x, y);
        c.scale(size / 100f, size / 100f);
        Path q = path;
        q.reset();
        switch (kind) {
            case 1: // 좌회전
                q.moveTo(68, 86); q.lineTo(68, 52); q.lineTo(32, 52);
                q.moveTo(48, 34); q.lineTo(28, 52); q.lineTo(48, 70);
                break;
            case 2: // 우회전
                q.moveTo(32, 86); q.lineTo(32, 52); q.lineTo(68, 52);
                q.moveTo(52, 34); q.lineTo(72, 52); q.lineTo(52, 70);
                break;
            case 3: // 좌측(살짝 왼쪽)
                q.moveTo(66, 86); q.lineTo(66, 58); q.lineTo(44, 40);
                q.moveTo(56, 33); q.lineTo(30, 30); q.lineTo(38, 55);
                break;
            case 4: // 우측(살짝 오른쪽)
                q.moveTo(34, 86); q.lineTo(34, 58); q.lineTo(56, 40);
                q.moveTo(44, 33); q.lineTo(70, 30); q.lineTo(62, 55);
                break;
            case 5: // 유턴
                q.moveTo(34, 86); q.lineTo(34, 48);
                q.cubicTo(34, 18, 66, 18, 66, 48);
                q.lineTo(66, 58);
                q.moveTo(50, 44); q.lineTo(66, 64); q.lineTo(82, 44);
                break;
            case 6: // 회전교차로
                oval.set(24, 26, 72, 74);
                q.addArc(oval, 30, 300);
                q.moveTo(48, 90); q.lineTo(48, 74);
                q.moveTo(66, 36); q.lineTo(84, 23);
                q.moveTo(65, 20); q.lineTo(88, 19); q.lineTo(79, 40);
                break;
            case 7: // 도착: 깃발
                q.moveTo(36, 88); q.lineTo(36, 18);
                c.drawPath(q, p);
                q.reset();
                q.moveTo(38, 22); q.lineTo(76, 35); q.lineTo(38, 48); q.close();
                p.setStyle(Paint.Style.FILL);
                c.drawPath(q, p);
                p.setStyle(Paint.Style.STROKE);
                c.restore();
                return;
            default: // 직진
                q.moveTo(50, 86); q.lineTo(50, 32);
                q.moveTo(30, 48); q.lineTo(50, 26); q.lineTo(70, 48);
                break;
        }
        c.drawPath(q, p);
        c.restore();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                down = true;
                drag = false;
                removeCallbacks(singleTap);
                downX = e.getRawX();
                downY = e.getRawY();
                fromX = lp.x;
                fromY = lp.y;
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (!down) return true;
                float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                if (!drag && Math.abs(dx) < SLOP && Math.abs(dy) < SLOP) return true;
                drag = true;
                move(fromX + Math.round(dx), fromY + Math.round(dy));
                return true;
            }
            case MotionEvent.ACTION_UP:
                if (!down) return true;
                down = false;
                if (drag) {
                    State s = core.model.s;
                    if (projection) {
                        s.hudCpX = lp.x;
                        s.hudCpY = lp.y;
                    } else {
                        s.hudNaviX = lp.x;
                        s.hudNaviY = lp.y;
                    }
                    core.model.save = true;
                } else {
                    // 한 번 탭: 카플레이로 돌아간다. 두 번 탭: 이번 목적지 안내를 닫는다. (320ms 안에 두 번째 탭이 오면 취소)
                    long now = SystemClock.elapsedRealtime();
                    if (now - lastTapAt <= DOUBLE_TAP_MS) {
                        lastTapAt = 0;
                        removeCallbacks(singleTap);
                        Hud.Snap s = snap != null ? snap : core.hud.snap(now);
                        String d = destOf(s);
                        if (d.length() > 0) {
                            dismissedDest = d;
                            absentSince = 0;
                        }
                        hide();
                    } else {
                        lastTapAt = now;
                        postDelayed(singleTap, DOUBLE_TAP_MS + 30);
                    }
                }
                return true;
            default:
                down = drag = false;
                return true;
        }
    }
}
