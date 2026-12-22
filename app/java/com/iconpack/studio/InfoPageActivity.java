package com.iconpack.studio;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

/**
 * 通用说明页：「使用说明 / 关于更新 / 关于PigBun」共用这一页。
 *
 * <p>正文由调用方通过 Intent 传进来（EXTRA_TITLE / EXTRA_BODY），
 * 这样「我的」页只需要放三个入口，长文案不再挤在卡片里。
 */
public class InfoPageActivity extends Activity {

    public static final String EXTRA_TITLE = "title";
    public static final String EXTRA_BODY = "body";

    public static void open(Activity from, String title, String body) {
        Intent it = new Intent(from, InfoPageActivity.class);
        it.putExtra(EXTRA_TITLE, title);
        it.putExtra(EXTRA_BODY, body);
        from.startActivity(it);
        from.overridePendingTransition(R.anim.slide_in, R.anim.slide_out);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_info_page);

        String title = getIntent().getStringExtra(EXTRA_TITLE);
        String body = getIntent().getStringExtra(EXTRA_BODY);

        TextView titleView = (TextView) findViewById(R.id.info_title);
        TextView bodyView = (TextView) findViewById(R.id.info_body);
        titleView.setText(title == null ? "" : title);
        bodyView.setText(body == null ? "" : body);

        findViewById(R.id.info_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        // 正文淡入 + 轻微上移，和图标包说明页保持同一种入场方式
        bodyView.setAlpha(0f);
        bodyView.setTranslationY(dp(10));
        bodyView.animate().alpha(1f).translationY(0f).setDuration(280).start();
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.anim.slide_in_back, R.anim.slide_out_back);
    }

    private int dp(int v) {
        return Math.round(getResources().getDisplayMetrics().density * v);
    }
}
