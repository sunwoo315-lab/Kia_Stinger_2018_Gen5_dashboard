package com.stinger.dashboard.core;

/**
 * 어댑터가 ATMA를 스스로 끝낼 때(BUFFER FULL 등) 다시 시작하는 규칙(v3.0, v3.4.9).
 *
 * 30초(GOOD_MS)를 못 버티고 끝난 것만 연속 실패로 센다. 1초, 3초 쉬고 다시 해 보고,
 * 3번째에는 수신 필터를 7E8(ECM 응답만)로 좁힌다. 좁힌 채로 또 3번 실패하면 이번 회차는
 * 그만두고 60초(STOP_WAIT_MS) 뒤 필터를 ALL로 되돌려 다시 시도한다(무송신 유지, CAN TX 없음).
 * 12-30 18:29 세션처럼 어댑터가 010C 한 줄을 폭주 출력하다 ATMA를 6번 끊은 뒤에도
 * 60초 뒤 재시도로 복구할 수 있게 하기 위해서다. 연결을 새로 하면 처음부터 센다.
 */
public final class SniffRetry {
    public static final long GOOD_MS = 30000;
    public static final int MAX = 3;
    /** 여섯 번 실패한 뒤 다시 시도하기까지의 무송신 대기(60초). */
    public static final long STOP_WAIT_MS = 60000;
    static final long[] WAIT_MS = {1000, 3000};

    /** drop()의 답: 같은 필터로 다시 / 7E8로 좁혀 다시 / 그만두기. */
    public static final int AGAIN = 0, NARROW = 1, STOP = 2;

    private int drops, starts;
    private boolean narrow;
    private long startAt, nextAt;

    public void reset() {
        drops = 0;
        starts = 0;
        narrow = false;
        startAt = 0;
        nextAt = Long.MIN_VALUE / 4;
    }

    public SniffRetry() {
        reset();
    }

    /** ECM 응답(7E8)만 받을지. */
    public boolean narrow() {
        return narrow;
    }

    /** 쉬는 시간이 끝나 ATMA를 시작해도 되는지. */
    public boolean ready(long now) {
        return now >= nextAt;
    }

    /** ATMA를 시작했다. filter는 실제로 걸린 필터다. 어댑터가 7EX를 몰라 7E8로 시작했으면 더 좁힐 것이 없다. */
    public void started(long now, String filter) {
        startAt = now;
        starts++;
        if ("7E8".equals(filter)) narrow = true;
    }

    /** 우리가 ATMA를 멈췄다. 오래 잘 들었으면 연속 실패를 지운다. */
    public void stopped(long now) {
        if (now - startAt >= GOOD_MS) drops = 0;
    }

    /** 어댑터가 ATMA를 스스로 끝냈다. 6번 실패하면 한 회차를 멈추고 60초 뒤 ALL 필터로 다시 시도한다. */
    public int drop(long now) {
        stopped(now);
        drops++;
        if (drops < MAX && starts < MAX * 2) {
            nextAt = now + WAIT_MS[Math.min(drops, WAIT_MS.length) - 1];
            return AGAIN;
        }
        if (narrow || starts >= MAX * 2) {
            // 이번 회차 종료. 60초 뒤 필터를 넓혀(ALL) 다시 시도할 수 있게 되돌린다.
            narrow = false;
            starts = 0;
            drops = 0;
            nextAt = now + STOP_WAIT_MS;
            return STOP;
        }
        narrow = true;
        drops = 0;
        nextAt = now + WAIT_MS[0];
        return NARROW;
    }
}
