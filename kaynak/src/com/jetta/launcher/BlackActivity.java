package com.jetta.launcher;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

/** "Ekranı kapat": simsiyah ekran, parlaklık en düşük. Müzik çalmaya devam eder. Dokununca açılır. */
public class BlackActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout f = new FrameLayout(this);
        f.setBackgroundColor(0xFF000000);
        final TextView hint = Ui.text(this, "Açmak için dokun", 16, 0x59FFFFFF, Ui.regular());
        f.addView(hint, new FrameLayout.LayoutParams(-2, -2, android.view.Gravity.CENTER));
        hint.animate().alpha(0f).setStartDelay(2500).setDuration(1500).start();
        f.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        setContentView(f);
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = 0.004f;
        getWindow().setAttributes(lp);
    }

    @Override protected void onResume() {
        super.onResume();
        OverlayService.setVisible(false);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override protected void onPause() {
        OverlayService.setVisible(true);
        super.onPause();
        finish();
    }
}
