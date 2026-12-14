# Лабораторная работа #2. Разрешения, компоненты и IPC

## Фиксированные идентификаторы

Их нельзя менять: по ним работают `scripts/check.sh` и клиент преподавателя.

| Что | Значение |
|---|---|
| applicationId «Заметок» | `edu.androidsec.notes` |
| applicationId клиента | `edu.androidsec.notes.client` |
| Deep link | `notes://note/<id>` |
| Authority FileProvider | `edu.androidsec.notes.files` |
| Authority провайдера заголовков | `edu.androidsec.notes.provider`, путь `/notes` |
| Signature-разрешение | `edu.androidsec.notes.permission.READ_NOTES` |
| Класс ресивера | `edu.androidsec.notes.reminder.ReminderActionReceiver` |
| Действие ресивера | `edu.androidsec.notes.action.DONE` |
| Id канала уведомлений | `reminders` |

## Что где доделывать

Каждый пункт задания помечен в коде комментарием `TODO(ipc-N)`. В комментарии написано, что
сделать, к какому блоку лекции это относится и каким шагом чек-листа проверяется.

| TODO | Файлы | Состояние в заготовке |
|---|---|---|
| ipc-1 | `notes/src/main/AndroidManifest.xml` | закомментированный блок разрешений: нужные и ненужные; `exported` только у лаунчера |
| ipc-2 | `reminder/ReminderPermission.kt`, `photo/PhotoPicker.kt` | функции с сигнатурами и заглушками, кнопки показывают Toast «TODO(ipc-2)» |
| ipc-3 | манифест, `deeplink/NoteDeepLink.kt`, `ui/note/NoteViewModel.kt` | нет intent-filter, `parse()` ничего не разбирает, несуществующий id не обрабатывается |
| ipc-4 | `reminder/ReminderScheduler.kt`, `reminder/ReminderActionReceiver.kt` | уведомление без `PendingIntent`, пустой `onReceive`, ресивера нет в манифесте |
| ipc-5 | `share/ShareNote.kt`, `res/xml/file_paths.xml` | функция пишет файл в `cacheDir/exports/` и возвращает его; `file_paths.xml` нет; провайдера нет в манифесте |
| ipc-6 | `provider/TitlesProvider.kt`, манифест | `query()` возвращает `null`; провайдера и `<permission>` нет в манифесте |

Что уже работает и трогать не нужно: список и экран заметки, Room (три стартовые заметки с
id 1, 2, 3), канал уведомлений, копирование выбранного фото во внутреннее хранилище
(`photo/PhotoStore.kt`), запись заметки в текстовый файл (`share/NoteExporter.kt`),
модуль `:client` целиком.

### Как устроен код

Один Gradle-проект, два application-модуля, только AndroidX и Kotlin. Каждый экран — это пара
файлов в `ui/<экран>/`:

- `…ViewModel.kt` держит состояние экрана в `StateFlow` и вызывает репозиторий
  (`data/NotesRepository.kt`, под ним Room). Одноразовые события — «показать сообщение»,
  «закрыть экран» — уходят через `Channel`.
- `…Screen.kt` (Compose) рисует состояние и вызывает методы ViewModel. Системные диалоги
  (запрос разрешения, выбор фото, «Поделиться») запускаются отсюда, потому что им нужна Activity.

Зависимости собираются вручную в `di/AppContainer.kt`.

## Окружение

- Android Studio актуальной версии. Gradle-демону нужна Java 25
  (`gradle/gradle-daemon-jvm.properties`); если её нет, Gradle скачает её сам при первой
  сборке — для этого один раз нужен интернет.
- **Эмулятор**: образ **Google Play**, API 34 или новее (заготовка проверена на API 36,
  Pixel 6). Обычный образ без Play тоже подойдёт, но в нём `adb root` доступен, и часть
  проверок теряет смысл.
- В SDK Manager включите **Android SDK Command-line Tools**: оттуда берётся `apkanalyzer`
  для `scripts/check.sh`.
- Сборка: `./gradlew :notes:assembleDebug :client:assembleDebug` (Windows: `gradlew.bat`).
  AGP 9.4, Kotlin 2.4, compileSdk 37, minSdk 26.
- Фото для проверки Photo Picker на эмуляторе: закинуть любую картинку и попросить систему
  её увидеть:

  ```bash
  adb push photo.jpg /sdcard/Pictures/photo.jpg
  adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/photo.jpg
  ```

