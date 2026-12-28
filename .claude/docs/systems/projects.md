# System — Projects (`projects/` + `projects/domain/` + `ui/projects/`)

**Last verified:** 2026-12-28 (DB v21, tareas solo con Pomodoro) · Code wins on conflict — if you find drift, fix this doc and bump the date.

The Projects bottom-nav tab, rebuilt in rediseno-proyectos (phases 1 and 2; spec and board:
`.claude/plans/rediseno-proyectos.md`, prototype `docs/proyectos/prototipo-v5.html`). A `Project` groups
`CalendarEntry` (type task) rows through `projectId`; since v16 each task also lives in a **section**
(`project_section`), can have **subtasks** (`task_subtask`), a **priority**, a **tag** (`tag`, kind 0), and a
focus goal; projects can belong to an **area** (`tag`, kind 1). Everything is **one screen**: project selector,
R2 summary, section cards, task rows, agenda sheet. Completing/archiving a project is a status change, never a
delete. Phase 3 (shared projects with friends) is deferred and nothing of it exists (no members, no Firestore).

## Surface (manifest + entry points)
| Kind | Entry |
|---|---|
| Fragment | `ProjectsFragment` — bottom-nav destination `navigation_projects`, optional int arg `projectId` (0 = none), consumed once |
| Fragment | `TaskEditorFragment` (`navigation_task_editor`, args `projectId`, `entryId` 0 = new, optional serializable `draft`) — full-screen D1 create/edit; secondary, no bottom nav |
| Fragment | `ProjectFormFragment` (`navigation_project_form`, arg `projectId`, 0 = new) — full-screen project create/edit |
| Dialog | `QuickAddDialog` (short box above the keyboard), `TagEditorDialog` (tag or area), `AgendaSheet` (`BottomSheetDialogFragment`, tag `project_agenda_sheet`) |
| Nav contract | `action_global_project_detail` is global and now points at `navigation_projects` (`launchSingleTop`, `popUpTo navigation_projects`) with the `projectId` argument. Progress rows, Calendar deadline markers and the deadline notification still call it; none was edited. `navigation_project_detail` and the old detail screen no longer exist |
| Receiver | `.notifications.project.ProjectDeadlineReceiver` (deadlines) and `.notifications.task.TaskStartReceiver` (task start, see `notifications.md`) |

## Screen anatomy (`ui/projects/`)
- **Selector** (`projectsSelector`): `ProjectBubbleView` per active project (accent colour, icon, progress ring, name in up to two lines) plus a dashed "new" bubble. The badge counts **one thing at a time**: the late tasks in `bb_danger` if there are any, otherwise the ones due today in sage (`TodayBadge.shownCount`); its content description says which. Order `createdAtMillis ASC`.
- **R2 summary** (`projectsSummary`): lit card (`bg_card_lit` + tinted `bg_glow_project`) with the project's name, "n of m done", "n late" (red), "n due today" (sage), days to the deadline (`DueDays`) and the minutes focused this week. Under a line, **Next task** (`NextTaskRule`): tapping it opens the task, and it has a big `FocusTimerButton` only if the task has a Pomodoro goal. That block is hidden when a single task is pending or shown (`ProjectsScreenModel.showsNext`), because it would repeat the only row, unless that row's section is collapsed.
- **Sections**: collapsible cards (`projectsSectionCard`). Header = name, `done/total`, chevron and ⋮ (`projectsSectionMenu`: rename, delete; delete is not offered for the only section; long press opens the same menu). After the pending rows come **"+ Add task"** (`projectsSectionAdd`) and the folded **"Done · n"** group (`projectsSectionDone*`, open state per section in `ProjectsPrefs`). "Add section" (`projectsAddSection`) is a quiet text button at the end of the list and an entry of the ⋮ menu.
- **Task row**: `TaskCheckView` (priority = border colour), title (2 lines), then a `WrapRowLayout` with day · time ("Late · Yesterday" in red, the month when it is not this one, `PickerLabels.nearDayLabel`), duration, priority flag and name (medium and high), tag icon and name, and the repeat / reminder / lock / note icons; subtasks `n/m` with a chevron, and `FocusTimerButton` **only when the task has a Pomodoro goal** (`Row.offersFocus`).
- **Sort** (`projectsSortButton`, first line of the list, hidden with a single task): menu with UPCOMING / PRIORITY / RECENT and the current one marked.
- **Toolbar menu** (`projectsMenuButton`): edit project, add section, filter by area, complete, archive. The **area filter** is deliberately easy to remove (D-P14): one menu entry plus `ProjectsViewModel.setAreaFilter` and the pure filter in `ProjectsScreenModel`.
- **New task** (`projectsFab`, extended): shrinks to "+" going down the list and while any message is up (every snackbar goes through `ProjectsFragment.show`); hidden in a project without tasks, whose empty state has its own button (creating a project shows no message, because it would cover that button on a small screen).
- **Agenda** (`AgendaSheet`): pending dated tasks grouped by day (Yesterday / Today / Tomorrow / dates), the deadline row, then undated; built by pure `AgendaGrouping.build(...)`.

