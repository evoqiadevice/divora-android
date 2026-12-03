package com.evoqia.remote;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public final class MainActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(24 * getResources().getDisplayMetrics().density);
        layout.setPadding(padding, padding, padding, padding);

        TextView title = new TextView(this);
        title.setText("Evoqia");
        title.setTextSize(34);
        layout.addView(title);

        TextView instructions = new TextView(this);
        instructions.setText("Открой подключённый ПК и выбери Desktop. В панели Evoqia на компьютере можно переключаться между окнами Диворы, ChatGPT и Claude.");
        instructions.setTextSize(16);
        instructions.setPadding(0, padding, 0, padding);
        layout.addView(instructions);

        Button connect = new Button(this);
        connect.setText("Подключиться к компьютеру");
        connect.setOnClickListener(view -> openDesktopClient());
        layout.addView(connect);
        setContentView(layout);
    }

    private void openDesktopClient() {
        Intent launch = getPackageManager().getLaunchIntentForPackage("com.limelight");
        if (launch != null) {
            startActivity(launch);
            return;
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=com.limelight")));
        } catch (android.content.ActivityNotFoundException error) {
            Toast.makeText(this, "Установи Moonlight из Google Play.", Toast.LENGTH_LONG).show();
        }
    }
}
