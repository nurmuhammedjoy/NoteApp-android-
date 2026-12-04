package com.example.noteapp;

import android.content.Context;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.format.DateUtils;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;

final class NoteAdapter extends ListAdapter<NoteAdapter.Row, NoteAdapter.Holder> {

    interface Listener {
        void onOpen(Note note);
        void onCopy(Note note);
    }

    /** A note plus the active search query (used to highlight matches). */
    static final class Row {
        final Note note;
        final String query;
        Row(Note note, String query) { this.note = note; this.query = query; }
    }

    private static final DiffUtil.ItemCallback<Row> DIFF = new DiffUtil.ItemCallback<Row>() {
        @Override public boolean areItemsTheSame(@NonNull Row a, @NonNull Row b) {
            return a.note.folder.equals(b.note.folder) && a.note.title.equals(b.note.title);
        }
        @Override public boolean areContentsTheSame(@NonNull Row a, @NonNull Row b) {
            return a.note.modified == b.note.modified
                    && a.note.body.length() == b.note.body.length()
                    && a.query.equals(b.query);
        }
    };

    private final Listener listener;

    NoteAdapter(Listener listener) {
        super(DIFF);
        this.listener = listener;
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final TextView title, preview, meta;
        final View copy;
        Holder(View v) {
            super(v);
            title = v.findViewById(R.id.note_title);
            preview = v.findViewById(R.id.note_preview);
            meta = v.findViewById(R.id.note_meta);
            copy = v.findViewById(R.id.note_copy);
        }
    }

    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_note, parent, false));
    }

    @Override public void onBindViewHolder(@NonNull Holder h, int position) {
        Row row = getItem(position);
        Note note = row.note;
        Context c = h.itemView.getContext();
        int bg = MaterialColors.getColor(h.itemView, com.google.android.material.R.attr.colorTertiaryContainer);
        int fg = MaterialColors.getColor(h.itemView, com.google.android.material.R.attr.colorOnTertiaryContainer);

        h.title.setText(highlight(note.title, row.query, bg, fg));
        String preview = excerpt(note.body, row.query);
        h.preview.setVisibility(preview.isEmpty() ? View.GONE : View.VISIBLE);
        h.preview.setText(highlight(preview, row.query, bg, fg));

        CharSequence when = DateUtils.isToday(note.modified)
                ? DateUtils.formatDateTime(c, note.modified, DateUtils.FORMAT_SHOW_TIME)
                : DateUtils.formatDateTime(c, note.modified, DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_ABBREV_MONTH);
        h.meta.setText(note.folder + "  ·  " + when);

        h.itemView.setOnClickListener(v -> listener.onOpen(note));
        h.itemView.setOnLongClickListener(v -> { listener.onCopy(note); return true; });
        h.copy.setOnClickListener(v -> listener.onCopy(note));
    }

    private static CharSequence highlight(String text, String query, int bg, int fg) {
        if (query.isEmpty() || text.isEmpty()) return text;
        SpannableString s = new SpannableString(text);
        int i = Note.indexOfIgnoreCase(text, query, 0);
        while (i >= 0) {
            int end = i + query.length();
            s.setSpan(new BackgroundColorSpan(bg), i, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            s.setSpan(new ForegroundColorSpan(fg), i, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            i = Note.indexOfIgnoreCase(text, query, end);
        }
        return s;
    }

    /** Short preview; when searching, keeps the matching passage visible. */
    static String excerpt(String body, String query) {
        String t = body.trim();
        if (t.isEmpty()) return "";
        int hit = query.isEmpty() ? -1 : Note.indexOfIgnoreCase(t, query, 0);
        if (hit < 0) return t.length() > 220 ? t.substring(0, 220) + "…" : t;
        int start = Math.max(0, hit - 45);
        while (start > 0 && !Character.isWhitespace(t.charAt(start - 1))) start--;
        int end = Math.min(t.length(), start + 220);
        return (start > 0 ? "…" : "") + t.substring(start, end) + (end < t.length() ? "…" : "");
    }
}
