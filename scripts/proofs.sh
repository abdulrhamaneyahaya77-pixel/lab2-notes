#!/usr/bin/env bash
#
# Печатает раздел README «Проверка закрытых точек входа» с настоящим выводом adb
# для пунктов 3–6. Нужен запущенный эмулятор с установленными «Заметками».
#
#   bash scripts/proofs.sh > scripts/out/proofs.md
#
set -u
PKG="edu.androidsec.notes"
ADB="${ANDROID_HOME:+$ANDROID_HOME/platform-tools/}adb"
command -v "$ADB" >/dev/null 2>&1 || ADB="adb"
mkdir -p "$(dirname "$0")/out"

run() {
    # run <команда...>: печатает команду и её вывод блоком кода
    printf '```console\n$ %s\n' "$*"
    "$@" 2>&1 | tr -d '\r'
    printf '```\n\n'
}

echo "### Пункт 3. Deep link: параметр проверяется"
echo
for id in 1 999999 abc ""; do
    "$ADB" shell am force-stop "$PKG" >/dev/null 2>&1
    "$ADB" logcat -c
    run "$ADB" shell am start -W -a android.intent.action.VIEW -d "notes://note/$id"
    sleep 3
    printf 'Строк `FATAL EXCEPTION` в logcat: %s\n\n' "$("$ADB" logcat -d | grep -c 'FATAL EXCEPTION')"
done

echo "### Пункт 4. Ресивер «Готово» закрыт"
echo
"$ADB" logcat -c
run "$ADB" shell am broadcast -n "$PKG/.reminder.ReminderActionReceiver" -a "$PKG.action.DONE" --el "$PKG.extra.NOTE_ID" 1
run "$ADB" shell am broadcast -a "$PKG.action.DONE" -p "$PKG" --el "$PKG.extra.NOTE_ID" 1
sleep 2
run "$ADB" logcat -d -s ReminderActionReceiver

echo "### Пункт 5. FileProvider не экспортирован"
echo
run "$ADB" shell content read --uri "content://$PKG.files/exports/1.txt"

echo "### Пункт 6. Провайдер заголовков под signature-разрешением"
echo
run "$ADB" shell content query --uri "content://$PKG.provider/notes"
run "$ADB" shell content insert --uri "content://$PKG.provider/notes" --bind title:s:hacked
run "$ADB" shell content delete --uri "content://$PKG.provider/notes"
run "$ADB" shell dumpsys package permission "$PKG.permission.READ_NOTES"
