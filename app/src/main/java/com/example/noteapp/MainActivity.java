package com.example.noteapp;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int BG = Color.rgb(16, 24, 21);
    private static final int CARD = Color.rgb(27, 37, 33);
    private static final int ACCENT = Color.rgb(54, 87, 77);
    private static final int FG = Color.rgb(237, 232, 241);
    private static final int MUTED = Color.rgb(190, 190, 196);

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private File notesRoot;
    private List<File> folders = new ArrayList<>();
    private List<Note> notes = new ArrayList<>();
    private String selectedFolder = "All";
    private String query = "";
    private LinearLayout page;
    private LinearLayout list;
    private TextView status;
    private EditText search;

    private static class Note {
        final File file;
        final String title;
        final String body;
        final long modified;
        Note(File f, String text) {
            file = f;
            title = f.getName().substring(0, f.getName().length() - 4);
            body = text;
            modified = f.lastModified();
        }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        notesRoot = new File(getFilesDir(), "notes");
        io.execute(() -> {
            notesRoot.mkdirs();
            new File(notesRoot, "Inbox").mkdirs();
            reload();
        });
        showHome();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        io.shutdown();
    }

    private int dp(float value) { return (int) (value * getResources().getDisplayMetrics().density + 0.5f); }
    private TextView text(String value, int size, int color) {
        TextView v = new TextView(this);
        v.setText(value); v.setTextSize(size); v.setTextColor(color);
        return v;
    }
    private LinearLayout vertical() {
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); return v;
    }
    private void pad(View v, int l, int t, int r, int b) { v.setPadding(dp(l), dp(t), dp(r), dp(b)); }
    private LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w < 0 ? w : dp(w), h < 0 ? h : dp(h)); }

    private void showHome() {
        page = vertical(); page.setBackgroundColor(BG);
        LinearLayout root = vertical(); root.setBackgroundColor(BG);
        LinearLayout header = new LinearLayout(this); header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("Note", 24, FG); title.setTypeface(null, Typeface.BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, dp(56), 1));
        Button newFolder = button("+ Folder");
        header.addView(newFolder, lp(-2, 44));
        newFolder.setOnClickListener(v -> promptFolder());
        pad(header, 20, 0, 16, 0); root.addView(header);

        search = new EditText(this); search.setSingleLine(true); search.setTextColor(FG);
        search.setHintTextColor(MUTED); search.setHint("Search notes"); search.setTextSize(16);
        search.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        pad(search, 18, 0, 18, 0);
        LinearLayout.LayoutParams slp = lp(-1, 54); slp.setMargins(dp(16), dp(8), dp(16), dp(8)); root.addView(search, slp);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int st,int c,int a) {}
            public void onTextChanged(CharSequence s,int st,int before,int count) { query=s.toString().trim().toLowerCase(Locale.ROOT); renderNotes(); }
            public void afterTextChanged(Editable e) {}
        });

        HorizontalScrollView chipsScroll = new HorizontalScrollView(this); chipsScroll.setFillViewport(false); chipsScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this); chips.setOrientation(LinearLayout.HORIZONTAL); pad(chips, 14, 2, 14, 8);
        chipsScroll.addView(chips, new LinearLayout.LayoutParams(-2, -1)); root.addView(chipsScroll, lp(-1, 48));
        addChip(chips, "All");
        for (File folder : folders) addChip(chips, folder.getName());

        status = text("", 14, MUTED); pad(status, 22, 8, 22, 4); root.addView(status);
        ScrollView scroller = new ScrollView(this); list = vertical(); pad(list, 14, 4, 14, 90);
        scroller.addView(list); root.addView(scroller, new LinearLayout.LayoutParams(-1, 0, 1));
        Button add = button("＋  New note"); add.setTextSize(18); add.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        LinearLayout.LayoutParams alp = lp(-1, 56); alp.setMargins(dp(18), dp(4), dp(18), dp(18)); root.addView(add, alp);
        add.setOnClickListener(v -> editNote(null));
        page.addView(root, new LinearLayout.LayoutParams(-1, -1)); setContentView(page);
        if (!query.isEmpty()) search.setText(query);
        renderNotes();
    }

    private Button button(String label) {
        Button b = new Button(this); b.setText(label); b.setTextColor(FG); b.setAllCaps(false);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(CARD)); return b;
    }
    private void addChip(LinearLayout row, String name) {
        Button b = button(name); b.setTextSize(14);
        if (name.equals(selectedFolder)) b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        LinearLayout.LayoutParams p = lp(-2, 38); p.setMargins(dp(4), 0, dp(4), 0); row.addView(b, p);
        b.setOnClickListener(v -> { selectedFolder = name; showHome(); });
    }

    private void renderNotes() {
        if (list == null) return;
        list.removeAllViews(); int count = 0;
        List<Note> ordered = new ArrayList<>(notes);
        Collections.sort(ordered, (a,b) -> Long.compare(b.modified, a.modified));
        for (Note note : ordered) {
            if (!selectedFolder.equals("All") && !note.file.getParentFile().getName().equals(selectedFolder)) continue;
            String haystack = (note.title + "\n" + note.body).toLowerCase(Locale.ROOT);
            if (!query.isEmpty() && !haystack.contains(query)) continue;
            count++; LinearLayout.LayoutParams cardParams = lp(-1, -2); cardParams.setMargins(0, 0, 0, dp(6)); list.addView(noteCard(note), cardParams);
        }
        if (status != null) status.setText(count == 0 ? (query.isEmpty() ? "No notes yet. Tap New note to start." : "No matches.") : count + (count == 1 ? " note" : " notes"));
    }

    private View noteCard(Note note) {
        LinearLayout card = vertical(); card.setBackgroundColor(CARD); pad(card, 18, 14, 14, 12);
        LinearLayout top = new LinearLayout(this); top.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading = text(note.title, 17, FG); heading.setTypeface(null, Typeface.BOLD);
        top.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        TextView copy = text("Copy", 14, FG); copy.setGravity(Gravity.CENTER); copy.setBackgroundColor(ACCENT); pad(copy, 12, 7, 12, 7);
        top.addView(copy); copy.setOnClickListener(v -> copyToClipboard(note.body)); card.addView(top);
        String preview = excerpt(note.body, query);
        if (!preview.isEmpty()) { TextView body = text(preview, 14, MUTED); body.setMaxLines(3); pad(body, 0, 5, 0, 4); card.addView(body); }
        TextView meta = text(note.file.getParentFile().getName() + "  ·  " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(note.modified), 12, MUTED);
        pad(meta, 0, 6, 0, 0); card.addView(meta);
        card.setOnClickListener(v -> editNote(note));
        card.setOnLongClickListener(v -> { copyToClipboard(note.body); return true; });
        return card;
    }

    private String excerpt(String body, String q) {
        String trimmed = body.trim(); if (trimmed.isEmpty()) return "";
        if (q.isEmpty() || trimmed.toLowerCase(Locale.ROOT).indexOf(q) < 0) return trimmed.length() > 220 ? trimmed.substring(0, 220) + "…" : trimmed;
        int hit = trimmed.toLowerCase(Locale.ROOT).indexOf(q);
        int start = Math.max(0, hit - 45); while (start > 0 && !Character.isWhitespace(trimmed.charAt(start - 1))) start--;
        int end = Math.min(trimmed.length(), start + 220);
        return (start > 0 ? "…" : "") + trimmed.substring(start, end) + (end < trimmed.length() ? "…" : "");
    }

    private void editNote(Note existing) {
        List<String> names = new ArrayList<>(); for (File f : folders) names.add(f.getName());
        if (names.isEmpty()) names.add("Inbox");
        LinearLayout form = vertical(); pad(form, 22, 10, 22, 0);
        EditText title = new EditText(this); title.setSingleLine(true); title.setTextColor(Color.DKGRAY); title.setHintTextColor(Color.GRAY); title.setHint("Title");
        EditText body = new EditText(this); body.setTextColor(Color.DKGRAY); body.setHintTextColor(Color.GRAY); body.setHint("Write your note"); body.setGravity(Gravity.TOP); body.setMinLines(8); body.setInputType( android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        Spinner folderPicker = new Spinner(this); folderPicker.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, names));
        if (existing != null) { title.setText(existing.title); body.setText(existing.body); int idx = names.indexOf(existing.file.getParentFile().getName()); if (idx >= 0) folderPicker.setSelection(idx); }
        else { int idx = names.indexOf(selectedFolder); folderPicker.setSelection(idx > 0 ? idx : 0); }
        TextView folderLabel = text("Folder", 14, Color.DKGRAY); pad(folderLabel, 0, 8, 0, 0);
        form.addView(title); form.addView(folderLabel); form.addView(folderPicker); form.addView(body, lp(-1, 220));
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(existing == null ? "New note" : "Edit note")
                .setView(form).setNegativeButton("Cancel", null).setPositiveButton("Save", null).create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String safeTitle = title.getText().toString().trim();
            String text = body.getText().toString(); String folderName = names.get(folderPicker.getSelectedItemPosition());
            String error = validateName(safeTitle);
            if (error != null) { title.setError(error); return; }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            File target = new File(new File(notesRoot, folderName), safeTitle + ".txt");
            io.execute(() -> {
                try {
                    File old = existing == null ? null : existing.file;
                    if (old == null && target.exists()) throw new IOException("A note with that title already exists in this folder.");
                    if (old != null && !old.equals(target) && target.exists()) throw new IOException("A note with that title already exists in this folder.");
                    writeSafely(target, text, old);
                    main.post(() -> { dialog.dismiss(); selectedFolder = folderName; reload(); toast("Saved."); });
                } catch (Exception e) { main.post(() -> { dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true); toast(e.getMessage() == null ? "Could not save note." : e.getMessage()); }); }
            });
        }));
        dialog.show();
    }

    private void promptFolder() {
        EditText input = new EditText(this); input.setSingleLine(true); input.setHint("Folder name");
        new AlertDialog.Builder(this).setTitle("New folder").setView(input).setNegativeButton("Cancel", null).setPositiveButton("Create", (d,w) -> {
            String name = input.getText().toString().trim(); String error = validateName(name);
            if (error != null) { toast(error); return; }
            io.execute(() -> {
                File folder = new File(notesRoot, name);
                if (folder.exists()) { main.post(() -> toast("That folder already exists.")); return; }
                boolean made = folder.mkdir();
                main.post(() -> { if (made) { selectedFolder = name; reload(); } else toast("Could not create folder."); });
            });
        }).show();
    }

    private String validateName(String value) {
        if (value.isEmpty()) return "Enter a name.";
        if (value.length() > 100) return "Use 100 characters or fewer.";
        if (value.equals(".") || value.equals("..") || value.endsWith(".") || value.endsWith(" ")) return "Choose a safe name.";
        for (int i=0; i<value.length(); i++) { char c=value.charAt(i); if (c=='/' || c=='\\' || Character.isISOControl(c)) return "Slashes and control characters are not allowed."; }
        return null;
    }

    private void writeSafely(File target, String contents, File oldFile) throws IOException {
        File parent = target.getParentFile(); if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Could not open that folder.");
        File temp = File.createTempFile(".note-", ".tmp", parent);
        try (FileOutputStream out = new FileOutputStream(temp)) { out.write(contents.getBytes(StandardCharsets.UTF_8)); out.getFD().sync(); }
        if (target.exists() && (oldFile == null || !target.equals(oldFile))) { temp.delete(); throw new IOException("A note with that title already exists in this folder."); }
        if (!temp.renameTo(target)) {
            temp.delete();
            throw new IOException("Could not save note.");
        }
        if (oldFile != null && !oldFile.equals(target) && oldFile.exists() && !oldFile.delete()) {
            throw new IOException("The new note was saved, but the old file could not be removed.");
        }
    }

    private void copyToClipboard(String value) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("Note", value)); toast("Copied.");
    }
    private void toast(String value) { Toast.makeText(this, value, Toast.LENGTH_SHORT).show(); }

    private void reload() {
        List<File> foundFolders = new ArrayList<>(); List<Note> foundNotes = new ArrayList<>();
        File[] dirs = notesRoot.listFiles(File::isDirectory);
        if (dirs != null) {
            Arrays.sort(dirs, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
            foundFolders.addAll(Arrays.asList(dirs));
            for (File dir : dirs) {
                File[] files = dir.listFiles((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(".txt") && new File(d,n).isFile());
                if (files == null) continue;
                for (File file : files) try { foundNotes.add(new Note(file, readUtf8(file))); } catch (Exception ignored) { }
            }
        }
        main.post(() -> {
            folders = foundFolders; notes = foundNotes;
            if (!selectedFolder.equals("All") && !new File(notesRoot, selectedFolder).isDirectory()) selectedFolder = "All";
            showHome();
        });
    }

    private String readUtf8(File file) throws IOException {
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] bytes = new byte[(int) Math.min(file.length(), Integer.MAX_VALUE)];
            int offset = 0;
            while (offset < bytes.length) { int n = in.read(bytes, offset, bytes.length - offset); if (n < 0) break; offset += n; }
            return new String(bytes, 0, offset, StandardCharsets.UTF_8);
        }
    }
}
