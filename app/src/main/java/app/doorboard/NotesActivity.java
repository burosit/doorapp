package app.doorboard;

import android.app.Activity;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** "Things to remember": one per line, typed on the tablet's own keyboard. Shown on the board. */
public class NotesActivity extends Activity {

    private EditText box;
    private Button clear;
    private boolean confirmClear;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(28), dp(16), dp(28), dp(16));

        TextView title = new TextView(this);
        title.setText("Things to remember");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        col.addView(title);

        TextView hint = new TextView(this);
        hint.setText("One thing per line. They stay on the board until you delete them here.");
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        hint.setPadding(0, dp(4), 0, dp(10));
        col.addView(hint);

        box = new EditText(this);
        box.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        box.setGravity(Gravity.TOP | Gravity.START);
        box.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        box.setHint("Take the bins out\nBuy coffee\nPost the parcel");
        box.setText(Prefs.notes(this));
        box.setSelection(box.getText().length());
        col.addView(box, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END);
        row.setPadding(0, dp(10), 0, 0);
        clear = new Button(this);
        clear.setText("Clear all");
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!confirmClear) {
                    confirmClear = true;
                    clear.setText("Tap again to clear");
                    return;
                }
                box.setText("");
                confirmClear = false;
                clear.setText("Clear all");
            }
        });
        row.addView(clear);
        Button done = new Button(this);
        done.setText("Done");
        done.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        row.addView(done);
        col.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(col);
        box.requestFocus();
    }

    @Override
    protected void onPause() {
        super.onPause();
        Prefs.setNotes(this, box.getText().toString());
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
