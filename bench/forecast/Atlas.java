package org.example.atlasbench;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/** A small native app with a restored scroll position, a variable hierarchy or a delayed page. */
public class Atlas extends Activity {
    private String[] labels = Choices.pages[0];
    private String[] colors = Choices.pages[1];
    private String mode = Choices.pages[2][0];
    private LinearLayout column;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(40, 180, 40, 100);
        setContentView(column);
        heading("Collections");
        if (mode.equals("restored")) {
            ScrollView list = new ScrollView(this);
            LinearLayout rows = new LinearLayout(this);
            rows.setOrientation(LinearLayout.VERTICAL);
            list.addView(rows);
            column.addView(list, new LinearLayout.LayoutParams(-1, 0, 1f));
            for (String label : labels) {
                rows.addView(button(label, v -> choose(label)), -1, 255);
            }
            list.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                public void onGlobalLayout() {
                    list.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                    list.scrollTo(0, rows.getHeight());
                }
            });
        } else {
            for (int i = 0; i < 4; i++) {
                String name = labels[i];
                column.addView(button(name, v -> open(name)));
            }
        }
    }

    private void open(String name) {
        column.removeAllViews();
        heading(name);
        if (mode.equals("delay")) {
            ProgressBar busy = new ProgressBar(this);
            column.addView(busy);
            column.postDelayed(() -> subpage(name), 480);
        } else {
            subpage(name);
        }
    }

    private void subpage(String name) {
        column.removeAllViews();
        heading(name);
        int start = mode.equals("compact") ? 8 : 4;
        for (int i = start; i < start + 4; i++) {
            String child = labels[i];
            column.addView(button(child, v -> choose(name + "/" + child)));
        }
    }

    private void heading(String name) {
        TextView title = new TextView(this);
        title.setTextSize(26);
        title.setText(name);
        title.setAccessibilityHeading(true);
        column.addView(title);
    }

    private Button button(String name, View.OnClickListener action) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setText(name);
        b.setOnClickListener(action);
        return b;
    }

    private void choose(String path) {
        column.removeAllViews();
        heading(path);
        RadioGroup group = new RadioGroup(this);
        for (String color : colors) {
            RadioButton option = new RadioButton(this);
            option.setText(color);
            option.setOnClickListener(v -> {
                try (FileOutputStream out = openFileOutput("changes", MODE_APPEND)) {
                    out.write((path + "/" + color + "\n").getBytes(StandardCharsets.UTF_8));
                } catch (java.io.IOException e) { throw new RuntimeException(e); }
            });
            group.addView(option);
        }
        column.addView(group);
    }
}
