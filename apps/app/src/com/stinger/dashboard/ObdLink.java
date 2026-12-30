package com.stinger.dashboard;

import android.app.PendingIntent;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbManager;
import android.os.Handler;
import android.os.SystemClock;

import com.stinger.dashboard.core.Elm;
import com.stinger.dashboard.core.Model;
import com.stinger.dashboard.core.Obd;
import com.stinger.dashboard.core.Poll;
import com.stinger.dashboard.core.SniffGate;
import com.stinger.dashboard.core.SniffRetry;
import com.stinger.dashboard.core.Sniffer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * OBD 어댑터 연결. 블루투스(classic SPP ELM327)와 USB(ELM327 USB 시리얼) 둘 다 지원한다.
 * 어댑터는 미리 정하지 않고, 페어링/검색 목록 또는 USB 장치 목록에서 사용자가 고른 MAC/ID를 저장해 쓴다.
 */
final class ObdLink implements Elm.Pipe {
    interface Sink {
        void onObd(Obd.Req r, int state, byte[] d, long t);

        /** 엿듣기(ATMA)로 얻은 OBD 응답. key는 Obd 키(0x10000|PID, 0x220000|DID)다. */
        void onSniff(int key, byte[] d, long t);

        /** 연결 상태나 오류를 기록에 남기려고 부른다. */
        void onObdLine(String s);
    }

    static final class Dev {
        public final String name, mac;
        public final boolean bonded;

        Dev(String name, String mac, boolean bonded) {
            this.name = name;
            this.mac = mac;
            this.bonded = bonded;
        }
    }

    private static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private static final String USB_PERM = "com.stinger.dashboard.USB_PERMISSION";
    private static final String PAIRING_REQ = "android.bluetooth.device.action.PAIRING_REQUEST";
    /** 시동을 켠 뒤 블루투스 어댑터가 부팅할 시간. 첫 연결만 이만큼 기다린다. */
    private static final long BT_GRACE_MS = 5000;
    private static final long USB_NOTE_MS = 2000;

    private final Context ctx;
    private final Handler main;
    private final Sink sink;
    private final UsbManager usb;

    private final Object lock = new Object();
    private final LinkedHashMap<String, String> found = new LinkedHashMap<String, String>();
    private volatile boolean discovering, wantScan, receiverOn;

    private volatile String target = "", usbTarget = "";
    private volatile boolean enabled;
    private volatile long enabledAt;
    private volatile Set<Integer> want = Collections.emptySet();
    /** 이번 연결에서 지원 비트맵으로 미지원이라 확인된 표준 PID 요청 키. */
    private volatile Set<Integer> unsupported = Collections.emptySet();
    /** 이번 연결에서 차가 부정 응답(7F)으로 거절한 요청 키. */
    private volatile Set<Integer> refused = Collections.emptySet();

    // 블루투스 연결
    private volatile BluetoothSocket sock;
    private volatile InputStream in;
    private volatile OutputStream out;
    private volatile String connMac = "", pairFor = "";
    private volatile long pairAt;
    private volatile int pairTry;

    // USB 연결
    private volatile UsbSerial usbPort;
    private volatile String usbConn = "", permFor = "";
    private volatile long permAt;

    // 공통
    private volatile boolean running;
    private volatile int state;
    private volatile String status = "어댑터를 고르지 않음";
    private Elm elm;
    private Poll poller;
    private long lastTry;
    /** 연결할 때마다 명령별 첫 응답 원문을 한 번씩만 기록한다(진단용). obd 스레드에서만 쓴다. */
    private final Set<Integer> firstRx = new HashSet<Integer>();
    private String lastUsbSeen = "";
    private long usbNoteAt;
    /** 연속 연결/통신 실패 횟수. 실패가 이어지면 재시도 간격을 1→2→4→8→15초로 늘린다. */
    private volatile int failCount;

    // v3.4.3 공존: 다른 OBD 진단기가 보이면 그 연결에서는 ATMA로만 엿듣고 능동 요청을 보내지 않는다.
    private final SniffGate gate = new SniffGate();
    private final Sniffer sniffer = new Sniffer();
    /** ATMA가 스스로 끝날 때 쉬었다 다시 하기, 필터 좁히기, 그만두기. */
    private final SniffRetry retry = new SniffRetry();
    private boolean sniffStarted;
    /** ATCFC0/ATMA를 지원하지 않아 안전한 무송신 엿듣기를 할 수 없는 어댑터. */
    private boolean sniffUnsupported;
    /** 엿보기 창에서 본 OBD 응답 줄 수. 늦게 온 우리 응답 1줄과 다른 진단기 활동을 구분한다. */
    private int checkHits;
    private String sniffFilter = "ALL";
    /** 진단 원문 기록 옵션과 이 연결에서의 진행 상태. */
    private volatile boolean rawSniff = true;
    /** 전체 CAN 수신(ALL)에서 원문 줄을 남긴 수와 상한 도달 여부. */
    private int rawLines;
    private boolean rawCapped;
    private static final int RAW_MAX = 12000;
    /** v3.4.10: 원문 상한 뒤에도 완성된 OBD 메시지를 key별 1초에 1개씩 요약 기록한다. */
    private static final int MSG_MAX = 30000;
    private static final long MSG_MS = 1000;
    private int msgLines;
    private final Map<Integer, Long> msgAt = new HashMap<Integer, Long>();
    /** v3.4.11: 연결당 상세 원문/요약 로그(detail) 시간 제한 10분. 주행 CSV와 이벤트 로그는 계속 남는다. */
    private static final long DETAIL_MS = 600000;
    private long detailAt = -1;
    private boolean detailCapped;
    /** 일반 CAN 신호(0x000~0x7FF)를 UI로 넘기는 최소 간격(ms). 초당 수십~수백 프레임을 25Hz로 줄인다. */
    private static final long CAN_MS = 40;
    private final long[] canAt = new long[0x800];
    /** 이번 연결에서 실제 타이어 값이 있는 22C00B 원문을 이미 남겼는지. 로그는 명령별 첫 응답만 남기므로 따로 기록한다. */
    private boolean tpmsValidLogged;
    /** 이번 엿듣기에서 어댑터가 ATMA를 스스로 끝낸 횟수(BUFFER FULL 등). */
    private int sniffDrops;
    private final Set<Integer> sniffLogged = new HashSet<Integer>();
    private int sniffCount;
    /** 엿듣기를 빠져나올 때 되돌릴 연결 상태 문구. */
    private String connLabel = "";