## Скрипт проверки

`scripts/check.sh` запускает adb-часть чек-листа. Нужны запущенный эмулятор с установленными
«Заметками», переменная `ANDROID_HOME` (или SDK в стандартном месте) и **bash** (на Windows —
Git Bash; на macOS запускайте именно `bash scripts/check.sh`, не `zsh`).

```bash
bash scripts/check.sh all
```

Отдельно: `manifest` (шаг 1), `closed` (шаг 2), `deeplink` (шаг 4), `provider` (шаг 7).
Каждая проверка печатает `PASS`/`FAIL` и сырой вывод adb под ним; код возврата 0 — все
PASS. На заготовке скрипт обязан падать по всем шагам безопасности: заглушки настоящие.

Что делает скрипт:

- `manifest` — скачивает установленный APK, печатает merged manifest через `apkanalyzer`,
  проверяет `exported` у каждого компонента, список экспортированных (допустимы
  `MainActivity`, `TitlesProvider` и компоненты, закрытые разрешением уровня `signature`, —
  они отмечаются `NOTE`), объявление ресивера, `FileProvider`, провайдера с
  signature-разрешением и список `uses-permission` (допустимо только `POST_NOTIFICATIONS`).
- `closed` — два `am broadcast` с действием «Готово»: явный на ресивер и в пакет приложения.
  Ресивер не должен среагировать: в logcat не должно появиться ни одной строки с тегом
  `ReminderActionReceiver`. Затем `content read` на URI FileProvider (должен быть
  `Permission Denial`).
- `deeplink` — `am start -d notes://note/{1,999999,abc,}`; после каждого смотрит logcat на
  `FATAL EXCEPTION`. Если ваш intent-filter строже и ссылки с `abc` или пустым id вообще не
  открываются (`unable to resolve Intent`), это тоже PASS; для `1` и `999999` — FAIL.
- `provider` — `content query`, `content insert`, `content delete`; все должны быть отклонены.

Подсказка к шагу 1: merged manifest — это не ваш `AndroidManifest.xml`, а его слияние с
манифестами библиотек. Посмотрите его в Android Studio (вкладка *Merged Manifest*) или
выводом `check.sh manifest`: библиотеки добавляют свои компоненты, и среди них может быть
экспортированный. Для каждого такого компонента разберитесь, кто может его вызвать. Если он
закрыт разрешением уровня `signature`, это не дыра, и скрипт его пропустит с пометкой `NOTE`.
Если компонент приложению не нужен, его можно убрать из итогового манифеста через
`tools:node="remove"`; на защите будьте готовы объяснить, зачем.

## Клиент с другим ключом

По умолчанию оба модуля подписываются debug-ключом Android Studio
(`~/.android/debug.keystore`), поэтому у вас клиент видит заголовки. Преподаватель соберёт
тот же модуль своим ключом и должен увидеть `SecurityException`. Проверьте это сами:

```bash
keytool -genkeypair -keystore other.jks -storepass other123 -keypass other123 -alias other -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Other, O=Test, C=RU"
./gradlew :client:assembleDebug -Psigning.storeFile=/абсолютный/путь/other.jks -Psigning.storePassword=other123 -Psigning.keyAlias=other -Psigning.keyPassword=other123
adb uninstall edu.androidsec.notes.client
adb install client/build/outputs/apk/debug/client-debug.apk
```

Вместо `-P` можно положить те же четыре параметра в `client/signing.properties`
(файл в `.gitignore`). Удалять установленный клиент перед установкой обязательно: подпись
изменилась, а обновление поверх старой подписи система не разрешает. Чтобы вернуть
debug-подпись — собрать без параметров и снова `uninstall` + `install`.

## Флоу работы

- Создайте свой репозиторий из ветки `starter` (fork или `git clone` + `git push` в свой
  remote) и работайте в нём. **История ветки `starter` должна сохраниться**: не пересоздавайте
  репозиторий и не схлопывайте коммиты заготовки — по истории видно, что именно сделали вы.
- Ссылку на репозиторий загрузите в Moodle до дедлайна. В README своего репозитория добавьте
  раздел с командами adb и их выводом для пунктов 3–6.
- Не коммитьте `local.properties`, ключи (`*.jks`) и `client/signing.properties`.

---

