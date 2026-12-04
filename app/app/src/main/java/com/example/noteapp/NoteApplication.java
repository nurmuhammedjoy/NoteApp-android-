package com.example.noteapp;

import android.app.Application;

import com.google.android.material.color.DynamicColors;

public class NoteApplication extends Application {
    @Override public void onCreate() {
        super.onCreate();
        // Material You: use the wallpaper-derived palette on Android 12+, static theme colors elsewhere.
        DynamicColors.applyToActivitiesIfAvailable(this);
    }
}
