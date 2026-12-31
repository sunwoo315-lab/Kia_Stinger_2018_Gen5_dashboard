#!/system/bin/sh
# Stinger dashboard: copies the app's logs to the SD card. Started as root by stinger_hook.sh, stays in the background.
# Works only while an (empty) file named LOG_COPY is in the root of the SD card.
# The card stays read-only. It is made writable only for the moment new data is added.
SD=/storage/sdcard1
OUT=$SD/StingerDash
STATE=/data/local/stinger
PKG=com.stinger.dashboard
EVERY=120
ME=$STATE/stinger_log.sh

# Run from internal storage, so nothing on the card stays open.
if [ "$0" != "$ME" ]; then
    mkdir $STATE 2>/dev/null
    cat "$0" > $ME.new && mv $ME.new $ME && exec /system/bin/sh $ME
    exit 1
fi
cd /
trap '' HUP

# Only one copy at a time.
old=$(cat $STATE/log.pid 2>/dev/null)
if [ -n "$old" ] && [ "$old" != $$ ] && grep -q 'stinger_lo[g]' /proc/$old/cmdline 2>/dev/null; then exit 0; fi
echo $$ > $STATE/log.pid

say() { echo "$(date) $*" >> $STATE/copy.log; }
mv $STATE/copy.log $STATE/copy_old.log 2>/dev/null
echo "$(date) start" > $STATE/copy.log

size() {
    [ -f "$1" ] || { echo 0; return; }
    set -- $(ls -l "$1")
    echo $4
}

# drive_20261228.csv (or drive_20261228_2.csv) goes to 2026-12/, everything else to log/
target() {
    n=${1##*/}
    case $n in
        drive_*) t=$OUT/${n:6:4}-${n:10:2}/$n ;;
        *) t=$OUT/log/$n ;;
    esac
}

# Lists in $todo the files that have more data than their copy on the card.
# v3.3: drive files are one per day (drive_YYYYMMDD[_n].csv), so check every drive and sig file.
look() {
    todo=
    for d in /data/media/0/Android/data/$PKG/files /data/data/$PKG/files; do
        set -- $d/drive/drive_*.csv $d/drive/dyno_*.csv $d/log/sig_*.csv
        for f in "$@"; do
            [ -f "$f" ] || continue
            target "$f"
            [ "$(size "$f")" -gt "$(size "$t")" ] && todo="$todo $f"
        done
        for f in $d/log/hud.log; do
            [ -f "$f" ] || continue
            target "$f"
            [ "$(size "$f")" -gt "$(size "$t")" ] && todo="$todo $f"
        done
        [ $first = 1 ] || continue
        for f in $d/log/crash.txt; do
            target "$f"
            [ -f "$f" ] && ! cmp -s "$f" "$t" && small="$small $f"
        done
    done
}

mounted() {
    case "$(grep " $SD " /proc/mounts)" in
        *" $1,"*) return 0 ;;
    esac
    return 1
}

# Leaves 1 GB free for map updates.
room() {
    set -- $(df $SD | grep "^$SD")
    case "$4" in
        *G) return 0 ;;
    esac
    say "less than 1 GB free: $4"
    return 1
}

# Adds only the new part. The last 4 KB block is written again, so a copy that was cut off repairs itself.
add() {
    target "$1"
    mkdir ${t%/*} 2>/dev/null
    b=$(($(size "$t") / 4096))
    dd if="$1" of="$t" bs=4096 skip=$b seek=$b conv=notrunc 2>/dev/null || { say "failed $t"; return 1; }
}

# Raw signal logs are kept on the card only as long as the app keeps them (24 MB).
tidy() {
    ls /data/media/0/Android/data/$PKG/files/log/sig_* /data/data/$PKG/files/log/sig_* 2>/dev/null | grep -q sig_ || return
    for t in $OUT/log/sig_*.csv; do
        n=${t##*/}
        [ -f "$t" ] && [ ! -f /data/media/0/Android/data/$PKG/files/log/$n ] && [ ! -f /data/data/$PKG/files/log/$n ] && rm "$t"
    done
}

# Switches the card back to read-only. If something is in the way, the next round tries again.
lock() {
    [ $ours = 1 ] || return 0
    mount -o remount,ro $SD && ours=0 || say "could not go back to read-only"
}

round() {
    lock
    [ $bad = 1 ] && return 0
    small=
    [ $first = 1 ] && small="$STATE/hook.log $STATE/usb_grant.log"
    look
    [ -n "$todo$small" ] || return 0
    room || return 1
    if mounted ro; then
        # At power-off the unit makes everything read-only and then cuts the card's power. Never write then.
        case "$(grep ' /data ' /proc/mounts)" in
            *" rw,"*) ;;
            *) return 1 ;;
        esac
        mount -o remount,rw $SD
        ours=1
    fi
    if ! mounted rw; then
        say "card is not writable"
        return 1
    fi
    ok=0
    mkdir $OUT 2>/dev/null
    for f in $todo; do
        add "$f" && continue
        ok=1
        # The card became read-only by itself: it has an error. Leave it alone until the next start.
        mounted rw || { bad=1; say "card turned read-only"; break; }
    done
    if [ $first = 1 ]; then
        mkdir $OUT/log 2>/dev/null
        for f in $small; do [ -f "$f" ] || continue; target "$f"; cat "$f" > "$t"; done
        tidy
        cat $STATE/copy_old.log $STATE/copy.log > $OUT/log/copy.log 2>/dev/null
    fi
    sync
    lock
    return $ok
}

first=1
ours=0
bad=0
sleep 40
while true; do
    if [ -f $SD/LOG_COPY ]; then
        round && first=0
    else
        first=1
        bad=0
    fi
    sleep $EVERY
done