# Отчёт по работе

Автор: Яхайя Мусса Абдурахман.

## Что сделано

| Пункт | Решение | Файлы |
|---|---|---|
| 1. Манифест | У каждого компонента явный `android:exported`. Экспортированы только `MainActivity` (лаунчер и deep link) и `TitlesProvider` (под signature-разрешением). Запрошено одно разрешение: `POST_NOTIFICATIONS`. Библиотечный `androidx.profileinstaller.ProfileInstallReceiver` (exported, закрыт `android.permission.DUMP`) удалён через `tools:node="remove"`: он нужен только для установки baseline-профилей по adb и для бенчмарков, приложению не нужен. | `notes/src/main/AndroidManifest.xml` |
| 2. Разрешения | Запрос `POST_NOTIFICATIONS` только по кнопке «Напомнить»; объяснение, если система его советует; после отказа приложение работает; после повторного отказа — диалог «Открыть настройки». Фото — через системный Photo Picker (`PickVisualMedia`), без разрешений на медиа. | `reminder/ReminderPermission.kt`, `photo/PhotoPicker.kt` |
| 3. Deep link | `notes://note/<id>`. Принимается только схема `notes`, хост `note`, один сегмент пути из цифр, id > 0. Иначе — сообщение «Некорректная ссылка», экран заметки не открывается. Несуществующий id — экран «Заметка не найдена» без редактора. | `deeplink/NoteDeepLink.kt`, `ui/note/NoteViewModel.kt`, `ui/note/NoteScreen.kt` |
| 4. PendingIntent | Оба `PendingIntent` с `FLAG_IMMUTABLE` и явным интентом (компонент указан классом). Ресивер «Готово»: `exported="false"`, без intent-filter, действие и extra проверяются. | `reminder/ReminderScheduler.kt`, `reminder/ReminderActionReceiver.kt` |
| 5. Экспорт файла | `FileProvider` (`exported="false"`, `grantUriPermissions="true"`), один каталог `cacheDir/exports/`; `ACTION_SEND` с `content://` и `FLAG_GRANT_READ_URI_PERMISSION`. | `share/ShareNote.kt`, `res/xml/file_paths.xml` |
| 6. Провайдер заголовков | `<permission>` `READ_NOTES` уровня `signature`; провайдер закрыт `android:permission` (чтение и запись). Только `/notes`, только `_id` и `title`; `insert`/`update`/`delete` — `UnsupportedOperationException`. | `provider/TitlesProvider.kt` |
| Бонус | Intent-filter `https` с `autoVerify="true"`; хост `abdulrhamaneyahaya77-pixel.github.io` (GitHub Pages), `assetlinks.json` размещён в `/.well-known/`, домен в состоянии `verified`. | манифест, `applink/` |

## Проверка закрытых точек входа (пункты 3–6)

Вывод ниже получен командой `bash scripts/proofs.sh` на устройстве Xiaomi (Android 16).

### Пункт 3. Deep link: параметр проверяется

На экране: `1` — открывается заметка; `999999` — экран «Заметка не найдена» без редактора; `abc` и пустой id — сообщение «Некорректная ссылка на заметку», экран заметки не открывается.

```console
$ adb shell am start -W -a android.intent.action.VIEW -d notes://note/1
Starting: Intent { act=android.intent.action.VIEW dat=notes://note/... }
Status: ok
LaunchState: COLD
Activity: edu.androidsec.notes/.MainActivity
TotalTime: 3476
WaitTime: 3486
Complete
```

Строк `FATAL EXCEPTION` в logcat: 0

```console
$ adb shell am start -W -a android.intent.action.VIEW -d notes://note/999999
Starting: Intent { act=android.intent.action.VIEW dat=notes://note/... }
Status: ok
LaunchState: COLD
Activity: edu.androidsec.notes/.MainActivity
TotalTime: 2046
WaitTime: 2062
Complete
```

Строк `FATAL EXCEPTION` в logcat: 0

```console
$ adb shell am start -W -a android.intent.action.VIEW -d notes://note/abc
Starting: Intent { act=android.intent.action.VIEW dat=notes://note/... }
Status: ok
LaunchState: COLD
Activity: edu.androidsec.notes/.MainActivity
TotalTime: 1852
WaitTime: 1860
Complete
```

Строк `FATAL EXCEPTION` в logcat: 0

