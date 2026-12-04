package com.example.noteapp;

/** Immutable snapshot of one note file: folder/title.txt */
final class Note {
    final String folder;
    final String title;
    final String body;
    final long modified;

    Note(String folder, String title, String body, long modified) {
        this.folder = folder;
        this.title = title;
        this.body = body;
        this.modified = modified;
    }

    boolean matches(String query) {
        return indexOfIgnoreCase(title, query, 0) >= 0 || indexOfIgnoreCase(body, query, 0) >= 0;
    }

    /** Case-insensitive search that keeps indexes valid for the original string. */
    static int indexOfIgnoreCase(String haystack, String needle, int from) {
        int n = needle.length();
        if (n == 0) return -1;
        for (int i = Math.max(0, from); i <= haystack.length() - n; i++) {
            if (haystack.regionMatches(true, i, needle, 0, n)) return i;
        }
        return -1;
    }
}
