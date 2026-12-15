# Automation

Two optional ways to connect Taskfern to other software on your own devices. Both are off until you turn them on, work
without any network access by Taskfern, and need no account.

- [Add tasks from other apps](#add-tasks-from-other-apps) — a broadcast that Home Assistant, Tasker, MacroDroid or your
  own app can send.
- [Automatic backups to a folder](#automatic-backups-to-a-folder) — the normal JSON backup, saved on a schedule, for a
  sync app to pick up.

## Add tasks from other apps

Turn on *Settings → Automation → Add tasks from other apps* and copy **your code**. Then let the other app, on the
same phone, send this broadcast:

| Part | Value |
| --- | --- |
| Package | `com.riyadmondol2006.taskfern` (required; Android does not deliver it otherwise) |
| Action | `com.riyadmondol2006.taskfern.action.ADD_TASK` |
| Extra `text` | the task, written as you would type it into Quick Add |
| Extra `code` | your code |

`buy cheese tomorrow 6pm #groceries !!` becomes the task “buy cheese”, due tomorrow at 18:00, tagged *groceries*, with
medium priority — exactly what Quick Add would make of it, including repeats (“every monday”), plans (“this month”),
your week start, your *New day starts at* time and your automatic-reminder setting. The task goes to the Inbox. One
broadcast adds one task; line breaks become spaces and text beyond 500 characters is cut.

### Home Assistant

With the [companion app](https://companion.home-assistant.io/docs/notifications/notification-commands/) on the phone:

```yaml
action: notify.mobile_app_your_phone
data:
  message: "command_broadcast_intent"
  data:
    intent_package_name: "com.riyadmondol2006.taskfern"
    intent_action: "com.riyadmondol2006.taskfern.action.ADD_TASK"
    intent_extras: "text:{{ 'buy cheese tomorrow 6pm' | urlencode }}:String.urlencoded,code:YOUR_CODE"
```

Keep the `urlencode` filter and the `String.urlencoded` type: without them, a comma or a colon (as in `18:00`) in the
text would split it. Put the code in `secrets.yaml` rather than in a shared automation.

### Tasker and MacroDroid

*Send Intent* with the action and package above, the extras `text:Buy cheese tomorrow 6pm` and `code:YOUR_CODE`, and
the target **Broadcast Receiver**.

### From a computer, for testing

```bash
adb shell "am broadcast -a com.riyadmondol2006.taskfern.action.ADD_TASK -p com.riyadmondol2006.taskfern \
  --es text 'buy cheese tomorrow 6pm' --es code YOUR_CODE"
```

An ordered broadcast (what `adb` sends) gets an answer:

| Result | Data | Meaning |
| --- | --- | --- |
| `-1` | `added` | the task was added |
| `1` | `wrong code`, `no text` | rejected; nothing was added |
| `0` | — | nobody received it: automation is off, the package name is wrong, or Taskfern was force-stopped |

After a force-stop Android delivers nothing to an app until you open it once.

### What it can and cannot do

- It can only **add** tasks. It cannot read, change, complete or delete anything.
- While the setting is off, the receiver itself is disabled, so no app can even wake Taskfern with it.
- The code is 20 random characters made by Taskfern. Any app that has it can add tasks, so share it only with apps you
  trust. *New code* makes the old one useless at once. The code is never part of a backup.

The action, extra names and result codes are a public interface: they will not change without notice in the
[changelog](../CHANGELOG.md), and new optional extras may be added.

## Automatic backups to a folder

*Settings → Backup & restore → Automatic backup → Choose folder*. Taskfern saves a first backup right away and then
every day or every week, shortly after your day starts. It runs inside the nightly job the app already has, so it costs
no extra wake-up; Android may run it a little later when the phone is busy or in battery saver.

| Keep | Files |
| --- | --- |
| One file | `taskfern-auto.json`, replaced each time — easiest for a script that always reads the same path |
| Last 7 / Last 30 | `taskfern-auto-YYYY-MM-DD.json`, one per day; older ones are deleted |

Taskfern only ever deletes files with that exact dated name. Manual exports (`taskfern-backup-…json`), conflict copies
from a sync app and anything else in the folder are left alone. Use a separate folder for each phone.

Every file is read back after it is written. If a backup fails (the folder was moved, the storage is full), the settings
screen says so and Taskfern tries again the next night.

Taskfern uploads nothing. To get the files onto a computer, point a sync app such as Syncthing at the folder. The file
contains your tasks in plain text, so treat the folder as private.

### Reading the file elsewhere

The backup is stable, versioned JSON:

- `format` is always `"taskfern-backup"` and `version` is a whole number, currently `1`. Check both first, and refuse a
  `version` newer than the one you know.
- Within a version, fields may be **added**. Ignore the ones you do not know, and treat a missing field as its default.
- `version` goes up only when an existing reader would misunderstand the file. The [changelog](../CHANGELOG.md) will say
  so.
- Dates are `YYYY-MM-DD`, times `HH:mm`, moments are milliseconds since 1970 (UTC).
- `id` values tie tasks, subtasks and reminders together **inside one file**. They can change after a *Merge* restore,
  so do not use them as permanent keys.

The fields are documented in
[BackupModel.kt](../app/src/main/java/com/riyadmondol2006/taskfern/backup/BackupModel.kt).