```console
$ adb shell am start -W -a android.intent.action.VIEW -d notes://note/
Starting: Intent { act=android.intent.action.VIEW dat=notes://note/... }
Status: ok
LaunchState: COLD
Activity: edu.androidsec.notes/.MainActivity
TotalTime: 2087
WaitTime: 2117
Complete
```

Строк `FATAL EXCEPTION` в logcat: 0

### Пункт 4. Ресивер «Готово» закрыт

```console
$ adb shell am broadcast -n edu.androidsec.notes/.reminder.ReminderActionReceiver -a edu.androidsec.notes.action.DONE --el edu.androidsec.notes.extra.NOTE_ID 1
Broadcasting: Intent { act=edu.androidsec.notes.action.DONE flg=0x400000 cmp=edu.androidsec.notes/.reminder.ReminderActionReceiver (has extras) }
Broadcast completed: result=0
```

```console
$ adb shell am broadcast -a edu.androidsec.notes.action.DONE -p edu.androidsec.notes --el edu.androidsec.notes.extra.NOTE_ID 1
Broadcasting: Intent { act=edu.androidsec.notes.action.DONE flg=0x400000 pkg=edu.androidsec.notes (has extras) }
Broadcast completed: result=0
```

```console
$ adb logcat -d -s ReminderActionReceiver
```

Вывод пуст: ресивер не был вызван (строки `DONE received` нет).

### Пункт 5. FileProvider не экспортирован

```console
$ adb shell content read --uri content://edu.androidsec.notes.files/exports/1.txt
Error while accessing provider:edu.androidsec.notes.files
java.lang.SecurityException: Permission Denial: opening provider androidx.core.content.FileProvider from (null) (pid=28152, uid=2000) that is not exported from UID 10395
	at android.os.Parcel.createExceptionOrNull(Parcel.java:3361)
	at android.os.Parcel.createException(Parcel.java:3345)
	at android.os.Parcel.readException(Parcel.java:3328)
	at android.os.Parcel.readException(Parcel.java:3270)
	at android.app.IActivityManager$Stub$Proxy.getContentProviderExternal(IActivityManager.java:8795)
	at com.android.commands.content.Content$Command.execute(Content.java:516)
	at com.android.commands.content.Content.main(Content.java:735)
	at com.android.internal.os.RuntimeInit.nativeFinishInit(Native Method)
	at com.android.internal.os.RuntimeInit.main(RuntimeInit.java:394)
Caused by: android.os.RemoteException: Remote stack trace:
	at com.android.server.am.ContentProviderHelper.checkAssociationAndPermissionLocked(ContentProviderHelper.java:884)
	at com.android.server.am.ContentProviderHelper.getContentProviderImpl(ContentProviderHelper.java:336)
	at com.android.server.am.ContentProviderHelper.getContentProviderExternalUnchecked(ContentProviderHelper.java:178)
	at com.android.server.am.ContentProviderHelper.getContentProviderExternal(ContentProviderHelper.java:172)
	at com.android.server.am.ActivityManagerService.getContentProviderExternal(ActivityManagerService.java:8152)

```

### Пункт 6. Провайдер заголовков под signature-разрешением

```console
$ adb shell content query --uri content://edu.androidsec.notes.provider/notes
Error while accessing provider:edu.androidsec.notes.provider
java.lang.SecurityException: Permission Denial: opening provider edu.androidsec.notes.provider.TitlesProvider from (null) (pid=28171, uid=2000) requires edu.androidsec.notes.permission.READ_NOTES or edu.androidsec.notes.permission.READ_NOTES
	at android.os.Parcel.createExceptionOrNull(Parcel.java:3361)
	at android.os.Parcel.createException(Parcel.java:3345)
	at android.os.Parcel.readException(Parcel.java:3328)
	at android.os.Parcel.readException(Parcel.java:3270)
	at android.app.IActivityManager$Stub$Proxy.getContentProviderExternal(IActivityManager.java:8795)
	at com.android.commands.content.Content$Command.execute(Content.java:516)
	at com.android.commands.content.Content.main(Content.java:735)
	at com.android.internal.os.RuntimeInit.nativeFinishInit(Native Method)
	at com.android.internal.os.RuntimeInit.main(RuntimeInit.java:394)
Caused by: android.os.RemoteException: Remote stack trace:
	at com.android.server.am.ContentProviderHelper.checkAssociationAndPermissionLocked(ContentProviderHelper.java:884)
	at com.android.server.am.ContentProviderHelper.getContentProviderImpl(ContentProviderHelper.java:336)
	at com.android.server.am.ContentProviderHelper.getContentProviderExternalUnchecked(ContentProviderHelper.java:178)
	at com.android.server.am.ContentProviderHelper.getContentProviderExternal(ContentProviderHelper.java:172)
	at com.android.server.am.ActivityManagerService.getContentProviderExternal(ActivityManagerService.java:8152)

```

