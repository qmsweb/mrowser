---
name: app-audit
description: Guided full audit of IPVIO Stream in stages (bugs, crashes, speed, UI, UX, wording, security, tech debt). Tells the maintainer which stage comes next, which model and effort to use, and when to start a new chat. Use when the maintainer says "audit", "analyse the whole app", "app-audit" or "next audit stage".
---

# App audit (guided, staged)

Goal: a solid foundation. Every Kotlin file under `app/src/main/java/com/ipvio/stream/` is read once, by area,
and every finding is recorded before anything is changed. Follows CLAUDE.md (protected areas, approval, English, tests).

## How to run this skill
1. Read `docs/audit/AUDIT-STATE.md`. If it does not exist, create it from the table below (all stages "open").
2. Tell the maintainer (in German, short): which stage is next, which model and effort, and whether a new chat is needed.
3. Work on exactly ONE stage per chat. At the end update `AUDIT-STATE.md` and `docs/tasks/WORK_STATE.md`, commit,
   push, and tell the maintainer the next stage with model and effort.
4. Never mix stages. Never start the next stage in the same chat if the context is already large.

## Branch
- One branch for the whole audit: `audit/full-<date>` from the latest `dev`. Findings and docs only.
- Fixes go into separate branches per stage (`audit-fix/<stage>`), from `dev`, each with its own PR into `dev`.

## Stages (order matters)

| # | Stage | Files (by area) | Model | Effort | New chat? |
|---|-------|-----------------|-------|--------|-----------|
| 0 | Inventory | list all files, size, area, owner screen; skip `Dict*.kt` except wording stage | Sonnet 5.5 | medium | yes |
| 1 | Start and loading | MainActivity, Profiles, PlaylistStore, PlaylistCacheIO, Models (parser), LinePump, Load*, Startup*, Lang, I18nCore | Opus 5.5 | high | yes |
| 2 | Player and Live TV | PlayerScreen, Player*, LiveTimeshift, LiveTap, HostFailover, Playback*, SoftAudio, Recorder, MultiView, DualView | Opus 5.5 | high | yes |
| 3 | Sources and EPG | XtreamApi/Logic, StalkerApi/Logic/More/Link, M3u*, Epg, EpgFull, EpgMatchLogic, Catchup*, LazySeries, SeasonMerge* | Opus 5.5 | high | yes |
| 4 | Screens (performance and focus) | HomeScreen, HomeParts, LiveTab, SearchScreen, BrowseScreen, CategoriesScreen, DetailScreen, Sidebar, Header, Nav, Components, Ui, Visuals | Opus 5.5 | high | yes |
| 5 | Settings and data safety | SettingsHub, Settings*, Backup, DriveSync, LiveSync, TraktSync/Auth, Secrets, Store, General, Config | Opus 5.5 | high | yes |
| 6 | Network, phone remote, security | Net, AppDns, AppVpn, TlsFallback, PhoneImport, PhoneEdit, RemoteHub, Updater, AppUpdate, UpdateVerify | Opus 5.5 | max | yes |
| 7 | Downloads, Sport Hub, extras | Download*, VodDownloadService, Sport*, Meta, Credits, Trailer*, Boomer, DemoMode | Sonnet 5.5 | high | yes |
| 8 | UI and UX review | all screens: layout, focus paths, D-pad flow, empty/error states, consistency | Opus 5.5 | high | yes |
| 9 | Wording | English column of `Dict*.kt`, hints, error texts: clarity, length, consistency (proposals only, UI strings are protected) | Sonnet 5.5 | medium | yes |
| 10 | Tests and tech debt | `app/src/test`, `*Logic.kt` coverage, TECH-DEBT.md, duplicate code, dead code | Sonnet 5.5 | high | yes |
| 11 | Summary and roadmap | merge all findings, rank, propose fix order and task IDs | Opus 5.5 | high | yes |

Model guide: Opus 5.5 for anything where a wrong conclusion is costly (threading, crashes, player, data, security).
Sonnet 5.5 for wide, more mechanical passes. Do not use Haiku for the audit.
Effort: "high" by default, "max" only for stage 6, "medium" for inventory and wording.

## What to check in every file
1. **Bugs and crashes**: unhandled exceptions (also OutOfMemoryError), null risks (`!!`), races between threads,
   state changed from background threads, leaks (listeners, handlers, players not released), lifecycle errors.
2. **Speed**: work on the main thread (file I/O, JSON, keystore, big filters/sorts in composition), repeated work
   on every recomposition, missing caches, network or parsing at every start, unnecessary recompositions.
3. **Stability under load**: many parallel jobs, memory peaks (two copies of a large list), missing limits.
4. **UI**: layout on 720p and 4K, focus visibility, consistency of sizes and colours, loading and empty states.
5. **UX**: D-pad paths (how many presses), Back behaviour, lost focus, confusing flows, missing feedback.
6. **Wording**: unclear or too long texts, inconsistent terms (English column only; German keys are protected).
7. **Security**: secrets, input validation (playlists, phone remote, backups), plain HTTP, permissions.
8. **Maintainability**: duplicated logic, dead code, German identifiers and comments, logic that belongs in a `*Logic.kt`.

## Output per stage
File `docs/audit/stage-<N>-<name>.md` with one table:

| ID | File:line | Category | Severity (critical/high/medium/low) | Finding | Proposal | Risk of the fix | Protected area? |

Rules:
- Read the code before writing a finding. Mark anything not verified as **unverified**.
- No fixes during the audit stages, findings only. Exception: none.
- At most 40 findings per stage; if more, keep the most severe and list the rest in one line each.
- Every finding that touches a protected area (CLAUDE.md section 5) needs the maintainer's approval before a fix.

## Fix rounds (after stage 11)
- One chat per fix group, model Opus 5.5, effort high, branch `audit-fix/<group>` from `dev`.
- Each fix: test in `app/src/test` where possible, behaviour register check, CHANGELOG, device test steps.
- Order: critical crashes → data safety → Live TV stability → start speed → screen speed → UX → UI → wording.

## Message to the maintainer at the end of every stage (German)
"Stufe N fertig: X Funde (Y kritisch). Datei: docs/audit/stage-N-....md.
Nächster Schritt: neuer Chat, Modell <Modell>, Aufwand <Aufwand>, Befehl: /app-audit"
