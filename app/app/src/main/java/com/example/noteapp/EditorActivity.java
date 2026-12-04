package com.example.noteapp;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Menu;
import android.view.View;
import android.widget.ArrayAdapter;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class EditorActivity extends AppCompatActivity {
    static final String EXTRA_FOLDER = "folder";
    static final String EXTRA_TITLE = "title";
    static final String EXTRA_DEFAULT_FOLDER = "default_folder";

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private NoteStore store;
    private MaterialToolbar toolbar;
    private TextInputLayout titleLayout, folderLayout;
    private TextInputEditText titleInput, bodyInput;
    private MaterialAutoCompleteTextView folderInput;

    private String oldFolder, oldTitle; // null oldTitle = new note
    private List<String> folders = new ArrayList<>();
    private String baseTitle = "", baseBody = "", baseFolder = "";
    private boolean loaded = false, busy = false;

    @Override protected void onCreate(Bundle state) {
        EdgeToEdge.enable(this);
        super.onCreate(state);
        setContentView(R.layout.activity_editor);
        store = new NoteStore(getFilesDir());

        oldFolder = getIntent().getStringExtra(EXTRA_FOLDER);
        oldTitle = getIntent().getStringExtra(EXTRA_TITLE);
        final String defaultFolder = getIntent().getStringExtra(EXTRA_DEFAULT_FOLDER);
        final boolean existing = oldTitle != null;

        toolbar = findViewById(R.id.toolbar);
        titleLayout = findViewById(R.id.title_layout);
        folderLayout = findViewById(R.id.folder_layout);
        titleInput = findViewById(R.id.title_input);
        bodyInput = findViewById(R.id.body_input);
        folderInput = findViewById(R.id.folder_input);

        toolbar.setTitle(existing ? R.string.edit_note : R.string.new_note);
        toolbar.inflateMenu(R.menu.menu_editor);
        toolbar.getMenu().findItem(R.id.action_delete).setVisible(existing);
        toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        toolbar.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_save) save();
            else if (id == R.id.action_copy) copy();
            else if (id == R.id.action_delete) confirmDelete();
            else return false;
            return true;
        });
        setActionsEnabled(false);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (isDirty()) confirmDiscard(); else finish();
            }
        });

        titleInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { titleLayout.setError(null); }
            @Override public void afterTextChanged(Editable e) { }
        });

        // Keep content clear of system bars and the keyboard.
        View scroll = findViewById(R.id.editor_scroll);
        ViewCompat.setOnApplyWindowInsetsListener(scroll, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, 0, bars.right, Math.max(bars.bottom, ime.bottom));
            return insets;
        });

        final boolean fresh = state == null;
        io.execute(() -> {
            store.init();
            List<String> names = store.folderNames();
            String body = "";
            if (existing) {
                try { body = store.read(oldFolder, oldTitle); }
                catch (IOException e) {
                    runOnUiThread(() -> { snack(getString(R.string.error_generic_open)); finish(); });
                    return;
                }
            }
            final String loadedBody = body;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                folders = names;
                folderInput.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, folders));
                String chosen = existing ? oldFolder
                        : (defaultFolder != null && folders.contains(defaultFolder)) ? defaultFolder
                        : folders.isEmpty() ? "" : folders.get(0);
                baseTitle = existing ? oldTitle : "";
                baseBody = loadedBody;
                baseFolder = chosen;
                if (fresh) {
                    titleInput.setText(baseTitle);
                    bodyInput.setText(baseBody);
                    folderInput.setText(chosen, false);
                    if (!existing) titleInput.requestFocus();
                }
                loaded = true;
                setActionsEnabled(true);
            });
        });
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        io.shutdown();
    }

    private String titleText() { return String.valueOf(titleInput.getText()).trim(); }
    private String bodyText() { return String.valueOf(bodyInput.getText()); }
    private String folderText() { return String.valueOf(folderInput.getText()); }

    private boolean isDirty() {
        return loaded && (!titleText().equals(baseTitle) || !bodyText().equals(baseBody) || !folderText().equals(baseFolder));
    }

    private void setActionsEnabled(boolean enabled) {
        Menu m = toolbar.getMenu();
        m.findItem(R.id.action_save).setEnabled(enabled);
        m.findItem(R.id.action_delete).setEnabled(enabled);
    }

    private void save() {
        if (!loaded || busy) return;
        final String title = titleText(), folder = folderText(), body = bodyText();
        String error = NoteStore.validateName(title);
        if (error != null) { titleLayout.setError(error); titleInput.requestFocus(); return; }
        if (!folders.contains(folder)) { folderLayout.setError(getString(R.string.error_choose_folder)); return; }
        folderLayout.setError(null);

        busy = true;
        setActionsEnabled(false);
        io.execute(() -> {
            try {
                store.save(oldFolder, oldTitle, folder, title, body);
                runOnUiThread(() -> finishWithResult(folder));
            } catch (NoteStore.NoteExistsException e) {
                runOnUiThread(() -> { busy = false; setActionsEnabled(true); titleLayout.setError(getString(R.string.error_note_exists)); });
            } catch (IOException e) {
                runOnUiThread(() -> {
                    busy = false; setActionsEnabled(true);
                    snack(e.getMessage() == null ? getString(R.string.error_generic_save) : e.getMessage());
                });
            }
        });
    }

    private void confirmDelete() {
        if (!loaded || busy || oldTitle == null) return;
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_delete_note_title)
                .setMessage(getString(R.string.dialog_delete_note_message, oldTitle))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.action_delete, (d, w) -> {
                    busy = true;
                    setActionsEnabled(false);
                    io.execute(() -> {
                        try {
                            store.delete(oldFolder, oldTitle);
                            runOnUiThread(() -> finishWithResult(oldFolder));
                        } catch (IOException e) {
                            runOnUiThread(() -> { busy = false; setActionsEnabled(true); snack(getString(R.string.error_generic_delete)); });
                        }
                    });
                })
                .show();
    }

    private void confirmDiscard() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_discard_title)
                .setMessage(R.string.dialog_discard_message)
                .setNegativeButton(R.string.action_keep_editing, null)
                .setPositiveButton(R.string.action_discard, (d, w) -> finish())
                .show();
    }

    private void copy() {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("Note", bodyText()));
        if (Build.VERSION.SDK_INT < 33) snack(getString(R.string.copied));
    }

    private void finishWithResult(String folder) {
        setResult(RESULT_OK, new Intent().putExtra(EXTRA_FOLDER, folder));
        finish();
    }

    private void snack(String message) {
        Snackbar.make(findViewById(R.id.root), message, Snackbar.LENGTH_SHORT).show();
    }
}