```console
$ adb shell content insert --uri content://edu.androidsec.notes.provider/notes --bind title:s:hacked
Error while accessing provider:edu.androidsec.notes.provider
java.lang.SecurityException: Permission Denial: opening provider edu.androidsec.notes.provider.TitlesProvider from (null) (pid=28187, uid=2000) requires edu.androidsec.notes.permission.READ_NOTES or edu.androidsec.notes.permission.READ_NOTES
	at android.os.Parcel.createExceptionOrNull(Parcel.java:3361)
	at android.os.Parcel.createException(Parcel.java:3345)
	at android.os.Parcel.readException(Parcel.java:3328)
	at android.os.Parcel.readException(Parcel.java:3270)
	at android.app.IActivityManager$Stub$Proxy.getContentProviderExternal(IActivityManager.java:8795)
	at com.android.commands.content.Content$Command.execute(Content.java:516)
	at com.android.commands.content.Content.main(Content.java:735)
	at com.android.internal.os.RuntimeInit.nativeFinishInit(Native Method)
	at com.android.internal.os.RuntimeInit.main(RuntimeInit.java:394)
Caused by: android.os.RemoteException: Remote stack trace:
	at com.android.server.am.ContentProviderHelper.checkAssociationAndPermissionLocked(ContentProviderHelper.java:884)
	at com.android.server.am.ContentProviderHelper.getContentProviderImpl(ContentProviderHelper.java:336)
	at com.android.server.am.ContentProviderHelper.getContentProviderExternalUnchecked(ContentProviderHelper.java:178)
	at com.android.server.am.ContentProviderHelper.getContentProviderExternal(ContentProviderHelper.java:172)
	at com.android.server.am.ActivityManagerService.getContentProviderExternal(ActivityManagerService.java:8152)

```

```console
$ adb shell content delete --uri content://edu.androidsec.notes.provider/notes
Error while accessing provider:edu.androidsec.notes.provider
java.lang.SecurityException: Permission Denial: opening provider edu.androidsec.notes.provider.TitlesProvider from (null) (pid=28206, uid=2000) requires edu.androidsec.notes.permission.READ_NOTES or edu.androidsec.notes.permission.READ_NOTES
	at android.os.Parcel.createExceptionOrNull(Parcel.java:3361)
	at android.os.Parcel.createException(Parcel.java:3345)
	at android.os.Parcel.readException(Parcel.java:3328)
	at android.os.Parcel.readException(Parcel.java:3270)
	at android.app.IActivityManager$Stub$Proxy.getContentProviderExternal(IActivityManager.java:8795)
	at com.android.commands.content.Content$Command.execute(Content.java:516)
	at com.android.commands.content.Content.main(Content.java:735)
	at com.android.internal.os.RuntimeInit.nativeFinishInit(Native Method)
	at com.android.internal.os.RuntimeInit.main(RuntimeInit.java:394)
Caused by: android.os.RemoteException: Remote stack trace:
	at com.android.server.am.ContentProviderHelper.checkAssociationAndPermissionLocked(ContentProviderHelper.java:884)
	at com.android.server.am.ContentProviderHelper.getContentProviderImpl(ContentProviderHelper.java:336)
	at com.android.server.am.ContentProviderHelper.getContentProviderExternalUnchecked(ContentProviderHelper.java:178)
	at com.android.server.am.ContentProviderHelper.getContentProviderExternal(ContentProviderHelper.java:172)
	at com.android.server.am.ActivityManagerService.getContentProviderExternal(ActivityManagerService.java:8152)

```

```console
$ adb shell dumpsys package permission edu.androidsec.notes.permission.READ_NOTES
Permissions:
  Permission [edu.androidsec.notes.permission.READ_NOTES] (6bbea45):
    sourcePackage=edu.androidsec.notes
    uid=10395 gids=[] type=0 prot=signature
    perm=PermissionInfo{5c1f59a edu.androidsec.notes.permission.READ_NOTES}
    flags=0x0
```

