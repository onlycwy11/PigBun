package com.iconpack.studio;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 反馈页：从「我的」页那一行「反馈」点进来。
 *
 * <p>以前这块内容（版本串 + 联系作者 + 两个按钮）是「我的」页里的一张卡片，
 * 和三个说明入口混在一起；现在统一成四行入口，卡片里的小字全撤掉，详细内容都放独立页。
 *
 * <p>诊断信息由 MainActivity 通过 Intent 传进来（要在那边才能读到图标包/配图状态），
 * 这里只负责发信和复制。
 */
public class FeedbackActivity extends Activity {

    public static final String EXTRA_DIAG = "diag";

    private SharedPreferences prefs;
    private EditText email;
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
        prefs = getSharedPreferences("studio", MODE_PRIVATE);

        diagnostics = getIntent().getStringExtra(EXTRA_DIAG);
        if (diagnostics == null) {
            diagnostics = "";
        }

        TextView version = (TextView) findViewById(R.id.fb_version);
        version.setText(getString(R.string.version_fmt, versionName()));

        email = (EditText) findViewById(R.id.fb_email);
        email.setText(prefs.getString("contact_email", getString(R.string.contact_default)));
        email.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                // 填一次就记住，下次进来还在
                prefs.edit().putString("contact_email", s == null ? "" : s.toString().trim()).apply();
            }
        });

        findViewById(R.id.fb_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        findViewById(R.id.fb_send).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                send();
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

    private void send() {
        String to = email.getText().toString().trim();
        if (TextUtils.isEmpty(to)) {
            Toast.makeText(this, getString(R.string.contact_empty), Toast.LENGTH_SHORT).show();
            return;
        }
        prefs.edit().putString("contact_email", to).apply();
        Intent mail = new Intent(Intent.ACTION_SENDTO);
        mail.setData(Uri.parse("mailto:" + to));
        mail.putExtra(Intent.EXTRA_SUBJECT, "PigBun v" + versionName() + " 反馈");
        mail.putExtra(Intent.EXTRA_TEXT, diagnostics);
        try {
            startActivity(mail);
        } catch (Throwable t) {
            copyText(to);
            Toast.makeText(this, getString(R.string.contact_no_app), Toast.LENGTH_SHORT).show();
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