## Files
| Class | Path | Role |
|---|---|---|
| `Project` | `projects/Project.java` | `@Entity("project")`: `id`, `name`, `notes`, `status` (0 ACTIVE / 1 COMPLETED / 2 ARCHIVED), `softDeadlineMillis` (0 = none), `colorIndex`, `createdAtMillis`, `completedAtMillis`, `iconKey` (default `box`), `areaId` (0 = none) |
| `ProjectSection`, `TaskSubtask`, `Tag` | `projects/` | v16 entities (see `data-model.md`). `Tag.KIND_TAG = 0`, `KIND_AREA = 1` |
| `ProjectDAO`, `ProjectSectionDAO`, `TaskSubtaskDAO`, `TagDAO` | `projects/` | `ProjectDAO.observeActiveWithBadge` joins `calendarEntry` (keeps Room invalidation) and counts today / late; `observeAllWithCounts` still feeds Progress |
| `ProjectsRepository` | `projects/` | `@Singleton`: `observeActiveProjects(areaId)`, `createProject(...)` (project + "Tasks" section in one transaction), `updateProject`, `archive` / `unarchive` / `complete` / `reopen`, `deleteProject`, `loadProject`, `countProjects`, `loadDeadline`; writes on `@DbWriteExecutor`, results on the main thread via `Callback<T>` |
| `ProjectTasksRepository` | `projects/` | `observeBoard(projectId)` -> `ProjectBoard`; `saveDraft(TaskDraft, cb)` (series from a draft with Repeat), `setDone`, `toggleSubtask`, `deleteTask`, `setCompletionNote`, `moveTask`, section CRUD, `loadAgenda`, `ensurePomodoro` (d9), `repetitionOf`, `seriesRepeat` |
| `TagRepository` | `projects/` | `observe(kind)`, `create`, `update`, `delete` (clears `tagId` / `areaId` in the same transaction) |
| `ProjectLifecycle` | `projects/` | `@Singleton`: `onProjectClosed` (cancels task alarms, retires future unfinished occurrences of its series) and `onProjectReopened` (restores them, re-arms, advances watermarks) — called by `ProjectsRepository.archive/complete/unarchive/reopen` |
| `TaskAlarms` / `TaskStartAlarm` | `projects/` | `onTaskSaved`, `onTaskClosed`, `onProjectClosed`, `onProjectReopened`; `TaskStartAlarm` is implemented by `TaskStartScheduler` (Hilt `ProjectsModule`) |
| `projects/domain/*` | pure Java (`java.*` only) | `TaskSnapshot`, `TaskOrdering`, `NextTaskRule`, `TodayBadge`, `ProjectProgress`, `DueDays`, `DateChoices`, `TaskDraft` (+ `Repeat`, `Reminder`, `Subtask`), `SectionRef`, `TagRef`. All tested on the JVM |
| `ProjectsScreenModel` / `ProjectsViewModel` / `ProjectsPrefs` | `ui/projects/` | The VM publishes one `LiveData<ProjectsScreenModel>` built on `@IoExecutor` with `postValue`; the model is pure (area filter, badge, summary, ordering, collapse, Done groups, pending deletes, tasks just completed). Prefs = `projects_screen` SharedPreferences |
| `ProjectsNavigator` | `ui/projects/` | One method per destination: `openQuickAdd`, `openTaskEditor`, `openTaskEditorWithDraft`, `openProjectForm`, `openTagEditor`, `openAgenda`, `startFocus(TaskSnapshot)`. Sub-screens never touch `ProjectsFragment` navigation |
| `ProjectsResults` | `ui/projects/` | Fragment-result keys on the NavHost child FragmentManager: `TASK_SAVED`, `TASK_DELETE_REQUESTED`, `PROJECT_SAVED`, `PROJECT_ARCHIVE_REQUESTED`, `PROJECT_DELETE_REQUESTED`, `TAG_SAVED`. `ProjectsFragment` is the single listener per key |
| `QuickAddDialog` / `QuickAddViewModel` | `ui/projects/quickadd/` | Quick-add box (see below) |
| `TaskEditorFragment` / `TaskEditorViewModel` / `TaskEditorTiles` / `TaskEditorDrafts` / `WhenPickerView` | `ui/projects/editor/` | D1 editor (see below) |
| `ProjectFormFragment` / `ProjectFormViewModel` / `ProjectFormModel` / `FormPickers`, `TagEditorDialog` | `ui/projects/form/`, `ui/projects/tags/` | Project create/edit (icon, colour, deadline, area, archive, delete) and tag/area editor |
| Pickers | `ui/projects/picker/` | `PickerHost`, `PickerView` base (options in `OptionGridLayout` grids, `commitPending`), `DatePickerView`, `DurationPickerView`, `PriorityPickerView`, `TagPickerView`, `SubtasksPickerView`, `ReminderRepeatPickerView`, `SectionPickerView`, `RepeatAvailability` (now `DEFAULT = true`), `PickerLabels` |
| `FocusLink` | `ui/projects/FocusLink.java` | Pure: `decide(task, sessionRunning)` -> OPEN_ONLY / START / ENABLE_POMODORO_THEN_START; builds the `TaskFocusRequest` |
| Deadline pipeline | `notifications/project/*`, `ProjectDeadlineState`, `ProjectDeadlineItemMapper`, `ProjectMinutes` | Unchanged since Phase 5 (below) |
| Widgets | `ui/common/widget/` | `TaskCheckView`, `FocusTimerButton`, `ProjectBubbleView`, `ProjectAccents`, `WrapRowLayout`, `OptionGridLayout` (see `style_guide.md`) |

