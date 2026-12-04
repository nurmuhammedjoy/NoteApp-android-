package com.example.noteapp;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {
    private static final String STATE_FOLDER = "folder";

    private interface NameHandler { String onName(String name); } // returns an error message, or null to accept

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private NoteStore store;
    private List<Note> notes = new ArrayList<>();
    private List<String> folders = new ArrayList<>();
    private List<String> chipFolders = null;
    private String selectedFolder = null; // null = all folders
    private String query = "";

    private NoteAdapter adapter;
    private MaterialToolbar toolbar;
    private ChipGroup chipGroup;
    private ChipGroup.OnCheckedStateChangeListener chipListener;
    private View emptyState;
    private TextView emptyTitle, emptyBody;
    private ExtendedFloatingActionButton fab;

    private final ActivityResultLauncher<Intent> editor =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                Intent data = result.getData();
                if (result.getResultCode() == RESULT_OK && data != null) {
                    String folder = data.getStringExtra(EditorActivity.EXTRA_FOLDER);
                    if (folder != null) selectedFolder = folder;
                }
            });

    @Override protected void onCreate(Bundle state) {
        EdgeToEdge.enable(this);
        super.onCreate(state);
        setContentView(R.layout.activity_main);
        store = new NoteStore(getFilesDir());
        if (state != null) selectedFolder = state.getString(STATE_FOLDER);

        toolbar = findViewById(R.id.toolbar);
        chipGroup = findViewById(R.id.folder_chips);
        emptyState = findViewById(R.id.empty_state);
        emptyTitle = findViewById(R.id.empty_title);
        emptyBody = findViewById(R.id.empty_body);
        fab = findViewById(R.id.fab_new);
        RecyclerView list = findViewById(R.id.notes_list);

        adapter = new NoteAdapter(new NoteAdapter.Listener() {
            @Override public void onOpen(Note n) { openEditor(n); }
            @Override public void onCopy(Note n) { copyToClipboard(n.body); }
        });
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);

        applyInsets(list, fab);

        toolbar.inflateMenu(R.menu.menu_main);
        toolbar.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_new_folder) promptNewFolder();
            else if (id == R.id.action_rename_folder) promptRenameFolder();
            else if (id == R.id.action_delete_folder) confirmDeleteFolder();
            else return false;
            return true;
        });
        updateFolderMenu();

        fab.setOnClickListener(v -> openEditor(null));

        TextInputEditText search = findViewById(R.id.search_input);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                query = s.toString().trim();
                applyFilter();
            }
            @Override public void afterTextChanged(Editable e) { }
        });
    }

    @Override protected void onResume() {
        super.onResume();
        reload();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString(STATE_FOLDER, selectedFolder);
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        io.shutdown();
    }

    private void applyInsets(RecyclerView list, View fabView) {
        final int listBottom = list.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(list, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(bars.left, v.getPaddingTop(), bars.right, listBottom + bars.bottom);
            return insets;
        });
        final ViewGroup.MarginLayoutParams base = (ViewGroup.MarginLayoutParams) fabView.getLayoutParams();
        final int bottom = base.bottomMargin, end = base.getMarginEnd();
        ViewCompat.setOnApplyWindowInsetsListener(fabView, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            ViewGroup.MarginLayoutParams p = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
            p.bottomMargin = bottom + bars.bottom;
            p.setMarginEnd(end + bars.right);
            v.setLayoutParams(p);
            return insets;
        });
    }

    // ---------- loading & filtering ----------

    private void reload() {
        io.execute(() -> {
            store.init();
            List<String> f = store.folderNames();
            List<Note> n = store.loadNotes();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                folders = f;
                notes = n;
                if (selectedFolder != null && !folders.contains(selectedFolder)) selectedFolder = null;
                syncChips();
                updateFolderMenu();
                applyFilter();
            });
        });
    }

    private void applyFilter() {
        List<NoteAdapter.Row> rows = new ArrayList<>();
        for (Note n : notes) {
            if (selectedFolder != null && !n.folder.equals(selectedFolder)) continue;
            if (!query.isEmpty() && !n.matches(query)) continue;
            rows.add(new NoteAdapter.Row(n, query));
        }
        adapter.submitList(rows);
        boolean empty = rows.isEmpty();
        emptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (empty) {
            boolean filtering = !query.isEmpty() || selectedFolder != null;
            emptyTitle.setText(filtering ? R.string.no_match_title : R.string.empty_title);
            emptyBody.setText(filtering ? R.string.no_match_body : R.string.empty_body);
        }
    }

    private void syncChips() {
        if (!folders.equals(chipFolders)) {
            chipGroup.setOnCheckedStateChangeListener(null);
            chipGroup.removeAllViews();
            addChip(null, getString(R.string.all_notes));
            for (String f : folders) addChip(f, f);
            chipFolders = new ArrayList<>(folders);
        } else {
            chipGroup.setOnCheckedStateChangeListener(null);
            for (int i = 0; i < chipGroup.getChildCount(); i++) {
                Chip c = (Chip) chipGroup.getChildAt(i);
                c.setChecked(Objects.equals(c.getTag(), selectedFolder));
            }
        }
        if (chipListener == null) {
            chipListener = (group, ids) -> {
                if (ids.isEmpty()) return;
                Chip c = group.findViewById(ids.get(0));
                selectedFolder = c == null ? null : (String) c.getTag();
                updateFolderMenu();
                applyFilter();
            };
        }
        chipGroup.setOnCheckedStateChangeListener(chipListener);
    }

    private void addChip(String folder, String label) {
        Chip chip = (Chip) LayoutInflater.from(this).inflate(R.layout.item_filter_chip, chipGroup, false);
        chip.setId(View.generateViewId());
        chip.setText(label);
        chip.setTag(folder);
        chip.setChecked(Objects.equals(folder, selectedFolder));
        chipGroup.addView(chip);
    }

    private void updateFolderMenu() {
        boolean specific = selectedFolder != null;
        toolbar.getMenu().findItem(R.id.action_rename_folder).setEnabled(specific);
        toolbar.getMenu().findItem(R.id.action_delete_folder).setEnabled(specific);
    }

    // ---------- note actions ----------

    private void openEditor(Note note) {
        Intent i = new Intent(this, EditorActivity.class);
        if (note != null) {
            i.putExtra(EditorActivity.EXTRA_FOLDER, note.folder);
            i.putExtra(EditorActivity.EXTRA_TITLE, note.title);
        } else if (selectedFolder != null) {
            i.putExtra(EditorActivity.EXTRA_DEFAULT_FOLDER, selectedFolder);
        }
        editor.launch(i);
    }

    private void copyToClipboard(String value) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("Note", value));
        // Android 13+ shows its own clipboard confirmation.
        if (Build.VERSION.SDK_INT < 33) snack(getString(R.string.copied));
    }

    private void snack(String message) {
        Snackbar.make(findViewById(R.id.root), message, Snackbar.LENGTH_SHORT).setAnchorView(fab).show();
    }

    // ---------- folder actions ----------

    private void promptNewFolder() {
        showNameDialog(R.string.dialog_new_folder, "", R.string.action_create, name -> {
            if (store.folderExists(name)) return getString(R.string.error_folder_exists);
            try { store.createFolder(name); } catch (IOException e) { return e.getMessage(); }
            selectedFolder = name;
            reload();
            return null;
        });
    }

    private void promptRenameFolder() {
        final String old = selectedFolder;
        if (old == null) return;
        showNameDialog(R.string.dialog_rename_folder, old, R.string.action_rename, name -> {
            if (name.equals(old)) return null;
            if (store.folderExists(name)) return getString(R.string.error_folder_exists);
            try { store.renameFolder(old, name); } catch (IOException e) { return e.getMessage(); }
            selectedFolder = name;
            reload();
            return null;
        });
    }

    private void confirmDeleteFolder() {
        final String name = selectedFolder;
        if (name == null) return;
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_delete_folder_title)
                .setMessage(getString(R.string.dialog_delete_folder_message, name))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.action_delete, (d, w) -> io.execute(() -> {
                    try {
                        store.deleteFolder(name);
                        runOnUiThread(() -> { selectedFolder = null; reload(); });
                    } catch (IOException e) {
                        runOnUiThread(() -> snack(e.getMessage() == null ? getString(R.string.error_generic_delete) : e.getMessage()));
                    }
                }))
                .show();
    }

    private void showNameDialog(int titleRes, String initial, int positiveRes, NameHandler handler) {
        View view = getLayoutInflater().inflate(R.layout.dialog_name, null);
        TextInputLayout layout = view.findViewById(R.id.name_layout);
        TextInputEditText input = view.findViewById(R.id.name_input);
        input.setText(initial);
        input.setSelection(initial.length());
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { layout.setError(null); }
            @Override public void afterTextChanged(Editable e) { }
        });
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(titleRes).setView(view)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(positiveRes, null).create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        dialog.setOnShowListener(d -> {
            input.requestFocus();
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String name = String.valueOf(input.getText()).trim();
                String error = NoteStore.validateName(name);
                if (error == null) error = handler.onName(name);
                if (error != null) layout.setError(error); else dialog.dismiss();
            });
        });
        dialog.show();
    }
}
