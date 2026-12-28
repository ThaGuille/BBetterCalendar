# The BBetter AI Harness — what it is and how to use it

**Last updated:** 2026-12-28 (reviewed against [Rethinking Claude Code best practices](https://claude.dev/blog/rethinking-claude-code-best-practices))

This is the single reference for the Claude Code "harness" built into this repo: the skills,
subagents, hooks, and code-intelligence index — plus the reusable plugin that
ports all of it to your next app. If you only read one section, read
[Daily usage](#daily-usage--what-to-type) and the [Cheat sheet](#cheat-sheet).

The design rationale lives in [`.claude/plans/ai-harness-roadmap.md`](../plans/ai-harness-roadmap.md);
this doc is the operating manual.

---

## 1. The idea in one picture

The harness is organised as **6 layers**. Every tool slots into exactly one. Claude (paid) is
the only non-free piece; everything else is free and local.

```
DISTRIBUTION   claude-harness plugin + marketplace   -> reuse across N apps
WORKFLOW       direct prompts + planner / /save-plan for bigger changes
CAPABILITIES   skills + 5 subagents + (a few MCP servers)
KNOWLEDGE      CLAUDE.md + .claude/docs + CodeGraph index (just-in-time)
GUARDRAILS     auto mode + deny rules + hooks + scripts/check.sh + CI + review
```

**How a turn actually flows:** the main chat session is the **orchestrator**. It pulls knowledge
just-in-time (CodeGraph, docs), delegates verbose work to **subagents** (which return ~1–2k-token
summaries, keeping your context clean), and **hooks**
run deterministic checks around edits and at the end of a turn.

---

## 2. What's installed (the inventory)

### 2a. Skills — type `/<name>`

| Skill | Run it when | Scope |
|---|---|---|
| **`/save-plan`** | You produced a plan you want to survive the conversation | generic |
| **`/check`** | You want to verify the current change: `scripts/check.sh` | **Android-specific** |
| **`/verify`** | You want proof that the change works in the running app (delegates to `ui-tester`) | **Android-specific** |
| **`/bb-build`** | "build / assemble / test / lint / clean" via the right `gradlew.bat` invocation | **Android-specific** |
| `/code-review` | Review the current diff for bugs (low→ultra effort; `ultra` = cloud multi-agent) | built-in |
| `/run` | Launch the app | built-in |

Skills are model-invoked too: if you describe a task that matches a skill's description, Claude
will use it without you typing the slash command.

### 2b. Subagents — isolated context, return a summary

Defined in [`.claude/agents/`](../agents/). The orchestrator **auto-delegates** when your request
matches an agent's `description`; you can also force one: *"use the explorer subagent to…"*.
They run in their own context window and **do not nest**.

| Subagent | Use for | Model | Writes? |
|---|---|---|---|
| **explorer** | "where / how does X work", trace a feature, map an area before editing | sonnet | read-only |
| **planner** | turn a goal into a step plan | opus | read-only |
| **code-reviewer** | review the current local diff vs `CLAUDE.md` rules | sonnet | read-only |
| **test-writer** | add/extend JUnit + Espresso tests, run the test task | sonnet | test sources only |
| **ui-tester** | drive a flow on a leased emulator and report pass/fail | sonnet | no |

The first four are **CodeGraph-first**: they query the index before grepping/reading, so they answer
in a few calls instead of dozens. The local (BBetter) copies are tuned with the project's rules
(bb_* palette, `postValue`, `EventBuilder`, schema policy); the plugin ships generic versions.

### 2c. Guardrails: what holds even when Claude forgets

A sentence in `CLAUDE.md` is advice, and it can be lost when the conversation is compacted. What must hold is below.
Everything is in [`.claude/settings.json`](../settings.json), which is committed; `.claude/settings.local.json` is
personal and git-ignored.

| Layer | What it does here |
|---|---|
| **Auto mode** | A classifier reviews each command. An `allow` rule skips it, so the allow list only has the Gradle checks and a few harmless entries |
| **`permissions.deny`** | What cannot be undone: discarding uncommitted work, force push, erasing the app's data through raw `adb`, `firebase deploy`, deleting or changing the GitHub repo, reading the signing keys. If you want one of these, run it yourself |
| **PostToolUse hook** `check-legacy-palette` | Warns when an edit adds a design-token violation (rule #2). The edit is kept |
| **Stop hook** `verify-ui-reminder` | Blocks the stop once when the uncommitted UI/runtime diff is large and an emulator is attached (rule #7) |
| **[`scripts/check.sh`](../../scripts/check.sh)** | Build, unit tests, lint, design tokens and harness script tests, in one command. `--quick` skips Gradle |
| **CI** ([`ci.yml`](../../.github/workflows/ci.yml)) | Runs `check.sh` and the Firebase suite on every push |
| **[`REVIEW.md`](../../REVIEW.md)** | What a review must treat as important. Read by `/code-review` and by `review-branch` |

Rules match the text of the command, so they are a net and not a wall: `sh -c '…'` or a script gets past them and falls to
the classifier. Native Windows has no sandbox.

Hook commands are `node "$CLAUDE_PROJECT_DIR/.claude/hooks/run-hook.js" <name>`: [`run-hook.js`](../hooks/run-hook.js) runs
`<name>.js` in-process on every OS when there is one; otherwise the `.ps1` on Windows and the `.sh` / `.py` twin
elsewhere. Change both twins together.

There is no Gradle-on-stop hook: it takes minutes, and several sessions share this machine.

### 2d. Knowledge + code intelligence

- **`CLAUDE.md`** — only what the code does not show: rules with their reason, machines, where the docs are. Before
  adding a line, ask whether Claude could read it in the code or a tool could check it. `/doctor prompt-audit` reviews it
  after a model change.
- **[`.claude/docs/`](.)** — the knowledge base (architecture, patterns, style, workflows, errors).
- **CodeGraph** — a local SQLite knowledge graph of every symbol/edge/file (MCP tools
  `codegraph_explore/search/callers/callees/impact/...`). ~234 files / 2.5k nodes indexed.
  Consulted just-in-time; **not** a context dump.

---

## 3. Daily usage — what to type

### Starting a non-trivial change

Describe it in a direct prompt. For anything big, ask for a plan first (**planner** subagent or
Plan mode) and `/save-plan` it if it should outlive the conversation. Then implement, and run
`/check` to verify it builds/lints.

### Smaller / exploratory work

- "How does the Pomodoro timer work?" → Claude auto-delegates to **explorer**; you get a
  `file:line` map, not a wall of code.
- "Plan how to add X" → **planner** returns a step plan.
- Just exploring, not sure it'll ship → `/save-plan` to park it in `.claude/plans/`.

### Building / testing

```
/bb-build               # or describe it: "build the debug APK", "run the unit tests"
/check                  # compile + lint the current change (cheapest sufficient check)
```

### Before you commit

- "review my changes" → **code-reviewer** subagent (fast, local, read-only), or
- `/code-review` for the heavier pass (`/code-review high`, or `/code-review ultra` for the
  cloud multi-agent review — billed, user-triggered).

### Before you push (AI-kit's review-branch)

- A `git push` from Claude that would publish ≥ 40 lines of unreviewed code is stopped once by the **push gate**, which
  asks for `/review-branch` (on `main` it reviews what is not on `origin/main` yet; later reviews are deltas). Pushing
  the same commit again passes, so you can always say "push without review". Settings: `review.*` in
  [`.agents/profile.yml`](../../.agents/profile.yml) (lenses get `CLAUDE.md`, `style_guide.md` and
  `architectural_patterns.md` as rules; the gate builds and runs the unit tests).

### Long tasks (AI-kit's `/big-task`)

- `/big-task "<goal>"` → you approve the plan once; the chat then orchestrates by itself and stops only for what its
  policy escalates. Up to **3 units run at once** (`bigTask.parallel`), each in its own worktree under
  `.claude/worktrees/`; Gradle builds share 2 machine-wide slots; units that drive the emulator say `@emulator` and never
  overlap (lease: `.claude/scripts/emulator-lease.ps1`, on Linux/macOS `emulator-lease.py`). It closes by merging into `main` and pushing.
- Its telemetry (and review-branch's) is the **Telemetry** tab of the Bench Log.

### Things that happen automatically (don't type anything)

- Any edit → legacy-palette warn check.
- Any architecture/trace question → CodeGraph is consulted before grep.
- `git push` from Claude → push gate (above).

---

## 4. The reusable plugin (`claude-harness`)

Phase 4 extracted the **generic** half of this harness into an installable plugin so a new app
starts at ~80% instead of zero. It lives in this repo at
[`.claude/harness-marketplace/`](../harness-marketplace/) (a self-contained Claude Code
*marketplace* containing one *plugin*).

**What the plugin ships** (project-agnostic — defers to the host app's `CLAUDE.md`):
`/save-plan` skill, the four subagents, and the SessionStart context hook.

**What it deliberately omits** (too project-specific): `/bb-build`, `/check`, and the
legacy-palette hook — each new project adds its own equivalents.

### Installing it in another project

From the Claude Code prompt in that project:

```
/plugin marketplace add C:\Users\guill\Documents\Proyectos\BBetter\BBetterCalendar\.claude\harness-marketplace
/plugin install claude-harness@harness-marketplace
```

To enable it for **every** project automatically, add to `~/.claude/settings.json`:

```json
{
  "enabledPlugins": {
    "claude-harness@harness-marketplace": true
  }
}
```

Manage installed plugins with `/plugin` (opens the manager UI),
`/plugin marketplace list`, `/plugin marketplace update harness-marketplace`,
`/plugin uninstall claude-harness@harness-marketplace`.

**Recommended companion:** install [CodeGraph](https://github.com/colbymchenry/codegraph) in the
target project so the subagents get their `codegraph_*` tools (they fall back to Grep/Read if it's
absent — functional, just slower). The plugin's hook paths use `${CLAUDE_PLUGIN_ROOT}`, so it works
wherever it's installed.

### Cross-machine reuse

The marketplace currently lives inside BBetter. To use it on another machine, copy the
`harness-marketplace/` folder into its own git repo, push it, and
`/plugin marketplace add <github-user>/<repo>`.

---

## 5. Cheat sheet

| I want to… | Do this |
|---|---|
| Start a real change | direct prompt (ask the **planner** first if it's big) |
| Understand how some code works | just ask — **explorer** + CodeGraph answer with `file:line` |
| Plan before coding | ask for a plan (**planner**), then `/save-plan` |
| Park an idea that may not ship | `/save-plan` |
| Build / test | `/bb-build` or `/check` |
| Review my diff | ask "review my changes" (**code-reviewer**) or `/code-review [high\|ultra]` |
| Add tests | "add tests for X" (**test-writer**) |
| Verify on the emulator | `/verify` |
| Reuse this setup in a new app | `/plugin marketplace add …` + `/plugin install claude-harness@harness-marketplace` |
| Force a specific subagent | "use the **<name>** subagent to …" |

### What you never type (it's automatic)

- Legacy-palette warn on edits · emulator reminder at the end of a large change · CodeGraph lookups · CI on push.

---

## 6. Where everything lives

| Path | What |
|---|---|
| [`.claude/skills/`](../skills/) | `save-plan`, `check`, `verify`, `bb-build`, `adb-ui-test` and the design skills |
| [`.claude/agents/`](../agents/) | explorer, planner, code-reviewer, test-writer, ui-tester |
| [`.claude/hooks/`](../hooks/) | `run-hook.js` (per-OS dispatcher) + `check-legacy-palette.js` (every OS, in-process), `verify-ui-reminder` (`.ps1` for Windows, `.sh` for Linux/macOS) |
| [`.claude/settings.json`](../settings.json) | hooks + allow and deny rules (committed; works on both OSes) |
| [`.claude/plans/`](../plans/) | saved plans (incl. the harness roadmap) |
| [`.claude/docs/`](.) | knowledge base (this file included); [`systems/`](systems/) holds the per-runtime-subsystem living docs — `capabilities/` is retired in favor of these |
| [`.claude/harness-marketplace/`](../harness-marketplace/) | the reusable plugin + marketplace (Phase 4) |