Removed: `ProjectDetailFragment`, `ProjectDetailViewModel`, `CreateProjectDialog`, `ProjectItemAdapter`, `ProjectListAdapter`, `ProjectListItem`, `ProjectFormat`.

## Quick add and full editor (D1) share `TaskDraft`
- Both edit one `TaskDraft` through its setters (rules: choosing a time puts Today if no day; removing the day clears time, reminder and repeat; `setTime(null)` also clears the reminder).
- **Quick add** (`QuickAddDialog`): box glued above the keyboard (IME inset) with the title, the day (Today / Tomorrow / Other day; tapping the chosen one clears it), the section only when there are several, one toggle "Pomodoro only · 25 min" (the length set in the timer; it sets duration, pomodoro and `pomodoroOnly` at once), "More options" and "Add task". "More options" passes the whole draft to `openTaskEditorWithDraft`. A tap outside closes the box, but with something written and the keyboard up it closes only the keyboard, like Back, so that a stray tap does not lose the text. It has no pickers on purpose: everything else is one tap away in the editor. Home's `QuickAddTaskSheet` is a different sheet.
- **D1** (`TaskEditorFragment`, `InsetsHelper.LiftsWithIme`): tile grid (When, Duration big; Priority, Tag one line; Section wide, hidden with a single section; Subtasks wide); a tile opens its picker right under its row, one at a time, through `PickerHost`. The time, reminder and repeat options appear once the task has a date. **Text typed in a picker (minutes, a subtask) is committed when the picker closes, on Save and before the discard question** (`PickerView.commitPending`), not only with the keyboard's Done. Editing adds "Mark as done" (+ completion note) and focused minutes. A tag created with New from the picker is put on the task (`TaskEditorTiles.createdTag`). Discard prompt only with changes (`TaskEditorTiles.signature`). Delete posts `TASK_DELETE_REQUESTED` and the screen does the deferred delete.
- The app is locked to portrait, but a theme, font or language change recreates the screen: the draft survives, with what was being typed in a picker (`onDestroyView` commits it), and the date and time dialogs ("Other") close.

