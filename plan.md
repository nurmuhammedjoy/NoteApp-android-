# NoteApp Android plan

Status: local file-based implementation plan. The Android project is currently a starter screen that displays “Hello from NoteApp!”.

Working assumption: keep the app native and small, use the existing Java starter, and store each note as a plain UTF-8 `.txt` file inside an app-managed folder.

## Goal

Build a minimal Android app for quickly writing, searching, and copying short notes. The title is the note’s file name. The user chooses a folder when creating or editing a note.

## Explicit constraints

- No GitHub, cloud service, remote database, or sync.
- No IndexedDB, SQLite, Room, or other database.
- No extra libraries unless a concrete feature cannot be done with Android’s built-in APIs.
- Keep the current Java and Android Views starter unless the owner approves a change.

## File layout and behavior

Use the app’s private files directory so no broad storage permission is needed:

```text
files/notes/
  Inbox/
    Shopping list.txt
  Work/
    Meeting notes.txt
```

- Each `.txt` file is one note. Its base file name is the title; its UTF-8 contents are the body.
- Folders are directories. The app lists them and lets the user select one for a note.
- Create `Inbox/` on first launch. A folder screen can create and rename folders.
- Renaming a note changes its file name. Renaming a folder changes its directory name.
- Reject empty titles and unsafe path characters. Never allow a title to escape its selected folder.
- If the selected folder already has a file with that name, do not overwrite it; show a clear message and let the user choose another title.
- Use file modification time for recent-first ordering and display dates; do not add metadata files or a database for this.
- Search file names and body text locally. Run file reads away from the UI thread.
- Save edits safely so an interrupted write does not leave a half-written note.

Assumption to confirm before implementation: “choose a folder” means choosing or creating a folder inside the app’s `files/notes/` area, not browsing arbitrary folders elsewhere on the device. If arbitrary device folders are required, use Android’s Storage Access Framework and update this plan.

## MVP behavior

1. Open directly to the local note list.
2. Search titles and note contents as the user types.
3. Keep the matching passage visible in a long-note preview.
4. Create and edit a note with title, body, and selected folder.
5. Copy a note with a long-press or a visible Copy action; show feedback.
6. Create and rename folders, then filter the note list by folder.
7. Delete a note only after a clear user action. Do not recursively delete folders containing notes.
8. Work offline; there is no network feature or network permission.

Markdown, cloud sync, accounts, database storage, and PWA backup-format compatibility are outside the minimal first version. Plain `.txt` files are the storage and portability format.

## Implementation phases

| Phase | Work | Owner | Acceptance |
|---|---|---|---|
| 1. UI direction | Claude reviews `img/` and `../NoteApp/preview/`, then proposes the list, editor, and folder screens | Claude + owner | Owner approves the screen flow and visual direction |
| 2. Native shell | Codex replaces the Hello screen with the approved native layout and navigation | Codex | App opens to an empty list and handles back navigation |
| 3. File operations | Codex adds folder listing/creation/rename and safe note create/read/update/rename/delete | Codex | Restart preserves files; duplicate titles never overwrite; unsafe names stay within the selected directory |
| 4. Search and copy | Codex adds local title/body search, matching previews, folder filtering, and clipboard actions | Codex | Search and copy work with airplane mode enabled |
| 5. Review | Claude reviews UI; OpenCode may take a small independent review or bug task | All | Diff is reviewed; no database, network, or unrelated dependencies were added |

Do not assign two assistants overlapping files at the same time. Each handoff should name the task, files, constraints, and acceptance check.

## References

- PWA behavior: `../NoteApp/README.md`, `../NoteApp/src/App.jsx`, and `../NoteApp/src/components/`.
- Search preview behavior: `../NoteApp/src/components/SnippetCard.jsx` and `../NoteApp/src/text.js`.
- Android visual references: `img/` and `../NoteApp/preview/`.

Use the PWA only as a behavior and visual reference. Do not carry its IndexedDB or GitHub implementation into Android.
