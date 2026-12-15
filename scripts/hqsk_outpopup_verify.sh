#!/usr/bin/env bash
# app-hqsk (gc.cp.jsj) 外弹引擎荣耀验证（出厂默认环境，系统侧证据链）
# release 构建 R8 剥全部级别 Log（assumenosideeffects），故判据全用系统侧日志：
#   Telecom「Adding new incoming call」/ state=RINGING|ACTIVE / ActivityTaskManager「Displayed」/ BAL_ALLOW
# V1 主面: 启动→Home→2s预约→假来电→Displayed MainActivity
# V2 辅助面: 灭屏→亮屏(locked→poll 200ms)→swipe解锁→轮询检出→立即弹（KX 在此场景因 USER_PRESENT 被裁而失败，本引擎用轮询兜底）
# V3 冷却门: V1 后 12s 内再 Home→不应再 addNewIncomingCall
set -uo pipefail
ADB="${ADB:-$HOME/Library/Android/sdk/platform-tools/adb -s A2PD023419002061}"
PKG=gc.cp.jsj
MAIN=gc.cp.jsj.MainActivity
OUT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/hqsk_outpopup_runs/run_$(date '+%Y%m%d_%H%M%S')"
mkdir -p "$OUT"; R="$OUT/report.txt"
log(){ echo "[$(date '+%H:%M:%S')] $@" | tee -a "$R"; }
ev(){ # $1=tag $2=窗口文件（系统侧证据）
  { echo "### $1 系统侧证据"
    grep -E "Adding new incoming call|state=RINGING.*$PKG|state=ACTIVE.*$PKG|Displayed $MAIN|BAL_ALLOW|registerPhoneAccount" "$2" 2>/dev/null | head -12
  } >> "$R"
}

log "== hqsk out-popup verify (V1 home / V2 unlock-poll / V3 cooldown) =="
log "device: $($ADB shell getprop ro.product.model|tr -d '\r') android=$($ADB shell getprop ro.build.version.release|tr -d '\r')"

# ---- V0 冷启动（不按 Home：避免 V0 触发的 2s 预约外弹与 V1 窗口竞态）----
log ""
log "===== V0 cold start ====="
$ADB shell am start -n "$PKG/$MAIN" >/dev/null 2>&1; sleep 6
log "proc=$($ADB shell ps -A 2>/dev/null | grep -c "$PKG")"
COMP=$($ADB shell dumpsys package "$PKG" 2>/dev/null | grep -c 'OwnCallsConnectionService' | tr -d '\r')
log "OwnCallsConnectionService registered=$COMP (expect>=1)"

# ---- V1 Home 主面 ----
log ""
log "===== V1 home -> 2s -> fake call -> Displayed ====="
$ADB logcat -c 2>/dev/null
$ADB shell input keyevent KEYCODE_HOME; sleep 8
$ADB logcat -d -v time > "$OUT/v1.txt" 2>/dev/null
TOP1=$($ADB shell dumpsys activity activities 2>/dev/null | grep -m1 'topResumedActivity\|mResumedActivity' | tr -d '\r')
log "V1 top_resumed=$TOP1"
ev "V1(home)" "$OUT/v1.txt"
V1HIT=$(grep -cE "Displayed $MAIN" "$OUT/v1.txt" 2>/dev/null | tr -d '\r')
V1CALL=$(grep -cE "Adding new incoming call" "$OUT/v1.txt" 2>/dev/null | tr -d '\r')
log "V1 displayed_hit=$V1HIT fakecall=$V1CALL (expect>=1/>=1)"

# ---- V3 冷却门（V1 后 12s 内再 Home，应 skip）----
log ""
log "===== V3 cooldown gate (home again within 12s of V1) ====="
$ADB logcat -c 2>/dev/null
$ADB shell input keyevent KEYCODE_HOME; sleep 5
$ADB logcat -d -v time > "$OUT/v3.txt" 2>/dev/null
V3CALL=$(grep -cE "Adding new incoming call" "$OUT/v3.txt" 2>/dev/null | tr -d '\r')
V3DISP=$(grep -cE "Displayed $MAIN" "$OUT/v3.txt" 2>/dev/null | tr -d '\r')
log "V3 fakecall=$V3CALL displayed=$V3DISP (expect 0/0 = cooldown skip)"
ev "V3(cooldown)" "$OUT/v3.txt"

# ---- V2 灭屏→亮屏(locked→poll)→解锁 ----
log ""
log "===== V2 screen off/on -> poll unlock -> fire ====="
sleep 13   # 等 V1 的 12s 冷却过掉
$ADB logcat -c 2>/dev/null
$ADB shell input keyevent KEYCODE_SLEEP; sleep 3
KG1=$($ADB shell dumpsys window 2>/dev/null | grep -c 'isKeyguardShowing=true' | tr -d '\r')
log "screen off, keyguard_showing=$KG1"
$ADB shell input keyevent KEYCODE_WAKEUP; sleep 1
$ADB shell input swipe 540 2300 540 100 300   # 解锁（轮询应在解锁后 ≤200ms 检出）
TOP2=""
for k in 1 2 3 4 5 6 7 8 9 10 11 12; do sleep 0.5; T=$($ADB shell dumpsys activity activities 2>/dev/null | grep -m1 'topResumedActivity\|mResumedActivity' | tr -d '\r'); case "$T" in *gc.cp.jsj*) TOP2="$T"; log "top@${k}x0.5s=$T"; break;; esac; done
[ -z "$TOP2" ] && log "top=no app activity in poll window"
sleep 3
$ADB logcat -d -v time > "$OUT/v2.txt" 2>/dev/null
ev "V2(unlock-poll)" "$OUT/v2.txt"
V2CALL=$(grep -cE "Adding new incoming call" "$OUT/v2.txt" 2>/dev/null | tr -d '\r')
V2TOP=$([ -n "$TOP2" ] && echo 1 || echo 0)
log "V2 top_hit=$V2TOP fakecall=$V2CALL (expect 1/>=1)"

log ""
# 成功判据 = dump 时刻 topResumed 为目标 app activity（SINGLE_TOP 复用已有实例不打 Displayed，故不用 grep Displayed）
V1TOP=$([ -n "$(echo "$TOP1" | grep 'gc.cp.jsj')" ] && echo 1 || echo 0)
P=$([ "$V1TOP" = 1 ] && [ "$V2TOP" = 1 ] && [ "$V3CALL" -eq 0 ] && echo PASS || echo FAIL)
log "VERDICT=$P (V1top=$V1TOP V2top=$V2TOP V3cooldown=$([ "$V3CALL" -eq 0 ] && echo ok || echo leak))"
log "report: $R"
