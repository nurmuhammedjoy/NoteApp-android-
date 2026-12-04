# NoteApp Android: LLM context

Read this before editing, along with [`plan.md`](./plan.md). The owner wants the smallest practical native app: local text files, no database, no cloud, and no sync.

## Current state

The app is implemented with Material 3 (Material Components + AppCompat + RecyclerView, approved by the owner; no other dependencies). Java and XML layouts. Not yet built or run on a device.

- `MainActivity`: note list (RecyclerView), search with highlighted matches, folder filter chips, extended FAB, folder new/rename/delete (empty folders only) in the toolbar menu.
- `EditorActivity`: full-screen editor (title, folder dropdown, body), save/copy/delete, discard-changes prompt.
- `NoteStore`: all file I/O (safe temp-file writes, name validation, no overwrites). `Note`, `NoteAdapter`, `NoteApplication` (Material You dynamic color).
- Theme: `res/values/themes.xml` + `colors.xml` / `values-night/colors.xml` (static green scheme, light and dark).

The sibling `../NoteApp/` directory is the React PWA. Use it only to understand desired behavior and appearance. Its IndexedDB and GitHub sync are explicitly not part of this Android implementation.

## Agreed product model

- A note is one plain UTF-8 `.txt` file.
- The file name without `.txt` is the note title.
- The file contents are the note body.
- Folders are directories; the user chooses a folder for each note.
- Use app-private storage rooted at `files/notes/`, with an `Inbox/` folder created on first launch.
- No cloud, network sync, GitHub, IndexedDB, SQLite, Room, or other database.
- Keep Java; the only dependencies are Material Components, AppCompat and RecyclerView (owner-approved). Avoid others.

The current working assumption is that folder selection means choosing an app-managed folder. If the owner means arbitrary directories elsewhere on the device, update the plan to use Android’s Storage Access Framework before implementing file access.

## Android project files

- `settings.gradle.kts`: root project and `:app` module.
- `build.gradle.kts`: Android Gradle Plugin version.
- `app/build.gradle.kts`: app ID and SDK settings.
- `app/src/main/AndroidManifest.xml`: app and launcher activity.
- `app/src/main/java/com/example/noteapp/MainActivity.java`: current entry point.
- `.github/workflows/android.yml`: CI build workflow.
- `img/`: screenshots from the PWA running in Chrome on Android.

## PWA behavior references

- `../NoteApp/src/App.jsx`: list, filtering, note and folder actions.
- `../NoteApp/src/components/SnippetCard.jsx`: title fallback, excerpts, dates, and long-press copy.
- `../NoteApp/src/components/SnippetEditor.jsx`: title/body editor and copy behavior.
- `../NoteApp/src/text.js`: search excerpt helper.
- `../NoteApp/preview/`: original PWA screen previews.

Do not reuse the PWA’s IndexedDB, GitHub auth/sync, Turso proposal, or database data model. The Android title comes from the filename; do not store a separate title field.

## File safety rules

- Sanitize and validate titles as file names. Never concatenate untrusted title text into a path without validation.
- A title rename is a file rename within the selected folder.
- Do not overwrite an existing note on a name collision; report it and ask for a different title.
- Use safe file writes, and keep file I/O off the main thread when searching or opening a library.
- Do not recursively remove a folder that contains notes.
- No network permission or remote credential handling is needed for this scope.

## Assistant roles

- **Claude:** propose and review UI flows and visual direction; wait for the owner’s approval before treating a design as settled.
- **Codex:** implement the Android app against the approved design and this plan.
- **OpenCode:** take small independent tasks with named files and a clear acceptance check.

Avoid overlapping edits. Each handoff should include scope, files, constraints, and a check. Report changed files, commands and results, skipped checks with reasons, and unresolved decisions. Review the final diff before handing work over.

## Build reference

The CI workflow uses Java 17 and Gradle 9.6.0, running `gradle assembleDebug` from the project root. There is no Gradle wrapper checked in. At the time these docs were updated, this shell had no `java`, `gradle`, or `adb` command available, so no local build or device run was verified.