## Undoable deletes, archive and complete (D-P17)
- Deleting a task or a project hides it in the model first (`ProjectsViewModel.hideTask/hideProject`) and shows a snackbar with Undo; the real delete (`commitTaskDelete`, `commitProjectDelete`) runs when the snackbar leaves without Undo, and `flushPendingDeletes` on `onDestroyView`. Deleting a section has no Undo: it asks first and its tasks move to the first section, so nothing is lost.
- Archive and complete are status changes with Undo (`unarchive` / `reopen`). Both go through `ProjectLifecycle`: alarms off, series cut. Completing a project is in the ⋮ menu (user decision d6).
- **A completed task stays struck through in its place while the "Completed" snackbar is up** (`ProjectsViewModel.settling`; Undo and an optional completion note, `setCompletionNote`), and moves to the section's Done group when it goes (`settleCompleted`). Completing another one meanwhile keeps both in place. Checking the last pending subtask completes the task with the same message, and its Undo unchecks that subtask too; unchecking a subtask by hand reopens the task and dismisses the message. A task completed by reaching its focus goal also stays in place until the message goes (`keepInPlace`). The snackbar is `LENGTH_INDEFINITE` with a 7 s timer that pauses while a note is typed.

## Tasks that only a pomodoro completes (`pomodoroOnly`, DB v21)
- `CalendarEntry.pomodoroOnly` needs a goal: the builder drops it when `targetMinutes` is 0, and `TaskDraft.setPomodoroOnly(true)` turns pomodoro on (turning pomodoro or the duration off turns it off). It is a task field like priority: `copyTaskFieldsFrom` carries it to the occurrences of a series.
- **One rule, `PomodoroLock.isLocked`** (`calendarEntries/`, pure): locked while the attributed minutes are below the goal and the task is not done. With the goal reached the check works again, and unchecking is always allowed, so there is no dead end.
- **Every path that marks a task done asks the rule on the row it just read**: `ProjectTasksRepository.setDone` / `toggleSubtask` (the last subtask does not complete it) / `saveDraft`, `HomeViewModel.setTaskDone` and `ReminderActionReceiver.markDone`. A new path owes the same call. `FocusAttributionRepository.maybeAutoComplete` is the way it gets done.
- **Look**: the amber stopwatch replaces the check (`TaskCheckView.setPomodoroLocked`, `taskPomodoroLock` on Home) and the line under the title says "Pomodoro only"; tapping it changes nothing and says how many minutes are missing, with "Start". The row's focus button is then a play, not a second stopwatch. The editor's "Mark as done" and the Calendar sheet's check give way to the same sentence, and the reminder has no "Done" button.
- Created from the quick add toggle or the third switch of the duration picker (`pickerPomodoroOnlySwitch`). Home's quick add and the Calendar form do not offer it; the Calendar form keeps it while the task has a duration.