Уровень защиты разрешения — `prot=signature`.


## `bash scripts/check.sh all`

```
ИТОГО: PASS=18 FAIL=0
```

## Проверка клиента с другим ключом

Клиент, подписанный тем же ключом, что и «Заметки», видит заголовки:

![Тот же ключ](Docs/client-same-key.jpg)

Клиент, подписанный другим ключом (`other.jks`), получает `SecurityException`:

![Другой ключ](Docs/client-other-key.jpg)

## Бонус: проверенная App Link

`assetlinks.json` размещён на GitHub Pages:
https://abdulrhamaneyahaya77-pixel.github.io/.well-known/assetlinks.json

```console
$ adb shell pm get-app-links edu.androidsec.notes
  edu.androidsec.notes:
    ID: 9bd61b99-263d-4c0c-bada-fe2e9b811788
    Signatures: [8E:E5:71:6D:B4:BB:4E:36:4E:41:CA:CC:F5:2B:E5:9A:35:7A:47:00:D6:7E:D5:57:9C:7E:B4:CD:C0:32:74:5C]
    Domain verification state:
      abdulrhamaneyahaya77-pixel.github.io: verified

$ adb shell am start -a android.intent.action.VIEW -d "https://abdulrhamaneyahaya77-pixel.github.io/note/1"
Starting: Intent { act=android.intent.action.VIEW dat=https://abdulrhamaneyahaya77-pixel.github.io/... }
Warning: Activity not started, intent has been delivered to currently running top-most instance.
```

---

# Лабораторная работа #3. Ввод, SQL, удаление с отменой, секретные заметки

Ветка `lr3`, ответвлена от решения ЛР2.

