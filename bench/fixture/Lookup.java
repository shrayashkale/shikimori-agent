package fixture;

import android.app.Activity;
import android.os.Bundle;
import android.widget.*;
import java.nio.charset.StandardCharsets;
import java.util.Random;

/** Offline, disposable. Only this activity knows the new value. Sampling an answer requires reaching the leaf. */
public class Lookup extends Activity {
    private final String answer = Integer.toString(100000 + new Random().nextInt(900000));

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        show(0);
    }

    private void show(int page) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(42, 200, 42, 42);
        TextView title = new TextView(this);
        title.setTextSize(28);
        title.setText(page == 0 ? getApplicationInfo().loadLabel(getPackageManager()) : Choices.pages[page - 1][0]);
        layout.addView(title);
        if (page == Choices.pages.length - 1) {
            TextView text = new TextView(this);
            text.setTextSize(23);
            text.setText(Choices.pages[page][0] + ": " + answer);
            layout.addView(text);
            try (java.io.FileOutputStream out = openFileOutput("seen", MODE_PRIVATE)) {
                out.write(answer.getBytes(StandardCharsets.UTF_8));
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
        } else {
            String[] names = Choices.pages[page];
            for (int i = 0; i < names.length; i++) {
                int choice = (page * 5 + i + 2) % names.length;
                Button button = new Button(this);
                button.setAllCaps(false);
                button.setText(names[choice]);
                button.setOnClickListener(v -> {
                    if (choice == 0) show(page + 1);
                    else Toast.makeText(this, "No entries", Toast.LENGTH_SHORT).show();
                });
                layout.addView(button);
            }
        }
        setContentView(layout);
    }
}