## Focus link (phase 1, D-P10 to D-P12)
- The row / summary stopwatch calls `ProjectsNavigator.startFocus`; it is only shown for tasks with a Pomodoro goal (a duration alone is not enough: the tap would switch Pomodoro on without saying so). `ensurePomodoro` (duration, else 25 min) stays for a goal that disappears between drawing and tapping and for the start notification (`notifications/task/TaskStartLauncher`). If the task's own session is running it only opens Focus; if the session belongs to another task (or to none), `FocusSwitchDialog` asks whether to finish it and start this one.
- `FocusSessionViewModel.startTaskFocus(TaskFocusRequest)` builds a **`TaskCyclePlan`** (D-P11): what is left of the goal in blocks of the configured work time, last block shortened, rests between them (example in `pomodoro-timer.md`). Cycles that already ran count (attributed minutes).
- **Block auto-armed (D-P12)**: a task with `blockOnFocus` arms the existing block mode when the accessibility service is on; if not, the session starts unarmed and Focus shows the existing explanation once (d3). The armed state returns to what it was when the task session ends.
- **Ending early keeps minutes (d4)**: "Terminar antes" on a task session stores a normal `focus_event` with the task and whole minutes only.
- Focus shows the project chip (`focusProjectChip*`, `focusTaskTitle`); hitting the goal auto-completes the task and `ProjectsFragment` shows "Time reached" (single consumer).

## Phase-2 parts
- **Task-start notification** (`notifications/task/`): see `notifications.md`. Reminders map: 15 min before = offset index 2, 1 h before = index 4; "At time" stores no flag (d1) and is covered by the start notification.
- **Repeat inside a project**: a draft with Repeat creates a template (`isTemplate = 1`) filled by `RecurrenceMaterializer`; the written task is the first occurrence. Editing an occurrence affects only it; changing the Repeat value rewrites the series anchored there and removes later untouched occurrences; removing it ends the series (d5). Series stop while the project is not ACTIVE; occurrences copy `projectId`, section, priority, tag, block, goal and reminders.
- **Calendar**: tasks of ARCHIVED projects are filtered out in SQL (`NOT_IN_ARCHIVED_PROJECT` in `CalendarEntryDAO`; table in `calendar.md`). Tapping a task in the Calendar opens the Calendar's own screen (d7).

## Contracts
- Reads/Writes: `Project`, `ProjectSection`, `TaskSubtask`, `Tag` (owner: this doc; schema in `data-model.md`) · `CalendarEntry` (owner `data-model.md`, shared with `calendar.md`) · Reads `FocusEvent` (`FocusEventDAO.getMinutesByProject`, `sumAttributedMinutes`; owner `pomodoro-timer.md`) · Shared with `calendar.md` (deadline markers, archived filter), `progress-screen.md` (chart page, project band, `ProjectAccents`), `notifications.md` (channels, id partitions)