| Пункт | Решение | Файлы |
|---|---|---|
| 1. Поля ввода | Поля — `TextFieldState`; `RejectingInputTransformation` пропускает правку только если весь текст после неё проходит белый список, иначе откатывает её целиком (`revertAllChanges`) и показывает причину под полем. Заголовок ≤ 100, одна строка; текст ≤ 5000; теги — до 5 через пробел, каждый 1–20 символов из `a-z`, `0-9`, `-`. | `ui/input/RejectingInputTransformation.kt`, `ui/note/NoteScreen.kt`, `ui/note/NoteViewModel.kt` |
| 2. Проверка в репозитории | Правила вынесены в `NoteRules`; `RoomNotesRepository.save()` проверяет их ещё раз и бросает `InvalidNoteException` — недопустимая заметка не попадает в базу. Тесты: допустимые значения, длина, символы, плохой тег, лишние теги. | `domain/NoteRules.kt`, `data/NotesRepository.kt`, `test/.../NoteRulesTest.kt`, `test/.../RoomNotesRepositoryTest.kt` |
| 3. Миграция | Версия 1 → 2: `ALTER TABLE … ADD COLUMN` для `tags`, `is_secret`, `deleted_at`. `fallbackToDestructiveMigration` не используется; тест создаёт базу версии 1 и проверяет, что заметка сохранилась. | `data/db/Migrations.kt`, `data/db/NotesDatabase.kt`, `androidTest/.../MigrationTest.kt` |
| 4. Поиск и сортировка | Экран поиска (значок лупы в списке). Строка запроса экранируется (`%`, `_`, `\`) и передаётся параметром в `LIKE :pattern ESCAPE '\'`. Две сортировки — два готовых `@Query`, без `@RawQuery` и без подстановки имён колонок. | `data/Search.kt`, `data/db/NoteDao.kt`, `ui/search/`, `androidTest/.../NoteSearchDaoTest.kt` |
| 5. Удаление с отменой | «Удалить» ставит `deleted_at`, заметка исчезает из списка; снэкбар «Заметка удалена» / «Отменить»; через 5 с строка удаляется окончательно. «Отменить» снимает пометку. Если процесс убит раньше, при запуске пометки, поставленные до старта процесса, снимаются — заметка не теряется. | `data/PendingDeletions.kt`, `ui/list/`, `NotesApp.kt` |
| 6. Секретные заметки | Переключатель «Секретная заметка». Для неё: `FLAG_SECURE` (+ `setRecentsScreenshotEnabled(false)` на API 33+) только пока открыт её экран; в списке и поиске — заголовок и замок без текста и тегов; «Копировать текст» ставит `ClipDescription.EXTRA_IS_SENSITIVE`; напоминание без заголовка и скрыто на экране блокировки; провайдер заголовков из ЛР2 секретные заметки не отдаёт. | `ui/note/SecureNote.kt`, `ui/common/NoteRow.kt`, `reminder/ReminderScheduler.kt`, `data/db/NoteDao.kt` |

## Тесты

```bash
./gradlew :notes:testDebugUnitTest            # NoteRules, LikePattern, репозиторий
./gradlew :notes:connectedDebugAndroidTest    # Room: поиск, сортировки, миграция 1 → 2
```

- `testDebugUnitTest` : BUILD SUCCESSFUL, 19 тестов, 0 ошибок
- `connectedDebugAndroidTest` (Xiaomi, Android 16) : BUILD SUCCESSFUL, 9 тестов, 0 ошибок

![Unit-тесты](Docs/lr3-unit-tests.png)
![Room-тесты](Docs/lr3-room-tests.png)

---

# Лабораторная работа #4. Шифрование

Ветка `lr4`, ответвлена от `lr3`.

| Пункт | Решение | Файлы |
|---|---|---|
| 1. Шифрование полей | `AES/GCM/NoPadding`, ключ AES-256 в `AndroidKeyStore` (`setRandomizedEncryptionRequired(true)`). На каждую операцию — новый `Cipher` без заданного IV: IV генерирует Keystore. Для заголовка, текста и тегов секретной заметки хранятся шифртекст и IV каждого поля (`*_ct`, `*_iv`). AAD = имя поля: шифртекст заголовка нельзя подставить вместо текста. | `crypto/TextCipher.kt`, `data/db/NoteEntity.kt`, `data/db/NoteCodec.kt` |
| 2. Миграция | Версия 2 → 3: шесть колонок `BLOB`, затем в той же транзакции миграции каждая секретная заметка шифруется, а `title`, `body`, `tags` очищаются. id, даты, `is_secret`, `deleted_at` сохраняются; строки обычных заметок не меняются. Тест: одна обычная и одна секретная заметка. | `data/db/Migrations.kt`, `androidTest/.../MigrationTest.kt` |
| 3. Чтение и сохранение | `RoomNotesRepository` шифрует при создании, изменении и при отметке заметки секретной (и расшифровывает обратно, если отметку снять). В списке — заголовок и замок. Секретные заметки исключены из поиска (`AND is_secret = 0`). | `data/NotesRepository.kt`, `data/db/NoteDao.kt` |
| 4. Функции ЛР2–ЛР3 | Без изменений; тесты ЛР3 проходят. | — |
| 5. Шаблон в DataStore | Экран «Настройки» (шестерёнка в списке): шаблон текста новой секретной заметки. В Preferences DataStore лежат только шифртекст и IV (Base64), отдельный ключ Keystore. Шаблон подставляется, когда новую пустую заметку отмечают секретной. | `settings/SecretTemplateStore.kt`, `ui/settings/SettingsScreen.kt` |
| 6. Резервное копирование | `notes.db` (+ `-wal`, `-shm`, `-journal`) и `datastore/secret_template.preferences_pb` исключены из облачной копии и из переноса на новое устройство. Ключ Keystore в копию не попадает, поэтому восстановленные шифртексты были бы бесполезны. | `res/xml/data_extraction_rules.xml`, `res/xml/backup_rules.xml`, манифест |

## Демонстрация миграции

1. Собрать и установить ветку `lr3`, создать секретную заметку.
2. Без удаления приложения собрать и установить `lr4`.
3. Android Studio → **App Inspection → Database Inspector** → `notes.db` → `notes`: у секретной заметки `title`, `body`, `tags` пустые, заполнены `*_ct` и `*_iv`; у обычных — как раньше. В приложении секретная заметка открывается с прежним текстом.

## Тесты ЛР4

```bash
./gradlew :notes:testDebugUnitTest            # + AesGcmTextCipherTest, шифрование в репозитории
./gradlew :notes:connectedDebugAndroidTest    # + миграция 2 → 3 с настоящим ключом Keystore
```

<!-- LR4-TESTS: вставьте сюда итог обеих команд и снимок Database Inspector -->
