package com.iconpack.studio;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 反馈页：从「我的」页那一行「反馈」点进来。
 *
 * <p>以前这里是一个邮箱输入框 + 写信按钮，装了的人还得自己找邮件应用；
 * 现在改成直接跳 GitHub Issues，诊断信息照旧在这里复制。
 *
 * <p>诊断信息由 MainActivity 通过 Intent 传进来（要在那边才能读到图标包/配图状态），
 * 这里只负责打开网页和复制。
 */
public class FeedbackActivity extends Activity {

    public static final String EXTRA_DIAG = "diag";

    private String diagnostics = "";

    /** 从「我的」页打开。 */
    public static void open(Activity from, String diagnostics) {
        Intent it = new Intent(from, FeedbackActivity.class);
        it.putExtra(EXTRA_DIAG, diagnostics);
        from.startActivity(it);
        from.overridePendingTransition(R.anim.slide_in, R.anim.slide_out);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_feedback);

        diagnostics = getIntent().getStringExtra(EXTRA_DIAG);
        if (diagnostics == null) {
            diagnostics = "";
        }

        TextView version = (TextView) findViewById(R.id.fb_version);
        version.setText(getString(R.string.version_fmt, versionName()));

        findViewById(R.id.fb_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        findViewById(R.id.fb_send).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openIssues();
            }
        });
        findViewById(R.id.fb_diag).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                copyText(diagnostics);
                Toast.makeText(FeedbackActivity.this, getString(R.string.diag_copied),
                        Toast.LENGTH_SHORT).show();
            }
        });
    }

    /** 打开 GitHub Issues；没有浏览器就把地址复制出来。 */
    private void openIssues() {
        String url = getString(R.string.fb_issue_url);
        try {
            Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(web);
        } catch (Throwable t) {
            copyText(url);
            Toast.makeText(this, getString(R.string.fb_issue_no_app), Toast.LENGTH_SHORT).show();
        }
    }

    private void copyText(String text) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText(getString(R.string.diag_title), text));
        } catch (Throwable ignored) {
        }
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "?";
        }
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.anim.slide_in_back, R.anim.slide_out_back);
    }
}