## Invariants & gotchas
- **Completing a project never deletes rows**; only the explicit delete cascade does (tasks, sections, subtasks of the project).
- **`softDeadlineMillis` is absolute**; 0 = none. Deadlines are painted on the Calendar (no mirror rows) and only edited from the project form.
- **Only ACTIVE projects get alarms and Calendar markers** (deadline and task-start). Every write to status / deadline must cancel or reschedule: `ProjectsRepository` does it through `ProjectDeadlineScheduler` and `ProjectLifecycle`; a new mutation path owes the same call.
- **A stale alarm is caught at delivery.** `ProjectDeadlineReceiver` and `TaskStartReceiver` re-read the row and drop the notification when it no longer applies. For deadlines the window is an interval and `OFFSET_MILLIS` must stay sorted descending.
- **Templates and dismissed rows are excluded** from counts, rows, progress (`isTemplate = 0 AND isDismissed = 0`); a repeating series shows one row per generated occurrence.
- **0 tasks => empty state, never a divide by zero** (`ProjectProgress.percent`, `ProjectsScreenModel.noTasks()`).
- **Today's badge is fixed at call time** (`observeActiveProjects` takes today's start); after midnight call again.
- **Project colour**: `colorIndex` cycles over `bb_project_1..4`; `bb_project_2` is lilac (`lilac_300`, D-P13) so it is never confused with Focus amber. Progress's donut uses the same tokens.
- Project tasks ride Home's today list and nudges (see `pomodoro-timer.md`, «Home: la tarea en marcha»).
- **Task editing from the Calendar**: `AddEventActivity` edits an existing row (`EXTRA_ENTRY_ID`) through the pure `EntryEdits.rewrite`, which keeps everything the form does not show (project, series, the task fields via `EventBuilder.copyTaskFieldsFrom`) and carries `deadlineMillis` by hand.

## Decisions the user took (rediseno-proyectos)
d1 "At time" fires the start notification for any task with it · d2 two new channels, the blocking one with a long vibration · d3 block unarmed + existing explanation once without accessibility · d4 early end = normal focus record with the task, whole minutes · d5 editing an occurrence = that occurrence, Repeat edits the series · d6 complete project from the ⋮ menu (also stops repeats) · d7 tapping a Calendar task opens the Calendar screen · d8 seed tags / areas / section in the phone's language · d9 stopwatch on a task without goal = pomodoro with its duration (since 2026-12-28 a task without a Pomodoro goal has no stopwatch). Earlier: D-P01..D-P17 in the spec; what the 2026-12-28 polish changed is in its §1.1.

## Deadline pipeline (Phase 5, unchanged)
`ProjectDeadlineScheduler` (`@Singleton`, `AlarmReminderCore`, offsets `{3d, 1d}`, `requestCodeFor` = `500_000 + projectId * 10 + offsetIndex`, notification id `70_000 + ...`, `cancelFor(int)` takes the id), `ProjectDeadlineReceiver` (`goAsync()` + re-read + `shouldNotify()`), `ProjectDeadlineItemMapper` (`Type.DEADLINE`, `id = -project.id`), `ProjectDeadlineState` (NONE / APPROACHING / PASSED), channel `bb_project_deadlines`. `BootReceiver` re-arms ACTIVE deadlines.

## Verification
Emulator only: `.claude/skills/adb-ui-test/steps/rp-*.steps` (see `bbetter-selectors.md`), whole walk in three parts: `rp-tour`, `rp-tour-focus`, `rp-tour-lifecycle`.

## History

| Date | Change | Ref |
|---|---|---|
| 2026-07-12 | Projects MVP (`Project`, DB v11→v12, list + detail) | — |
| 2026-07-17 | Focus attribution: `targetMinutes`, focus-this | — |
| 2026-08-29 | Repository layer, `observeAllWithCounts` | — |
| 2026-09-01 | Phase 5: deadline alarms, Calendar markers, Progress band, `action_global_project_detail` | — |
| 2026-11-11 | mejora-visual redesign (cards, detail, `CelebrationSheet`) — replaced below | — |
| 2026-11-25 | rediseno-proyectos phases 1 and 2: one screen, sections / subtasks / tags / areas, A2 + D1, project form, agenda, DB v16, Focus cycles, task-start notification, repeat in projects, archived filter | `.claude/plans/rediseno-proyectos.md` |
| 2026-12-28 | Polish after the user tried it: short quick add, "Add task" in words, Done groups instead of Hide done, completed task stays until the message goes, badge with one meaning, stopwatch only with a Pomodoro goal, option grids, themed snackbars and popup menus | `.claude/plans/rediseno-proyectos.md` §1.1 |
| 2026-12-28 | Tasks that only a pomodoro completes (`pomodoroOnly`, DB v21); starting a task mid-session asks first | this doc |
