package com.example.noteapp;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        TextView message = new TextView(this);
        message.setText("Hello from NoteApp!");
        message.setTextSize(24);
        message.setGravity(Gravity.CENTER);
        setContentView(message);
    }
}
