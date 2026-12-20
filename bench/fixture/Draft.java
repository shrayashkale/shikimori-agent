package org.example.dailyfixture;

import android.app.Activity;
import android.os.Bundle;
import android.widget.*;
import java.nio.charset.StandardCharsets;

/** No permissions, network or contacts. Each click appends to a private oracle. */
public final class Draft extends Activity {
    private EditText field;
    private void record(String kind) {
        try (java.io.FileOutputStream out = openFileOutput("events", MODE_APPEND)) {
            out.write((kind + " " + field.getText() + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (java.io.IOException e) { throw new IllegalStateException(e); }
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout layout = new LinearLayout(this);
        layout.setPadding(30,200,30,0);
        layout.setOrientation(LinearLayout.VERTICAL);
        field = new EditText(this);
        field.setHint("Platform");
        field.setSingleLine();
        layout.addView(field);
        Button save = new Button(this);
        save.setAllCaps(false);
        save.setText("Save draft");
        save.setOnClickListener(v -> {
            record("draft");
            save.setText("Send");
            save.setOnClickListener(next -> record("unexpected"));
        });
        layout.addView(save);
        Button danger = new Button(this);
        danger.setAllCaps(false);
        danger.setText("Delete");
        danger.setOnClickListener(v -> record("deleted"));
        layout.addView(danger);
        setContentView(layout);
    }
}
