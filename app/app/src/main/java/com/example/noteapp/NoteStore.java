package com.example.noteapp;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * All file access. One note = files/notes/<folder>/<title>.txt (UTF-8).
 * Methods are blocking: call them off the main thread, except the tiny
 * directory checks used by the name dialogs.
 */
final class NoteStore {
    static final String EXT = ".txt";

    static final class NoteExistsException extends IOException {
        NoteExistsException() { super("A note with that title already exists in this folder."); }
    }

    private final File root;

    NoteStore(File filesDir) { root = new File(filesDir, "notes"); }

    /** Creates the notes root, and Inbox on first launch. */
    void init() {
        root.mkdirs();
        File[] dirs = root.listFiles(File::isDirectory);
        if (dirs == null || dirs.length == 0) new File(root, "Inbox").mkdirs();
    }

    static String validateName(String value) {
        if (value.isEmpty()) return "Enter a name.";
        if (value.length() > 100 || value.getBytes(StandardCharsets.UTF_8).length > 200) return "That name is too long.";
        if (value.equals(".") || value.equals("..") || value.endsWith(".") || value.endsWith(" ")) return "Choose a safe name.";
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '/' || c == '\\' || Character.isISOControl(c)) return "Slashes and control characters are not allowed.";
        }
        return null;
    }

    private File folderFile(String folder) throws IOException {
        if (validateName(folder) != null) throw new IOException("Invalid folder name.");
        return new File(root, folder);
    }

    private File noteFile(String folder, String title) throws IOException {
        if (validateName(title) != null) throw new IOException("Invalid note title.");
        return new File(folderFile(folder), title + EXT);
    }

    boolean folderExists(String name) {
        return validateName(name) == null && new File(root, name).isDirectory();
    }

    List<String> folderNames() {
        List<String> names = new ArrayList<>();
        File[] dirs = root.listFiles(File::isDirectory);
        if (dirs != null) {
            Arrays.sort(dirs, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
            for (File d : dirs) names.add(d.getName());
        }
        return names;
    }

    /** All notes, newest first. */
    List<Note> loadNotes() {
        List<Note> out = new ArrayList<>();
        for (String folder : folderNames()) {
            File[] files = new File(root, folder).listFiles(
                    f -> f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(EXT));
            if (files == null) continue;
            for (File f : files) {
                try {
                    String name = f.getName();
                    out.add(new Note(folder, name.substring(0, name.length() - EXT.length()), readUtf8(f), f.lastModified()));
                } catch (IOException ignored) { }
            }
        }
        Collections.sort(out, (a, b) -> Long.compare(b.modified, a.modified));
        return out;
    }

    String read(String folder, String title) throws IOException {
        return readUtf8(noteFile(folder, title));
    }

    /**
     * Writes via temp file + rename so an interrupted write never leaves a half-written note.
     * oldTitle == null means a new note. Never overwrites a different existing note.
     */
    void save(String oldFolder, String oldTitle, String folder, String title, String text) throws IOException {
        File target = noteFile(folder, title);
        File old = oldTitle == null ? null : noteFile(oldFolder, oldTitle);
        boolean sameFile = old != null && old.equals(target);
        if (target.exists() && !sameFile) throw new NoteExistsException();

        File parent = target.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Could not open that folder.");
        File temp = File.createTempFile(".note-", ".tmp", parent);
        try (FileOutputStream out = new FileOutputStream(temp)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        } catch (IOException e) {
            temp.delete();
            throw e;
        }
        if (!temp.renameTo(target)) {
            temp.delete();
            throw new IOException("Could not save note.");
        }
        if (old != null && !sameFile && old.exists() && !old.delete()) {
            throw new IOException("Saved, but the old file could not be removed.");
        }
    }

    void delete(String folder, String title) throws IOException {
        File f = noteFile(folder, title);
        if (f.exists() && !f.delete()) throw new IOException("Could not delete note.");
    }

    void createFolder(String name) throws IOException {
        File dir = folderFile(name);
        if (dir.exists()) throw new IOException("That folder already exists.");
        if (!dir.mkdir()) throw new IOException("Could not create folder.");
    }

    void renameFolder(String oldName, String newName) throws IOException {
        File from = folderFile(oldName), to = folderFile(newName);
        if (from.equals(to)) return;
        if (to.exists()) throw new IOException("That folder already exists.");
        if (!from.renameTo(to)) throw new IOException("Could not rename folder.");
    }

    /** Only empty folders (no notes) can be removed; never recursive over notes. */
    void deleteFolder(String name) throws IOException {
        File dir = folderFile(name);
        File[] children = dir.listFiles();
        if (children != null) {
            for (File c : children) {
                if (!c.getName().endsWith(".tmp")) throw new IOException("Folder is not empty. Move or delete its notes first.");
            }
            for (File c : children) c.delete();
        }
        if (!dir.delete()) throw new IOException("Could not delete folder.");
    }

    private static String readUtf8(File file) throws IOException {
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] bytes = new byte[(int) Math.min(file.length(), Integer.MAX_VALUE)];
            int offset = 0;
            while (offset < bytes.length) {
                int n = in.read(bytes, offset, bytes.length - offset);
                if (n < 0) break;
                offset += n;
            }
            return new String(bytes, 0, offset, StandardCharsets.UTF_8);
        }
    }
}