    /** 연결이 새로 맺어지거나 끊길 때 엿듣기 상태를 모두 지운다. */
    private void resetSniff() {
        gate.reset();
        sniffer.reset();
        retry.reset();
        sniffStarted = false;
        sniffUnsupported = false;
        checkHits = 0;
        sniffFilter = "ALL";
        rawLines = 0;
        rawCapped = false;
        msgLines = 0;
        msgAt.clear();
        detailAt = -1;
        detailCapped = false;
        tpmsValidLogged = false;
        sniffCount = 0;
        sniffDrops = 0;
        sniffLogged.clear();
        connLabel = "";
    }

    ObdLink(Context c, Handler main, Sink sink) {
        this.ctx = c.getApplicationContext();
        this.main = main;
        this.sink = sink;
        this.usb = (UsbManager) this.ctx.getSystemService(Context.USB_SERVICE);
    }

    void start() {
        if (running) return;
        running = true;
        IntentFilter f = new IntentFilter();
        f.addAction(BluetoothDevice.ACTION_FOUND);
        f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        f.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        f.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        f.addAction(PAIRING_REQ);
        f.addAction(USB_PERM);
        f.setPriority(1000);
        try {
            ctx.registerReceiver(receiver, f);
            receiverOn = true;
        } catch (RuntimeException e) {
            receiverOn = false;
        }
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                loop();
            }
        }, "obd");
        t.setDaemon(true);
        t.start();
    }

    /** Core가 0.25초마다 부른다. 고른 블루투스 MAC, USB ID, 시동 상태, 필요한 요청을 넘긴다. */
    void sync(String mac, String usbId, boolean on, Set<Integer> keys, boolean sniffRaw) {
        rawSniff = sniffRaw;
        if (mac == null) mac = "";
        if (usbId == null) usbId = "";
        mac = mac.toUpperCase(Locale.US);
        usbId = usbId.toUpperCase(Locale.US);
        if (usbId.length() > 0) {
            if (!usbId.equals(usbTarget)) usbTarget = usbId;
            target = "";
        } else {
            usbTarget = "";
            String old = target;
            if (!mac.equals(old)) {
                target = mac;
                if (old.length() > 0) closeSocket();
            }
        }
        if (on && !enabled) {
            enabledAt = SystemClock.elapsedRealtime();
            failCount = 0;
        }
        enabled = on;
        want = keys;
    }

    /** 연결 화면과 신호 화면에서 "미지원"을 표시할지. 지원 비트맵 또는 이번 연결의 부정 응답으로 판단한다. */
    boolean unavailable(int key) {
        return unsupported.contains(key) || refused.contains(key);
    }

    String status() {
        return status;
    }

    /** 사용자가 같은 기기를 다시 눌렀을 때 권한/페어링 요청을 바로 다시 하게 한다. */
    void retry() {
        pairFor = "";
        pairAt = 0;
        pairTry = 0;
        permFor = "";
        permAt = 0;
    }

    boolean discovering() {
        return discovering;
    }

    void startDiscovery() {
        BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
        if (a == null) {
            setState(5, "▲ 블루투스를 쓸 수 없습니다");
            return;
        }
        synchronized (lock) {
            found.clear();
        }
        wantScan = true;
        if (!a.isEnabled()) {
            try {
                a.enable();
            } catch (RuntimeException e) {
                setState(5, "▲ 블루투스를 켜지 못했습니다");
                return;
            }
            setState(0, "블루투스를 켜는 중…");
            return;
        }
        scan(a);
    }

    private void scan(BluetoothAdapter a) {
        try {
            a.cancelDiscovery();
            boolean ok = a.startDiscovery();
            discovering = ok;
            if (ok) setState(state, "주변 기기를 찾는 중…");
            else setState(state, "▲ 기기 찾기를 시작하지 못했습니다");
        } catch (RuntimeException e) {
            discovering = false;
            setState(5, "▲ 기기 찾기를 시작하지 못했습니다");
        }
    }

    /** 페어링된 블루투스, 방금 찾은 블루투스, 연결된 USB OBD 어댑터를 합쳐 돌려준다. USB가 먼저다. */
    List<Dev> devices() {
        LinkedHashMap<String, Dev> all = new LinkedHashMap<String, Dev>();
        if (usb != null) {
            try {
                HashMap<String, UsbDevice> list = usb.getDeviceList();
                if (list != null) {
                    for (UsbDevice d : list.values()) {
                        if (UsbSerial.typeOf(d) == 0) continue;
                        String id = UsbSerial.idOf(d);
                        String n = UsbSerial.nameOf(d) + " " + id.substring(4);
                        all.put(id, new Dev(n, id, false));
                    }
                }
            } catch (RuntimeException e) {
                // USB 서비스를 못 쓰면 블루투스 목록만 보여준다
            }
        }
        BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
        if (a != null) {
            try {
                if (a.isEnabled()) {
                    for (BluetoothDevice d : a.getBondedDevices()) add(all, d, true);
                }
            } catch (RuntimeException e) {
                // 권한이 없거나 블루투스가 꺼진 순간이면 찾은 목록만 보여준다
            }
        }
        synchronized (lock) {
            for (Map.Entry<String, String> e : found.entrySet()) {
                if (!all.containsKey(e.getKey())) all.put(e.getKey(), new Dev(e.getValue(), e.getKey(), false));
            }
        }
        ArrayList<Dev> list = new ArrayList<Dev>(all.values());
        Collections.sort(list, new Comparator<Dev>() {
            @Override public int compare(Dev x, Dev y) {
                int a = rank(x), b = rank(y);
                if (a != b) return a - b;
                String n = x.name == null ? "" : x.name.toLowerCase(Locale.US), o = y.name == null ? "" : y.name.toLowerCase(Locale.US);
                return n.compareTo(o);
            }
        });
        return list;
    }

    private static int rank(Dev d) {
        if (d.mac.toUpperCase(Locale.US).startsWith("USB:")) return 0;
        return d.bonded ? 1 : 2;
    }

    private static void add(Map<String, Dev> all, BluetoothDevice d, boolean bonded) {
        String mac = d.getAddress();
        if (mac == null) return;
        mac = mac.toUpperCase(Locale.US);
        String n = null;
        try {
            n = d.getName();
        } catch (RuntimeException e) {
            // 이름을 못 읽으면 주소만 보여준다
        }
        if (n == null || n.trim().length() == 0) n = "(이름 없음)";
        all.put(mac, new Dev(n, mac, bonded));
    }

    private void setState(int s, String msg) {
        boolean changed = s != state || !msg.equals(status);
        state = s;
        status = msg;
        if (changed) notifyLine("obd " + msg);
    }

    private void notifyLine(final String s) {
        main.post(new Runnable() {
            @Override public void run() {
                sink.onObdLine(s);
            }
        });
    }

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            try {
                String a = i.getAction();
                if (BluetoothDevice.ACTION_FOUND.equals(a)) {
                    BluetoothDevice d = (BluetoothDevice) i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                    if (d == null) return;
                    String mac = d.getAddress();
                    if (mac == null) return;
                    mac = mac.toUpperCase(Locale.US);
                    String n = null;
                    try {
                        n = d.getName();
                    } catch (RuntimeException e) {
                        // 이름은 나중에 붙을 수 있다
                    }
                    if (n == null || n.trim().length() == 0) n = "(이름 없음)";
                    synchronized (lock) {
                        found.put(mac, n);
                    }
                } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(a)) {
                    discovering = false;
                    wantScan = false;
                    if (target.length() == 0 && usbTarget.length() == 0) setState(0, "주변 기기 찾기를 마쳤습니다");
                } else if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(a)) {
                    int st = i.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1);
                    if (st == BluetoothAdapter.STATE_ON && wantScan) {
                        BluetoothAdapter ba = BluetoothAdapter.getDefaultAdapter();
                        if (ba != null) scan(ba);
                    }
                } else if (BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(a)) {
                    BluetoothDevice d = (BluetoothDevice) i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                    if (d == null || d.getAddress() == null) return;
                    String mac = d.getAddress().toUpperCase(Locale.US);
                    int bs = i.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, -1);
                    if (mac.equals(target) && bs == BluetoothDevice.BOND_BONDED) {
                        pairFor = "";
                        pairTry = 0;
                    }
                } else if (PAIRING_REQ.equals(a)) {
                    // 이 내비(LGE)에는 PIN 입력창이 없다. 폰 등록용 0000 팝업만 띄우므로
                    // 앱이 어댑터 PIN(1234, 실패 시 다음 시도에 0000)을 직접 넣어 준다.
                    BluetoothDevice d = (BluetoothDevice) i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                    if (d == null || d.getAddress() == null) return;
                    String mac = d.getAddress().toUpperCase(Locale.US);
                    if (!mac.equals(target)) return;
                    int variant = i.getIntExtra("android.bluetooth.device.extra.PAIRING_VARIANT", Integer.MIN_VALUE);
                    // pairTry는 요청할 때 먼저 1이 되므로 첫 시도가 1234, 다음 시도가 0000이다.
                    String pin = (pairTry % 2 == 1) ? "1234" : "0000";
                    boolean ok = false;
                    if (variant == 0 || variant == 5) ok = setPin(d, pin);
                    else if (variant == 1) ok = setPasskey(d, Integer.parseInt(pin));
                    else if (variant == 2 || variant == 3) ok = confirmPairing(d);
                    if (ok) {
                        try {
                            abortBroadcast();
                        } catch (RuntimeException e) {
                            // 순서 없는 방송이면 취소할 수 없다. 팝업은 페어링이 끝나면 닫힌다
                        }
                        setState(4, "페어링 중… PIN 자동 입력");
                    }
                } else if (USB_PERM.equals(a)) {
                    boolean ok = i.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false);
                    if (ok) {
                        permFor = "";
                        setState(2, "USB 연결 준비…");
                    } else {
                        setState(5, "▲ USB 권한이 거부되었습니다");
                    }
                }
            } catch (RuntimeException e) {
                // 방송 하나가 잘못돼도 연결 스레드는 계속 돈다
            }
        }
    };

    // ---- 연결과 폴링

    /** 실패가 이어질 때 잠깐 쉰다. USB 재연결/CAN ERROR 반복으로 로그와 요청이 쏟아지지 않게 한다. */
    private void backoff() {
        failCount = Math.min(failCount + 1, 6);
        long ms = failCount <= 1 ? 1000 : failCount == 2 ? 2000 : failCount == 3 ? 4000 : failCount == 4 ? 8000 : 15000;
        sleep(ms);
    }

    private void loop() {
        while (running) {
            // 예전에는 150ms였는데, 요청마다 150ms씩 쉬어 느린 값이 폴링 부족으로 밀렸다.
            // MAF·DPF까지 빠른 순환에 넣어도 요청 사이 쉬는 시간을 10ms로 줄여 여유를 둔다.
            sleep(10);
            noteUsb();
            String ut = usbTarget;
            if (ut.length() > 0) {
                if (sock != null) {
                    closeSocket();
                    elm = null;
                    poller = null;
                }
                loopUsb(ut);
                continue;
            }
            if (usbPort != null) {
                closeUsb();
                elm = null;
                poller = null;
            }
            loopBt();
        }
        closeSocket();
        closeUsb();
    }

    private static UsbDevice findUsb(UsbManager um, String id) {
        if (um == null || id == null) return null;
        try {
            HashMap<String, UsbDevice> list = um.getDeviceList();
            if (list == null) return null;
            for (UsbDevice d : list.values()) if (UsbSerial.idOf(d).equals(id)) return d;
        } catch (RuntimeException e) {
            return null;
        }
        return null;
    }

    private void loopUsb(String ut) {
        if (!enabled) {
            if (usbPort != null) {
                closeUsb();
                elm = null;
                poller = null;
            }
            setState(1, "시동을 켜면 연결합니다");
            return;
        }
        if (usb == null) {
            setState(5, "▲ USB를 쓸 수 없습니다");
            return;
        }
        if (usbPort != null && !ut.equals(usbConn)) {
            closeUsb();
            elm = null;
            poller = null;
        }
        UsbDevice d = findUsb(usb, ut);
        if (d == null) {
            if (usbPort != null) {
                closeUsb();
                elm = null;
                poller = null;
            }
            setState(5, "▲ USB OBD 어댑터를 찾지 못했습니다");
            // 빠진 동안 USB 목록을 1초에 100번씩 묻지 않게 한다. 다시 꽂으면 1초 안에 알아챈다
            sleep(1000);
            return;
        }
        if (usbPort == null) {
            long now = SystemClock.elapsedRealtime();
            if (!usb.hasPermission(d)) {
                if (!ut.equals(permFor) || now - permAt > 10000) {
                    permFor = ut;
                    permAt = now;
                    try {
                        // AOSP 4.2 UsbPermissionActivity는 이 PendingIntent로 "permission" 불린 extra를 돌려보낸다.
                        usb.requestPermission(d, PendingIntent.getBroadcast(ctx, 0, new Intent(USB_PERM), 0));
                    } catch (RuntimeException e) {
                        setState(5, "▲ USB 권한을 요청하지 못했습니다");
                        return;
                    }
                }
                setState(4, "USB 권한을 허용해 주세요");
                sleep(1000);
                return;
            }
            if (now - lastTry < 1500) return;
            lastTry = now;
            setState(2, "USB 연결 중… " + UsbSerial.nameOf(d));
            UsbDeviceConnection conn;
            try {
                conn = usb.openDevice(d);
            } catch (RuntimeException e) {
                conn = null;
            }
            if (conn == null) {
                setState(5, "▲ USB 장치를 열지 못했습니다");
                return;
            }
            UsbSerial p = null;
            try {
                p = new UsbSerial(conn, d);
                // OBDLink EX(FTDI)는 115200으로 연결한다. 일반 ELM327 USB는 보통 38400이라 실패하면 반대로 한 번 더 해 본다.
                int baud = p.type == UsbSerial.FTDI ? 115200 : 38400;
                p.open(baud);
                usbPort = p;
                usbConn = ut;
                permFor = "";
                elm = new Elm(new UsbPipe(p), silentLog());
                poller = new Poll();
                try {
                    elm.open();
                } catch (IOException first) {
                    int alt = baud == 115200 ? 38400 : 115200;
                    p.setBaud(alt);
                    elm = new Elm(new UsbPipe(p), silentLog());
                    poller = new Poll();
                    elm.open();
                }
                firstRx.clear();
                resetSniff();
                initialListen(elm);
                if (!gate.sniffing()) probe(elm);
                connLabel = "연결됨 · " + UsbSerial.nameOf(d);
                setState(3, gate.sniffing() ? "연결됨 · 엿듣는 중(ATMA " + sniffFilter + ")" : connLabel);
                notifyLine("obd usb " + ut + " " + elm.name);
            } catch (IOException e) {
                if (p != null) p.close();
                else {
                    try {
                        conn.close();
                    } catch (RuntimeException x) {
                        // 이미 닫힘
                    }
                }
                usbPort = null;
                usbConn = "";
                elm = null;
                poller = null;
                resetSniff();
                setState(5, "▲ USB 연결하지 못했습니다: " + shortMsg(e));
                backoff();
                return;
            } catch (RuntimeException e) {
                if (p != null) p.close();
                usbPort = null;
                usbConn = "";
                elm = null;
                poller = null;
                resetSniff();
                setState(5, "▲ USB 연결하지 못했습니다: " + shortMsg(e));
                backoff();
                return;
            }
        }
        pollOnce();
    }

    private void loopBt() {
        BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
        String tgt = target;
        if (a == null) {
            closeSocket();
            setState(5, "▲ 블루투스 장치가 없습니다");
            return;
        }
        if (!a.isEnabled()) {
            closeSocket();
            if (wantScan) setState(0, "블루투스를 켜는 중…");
            else setState(0, tgt.length() == 0 ? "어댑터를 고르지 않음" : "블루투스가 꺼져 있습니다");
            return;
        }
        if (tgt.length() == 0) {
            closeSocket();
            if (discovering) setState(0, "주변 기기를 찾는 중…");
            else setState(0, "어댑터를 고르지 않음");
            return;
        }
        if (!enabled) {
            closeSocket();
            elm = null;
            poller = null;
            setState(1, "시동을 켜면 연결합니다");
            return;
        }
        if (sock != null && !tgt.equals(connMac)) {
            closeSocket();
            elm = null;
            poller = null;
        }
        if (sock == null) {
            long now = SystemClock.elapsedRealtime();
            if (now - lastTry < 1500) return;
            lastTry = now;
            BluetoothDevice d;
            try {
                d = a.getRemoteDevice(tgt);
            } catch (IllegalArgumentException e) {
                setState(5, "▲ 어댑터 주소가 잘못되었습니다");
                return;
            }
            int bond;
            try {
                bond = d.getBondState();
            } catch (RuntimeException e) {
                bond = BluetoothDevice.BOND_NONE;
            }
            if (bond != BluetoothDevice.BOND_BONDED) {
                if (bond == BluetoothDevice.BOND_NONE) {
                    if (!tgt.equals(pairFor) || now - pairAt > 12000) {
                        pairFor = tgt;
                        pairAt = now;
                        pairTry++;
                        // 검색 중에는 createBond가 실패한다. LGE BTServer도 검색을 먼저 끄고 페어링한다.
                        try {
                            a.cancelDiscovery();
                        } catch (RuntimeException e) {
                            // 이미 꺼져 있음
                        }
                        discovering = false;
                        wantScan = false;
                        sleep(300);
                        boolean ok = requestBond(d);
                        setState(ok ? 4 : 5, ok ? "페어링 중… PIN 자동 입력"
                            : "▲ 페어링 요청 실패. 카플레이를 끄고 기기를 다시 선택하세요");
                    } else {
                        setState(4, "페어링 중… PIN 자동 입력");
                    }
                } else {
                    setState(4, "페어링 중… PIN 자동 입력");
                }
                return;
            }
            pairFor = "";
            // 시동을 막 켰을 때는 어댑터가 아직 부팅 중일 수 있어 잠깐 기다린다.
            if (now - enabledAt < BT_GRACE_MS) {
                setState(2, "연결 준비… " + nameOf(d, tgt));
                return;
            }
            setState(2, "연결 중… " + nameOf(d, tgt));
            try {
                a.cancelDiscovery();
                BluetoothSocket s = open(a, d);
                sock = s;
                in = s.getInputStream();
                out = s.getOutputStream();
            } catch (IOException e) {
                closeSocket();
                elm = null;
                poller = null;
                setState(5, "▲ 블루투스 연결 실패: " + shortMsg(e));
                sleep(1000);
                return;
            } catch (RuntimeException e) {
                closeSocket();
                elm = null;
                poller = null;
                setState(5, "▲ 블루투스 연결 실패: " + shortMsg(e));
                sleep(1000);
                return;
            }
            try {
                elm = new Elm(this, silentLog());
                poller = new Poll();
                elm.open();
                firstRx.clear();
                resetSniff();
                initialListen(elm);
                if (!gate.sniffing()) probe(elm);
                connMac = tgt;
                connLabel = "연결됨 · " + nameOf(d, tgt);
                setState(3, gate.sniffing() ? "연결됨 · 엿듣는 중(ATMA " + sniffFilter + ")" : connLabel);
                notifyLine("obd link " + tgt + " " + elm.name);
            } catch (IOException e) {
                closeSocket();
                elm = null;
                poller = null;
                setState(5, "▲ 어댑터 초기화 실패: " + shortMsg(e));
                sleep(1000);
                return;
            } catch (RuntimeException e) {
                closeSocket();
                elm = null;
                poller = null;
                setState(5, "▲ 어댑터 초기화 실패: " + shortMsg(e));
                sleep(1000);
                return;
            }
        }
        pollOnce();
    }

    /** 연결 직후 한 번: 표준 PID 지원 비트맵(0100…0160)을 기록한다. */
    private void probe(Elm e) {
        HashMap<Integer, byte[]> maps = new HashMap<Integer, byte[]>();
        for (int base : Obd.SUPPORT_BASES) {
            Obd.Req q = Obd.supportProbe(base);
            long t0 = SystemClock.elapsedRealtime();
            Elm.Reply r;
            try {
                r = e.ask(q);
            } catch (IOException ex) {
                notifyLine("obd probe " + q.cmd + " fail " + shortMsg(ex));
                break;
            }
            long ms = SystemClock.elapsedRealtime() - t0;
            boolean ok = r.state == Elm.OK && r.d != null && r.d.length >= 4;
            notifyLine("obd probe " + q.cmd + " " + stateName(r.state)
                + (r.state == Elm.REFUSED ? " " + hex2(r.code) : "") + " " + ms + "ms " + clip(r.raw, 120));
            if (ok) {
                maps.put(base, r.d);
                failCount = 0;
            }
            // 버스가 CAN ERROR면 나머지 probe를 보내지 않는다(19:44 실차 로그의 반복 로그 억제).
            if (r.state == Elm.BUS) return;
        }
        // 22ECD0은 가이드에만 있는 배터리 DID 후보다(12-28 실차 REFUSED 31). 응답 원문만 한 번 남긴다.
        Obd.Req bp = Obd.batteryProbe();
        long bt0 = SystemClock.elapsedRealtime();
        try {
            Elm.Reply br = e.ask(bp);
            notifyLine("obd probe " + bp.cmd + " " + stateName(br.state)
                + (br.state == Elm.REFUSED ? " " + hex2(br.code) : "") + " "
                + (SystemClock.elapsedRealtime() - bt0) + "ms " + clip(br.raw, 120));
        } catch (IOException ex) {
            notifyLine("obd probe " + bp.cmd + " fail " + shortMsg(ex));
        }
        HashSet<Integer> bad = new HashSet<Integer>();
        if (!maps.isEmpty()) {
            for (Obd.Req q : Obd.ALL.values()) {
                if (q.sid != 1) continue;
                int base = Obd.baseOf(q.id);
                byte[] m = maps.get(base);
                if (m != null && !Obd.supports(base, q.id, m)) bad.add(q.key);
            }
        }
        unsupported = bad;
        StringBuilder b = new StringBuilder();
        for (int key : bad) {
            if (b.length() > 0) b.append(',');
            b.append(Obd.cmd(key));
        }
        notifyLine("obd pids unsupported " + (b.length() == 0 ? "none" : b.toString()));
    }

    /** USB 장치 목록과 권한 여부가 바뀔 때만 기록한다. 권한 창이 안 뜨는 원인을 로그로 가리기 위해서다. */
    private void noteUsb() {
        if (usb == null) return;
        long now = SystemClock.elapsedRealtime();
        if (now - usbNoteAt < USB_NOTE_MS) return;
        usbNoteAt = now;
        String s;
        try {
            HashMap<String, UsbDevice> list = usb.getDeviceList();
            ArrayList<String> a = new ArrayList<String>();
            if (list != null) {
                for (UsbDevice d : list.values()) {
                    String perm;
                    try {
                        perm = usb.hasPermission(d) ? ":ok" : ":no";
                    } catch (RuntimeException x) {
                        perm = ":?";
                    }
                    a.add(hex4(d.getVendorId()) + ":" + hex4(d.getProductId()) + perm);
                }
            }
            Collections.sort(a);
            StringBuilder b = new StringBuilder();
            for (String x : a) {
                if (b.length() > 0) b.append(' ');
                b.append(x);
            }
            s = b.length() == 0 ? "none" : b.toString();
        } catch (RuntimeException e) {
            s = "error";
        }
        if (!s.equals(lastUsbSeen)) {
            lastUsbSeen = s;
            notifyLine("obd usb list " + s);
        }
    }

    private static String stateName(int st) {
        switch (st) {
            case Elm.OK: return "OK";
            case Elm.NONE: return "NONE";
            case Elm.REFUSED: return "REFUSED";
            case Elm.BUS: return "BUS";
            case Elm.BAD: return "BAD";
            default: return "?";
        }
    }

    private static String clip(String s, int n) {
        if (s == null) return "";
        return s.length() <= n ? s : s.substring(0, n);
    }

    private static String hex2(int v) {
        String h = Integer.toHexString(v & 255).toUpperCase(Locale.US);
        return h.length() < 2 ? "0" + h : h;
    }

    private static String hex4(int v) {
        String h = Integer.toHexString(v & 65535).toUpperCase(Locale.US);
        while (h.length() < 4) h = "0" + h;
        return h;
    }

    private Elm.Log silentLog() {
        return new Elm.Log() {
            @Override public void line(String s) {
                // AT 명령 한 줄마다 기록하면 너무 길어져서 남기지 않는다
            }
        };
    }

    private void logRawLine(String line) {
        if (!rawSniff) return;
        long now = SystemClock.elapsedRealtime();
        if (detailAt < 0) detailAt = now;
        if (now - detailAt >= DETAIL_MS) {
            if (!detailCapped) {
                detailCapped = true;
                notifyLine("obd 상세 로그 10분 제한 도달 → 이 연결의 원문/요약 기록 중단");
            }
            return;
        }
        if (rawLines < RAW_MAX && Sniffer.isRawLine(line)) {
            rawLines++;
            notifyLine("obd raw " + clip(line.trim(), 160));
            if (rawLines == RAW_MAX && !rawCapped) {
                rawCapped = true;
                notifyLine("obd raw 상한 " + RAW_MAX + "줄 도달 → 원문 기록 중단, 완성 메시지는 obd msg로 기록");
            }
        }
    }

    /**
     * v3.4.10: 원문 12000줄 상한 뒤에도 완성된 OBD 응답을 `obd msg <CMD> <HEX>`로 남긴다.
     * key(명령)마다 1초에 1개, 연결당 30000줄까지. 12-30 저녁 50분 주행에서 원문이 약 100초 만에
     * 끝나 고부하 구간이 사라진 문제를 보완한다(raw 프레임 재조립 없이 완성 데이터만 기록).
     */
    private void logCompactMsg(Sniffer.Msg m, long t) {
        if (!rawSniff || !rawCapped || detailCapped || m.key < 0x800 || msgLines >= MSG_MAX) return;
        if (detailAt < 0) detailAt = t;
        if (t - detailAt >= DETAIL_MS) {
            detailCapped = true;
            notifyLine("obd 상세 로그 10분 제한 도달 → 이 연결의 원문/요약 기록 중단");
            return;
        }
        Long last = msgAt.get(m.key);
        if (last != null && t - last < MSG_MS) return;
        msgAt.put(m.key, t);
        StringBuilder b = new StringBuilder(m.d.length * 2);
        for (byte x : m.d) b.append(hex2(x & 255));
        notifyLine("obd msg " + keyName(m.key) + " " + b);
        msgLines++;
        if (msgLines == MSG_MAX) notifyLine("obd msg 상한 " + MSG_MAX + "줄 도달 → 이 연결의 요약 기록 중단");
    }

    private void takeSniff(Sniffer.Msg m, long t) {
        sniffCount++;
        if (sniffLogged.add(m.key)) {
            notifyLine("obd sniff " + keyName(m.key) + " " + m.d.length + "B");
        }
        logCompactMsg(m, t);
        // 일반 CAN은 같은 ID를 25Hz 이하로만 UI에 넘긴다. OBD 응답은 그대로 전달.
        if (m.key >= 0x800 || t - canAt[m.key] >= CAN_MS) {
            if (m.key < 0x800) canAt[m.key] = t;
            deliverSniff(m.key, m.d, t);
        }
    }

    /** 엿보기 창에서 다른 진단기 활동을 확인한다. true면 이번 줄에서 엿듣기 고정으로 바뀌었다. */
    private boolean checkLine(String line, long t) {
        if (!gate.checking()) return false;
        boolean req = Sniffer.requestLine(line);
        boolean act = sniffer.activity();
        if (!req && !act) return false;
        if (!req && ++checkHits < 2) return false;
        if (!gate.checkActivity(t)) return false;
        retry.reset();
        retry.started(t, sniffFilter);
        notifyLine("obd ▲ 공존 엿보기: 다른 OBD 통신 감지 → 엿듣기 고정(무송신)");
        if (connLabel.length() > 0) setState(3, "연결됨 · 엿듣는 중(ATMA " + sniffFilter + ")");
        return true;
    }

    /** ATMA 시작 실패. 엿듣기 중이면 무송신 대기로, 능동 엿보기 중이면 능동 모드로 돌아간다. */
    private void sniffStartFailed(Elm e, Throwable ex) {
        sniffStarted = false;
        sniffUnsupported = true;
        try {
            e.monitorAbort();
        } catch (RuntimeException ignore) {
            // 이미 닫힘
        }
        sniffer.reset();
        if (gate.sniffing()) {
            gate.silence();
            notifyLine("obd ▲ 엿듣기 시작 실패(ATCFC0/ATMA) → 무송신 대기: " + shortMsg(ex));
            setState(3, "연결됨 · 공존 대기(무송신)");
        } else {
            gate.reset();
            notifyLine("obd ▲ ATCFC0/ATMA 불가 → 공존 엿보기 끔(능동 모드): " + shortMsg(ex));
            if (connLabel.length() > 0) setState(3, connLabel);
        }
    }

    /**
     * v3.4.3: 연결 직후 능동 요청을 보내기 전에 600ms만 ATMA로 엿본다.
     * 다른 진단기 요청이 보이면 그 자리에서 엿듣기 고정(무송신)으로 두고 ATMA를 켜 둔 채 돌아간다.
     */
    private void initialListen(Elm e) {
        long now = SystemClock.elapsedRealtime();
        gate.beginCheck(now);
        String filter;
        try {
            filter = e.monitorStart(false);
        } catch (IOException ex) {
            sniffStartFailed(e, ex);
            return;
        } catch (RuntimeException ex) {
            sniffStartFailed(e, ex);
            return;
        }
        sniffFilter = filter;
        sniffStarted = true;
        sniffCount = 0;
        sniffDrops = 0;
        sniffLogged.clear();
        checkHits = 0;
        retry.reset();
        sniffer.reset();
        long end = now + SniffGate.CHECK_MS;
        try {
            while (SystemClock.elapsedRealtime() < end) {
                if (!e.monitoring()) break;
                String line = e.monitorLine(10);
                long t = SystemClock.elapsedRealtime();
                if (line == null) continue;
                if (line.trim().equals("?")) {
                    sniffStartFailed(e, new IOException("ATMA ?"));
                    return;
                }
                logRawLine(line);
                Sniffer.Msg m = sniffer.feed(line, t);
                if (checkLine(line, t)) return; // ATMA는 켜 둔 채 엿듣기 고정
                if (gate.sniffing() && m != null) takeSniff(m, t);
            }
        } catch (IOException ex) {
            sniffStartFailed(e, ex);
            return;
        } catch (RuntimeException ex) {
            sniffStartFailed(e, ex);
            return;
        }
        sniffStarted = false;
        try {
            if (e.monitoring()) e.monitorStop();
            else e.monitorAbort();
        } catch (IOException ex) {
            e.monitorAbort();
        }
        sniffer.reset();
        gate.checkDone(SystemClock.elapsedRealtime());
        notifyLine("obd 공존 확인(무송신 " + SniffGate.CHECK_MS + "ms): 다른 OBD 없음 → 능동 폴링");
    }

    private void pollOnce() {
        Elm e = elm;
        Poll p = poller;
        if (e == null || p == null) return;
        if (gate.silent()) return;
        if (gate.sniffing() || gate.checking()) {
            sniffOnce(e);
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (!sniffUnsupported && gate.checkDue(now)) {
            gate.beginCheck(now);
            sniffOnce(e);
            return;
        }
        Set<Integer> keys = want;
        Set<Integer> bad = unsupported;
        if (!bad.isEmpty()) {
            HashSet<Integer> left = new HashSet<Integer>(keys);
            left.removeAll(bad);
            keys = left;
        }
        Obd.Req r = p.next(keys, now);
        if (r == null) return;
        try {
            long t0 = SystemClock.elapsedRealtime();
            Elm.Reply rep = e.ask(r);
            long t = SystemClock.elapsedRealtime();
            p.done(r, rep.state, t);
            if (rep.state == Elm.REFUSED && p.never(r.key) && !refused.contains(r.key)) {
                // 한 번의 7F는 남의 거절일 수 있어 Poll이 두 번 연속일 때만 미지원으로 확정한다
                HashSet<Integer> n = new HashSet<Integer>(refused);
                n.add(r.key);
                refused = n;
            }
            // BUS(CAN ERROR)가 반복되는 동안에는 첫 실패 줄만 남기고 다음 재시도부터는 원문 로그를 줄인다.
            boolean logFirst = firstRx.add(r.key)
                && (rep.state == Elm.OK || rep.state == Elm.REFUSED || failCount == 0);
            // 22C00B는 정차/연결 직후 네 바퀴가 0인 응답이 먼저 온다. 첫 응답만 남기면 실제 값 원문을 영영 못 본다.
            if (r.key == Obd.TPMS_REQ && rep.state == Elm.OK && Model.tpmsAny(rep.d) && !tpmsValidLogged) {
                tpmsValidLogged = true;
                logFirst = true;
            }
            if (rep.state == Elm.OK) failCount = 0;
            else if (rep.state == Elm.BUS && failCount == 0) failCount = 1;
            if (logFirst) {
                notifyLine("obd rx " + r.cmd + " " + stateName(rep.state)
                    + (rep.state == Elm.REFUSED ? " " + hex2(rep.code) : "")
                    + " " + (t - t0) + "ms " + clip(rep.raw, 220));
            }
            deliver(r, rep.state, rep.d, t);
            if (rep.foreign) {
                // 다른 진단기 응답이 섞였다: 이 연결에서는 더 이상 능동 요청을 보내지 않는다.
                p.resetMiss();
                sniffCount = 0;
                sniffDrops = 0;
                sniffLogged.clear();
                sniffStarted = false;
                checkHits = 0;
                if (sniffUnsupported) {
                    gate.silence();
                    notifyLine("obd ▲ 다른 OBD 응답 감지 · 엿보기 불가 → 무송신 대기");
                    setState(3, "연결됨 · 공존 대기(무송신)");
                } else {
                    gate.foreign(t);
                    notifyLine("obd ▲ 다른 OBD 응답 감지 → 엿듣기 고정(무송신)");
                }
                return;
            }
            if (rep.state != Elm.OK && p.quiet()) {
                setState(5, "▲ OBD 어댑터가 답하지 않습니다");
                if (usbTarget.length() > 0) closeUsb();
                else closeSocket();
                elm = null;
                poller = null;
                backoff();
            }
        } catch (IOException ex) {
            setState(5, "▲ OBD 응답이 끊겼습니다: " + shortMsg(ex));
            if (usbTarget.length() > 0) closeUsb();
            else closeSocket();
            elm = null;
            poller = null;
            backoff();
        } catch (RuntimeException ex) {
            setState(5, "▲ OBD 통신 오류: " + shortMsg(ex));
            if (usbTarget.length() > 0) closeUsb();
            else closeSocket();
            elm = null;
            poller = null;
            backoff();
        }
    }

    /**
     * ATMA로 버스를 엿듣는다.
     * - 엿보기(CHECK): 600ms 창 동안 다른 진단기 활동이 보이면 엿듣기 고정(SNIFF)으로 바꾸고,
     *   없으면 ATMA를 멈추고 능동 폴링으로 돌아간다.
     * - 엿듣기 고정(SNIFF): 다른 진단기가 조용해져도 능동 요청을 보내지 않는다(무송신).
     *   어댑터가 ATMA를 자주 스스로 끝내면 SniffRetry로 재시작/필터 축소/무송신 대기.
     */
    private void sniffOnce(Elm e) {
        long now = SystemClock.elapsedRealtime();
        if (!sniffStarted) {
            if (!retry.ready(now)) return;
            try {
                String filter = e.monitorStart(retry.narrow());
                now = SystemClock.elapsedRealtime();
                sniffFilter = filter;
                if (gate.sniffing()) retry.started(now, filter);
                sniffer.reset();
                sniffStarted = true;
                checkHits = 0;
                if (gate.sniffing() && connLabel.length() > 0) setState(3, "연결됨 · 엿듣는 중(ATMA " + sniffFilter + ")");
            } catch (IOException ex) {
                sniffStartFailed(e, ex);
                return;
            } catch (RuntimeException ex) {
                sniffStartFailed(e, ex);
                return;
            }
        }
        try {
            long until = now + 100;   // 한 바퀴에 이만큼만 줄을 처리하고 loop로 돌아간다
            boolean unsupported = false;
            for (int i = 0; i < 400; i++) {
                String line = e.monitorLine(0);
                if (line == null) break;
                long t = SystemClock.elapsedRealtime();
                if (line.trim().equals("?")) {
                    // ATMA를 모르는 어댑터
                    unsupported = true;
                    break;
                }
                logRawLine(line);
                Sniffer.Msg m = sniffer.feed(line, t);
                if (gate.checking()) {
                    checkLine(line, t);
                }
                if (gate.sniffing() && m != null) takeSniff(m, t);
                if (t >= until) break;
            }
            now = SystemClock.elapsedRealtime();
            if (unsupported) {
                if (gate.sniffing()) {
                    sniffUnsupported = true;
                    sniffStarted = false;
                    e.monitorAbort();
                    gate.silence();
                    notifyLine("obd ▲ 이 어댑터는 ATMA를 지원하지 않음 → 무송신 대기");
                    setState(3, "연결됨 · 공존 대기(무송신)");
                } else {
                    sniffUnsupported = true;
                    sniffStarted = false;
                    e.monitorAbort();
                    sniffer.reset();
                    gate.reset();
                    notifyLine("obd ▲ 이 어댑터는 ATMA 엿보기를 지원하지 않음 → 능동 모드");
                    if (connLabel.length() > 0) setState(3, connLabel);
                }
            } else if (gate.checking()) {
                if (now >= gate.checkUntil() || !e.monitoring()) {
                    if (e.monitoring()) e.monitorStop();
                    else e.monitorAbort();
                    sniffStarted = false;
                    sniffer.reset();
                    gate.checkDone(SystemClock.elapsedRealtime());
                    if (connLabel.length() > 0) setState(3, connLabel);
                }
            } else if (gate.sniffing()) {
                if (!e.monitoring()) {
                    // 버퍼가 넘치는 등으로 어댑터가 ATMA를 끝냈다. 능동으로 돌아가지 않고 재시작하거나 무송신 대기.
                    sniffStarted = false;
                    int act = retry.drop(now);
                    if (sniffDrops++ == 0 && act == SniffRetry.AGAIN) notifyLine("obd ▲ ATMA가 스스로 멈춤 → 쉬었다 다시 시작");
                    if (act == SniffRetry.NARROW) notifyLine("obd ▲ ATMA가 자꾸 멈춤(" + sniffDrops + "번) → 필터를 7E8로 좁힘");
                    else if (act == SniffRetry.STOP) {
                        // v3.4.9: 영구 무송신 대신 60초 뒤 ATMA ALL로 재시도한다(ELM 명령만, CAN 송신 없음).
                        e.monitorAbort();
                        notifyLine("obd ▲ ATMA가 계속 멈춤(" + sniffDrops + "번) → " + (SniffRetry.STOP_WAIT_MS / 1000) + "초 뒤 다시 시도(무송신)");
                        sniffDrops = 0;
                        setState(3, "연결됨 · 엿듣기 재시도 대기");
                    }
                }
            }
        } catch (IOException ex) {
            setState(5, "▲ OBD 엿듣기 끊김: " + shortMsg(ex));
            if (usbTarget.length() > 0) closeUsb();
            else closeSocket();
            elm = null;
            poller = null;
            backoff();
        } catch (RuntimeException ex) {
            setState(5, "▲ OBD 엿듣기 오류: " + shortMsg(ex));
            if (usbTarget.length() > 0) closeUsb();
            else closeSocket();
            elm = null;
            poller = null;
            backoff();
        }
    }

    private static String keyName(int key) {
        Obd.Req r = Obd.get(key);
        if (r != null) return r.cmd;
        if ((key & 0xff0000) == 0x220000) return String.format(Locale.US, "22%04X", key & 0xffff);
        if ((key & 0xff0000) == 0x010000) return String.format(Locale.US, "01%02X", key & 0xff);
        return Integer.toHexString(key).toUpperCase(Locale.US);
    }

    private void deliver(final Obd.Req r, final int st, final byte[] d, final long t) {
        main.post(new Runnable() {
            @Override public void run() {
                sink.onObd(r, st, d, t);
            }
        });
    }

    private void deliverSniff(final int key, final byte[] d, final long t) {
        main.post(new Runnable() {
            @Override public void run() {
                sink.onSniff(key, d, t);
            }
        });
    }

    private static String nameOf(BluetoothDevice d, String mac) {
        try {
            String n = d.getName();
            if (n != null && n.trim().length() > 0) return n;
        } catch (RuntimeException e) {
            // 이름이 없으면 주소
        }
        return mac;
    }

    private static String shortMsg(Throwable e) {
        String m = e.getMessage();
        if (m == null || m.length() == 0) m = e.getClass().getSimpleName();
        return m.length() > 60 ? m.substring(0, 60) : m;
    }

    /** 표준 SPP 소켓. 일부 클론 어댑터는 채널 1만 받아서 실패하면 그쪽으로 한 번 더 해본다. */
    private static BluetoothSocket open(BluetoothAdapter a, BluetoothDevice d) throws IOException {
        IOException first;
        try {
            BluetoothSocket s = d.createRfcommSocketToServiceRecord(SPP);
            s.connect();
            return s;
        } catch (IOException e) {
            first = e;
        }
        try {
            Method m = d.getClass().getMethod("createRfcommSocket", int.class);
            BluetoothSocket s = (BluetoothSocket) m.invoke(d, 1);
            if (s == null) throw first;
            s.connect();
            return s;
        } catch (Throwable e) {
            throw first;
        }
    }

    private static boolean requestBond(BluetoothDevice d) {
        try {
            Method m = BluetoothDevice.class.getMethod("createBond");
            Object r = m.invoke(d);
            return !(r instanceof Boolean) || ((Boolean) r).booleanValue();
        } catch (Throwable e) {
            return false;
        }
    }

    private static boolean setPin(BluetoothDevice d, String pin) {
        try {
            Method m = BluetoothDevice.class.getMethod("setPin", byte[].class);
            Object r = m.invoke(d, (Object) pin.getBytes("US-ASCII"));
            return !(r instanceof Boolean) || ((Boolean) r).booleanValue();
        } catch (Throwable e) {
            return false;
        }
    }

    private static boolean setPasskey(BluetoothDevice d, int key) {
        try {
            Method m = BluetoothDevice.class.getMethod("setPasskey", int.class);
            Object r = m.invoke(d, key);
            return !(r instanceof Boolean) || ((Boolean) r).booleanValue();
        } catch (Throwable e) {
            return false;
        }
    }

    private static boolean confirmPairing(BluetoothDevice d) {
        try {
            Method m = BluetoothDevice.class.getMethod("setPairingConfirmation", boolean.class);
            Object r = m.invoke(d, Boolean.TRUE);
            return !(r instanceof Boolean) || ((Boolean) r).booleanValue();
        } catch (Throwable e) {
            return false;
        }
    }

    private void closeSocket() {
        BluetoothSocket s = sock;
        sock = null;
        connMac = "";
        unsupported = Collections.emptySet();
        refused = Collections.emptySet();
        firstRx.clear();
        resetSniff();
        in = null;
        out = null;
        if (s != null) {
            try {
                s.close();
            } catch (IOException e) {
                // 이미 닫힘
            }
        }
    }

    private void closeUsb() {
        UsbSerial p = usbPort;
        usbPort = null;
        usbConn = "";
        unsupported = Collections.emptySet();
        refused = Collections.emptySet();
        firstRx.clear();
        resetSniff();
        if (p != null) p.close();
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            // 그만두라는 신호는 따로 없다. 다음 바퀴에 상태를 본다
        }
    }

    /** USB-시리얼 포트를 Elm의 글자 스트림으로 감싼다. */
    private static final class UsbPipe implements Elm.Pipe {
        private final UsbSerial port;
        private final byte[] buf = new byte[512];
        private int pos, len;

        UsbPipe(UsbSerial p) {
            port = p;
        }

        @Override public void write(byte[] b) throws IOException {
            port.write(b);
        }

        @Override public int read(int ms) throws IOException {
            if (pos < len) return buf[pos++] & 255;
            long end = ms <= 0 ? 0 : SystemClock.elapsedRealtime() + ms;
            while (true) {
                long left = ms <= 0 ? 0 : end - SystemClock.elapsedRealtime();
                int wait = ms <= 0 ? 0 : (int) Math.max(1, Math.min(50, left));
                int n = port.read(buf, wait);
                if (n > 0) {
                    pos = 0;
                    len = n;
                    return buf[pos++] & 255;
                }
                if (ms <= 0 || SystemClock.elapsedRealtime() >= end) return -1;
            }
        }
    }

    // ---- 블루투스 Elm.Pipe

    @Override public void write(byte[] b) throws IOException {
        OutputStream o = out;
        if (o == null) throw new IOException("닫힘");
        o.write(b);
        o.flush();
    }

    @Override public int read(int ms) throws IOException {
        InputStream i = in;
        if (i == null) throw new IOException("닫힘");
        long end = ms <= 0 ? 0 : SystemClock.elapsedRealtime() + ms;
        while (true) {
            if (i.available() > 0) return i.read();
            if (ms <= 0 || SystemClock.elapsedRealtime() >= end) return -1;
            if (sock == null) throw new IOException("닫힘");
            sleep(2);
        }
    }
}
