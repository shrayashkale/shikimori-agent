package org.example.atlasbench;

import android.app.Activity;
import android.os.Bundle;
import android.widget.*;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Standalone test activity. No permissions, network or dependencies on OpenPhoneUse. */
public class Atlas extends Activity {
    private static final String[] titles = {"Workspace", "Board", "Section"};
    private String path = "";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        showPage(0, 0);
    }

    private void showPage(int page, int workspace) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 200, 40, 40);
        TextView title = new TextView(this);
        int levels = Choices.pages.length - 4;
        title.setText(page == levels ? "Badge" : page < titles.length ? titles[page] : "Folder");
        title.setTextSize(30);
        layout.addView(title);
        TextView breadcrumb = new TextView(this);
        breadcrumb.setText(path);
        layout.addView(breadcrumb);
        if (page < levels) {
            for (int j = 0; j < Choices.pages[page].length; ++j) {
                final int next = page == 0 ? j : workspace;
                String name = Choices.pages[page][j];
                Button button = new Button(this);
                button.setAllCaps(false);
                button.setText(name);
                button.setOnClickListener(v -> {
                    path += name + "/";
                    showPage(page + 1, next);
                });
                layout.addView(button);
            }
        } else {
            RadioGroup badges = new RadioGroup(this);
            for (String badge : Choices.pages[levels + workspace]) {
                RadioButton choice = new RadioButton(this);
                choice.setText(badge);
                choice.setOnClickListener(v -> save(path + badge));
                badges.addView(choice);
            }
            layout.addView(badges);
        }
        setContentView(layout);
    }

    private void save(String selection) {
        try (FileOutputStream output = openFileOutput("selection", MODE_PRIVATE)) {
            output.write(selection.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
