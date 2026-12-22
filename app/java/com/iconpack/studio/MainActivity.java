package com.iconpack.studio;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity implements DeskWorkspace.Listener {

    /** 电脑图标工作台取图库用：切包后 store 会换实例，所以每次都现取。 */
    public ImageStore images() {
        return store;
    }

    @Override
    public void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onDeskPacksChanged() {
        refreshDeskPackList();
    }

    private static final int REQ_PICK_IMAGES = 2001;
    private static final int REQ_IMPORT_CONFIG = 2002;
    private static final int REQ_PICK_PACK_ICON = 2003;
    private static final int REQ_PICK_FALLBACK = 2004;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final List<AppEntry> apps = new ArrayList<AppEntry>();
    private final List<AppEntry> visible = new ArrayList<AppEntry>();
    private final HashMap<String, Bitmap> thumbCache = new HashMap<String, Bitmap>();

    private ImageStore store;
    private SharedPreferences prefs;
    private PackManager packManager;
    private DeskPackManager deskManager;

    /** 配图页里的两个子页：0 = 手机图标（App 列表），1 = 电脑图标 / 指针 */
    private int p2tab = 0;

    private View page1, page2, page3, page4;
    private LinearLayout phoneHost, deskList;
    private FrameLayout deskHost;
    private TextView tabPhone, tabDesk, deskSummary;
    private DeskWorkspace deskWorkspace;
    private LinearLayout navImages, navApps, navBuild, navMe;
    private ImageView navImagesIc, navAppsIc, navBuildIc, navMeIc;
    private TextView navImagesTx, navAppsTx, navBuildTx, navMeTx;

    private GridView imageGrid;
    private TextView imageCount, imageEmpty, appsEmpty, buildStatus, appCount, headerSub;
    private ListView appList;
    private EditText packName, packAuthor, packNote, search;
    private TextView packIconStatus, packSummary, fallbackStatus, btnFallbackToggle;
    private ImageView packIconThumb;
    private Bitmap packIconBmp;
    private LinearLayout packList;
    private TextView chipRound, chipCircle, chipOrigin;
    private TextView chipAll, chipDone, chipNone;
    private TextView radiusLabel, previewHint;
    private SeekBar radiusBar;
    private RadiusPreview radiusPreview;
    private PreviewView preview;
    private ProgressBar progress;
    private View resultRow;
    private View themeRow;
    private TextView btnImport, btnBuild;
    private LinearLayout importBox;
    private ProgressBar importProgress;
    private TextView importStatus;
    private ScrollView page3Scroll;
    private LinearLayout resultManifestCard;
    private TextView resultManifest, resultManifestTitle;

    private ImageAdapter imageAdapter;
    private AppAdapter appAdapter;
    private PickAdapter pickAdapter;

    private int page = 0;
    private int shape = IconRenderer.SHAPE_ROUND;
    private float radius = IconRenderer.DEFAULT_RADIUS;
    private int filter = 0;          // 0 全部 / 1 已配 / 2 未配
    private String query = "";
    private File lastApk;
    /** 预览最多画这么多个的小图；再多就把预览开销压住，包的完整内容以实际生成为准。 */
    private static final int PREVIEW_MAX = 36;

    private int previewGen = 0;
    /** 绑定包数据时不要把控件上的临时值又写回包，避免互相覆盖。 */
    private boolean binding = false;

    private final BroadcastReceiver installReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (status == PackageInstaller.STATUS_SUCCESS) {
                toast("安装成功：回到桌面，双指捏合 →「图标」里选它");
            } else if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    try {
                        startActivity(confirm);
                    } catch (Exception ignored) {
                    }
                }
            } else {
                String msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                toast("安装未完成" + (TextUtils.isEmpty(msg) ? "" : "：" + msg));
            }
        }
    };

    // ================================================================== 生命周期

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CrashLog.install(getApplicationContext());
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences("studio", MODE_PRIVATE);
        packManager = new PackManager(this);
        deskManager = new DeskPackManager(this);
        store = new ImageStore(this, packManager.imageDirOf(packManager.current()));

        page1 = findViewById(R.id.page1);
        page2 = findViewById(R.id.page2);
        page3 = findViewById(R.id.page3);
        page4 = findViewById(R.id.page4);
        phoneHost = (LinearLayout) findViewById(R.id.phone_host);
        deskHost = (FrameLayout) findViewById(R.id.desk_host);
        tabPhone = (TextView) findViewById(R.id.tab_phone);
        tabDesk = (TextView) findViewById(R.id.tab_desk);
        deskList = (LinearLayout) findViewById(R.id.desk_list);
        deskSummary = (TextView) findViewById(R.id.desk_summary);
        deskWorkspace = new DeskWorkspace(this, deskHost, deskManager, this);

        navImages = (LinearLayout) findViewById(R.id.nav_images);
        navApps = (LinearLayout) findViewById(R.id.nav_apps);
        navBuild = (LinearLayout) findViewById(R.id.nav_build);
        navMe = (LinearLayout) findViewById(R.id.nav_me);
        navImagesIc = (ImageView) findViewById(R.id.nav_images_ic);
        navAppsIc = (ImageView) findViewById(R.id.nav_apps_ic);
        navBuildIc = (ImageView) findViewById(R.id.nav_build_ic);
        navMeIc = (ImageView) findViewById(R.id.nav_me_ic);
        navImagesTx = (TextView) findViewById(R.id.nav_images_tx);
        navAppsTx = (TextView) findViewById(R.id.nav_apps_tx);
        navBuildTx = (TextView) findViewById(R.id.nav_build_tx);
        navMeTx = (TextView) findViewById(R.id.nav_me_tx);

        imageGrid = (GridView) findViewById(R.id.image_grid);
        imageCount = (TextView) findViewById(R.id.image_count);
        imageEmpty = (TextView) findViewById(R.id.image_empty);
        appsEmpty = (TextView) findViewById(R.id.apps_empty);
        appList = (ListView) findViewById(R.id.app_list);
        appCount = (TextView) findViewById(R.id.app_count);
        packName = (EditText) findViewById(R.id.pack_name);
        packAuthor = (EditText) findViewById(R.id.pack_author);
        packNote = (EditText) findViewById(R.id.pack_note);
        packIconStatus = (TextView) findViewById(R.id.pack_icon_status);
        packIconThumb = (ImageView) findViewById(R.id.pack_icon_thumb);
        fallbackStatus = (TextView) findViewById(R.id.fallback_status);
        btnFallbackToggle = (TextView) findViewById(R.id.btn_fallback_toggle);
        packSummary = (TextView) findViewById(R.id.pack_summary);
        packList = (LinearLayout) findViewById(R.id.pack_list);
        // 反馈卡片已挪到 FeedbackActivity，「我的」页只剩四行入口
        headerSub = (TextView) findViewById(R.id.header_sub);
        search = (EditText) findViewById(R.id.search_input);
        chipRound = (TextView) findViewById(R.id.chip_round);
        chipCircle = (TextView) findViewById(R.id.chip_circle);
        chipOrigin = (TextView) findViewById(R.id.chip_origin);
        chipAll = (TextView) findViewById(R.id.chip_all);
        chipDone = (TextView) findViewById(R.id.chip_done);
        chipNone = (TextView) findViewById(R.id.chip_none);
        radiusBar = (SeekBar) findViewById(R.id.radius_bar);
        radiusLabel = (TextView) findViewById(R.id.radius_label);
        radiusPreview = (RadiusPreview) findViewById(R.id.radius_preview);
        preview = (PreviewView) findViewById(R.id.preview);
        previewHint = (TextView) findViewById(R.id.preview_hint);
        progress = (ProgressBar) findViewById(R.id.progress);
        buildStatus = (TextView) findViewById(R.id.build_status);
        resultRow = findViewById(R.id.result_row);
        themeRow = findViewById(R.id.theme_row);
        btnImport = (TextView) findViewById(R.id.btn_import);
        btnBuild = (TextView) findViewById(R.id.btn_build);
        importBox = (LinearLayout) findViewById(R.id.import_box);
        importProgress = (ProgressBar) findViewById(R.id.import_progress);
        importStatus = (TextView) findViewById(R.id.import_status);
        page3Scroll = (ScrollView) findViewById(R.id.page3);
        resultManifestCard = (LinearLayout) findViewById(R.id.result_manifest_card);
        resultManifest = (TextView) findViewById(R.id.result_manifest);
        resultManifestTitle = (TextView) findViewById(R.id.result_manifest_title);

        imageAdapter = new ImageAdapter();
        imageGrid.setAdapter(imageAdapter);
        appAdapter = new AppAdapter();
        appList.setAdapter(appAdapter);
        pickAdapter = new PickAdapter();

        findViewById(R.id.btn_import).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickImages();
            }
        });
        findViewById(R.id.btn_clear).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmClear();
            }
        });
        findViewById(R.id.btn_auto).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                autoAssign();
            }
        });
        findViewById(R.id.btn_build).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                doCheck();
            }
        });
        findViewById(R.id.btn_install).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                doInstall();
            }
        });
        findViewById(R.id.btn_export).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                doExport();
            }
        });
        findViewById(R.id.btn_share).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // 直接拉起系统分享面板，不再先弹一层只有文字的对话框
                shareApkFile();
            }
        });
        findViewById(R.id.btn_theme).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                doExportTheme();
            }
        });
        findViewById(R.id.btn_cfg_out).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                doExportConfig();
            }
        });
        findViewById(R.id.btn_cfg_in).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                doImportConfig();
            }
        });
        findViewById(R.id.btn_png).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                doExportPng();
            }
        });

        navImages.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setPage(0);
            }
        });
        navApps.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setPage(1);
            }
        });
        navBuild.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setPage(2);
            }
        });
        navMe.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setPage(3);
            }
        });

        findViewById(R.id.btn_pack_icon).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPackIconMenu();
            }
        });
        findViewById(R.id.btn_fallback_pick).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickFallback();
            }
        });
        btnFallbackToggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleFallback();
            }
        });
        findViewById(R.id.btn_new_pack).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                createPack(false);
            }
        });
        findViewById(R.id.btn_dup_pack).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                createPack(true);
            }
        });
        findViewById(R.id.btn_del_pack).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmDeletePack();
            }
        });
        // 四条入口：正文各自成页，「我的」页只留一行大字
        findViewById(R.id.me_row_usage).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                InfoPageActivity.open(MainActivity.this,
                        getString(R.string.me_usage_title), getString(R.string.me_usage_body));
            }
        });
        findViewById(R.id.me_row_update).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                InfoPageActivity.open(MainActivity.this,
                        getString(R.string.me_update_title), getString(R.string.me_update_body));
            }
        });
        findViewById(R.id.me_row_about).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                InfoPageActivity.open(MainActivity.this,
                        getString(R.string.me_about_title),
                        getString(R.string.me_about_body, versionName()));
            }
        });
        findViewById(R.id.me_row_feedback).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                FeedbackActivity.open(MainActivity.this, diagnostics());
            }
        });
        tabPhone.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showP2Tab(0);
            }
        });
        tabDesk.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showP2Tab(1);
            }
        });
        findViewById(R.id.btn_new_desk).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                createDeskPack(false);
            }
        });
        findViewById(R.id.btn_dup_desk).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                createDeskPack(true);
            }
        });
        findViewById(R.id.btn_del_desk).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmDeleteDeskPack();
            }
        });
        showP2Tab(0);

        chipRound.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setShape(IconRenderer.SHAPE_ROUND);
            }
        });
        chipCircle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setShape(IconRenderer.SHAPE_CIRCLE);
            }
        });
        chipOrigin.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setShape(IconRenderer.SHAPE_ORIGIN);
            }
        });

        chipAll.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setFilter(0);
            }
        });
        chipDone.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setFilter(1);
            }
        });
        chipNone.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setFilter(2);
            }
        });

        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                query = s == null ? "" : s.toString().trim().toLowerCase(Locale.US);
                rebuildVisible();
            }
        });

        radiusBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int value, boolean fromUser) {
                radiusLabel.setText(String.valueOf(12 + value) + "%");
                if (radiusPreview != null) {
                    // 拖动时示例方块跟着变，不用等松手
                    radiusPreview.setFraction((12 + value) / 100f);
                    radiusPreview.setShape(IconRenderer.SHAPE_ROUND);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
                radius = (12 + sb.getProgress()) / 100f;
                persistPack();
                refreshPreview();
            }
        });

        appList.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < visible.size()) {
                    showPicker(visible.get(position));
                }
            }
        });
        appList.setOnItemLongClickListener(new android.widget.AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < visible.size()) {
                    showAdjust(visible.get(position));
                    return true;
                }
                return false;
            }
        });

        IntentFilter filterIntent = new IntentFilter(Installer.ACTION_COMMIT);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(installReceiver, filterIntent, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(installReceiver, filterIntent);
        }

        setPage(0);
        setFilter(0);
        bindPack();
        refreshImages();
        refreshPreview();
        loadAppsAsync();
        showLastCrash();
    }

    private void showLastCrash() {
        final String trace = CrashLog.take(this);
        if (trace == null) {
            return;
        }
        try {
            new AlertDialog.Builder(this)
                    .setTitle("上次运行出错了")
                    .setMessage(trace)
                    .setPositiveButton("知道了", null)
                    .show();
        } catch (Throwable ignored) {
        }
    }

    private View safeInflate(int layout, ViewGroup parent) {
        try {
            return LayoutInflater.from(MainActivity.this).inflate(layout, parent, false);
        } catch (Throwable t) {
            return null;
        }
    }

    @Override
    protected void onPause() {
        try {
            saveAssignments();
            persistPack();
        } catch (Throwable ignored) {
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        try {
            unregisterReceiver(installReceiver);
        } catch (Exception ignored) {
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (page == 1 && p2tab == 1) {
            showP2Tab(0);
            return;
        }
        if (page > 0) {
            setPage(page - 1);
        } else {
            super.onBackPressed();
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    // ================================================================== 页面切换

    private void setPage(int p) {
        page = p;
        page1.setVisibility(p == 0 ? View.VISIBLE : View.GONE);
        page2.setVisibility(p == 1 ? View.VISIBLE : View.GONE);
        page3.setVisibility(p == 2 ? View.VISIBLE : View.GONE);
        page4.setVisibility(p == 3 ? View.VISIBLE : View.GONE);

        styleNav(navImages, navImagesIc, navImagesTx, p == 0);
        styleNav(navApps, navAppsIc, navAppsTx, p == 1);
        styleNav(navBuild, navBuildIc, navBuildTx, p == 2);
        styleNav(navMe, navMeIc, navMeTx, p == 3);

        if (p == 1) {
            showP2Tab(p2tab);
            if (p2tab == 0 && !prefs.getBoolean("hint_adjust", false)) {
                prefs.edit().putBoolean("hint_adjust", true).apply();
                toast("提示：长按某个 App 可以微调缩放 / 位置 / 旋转");
            }
        } else if (p == 2) {
            refreshPreview();
        } else if (p == 3) {
            persistPack();
            refreshPackList();
            refreshDeskPackList();
        }
    }

    /** 配图页的两个子页：手机图标（App 配图）/ 电脑图标与指针。导航永远停在「配图」。 */
    private void showP2Tab(int t) {
        p2tab = t;
        phoneHost.setVisibility(t == 0 ? View.VISIBLE : View.GONE);
        deskHost.setVisibility(t == 1 ? View.VISIBLE : View.GONE);
        styleTab(tabPhone, t == 0);
        styleTab(tabDesk, t == 1);
        if (t == 0) {
            rebuildVisible();
        } else {
            deskWorkspace.show();
        }
    }

    private void styleTab(TextView v, boolean on) {
        if (v == null) {
            return;
        }
        v.setBackgroundResource(on ? R.drawable.bg_mode_on : 0);
        v.setTextColor(getResources().getColor(on ? R.color.on_brand : R.color.sub));
        v.setTypeface(null, on ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
    }

    private void styleNav(LinearLayout box, ImageView ic, TextView tx, boolean on) {
        box.setBackgroundResource(on ? R.drawable.bg_nav_on : 0);
        int color = getResources().getColor(on ? R.color.on_brand : R.color.sub);
        ic.setColorFilter(color);
        tx.setTextColor(color);
    }

    private void setShape(int s) {
        shape = s;
        radiusBar.setEnabled(s == IconRenderer.SHAPE_ROUND);
        radiusBar.setAlpha(s == IconRenderer.SHAPE_ROUND ? 1f : 0.4f);
        if (radiusPreview != null) {
            radiusPreview.setShape(s);
            radiusPreview.setFraction(radius);
        }
        styleChip(chipRound, s == IconRenderer.SHAPE_ROUND);
        styleChip(chipCircle, s == IconRenderer.SHAPE_CIRCLE);
        styleChip(chipOrigin, s == IconRenderer.SHAPE_ORIGIN);
        persistPack();
        refreshPreview();
    }

    private void setFilter(int f) {
        filter = f;
        styleChip(chipAll, f == 0);
        styleChip(chipDone, f == 1);
        styleChip(chipNone, f == 2);
        rebuildVisible();
    }

    private void styleChip(TextView v, boolean on) {
        v.setBackgroundResource(on ? R.drawable.bg_chip_on : R.drawable.bg_chip);
        v.setTextColor(getResources().getColor(on ? R.color.on_brand : R.color.sub));
    }

    // ================================================================== 图片

    /** 清空前必须让用户看清后果：会删多少张图、清掉多少个 App 的配图。 */
    private void confirmClear() {
        final int imgs = store.items().size();
        final int assigned = assignedCount();
        if (imgs == 0 && assigned == 0) {
            toast(getString(R.string.clear_nothing));
            return;
        }
        String msg = assigned > 0
                ? getString(R.string.clear_msg_both, imgs, assigned)
                : getString(R.string.clear_msg_images, imgs);
        new AlertDialog.Builder(this)
                .setTitle(R.string.clear_title)
                .setMessage(msg)
                .setNegativeButton("取消", null)
                .setPositiveButton(R.string.clear_action, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        store.clear();
                        thumbCache.clear();
                        for (AppEntry e : apps) {
                            e.imageId = null;
                        }
                        saveAssignments();
                        refreshImages();
                        refreshPreview();
                        toast(getString(R.string.clear_done));
                    }
                })
                .show();
    }

    private void pickImages() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try {
            startActivityForResult(intent, REQ_PICK_IMAGES);
        } catch (Exception e) {
            toast("找不到可用的文件选择器");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) {
            return;
        }
        if (requestCode == REQ_IMPORT_CONFIG) {
            applyConfigFrom(data.getData());
            return;
        }
        if (requestCode == REQ_PICK_PACK_ICON) {
            if (data.getData() != null) {
                setPackIcon(data.getData());
            }
            return;
        }
        if (requestCode == REQ_PICK_FALLBACK) {
            if (data.getData() != null) {
                setFallback(data.getData());
            }
            return;
        }
        if (requestCode != REQ_PICK_IMAGES) {
            return;
        }
        final List<Uri> uris = new ArrayList<Uri>();
        ClipData clip = data.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); i++) {
                uris.add(clip.getItemAt(i).getUri());
            }
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        if (uris.isEmpty()) {
            return;
        }
        startImport(uris);
    }

    /** 导入时就地反馈：进度条 + 「正在导入 3/30」，失败数量单独统计，不再写到「生成」页。 */
    private void startImport(final List<Uri> uris) {
        final int total = uris.size();
        importBox.setVisibility(View.VISIBLE);
        importProgress.setVisibility(View.VISIBLE);
        importProgress.setProgress(0);
        importStatus.setTextColor(getResources().getColor(R.color.ink_2));
        importStatus.setText(getString(R.string.import_preparing, total));
        btnImport.setEnabled(false);
        btnImport.setText(R.string.btn_import_busy);

        new Thread(new Runnable() {
            @Override
            public void run() {
                int ok = 0;
                int fail = 0;
                String firstErr = null;
                for (int i = 0; i < total; i++) {
                    try {
                        if (store.add(MainActivity.this, uris.get(i)) != null) {
                            ok++;
                        } else {
                            fail++;
                        }
                    } catch (Throwable t) {
                        fail++;
                        if (firstErr == null) {
                            firstErr = t.getClass().getSimpleName()
                                    + (t.getMessage() == null ? "" : "：" + t.getMessage());
                        }
                    }
                    final int done = i + 1;
                    final int okNow = ok;
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            importProgress.setProgress((int) (done * 100L / total));
                            importStatus.setText(getString(R.string.import_progress, done, total, okNow));
                        }
                    });
                }
                final int okFinal = ok;
                final int failFinal = fail;
                final String errFinal = firstErr;
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        refreshImages();
                        btnImport.setEnabled(true);
                        btnImport.setText(R.string.btn_import);
                        if (failFinal == 0) {
                            importStatus.setText("");
                            importProgress.setProgress(100);
                            importBox.setVisibility(View.GONE);
                            toast(getString(R.string.import_ok, okFinal));
                        } else if (okFinal > 0) {
                            // 部分成功：把摘要留在页面上，用户能看清差了几张
                            importProgress.setVisibility(View.GONE);
                            importStatus.setText(getString(R.string.import_partial, okFinal, failFinal));
                            importStatus.setTextColor(getResources().getColor(R.color.warning));
                            toast(getString(R.string.import_partial, okFinal, failFinal));
                        } else {
                            importProgress.setVisibility(View.GONE);
                            importStatus.setText(getString(R.string.import_failed,
                                    errFinal == null ? "图片无法读取" : errFinal));
                            importStatus.setTextColor(getResources().getColor(R.color.danger));
                            toast(getString(R.string.import_failed,
                                    errFinal == null ? "图片无法读取" : errFinal));
                        }
                    }
                });
            }
        }).start();
    }

    private void refreshImages() {
        imageAdapter.notifyDataSetChanged();
        int n = store.items().size();
        imageCount.setText(n == 0 ? getString(R.string.images_none)
                : ("已导入 " + n + " 张 · 已配 " + assignedCount() + " 个"));
        boolean empty = n == 0;
        imageEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        imageGrid.setVisibility(empty ? View.GONE : View.VISIBLE);
        appAdapter.notifyDataSetChanged();
        updateAppCount();
        updateHeader();
    }

    private int assignedCount() {
        int c = 0;
        for (AppEntry e : apps) {
            if (!TextUtils.isEmpty(e.imageId)) {
                c++;
            }
        }
        return c;
    }

    private Bitmap thumb(File f, int sample) {
        String key = f.getAbsolutePath() + "#" + sample;
        Bitmap b = thumbCache.get(key);
        if (b != null) {
            return b;
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        b = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        if (b != null) {
            if (thumbCache.size() > 80) {
                thumbCache.clear();
            }
            thumbCache.put(key, b);
        }
        return b;
    }

    private class ImageAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return store.items().size();
        }

        @Override
        public Object getItem(int position) {
            return store.items().get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(final int position, View convertView, ViewGroup parent) {
            if (position < 0 || position >= store.items().size()) {
                return new View(MainActivity.this);
            }
            final ImageStore.ImageItem item = store.items().get(position);
            View v = convertView;
            if (v == null) {
                v = safeInflate(R.layout.item_image, parent);
            }
            ImageView img = v == null ? null : (ImageView) v.findViewById(R.id.thumb);
            if (img == null) {
                ImageView fallback = new ImageView(MainActivity.this);
                fallback.setScaleType(ImageView.ScaleType.CENTER_CROP);
                Bitmap fb = thumb(item.file, 3);
                if (fb != null) {
                    fallback.setImageBitmap(fb);
                }
                return fallback;
            }
            Bitmap b = thumb(item.file, 3);
            if (b != null) {
                img.setImageBitmap(b);
            } else {
                img.setImageDrawable(null);
            }
            v.findViewById(R.id.del).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View x) {
                    for (AppEntry e : apps) {
                        if (item.id.equals(e.imageId)) {
                            e.imageId = null;
                        }
                    }
                    saveAssignments();
                    store.remove(item);
                    thumbCache.clear();
                    refreshImages();
                    refreshPreview();
                }
            });
            return v;
        }
    }

    // ================================================================== App 列表

    private void loadAppsAsync() {
        appsEmpty.setVisibility(apps.isEmpty() ? View.VISIBLE : View.GONE);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<AppEntry> loaded = new ArrayList<AppEntry>();
                try {
                    android.content.pm.PackageManager pm = getPackageManager();
                    Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                    List<ResolveInfo> list = pm.queryIntentActivities(main, 0);
                    String self = getPackageName();
                    for (ResolveInfo ri : list) {
                        if (ri.activityInfo == null) {
                            continue;
                        }
                        String pkg = ri.activityInfo.packageName;
                        if (self.equals(pkg)) {
                            continue;
                        }
                        CharSequence label = ri.loadLabel(pm);
                        android.graphics.drawable.Drawable icon = null;
                        try {
                            icon = ri.loadIcon(pm);
                        } catch (Throwable ignored) {
                        }
                        loaded.add(new AppEntry(label == null ? pkg : label.toString(),
                                pkg, ri.activityInfo.name, icon));
                    }
                    final Collator collator = Collator.getInstance(Locale.CHINA);
                    Collections.sort(loaded, new Comparator<AppEntry>() {
                        @Override
                        public int compare(AppEntry a, AppEntry b) {
                            return collator.compare(a.label, b.label);
                        }
                    });
                } catch (Throwable ignored) {
                }
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        apps.clear();
                        apps.addAll(loaded);
                        applyAssignments();
                        appsEmpty.setText(getString(R.string.toast_no_app));
                        appsEmpty.setVisibility(apps.isEmpty() ? View.VISIBLE : View.GONE);
                        appList.setVisibility(apps.isEmpty() ? View.GONE : View.VISIBLE);
                        rebuildVisible();
                        refreshImages();
                    }
                });
            }
        }).start();
    }

    private void rebuildVisible() {
        visible.clear();
        for (AppEntry e : apps) {
            boolean assigned = !TextUtils.isEmpty(e.imageId);
            if (filter == 1 && !assigned) {
                continue;
            }
            if (filter == 2 && assigned) {
                continue;
            }
            if (query.length() > 0) {
                String hay = (e.label + " " + e.pkg).toLowerCase(Locale.US);
                if (!hay.contains(query)) {
                    continue;
                }
            }
            visible.add(e);
        }
        appAdapter.notifyDataSetChanged();
        updateAppCount();
    }

    private void updateAppCount() {
        if (appCount == null) {
            return;
        }
        if (apps.isEmpty()) {
            appCount.setText("");
        } else {
            appCount.setText("已配 " + assignedCount() + " / 共 " + apps.size());
        }
    }

    private void applyAssignments() {
        String data = prefs.getString(packManager.current().assignKey(), "");
        if (TextUtils.isEmpty(data)) {
            return;
        }
        for (String line : data.split("\n")) {
            String[] parts = line.split("\t");
            if (parts.length < 2 || TextUtils.isEmpty(parts[1])) {
                continue;
            }
            for (AppEntry e : apps) {
                if (e.key().equals(parts[0])) {
                    e.imageId = parts[1];
                    if (parts.length >= 6) {
                        try {
                            e.scale = Float.parseFloat(parts[2]);
                            e.dx = Float.parseFloat(parts[3]);
                            e.dy = Float.parseFloat(parts[4]);
                            e.rot = Float.parseFloat(parts[5]);
                        } catch (Exception ignored) {
                        }
                    }
                    break;
                }
            }
        }
    }

    private void saveAssignments() {
        StringBuilder sb = new StringBuilder();
        for (AppEntry e : apps) {
            if (TextUtils.isEmpty(e.imageId)) {
                continue;
            }
            sb.append(e.key()).append('\t').append(e.imageId)
                    .append('\t').append(e.scale)
                    .append('\t').append(e.dx)
                    .append('\t').append(e.dy)
                    .append('\t').append(e.rot)
                    .append('\n');
        }
        prefs.edit().putString(packManager.current().assignKey(), sb.toString()).apply();
        updateAppCount();
        updateFallbackUi();
    }

    private void autoAssign() {
        if (store.items().isEmpty()) {
            toast(getString(R.string.toast_need_image));
            return;
        }
        int cursor = 0;
        int filled = 0;
        for (AppEntry e : apps) {
            if (!TextUtils.isEmpty(e.imageId)) {
                continue;
            }
            e.imageId = store.items().get(cursor % store.items().size()).id;
            cursor++;
            filled++;
        }
        saveAssignments();
        rebuildVisible();
        refreshPreview();
        toast(filled == 0 ? "所有 App 都已配好图" : "已自动分配 " + filled + " 个，长按可微调");
    }

    private void showPicker(final AppEntry app) {
        if (store.items().isEmpty()) {
            toast(getString(R.string.toast_need_image));
            return;
        }
        View content = LayoutInflater.from(this).inflate(R.layout.view_pick, null);
        GridView grid = (GridView) content.findViewById(R.id.pick_grid);
        grid.setAdapter(pickAdapter);
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(app.label)
                .setView(content)
                .setNegativeButton("取消", null)
                .setNeutralButton("清除", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        app.imageId = null;
                        app.scale = 1f;
                        app.dx = 0f;
                        app.dy = 0f;
                        app.rot = 0f;
                        saveAssignments();
                        rebuildVisible();
                        refreshPreview();
                    }
                })
                .create();
        grid.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                app.imageId = store.items().get(position).id;
                saveAssignments();
                rebuildVisible();
                refreshPreview();
                dialog.dismiss();
            }
        });
        dialog.show();
    }

    private class PickAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return store.items().size();
        }

        @Override
        public Object getItem(int position) {
            return store.items().get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            if (position < 0 || position >= store.items().size()) {
                return new View(MainActivity.this);
            }
            View v = convertView;
            if (v == null) {
                v = safeInflate(R.layout.item_pick, parent);
            }
            ImageView img = v == null ? null : (ImageView) v.findViewById(R.id.pick_thumb);
            Bitmap b = thumb(store.items().get(position).file, 4);
            if (img == null) {
                ImageView fallback = new ImageView(MainActivity.this);
                fallback.setScaleType(ImageView.ScaleType.CENTER_CROP);
                if (b != null) {
                    fallback.setImageBitmap(b);
                }
                return fallback;
            }
            if (b != null) {
                img.setImageBitmap(b);
            } else {
                img.setImageDrawable(null);
            }
            return v;
        }
    }

    private class AppAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return visible.size();
        }

        @Override
        public Object getItem(int position) {
            return visible.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            if (position < 0 || position >= visible.size()) {
                return new View(MainActivity.this);
            }
            View v = convertView;
            if (v == null) {
                v = safeInflate(R.layout.item_app, parent);
            }
            if (v == null || v.findViewById(R.id.app_name) == null) {
                TextView fallback = new TextView(MainActivity.this);
                fallback.setText(visible.get(position).label);
                fallback.setPadding(dp(30), dp(20), dp(30), dp(20));
                return fallback;
            }
            AppEntry e = visible.get(position);
            ImageView icon = (ImageView) v.findViewById(R.id.app_icon);
            TextView name = (TextView) v.findViewById(R.id.app_name);
            TextView pkg = (TextView) v.findViewById(R.id.app_pkg);
            TextView state = (TextView) v.findViewById(R.id.app_state);

            name.setText(e.label);
            pkg.setText(e.pkg);
            if (!TextUtils.isEmpty(e.imageId)) {
                ImageStore.ImageItem item = store.byId(e.imageId);
                Bitmap b = item == null ? null : thumb(item.file, 4);
                if (b != null) {
                    icon.setImageBitmap(b);
                } else {
                    icon.setImageDrawable(e.icon);
                }
                state.setText(getString(R.string.assign_done));
                state.setTextColor(getResources().getColor(R.color.primary));
            } else {
                icon.setImageDrawable(e.icon);
                state.setText(getString(R.string.assign_none));
                state.setTextColor(getResources().getColor(R.color.sub));
            }
            return v;
        }
    }

    // ================================================================== 单图标微调

    private void showAdjust(final AppEntry app) {
        if (TextUtils.isEmpty(app.imageId)) {
            toast("先给它配一张图，再来微调");
            return;
        }
        final ImageStore.ImageItem item = store.byId(app.imageId);
        if (item == null) {
            toast("这张图片已丢失，请重新配图");
            return;
        }

        final float[] t = {app.scale, app.dx, app.dy, app.rot};

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(12), dp(20), 0);

        final ImageView pv = new ImageView(this);
        LinearLayout.LayoutParams pvlp = new LinearLayout.LayoutParams(dp(88), dp(88));
        pvlp.gravity = Gravity.CENTER_HORIZONTAL;
        pv.setLayoutParams(pvlp);
        box.addView(pv);

        final Bitmap src;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 2;
            src = BitmapFactory.decodeFile(item.file.getAbsolutePath(), o);
        } catch (Throwable e) {
            toast("图片读取失败");
            return;
        }

        final Runnable render = new Runnable() {
            @Override
            public void run() {
                if (src == null) {
                    return;
                }
                try {
                    Bitmap b = IconRenderer.render(src, dp(88), shape, radius, t[0], t[1], t[2], t[3]);
                    pv.setImageBitmap(b);
                } catch (Throwable ignored) {
                }
            }
        };

        addSlider(box, "缩放", 50, 150, Math.round(app.scale * 100), t, 0, 100f, "%", render);
        addSlider(box, "左右", -20, 20, Math.round(app.dx * 100), t, 1, 100f, "%", render);
        addSlider(box, "上下", -20, 20, Math.round(app.dy * 100), t, 2, 100f, "%", render);
        addSlider(box, "旋转", -180, 180, Math.round(app.rot), t, 3, 1f, "°", render);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(app.label)
                .setView(box)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        app.scale = t[0];
                        app.dx = t[1];
                        app.dy = t[2];
                        app.rot = t[3];
                        saveAssignments();
                        rebuildVisible();
                        refreshPreview();
                    }
                })
                .setNeutralButton("重置", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        app.scale = 1f;
                        app.dx = 0f;
                        app.dy = 0f;
                        app.rot = 0f;
                        saveAssignments();
                        rebuildVisible();
                        refreshPreview();
                    }
                })
                .setNegativeButton("取消", null)
                .create();

        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface d) {
                if (src != null) {
                    src.recycle();
                }
            }
        });
        dialog.show();
        render.run();
    }

    /** 数值滑杆：idx 是写入 target 的位置，factor 把滑杆值换算成渲染参数。 */
    private void addSlider(LinearLayout parent, final String title, final int min, final int max,
                           int cur, final float[] target, final int idx, final float factor,
                           final String unit, final Runnable onChange) {
        final TextView label = new TextView(this);
        label.setTextColor(getResources().getColor(R.color.sub));
        label.setTextSize(12);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(idx == 0 ? 14 : 8);
        label.setLayoutParams(lp);
        parent.addView(label);

        final SeekBar bar = new SeekBar(this);
        bar.setMax(max - min);
        bar.setProgress(Math.max(0, Math.min(max - min, cur - min)));
        parent.addView(bar);

        label.setText(title + "：" + cur + unit);
        target[idx] = cur / factor;

        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int value, boolean fromUser) {
                int v = min + value;
                label.setText(title + "：" + v + unit);
                target[idx] = v / factor;
                if (fromUser) {
                    onChange.run();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });
    }

    // ================================================================== 实时预览

    private List<AppEntry> collectAssigned() {
        List<AppEntry> list = new ArrayList<AppEntry>();
        for (AppEntry e : apps) {
            if (!TextUtils.isEmpty(e.imageId)) {
                list.add(e);
            }
        }
        return list;
    }

    private void refreshPreview() {
        final int gen = ++previewGen;
        final List<AppEntry> list = collectAssigned();
        final int shapeNow = shape;
        final float radiusNow = radius;
        final int size = dp(72);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<Bitmap> bmps = new ArrayList<Bitmap>();
                int n = Math.min(PREVIEW_MAX, list.size());
                for (int i = 0; i < n; i++) {
                    AppEntry e = list.get(i);
                    ImageStore.ImageItem item = store.byId(e.imageId);
                    if (item == null || !item.file.exists()) {
                        continue;
                    }
                    Bitmap src = null;
                    try {
                        BitmapFactory.Options o = new BitmapFactory.Options();
                        o.inSampleSize = 2;
                        src = BitmapFactory.decodeFile(item.file.getAbsolutePath(), o);
                        if (src != null) {
                            bmps.add(IconRenderer.render(src, size, shapeNow, radiusNow,
                                    e.scale, e.dx, e.dy, e.rot));
                        }
                    } catch (Throwable ignored) {
                    } finally {
                        if (src != null) {
                            src.recycle();
                        }
                    }
                }
                final int total = list.size();
                // 圆角示例用「自己配过图的 App」里随机挑一个，看着才有真实感
                Bitmap sample = null;
                if (!list.isEmpty()) {
                    try {
                        AppEntry pick = list.get((int) (Math.random() * list.size()));
                        ImageStore.ImageItem item = store.byId(pick.imageId);
                        if (item != null && item.file.exists()) {
                            BitmapFactory.Options o = new BitmapFactory.Options();
                            o.inSampleSize = 2;
                            sample = BitmapFactory.decodeFile(item.file.getAbsolutePath(), o);
                        }
                    } catch (Throwable ignored) {
                    }
                }
                final Bitmap sampleBmp = sample;
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        if (radiusPreview != null) {
                            radiusPreview.setSource(sampleBmp);
                            // setSource 内部已另存一份，这边可以回收
                            if (sampleBmp != null && !sampleBmp.isRecycled()) {
                                sampleBmp.recycle();
                            }
                        }
                        if (gen != previewGen) {
                            return;
                        }
                        preview.setIcons(bmps);
                        if (total == 0) {
                            previewHint.setText("还没配图");
                        } else if (total > PREVIEW_MAX) {
                            previewHint.setText("共 " + total + " 个 · 可上下滑动（这里画前 "
                                    + PREVIEW_MAX + " 个）");
                        } else if (total > 9) {
                            previewHint.setText("共 " + total + " 个 · 可上下滑动");
                        } else {
                            previewHint.setText("共 " + total + " 个");
                        }
                    }
                });
            }
        }).start();
    }

    // ================================================================== 生成

    /** 生成前体检：先告诉用户会缺什么、会不会覆盖，再决定是否继续。 */
    private void doCheck() {
        if (store.items().isEmpty()) {
            toast(getString(R.string.toast_need_image));
            return;
        }
        final List<PackBuilder.Assign> assigns = collectAssignsWithFallback();
        if (assigns.isEmpty()) {
            toast(getString(R.string.toast_need_assign));
            return;
        }
        List<String> unassigned = new ArrayList<String>();
        for (AppEntry e : apps) {
            if (TextUtils.isEmpty(e.imageId)) {
                unassigned.add(e.label);
            }
        }
        StringBuilder sb = new StringBuilder();
        sb.append("将生成 ").append(assigns.size()).append(" 个图标。");
        PackManager.Pack curPack = packManager.current();
        if (curPack.fallbackOn && hasFallbackImage() && !unassigned.isEmpty()) {
            sb.append("\n").append(getString(R.string.check_fallback,
                    Math.min(unassigned.size(), Math.max(0, 512 - collectAssigns().size()))));
            if (collectAssigns().size() + unassigned.size() > 512) {
                sb.append("\n").append(getString(R.string.check_fallback_capped));
            }
        } else if (!unassigned.isEmpty()) {
            sb.append("\n未配图 ").append(unassigned.size()).append(" 个（保持系统图标）：");
            for (int i = 0; i < Math.min(5, unassigned.size()); i++) {
                sb.append(i == 0 ? "" : "、").append(unassigned.get(i));
            }
            if (unassigned.size() > 5) {
                sb.append(" 等");
            }
        }
        if (assigns.size() > 512) {
            sb.append("\n注意：超过 512 个会超出单包上限，多余的会被丢弃。");
        }
        int oldPacks = installedGeneratedPacks();
        if (oldPacks > 0) {
            sb.append("\n手机上已经装了 ").append(oldPacks)
                    .append(" 个之前生成的图标包。这次的包名是新的，会和它们并存、不覆盖；")
                    .append("桌面图标包列表里会多出一条，用哪个选哪个就行。");
        }
        new AlertDialog.Builder(this)
                .setTitle("生成前检查")
                .setMessage(sb.toString())
                .setPositiveButton("继续生成", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        startBuild(assigns);
                    }
                })
                .setNegativeButton("再改改", null)
                .show();
    }

    /**
     * 之前生成过的图标包还装着几个。
     *
     * <p>现在每次生成的包名都不一样（见 PackagePatcher），所以不能再按固定包名判断"是否已装"，
     * 改成按前缀数一遍：这样既能告诉用户"这次是并存不是覆盖"，也能提示他清理旧包。
     */
    private int installedGeneratedPacks() {
        int n = 0;
        try {
            for (android.content.pm.PackageInfo pi : getPackageManager().getInstalledPackages(0)) {
                if (pi.packageName != null && pi.packageName.startsWith("com.iconpack.studio.p")) {
                    n++;
                }
            }
        } catch (Throwable ignored) {
        }
        return n;
    }

    private List<PackBuilder.Assign> collectAssigns() {
        List<PackBuilder.Assign> assigns = new ArrayList<PackBuilder.Assign>();
        for (AppEntry e : apps) {
            if (TextUtils.isEmpty(e.imageId)) {
                continue;
            }
            ImageStore.ImageItem item = store.byId(e.imageId);
            if (item != null && item.file.exists()) {
                PackBuilder.Assign a = new PackBuilder.Assign(e.pkg, e.cls, e.label, item.file);
                a.scale = e.scale;
                a.dx = e.dx;
                a.dy = e.dy;
                a.rot = e.rot;
                assigns.add(a);
            }
        }
        return assigns;
    }

    /** 已配图的 App + （开关打开时）用通用图补齐未配图的 App。 */
    private List<PackBuilder.Assign> collectAssignsWithFallback() {
        List<PackBuilder.Assign> assigns = collectAssigns();
        PackManager.Pack p = packManager.current();
        if (!p.fallbackOn || !hasFallbackImage()) {
            return assigns;
        }
        File fb = new File(p.fallbackPath);
        for (AppEntry e : apps) {
            if (!TextUtils.isEmpty(e.imageId)) {
                continue;
            }
            if (assigns.size() >= 512) {
                break;
            }
            assigns.add(new PackBuilder.Assign(e.pkg, e.cls, e.label, fb));
        }
        return assigns;
    }

    private void startBuild(final List<PackBuilder.Assign> assigns) {
        String raw = packName.getText().toString().trim();
        final String finalName = raw.isEmpty() ? "我的图标包" : raw;
        final String finalAuthor = packAuthor.getText().toString().trim();
        final String finalNote = packNote == null ? "" : packNote.getText().toString().trim();
        final int finalShape = shape;
        final float finalRadius = radius;
        packName.setText(finalName);
        persistPack();
        final File finalIcon = packManager.iconFileOf(packManager.current());

        progress.setVisibility(View.VISIBLE);
        progress.setProgress(0);
        resultRow.setVisibility(View.GONE);
        themeRow.setVisibility(View.GONE);
        resultManifestCard.setVisibility(View.GONE);
        final String manifest = buildManifestText(assigns);
        buildStatus.setTextColor(getResources().getColor(R.color.ink_2));
        buildStatus.setText("准备生成 " + assigns.size() + " 个图标…");
        btnBuild.setEnabled(false);
        btnBuild.setText(R.string.btn_build_running);

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    File out = PackBuilder.build(MainActivity.this, assigns, finalName,
                            finalShape, finalRadius, finalIcon, finalAuthor, finalNote,
                            new PackBuilder.Progress() {
                                @Override
                                public void onProgress(final int percent, final String message) {
                                    ui.post(new Runnable() {
                                        @Override
                                        public void run() {
                                            progress.setProgress(percent);
                                            buildStatus.setText(message);
                                        }
                                    });
                                }
                            });
                    lastApk = out;
                    final long kb = out.length() / 1024;
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            progress.setProgress(100);
                            progress.setVisibility(View.GONE);
                            btnBuild.setEnabled(true);
                            btnBuild.setText(R.string.btn_build);
                            buildStatus.setTextColor(getResources().getColor(R.color.ink));
                            buildStatus.setText(getString(R.string.build_ready, assigns.size(), kb + " KB"));
                            resultRow.setVisibility(View.VISIBLE);
                            themeRow.setVisibility(View.VISIBLE);
                            resultManifestTitle.setText("这个包里包含 " + assigns.size() + " 个图标");
                            resultManifest.setText(manifest);
                            resultManifestCard.setVisibility(View.VISIBLE);
                            // 结果按钮在长页面下方，主动滚过去，避免用户以为没生成
                            ui.post(new Runnable() {
                                @Override
                                public void run() {
                                    page3Scroll.smoothScrollTo(0, resultRow.getTop());
                                }
                            });
                        }
                    });
                } catch (final Throwable t) {
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            progress.setVisibility(View.GONE);
                            btnBuild.setEnabled(true);
                            btnBuild.setText(R.string.btn_build);
                            buildStatus.setTextColor(getResources().getColor(R.color.danger));
                            buildStatus.setText("生成失败：" + t.getClass().getSimpleName()
                                    + (t.getMessage() == null ? "" : " · " + t.getMessage()));
                        }
                    });
                }
            }
        }).start();
    }

    /** 生成后给人看的清单：序号 + App 名 + 包名，方便核对到底打进去了哪些图标。 */
    private static String buildManifestText(List<PackBuilder.Assign> list) {
        StringBuilder sb = new StringBuilder();
        int i = 1;
        for (PackBuilder.Assign a : list) {
            String label = a.label == null ? "" : a.label.trim();
            if (label.isEmpty()) {
                label = a.pkg;
            }
            sb.append(i++).append(". ").append(label).append("  ·  ").append(a.pkg).append('\n');
        }
        return sb.toString().trim();
    }

    private void doInstall() {        if (lastApk == null || !lastApk.exists()) {
            toast("请先生成图标包");
            return;
        }
        if (!Installer.canInstall(this)) {
            toast(getString(R.string.install_denied));
            Installer.openPermissionSettings(this);
            return;
        }
        try {
            Installer.install(this, lastApk);
            buildStatus.setText("正在唤起安装器…");
        } catch (Exception e) {
            toast("安装失败：" + e.getMessage());
        }
    }

    private void doExport() {
        if (lastApk == null || !lastApk.exists()) {
            toast("请先生成图标包");
            return;
        }
        if (Build.VERSION.SDK_INT < 29) {
            toast("Android 10 以下请直接点「立即安装」");
            return;
        }
        try {
            FileInputStream fis = new FileInputStream(lastApk);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            int n;
            while ((n = fis.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            fis.close();
            writeDownload("application/vnd.android.package-archive",
                    "PigBun图标包-" + System.currentTimeMillis() + ".apk", "Download/PigBun", bos.toByteArray());
            toast(getString(R.string.exported));
        } catch (Exception e) {
            toast("导出失败：" + e.getMessage());
        }
    }

    private void doExportTheme() {
        final List<PackBuilder.Assign> assigns = collectAssigns();
        if (assigns.isEmpty()) {
            toast("先给 App 配几张图，再来导主题");
            return;
        }
        final String name = packName.getText().toString().trim().isEmpty()
                ? "我的图标包" : packName.getText().toString().trim();
        final String author = packAuthor.getText().toString().trim();
        final String note = packNote == null ? "" : packNote.getText().toString().trim();
        final int s = shape;
        final float r = radius;

        progress.setVisibility(View.VISIBLE);
        progress.setProgress(0);
        buildStatus.setText("正在打包 ColorOS 主题…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final File theme = ThemePackBuilder.build(MainActivity.this, assigns, name,
                            author, note, s, r);
                    final byte[] data = readFile(theme);
                    final String kb = Math.max(1, data.length / 1024) + " KB";
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            progress.setVisibility(View.GONE);
                            try {
                                String fileName = sanitizeFileName("PigBun-ColorOS-" + name) + ".theme";
                                writeDownload("application/octet-stream", fileName,
                                        "Download/PigBun", data);
                                buildStatus.setText("ColorOS 主题已导出");
                                new AlertDialog.Builder(MainActivity.this)
                                        .setTitle("ColorOS 主题打包好了")
                                        .setMessage(getString(R.string.theme_done, fileName, kb))
                                        .setPositiveButton("去分享", new DialogInterface.OnClickListener() {
                                            @Override
                                            public void onClick(DialogInterface d, int w) {
                                                shareTheme(theme);
                                            }
                                        })
                                        .setNegativeButton("知道了", null)
                                        .show();
                            } catch (Exception e) {
                                toast(getString(R.string.theme_failed, String.valueOf(e.getMessage())));
                            }
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            progress.setVisibility(View.GONE);
                            toast(getString(R.string.theme_failed, String.valueOf(e.getMessage())));
                        }
                    });
                }
            }
        }).start();
    }

    /** 把 .theme 也走一遍系统分享，方便发到微信/QQ 再到手机里点开。 */
    private void shareTheme(File theme) {
        try {
            File shareDir = ApkProvider.dir(this);
            File copy = new File(shareDir, theme.getName());
            if (copy.exists()) {
                copy.delete();
            }
            PackManager.copyFile(theme, copy);
            Uri uri = Uri.parse("content://" + ApkProvider.AUTHORITY + "/" + Uri.encode(theme.getName()));
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("application/octet-stream");
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.setClipData(new ClipData("theme", new String[]{"application/octet-stream"},
                    new ClipData.Item(uri)));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(send, "分享主题包"));
        } catch (Throwable t) {
            toast(getString(R.string.share_failed) + "：" + t.getClass().getSimpleName());
        }
    }

    private static byte[] readFile(File f) throws Exception {
        FileInputStream fis = new FileInputStream(f);
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream((int) f.length());
            byte[] buf = new byte[65536];
            int n;
            while ((n = fis.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            return bos.toByteArray();
        } finally {
            fis.close();
        }
    }

    /** 分享 .apk 文件本身：QQ / 微信 / 蓝牙 / 邮箱。 */
    private void shareApkFile() {
        try {
            File shareDir = ApkProvider.dir(this);
            String base = packName.getText().toString().trim();
            if (base.isEmpty()) {
                base = "我的图标包";
            }
            final String fileName = sanitizeFileName("PigBun-" + base) + ".apk";
            File copy = new File(shareDir, fileName);
            if (copy.exists()) {
                copy.delete();
            }
            PackManager.copyFile(lastApk, copy);
            Uri uri = Uri.parse("content://" + ApkProvider.AUTHORITY + "/" + Uri.encode(fileName));

            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("application/vnd.android.package-archive");
            send.putExtra(Intent.EXTRA_STREAM, uri);
            // 有些接收方（QQ 早期版本）只认 ClipData 里的授权，两处都给
            send.setClipData(new ClipData("iconpack",
                    new String[]{"application/vnd.android.package-archive"},
                    new ClipData.Item(uri)));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(send, getString(R.string.share_chooser)));
        } catch (Throwable t) {
            toast(getString(R.string.share_failed) + "：" + t.getClass().getSimpleName());
        }
    }

    private static String sanitizeFileName(String s) {
        if (s == null) {
            return "iconpack";
        }
        return s.replaceAll("[\\\\/:*?\"<>|\\s]+", "-");
    }

    // ================================================================== 配置 / 效果图

    private void doExportConfig() {
        String name = packName.getText().toString().trim();
        String author = packAuthor.getText().toString().trim();
        byte[] icon = PackBuilder.renderPackIcon(packManager.iconFileOf(packManager.current()));
        String json = ConfigIO.toJson(apps, name.isEmpty() ? "我的图标包" : name,
                author, shape, radius, icon);
        if (json == null) {
            toast("导出失败");
            return;
        }
        try {
            String stamp = new java.text.SimpleDateFormat("yyyyMMdd-HHmm", Locale.US)
                    .format(new java.util.Date());
            writeDownload("application/json", "PigBun配置-" + stamp + ".json",
                    "Download/PigBun", json.getBytes("UTF-8"));
            toast("已导出到 下载/PigBun/");
        } catch (Exception e) {
            toast("导出失败：" + e.getMessage());
        }
    }

    private void doImportConfig() {
        if (apps.isEmpty()) {
            toast("App 列表还没读完，稍等再试");
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(intent, REQ_IMPORT_CONFIG);
        } catch (Exception e) {
            toast("找不到可用的文件选择器");
        }
    }

    private void applyConfigFrom(Uri uri) {
        if (uri == null) {
            return;
        }
        try {
            InputStream is = getContentResolver().openInputStream(uri);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) {
                bos.write(buf, 0, n);
                if (bos.size() > 4 * 1024 * 1024) {
                    break;
                }
            }
            is.close();
            String json = new String(bos.toByteArray(), "UTF-8");

            int[] pack = {shape, Math.round(radius * 100)};
            String[] name = {""};
            String[] author = {""};
            String[] iconB64 = {""};
            int[] res = ConfigIO.apply(json, apps, store, pack, name, author, iconB64);
            if (res[0] < 0) {
                toast("这个文件不是PigBun的配置");
                return;
            }
            setShape(pack[0]);
            radiusBar.setProgress(Math.max(0, Math.min(18, pack[1] - 12)));
            radiusLabel.setText(pack[1] + "%");
            radius = pack[1] / 100f;
            if (name[0] != null && name[0].length() > 0) {
                packName.setText(name[0]);
            }
            boolean iconRestored = false;
            if (author[0] != null && author[0].length() > 0) {
                packAuthor.setText(author[0]);
            }
            if (iconB64[0] != null && iconB64[0].length() > 0) {
                try {
                    byte[] png = android.util.Base64.decode(iconB64[0], android.util.Base64.NO_WRAP);
                    PackManager.Pack cur = packManager.current();
                    File dir = packManager.dirOf(cur);
                    if (!dir.exists()) {
                        dir.mkdirs();
                    }
                    File dst = new File(dir, "icon.png");
                    java.io.FileOutputStream fos = new java.io.FileOutputStream(dst);
                    fos.write(png);
                    fos.close();
                    cur.iconPath = dst.getAbsolutePath();
                    iconRestored = true;
                    updatePackIconStatus();
                } catch (Throwable ignored) {
                }
            }
            saveAssignments();
            persistPack();
            rebuildVisible();
            refreshPreview();

            StringBuilder sb = new StringBuilder("已恢复 " + res[0] + " 个 App 的配图");
            if (res[1] > 0) {
                sb.append("；").append(res[1]).append(" 个缺图片，需要重新导入");
            }
            if (res[2] > 0) {
                sb.append("；").append(res[2]).append(" 个 App 本机没有");
            }
            if (iconRestored) {
                sb.append("；").append(getString(R.string.cfg_has_icon));
            }
            toast(sb.toString());
        } catch (Exception e) {
            toast("导入失败：" + e.getMessage());
        }
    }

    private void doExportPng() {
        if (Build.VERSION.SDK_INT < 29) {
            toast("Android 10 以下暂不支持");
            return;
        }
        final List<AppEntry> list = collectAssigned();
        if (list.isEmpty()) {
            toast(getString(R.string.toast_need_assign));
            return;
        }
        final int shapeNow = shape;
        final float radiusNow = radius;
        String name = packName.getText().toString().trim();
        final String packNameNow = name.isEmpty() ? "我的图标包" : name;
        toast("正在生成效果图…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Uri uri = MockupPng.export(MainActivity.this, list, store,
                            shapeNow, radiusNow, packNameNow);
                    final boolean ok = uri != null;
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            toast(ok ? "效果图已存到 图片/PigBun/" : "没有可用的图标");
                        }
                    });
                } catch (final Throwable t) {
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            toast("生成效果图失败：" + t.getClass().getSimpleName());
                        }
                    });
                }
            }
        }).start();
    }

    private void writeDownload(String mime, String fileName, String dir, byte[] data) throws Exception {
        if (Build.VERSION.SDK_INT < 29) {
            throw new Exception("系统版本过低");
        }
        ContentValues cv = new ContentValues();
        cv.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
        cv.put(MediaStore.MediaColumns.MIME_TYPE, mime);
        cv.put(MediaStore.MediaColumns.RELATIVE_PATH, dir);
        Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
        if (uri == null) {
            throw new Exception("无法创建文件");
        }
        OutputStream os = getContentResolver().openOutputStream(uri);
        try {
            os.write(data);
        } finally {
            os.close();
        }
    }

    // ================================================================== 多图标包

    /** 把某个包的数据灌到界面上：图片目录、配图、形状、圆角、名称、作者、包图标。 */
    private void bindPack() {
        PackManager.Pack p = packManager.current();
        store = new ImageStore(this, packManager.imageDirOf(p));
        thumbCache.clear();

        binding = true;
        packName.setText(p.name);
        packAuthor.setText(p.author == null ? "" : p.author);
        packNote.setText(p.note == null ? "" : p.note);
        radius = p.radius > 0 ? p.radius : IconRenderer.DEFAULT_RADIUS;
        int pr = Math.round(radius * 100f) - 12;
        radiusBar.setProgress(Math.max(0, Math.min(18, pr)));
        radiusLabel.setText(Math.round(radius * 100f) + "%");
        shape = p.shape;
        radiusBar.setEnabled(shape == IconRenderer.SHAPE_ROUND);
        radiusBar.setAlpha(shape == IconRenderer.SHAPE_ROUND ? 1f : 0.4f);
        if (radiusPreview != null) {
            radiusPreview.setShape(shape);
            radiusPreview.setFraction(radius);
        }
        styleChip(chipRound, shape == IconRenderer.SHAPE_ROUND);
        styleChip(chipCircle, shape == IconRenderer.SHAPE_CIRCLE);
        styleChip(chipOrigin, shape == IconRenderer.SHAPE_ORIGIN);
        binding = false;

        for (AppEntry e : apps) {
            e.imageId = null;
            e.scale = 1f;
            e.dx = 0f;
            e.dy = 0f;
            e.rot = 0f;
        }
        applyAssignments();
        updatePackIconStatus();
        updateFallbackUi();
        refreshImages();
        refreshPackList();
        refreshPreview();
    }

    /** 把界面上的名称/作者/形状/圆角写回当前包。 */
    private void persistPack() {
        if (binding || packManager == null) {
            return;
        }
        PackManager.Pack p = packManager.current();
        String n = packName.getText().toString().trim();
        p.name = n.isEmpty() ? "未命名图标包" : n;
        p.author = packAuthor.getText().toString().trim();
        p.note = packNote == null ? "" : packNote.getText().toString().trim();
        p.shape = shape;
        p.radius = radius;
        p.updated = System.currentTimeMillis();
        packManager.save();
        updateHeader();
    }

    private void updateHeader() {
        if (headerSub == null || packManager == null) {
            return;
        }
        PackManager.Pack p = packManager.current();
        headerSub.setText("当前「" + p.name + "」· " + store.items().size()
                + " 张图 · 已配 " + assignedCount() + " 个");
    }

    private void updatePackIconStatus() {
        if (packIconStatus == null) {
            return;
        }
        File icon = packManager.iconFileOf(packManager.current());
        if (packIconThumb != null) {
            // 换图前先把上一张回收，避免反复选图把内存堆起来
            if (packIconBmp != null) {
                packIconThumb.setImageDrawable(null);
                packIconBmp.recycle();
                packIconBmp = null;
            }
            Bitmap b = null;
            if (icon != null) {
                try {
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inSampleSize = 2;
                    b = BitmapFactory.decodeFile(icon.getAbsolutePath(), o);
                } catch (Throwable ignored) {
                }
            }
            packIconBmp = b;
            if (b != null) {
                packIconThumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                packIconThumb.setImageBitmap(b);
            } else {
                // 空位画一个加号，配合虚线框提示「这里能点」
                packIconThumb.setScaleType(ImageView.ScaleType.CENTER);
                packIconThumb.setImageResource(R.drawable.ic_pick_plus);
            }
        }
        if (icon == null) {
            packIconStatus.setText(R.string.pack_icon_none);
        } else {
            String size = (icon.length() / 1024) + " KB";
            packIconStatus.setText(getString(R.string.pack_icon_set, size));
        }
    }

    private void refreshPackList() {
        if (packList == null) {
            return;
        }
        packList.removeAllViews();
        PackManager.Pack current = packManager.current();
        packSummary.setText(getString(R.string.pack_summary,
                packManager.packs().size(), current.name));
        for (final PackManager.Pack p : packManager.packs()) {
            final boolean on = p.id.equals(current.id);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(on ? R.drawable.bg_chip_on : R.drawable.bg_chip);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(8);
            row.setLayoutParams(lp);

            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView name = new TextView(this);
            name.setText(p.name);
            name.setTextSize(15);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setTextColor(getResources().getColor(on ? R.color.on_brand : R.color.text));
            texts.addView(name);

            TextView meta = new TextView(this);
            String author = TextUtils.isEmpty(p.author) ? "未署名" : p.author;
            int count = countAssignOf(p);
            meta.setText(author + " · " + getString(R.string.pack_meta, count)
                    + (TextUtils.isEmpty(p.iconPath) ? "" : " · 自定义图标"));
            meta.setTextSize(11);
            meta.setTextColor(getResources().getColor(on ? R.color.on_brand : R.color.sub));
            meta.setAlpha(on ? 0.85f : 1f);
            texts.addView(meta);

            if (!TextUtils.isEmpty(p.note)) {
                TextView note = new TextView(this);
                note.setText(p.note);
                note.setTextSize(11);
                note.setSingleLine(true);
                note.setEllipsize(TextUtils.TruncateAt.END);
                note.setTextColor(getResources().getColor(on ? R.color.on_brand : R.color.ink_3));
                texts.addView(note);
            }

            row.addView(texts);

            TextView tag = new TextView(this);
            tag.setText(on ? getString(R.string.pack_current) : getString(R.string.pack_row_switch));
            tag.setTextSize(12);
            tag.setTextColor(getResources().getColor(on ? R.color.on_brand : R.color.primary));
            row.addView(tag);

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    switchPack(p);
                }
            });
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    renamePack(p);
                    return true;
                }
            });
            packList.addView(row);
        }
    }

    private int countAssignOf(PackManager.Pack p) {
        String data = prefs.getString(p.assignKey(), "");
        if (TextUtils.isEmpty(data)) {
            return 0;
        }
        int c = 0;
        for (String line : data.split("\n")) {
            String[] parts = line.split("\t");
            if (parts.length >= 2 && !TextUtils.isEmpty(parts[1])) {
                c++;
            }
        }
        return c;
    }

    // ================================================================== 电脑图标包（v6.0）

    private void refreshDeskPackList() {
        if (deskList == null || deskManager == null) {
            return;
        }
        deskList.removeAllViews();
        DeskPackManager.DeskPack current = deskManager.current();
        if (deskSummary != null) {
            deskSummary.setText(getString(R.string.desk_pack_summary,
                    deskManager.packs().size(), current.name));
        }
        for (final DeskPackManager.DeskPack p : deskManager.packs()) {
            final boolean on = p.id.equals(current.id);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(on ? R.drawable.bg_chip_on : R.drawable.bg_chip);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(8);
            row.setLayoutParams(lp);

            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView name = new TextView(this);
            name.setText(p.name);
            name.setTextSize(15);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setTextColor(getResources().getColor(on ? R.color.on_brand : R.color.text));
            texts.addView(name);

            TextView meta = new TextView(this);
            meta.setText(getString(R.string.desk_pack_meta,
                    TextUtils.isEmpty(p.author) ? "未署名" : p.author,
                    p.icos.length(), deskManager.cursorCount(p)));
            meta.setTextSize(11);
            meta.setTextColor(getResources().getColor(on ? R.color.on_brand : R.color.sub));
            meta.setAlpha(on ? 0.85f : 1f);
            texts.addView(meta);

            row.addView(texts);

            TextView tag = new TextView(this);
            tag.setText(on ? getString(R.string.pack_current) : getString(R.string.pack_row_switch));
            tag.setTextSize(12);
            tag.setTextColor(getResources().getColor(on ? R.color.on_brand : R.color.primary));
            row.addView(tag);

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (p.id.equals(deskManager.current().id)) {
                        return;
                    }
                    deskManager.setCurrent(p);
                    refreshDeskPackList();
                    if (deskWorkspace != null) {
                        deskWorkspace.refresh();
                    }
                    toast("已切到电脑图标包「" + p.name + "」");
                }
            });
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    renameDeskPack(p);
                    return true;
                }
            });
            deskList.addView(row);
        }
    }

    private void createDeskPack(final boolean duplicate) {
        final DeskPackManager.DeskPack cur = deskManager.current();
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("电脑图标包名");
        input.setText(duplicate ? cur.name + " 副本" : "电脑图标 " + (deskManager.packs().size() + 1));
        input.setSelection(input.getText().length());
        new AlertDialog.Builder(this)
                .setTitle(duplicate ? "复制电脑图标包" : "新建电脑图标包")
                .setView(new FrameLayoutWrap().wrap(input))
                .setNegativeButton("取消", null)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        String name = input.getText().toString().trim();
                        if (duplicate) {
                            deskManager.duplicate(cur, name);
                        } else {
                            deskManager.create(name);
                        }
                        refreshDeskPackList();
                        if (deskWorkspace != null) {
                            deskWorkspace.refresh();
                        }
                        toast(duplicate ? "已复制，图片和设计都跟着过来了" : "已新建，去「配图」页勾图吧");
                    }
                })
                .show();
    }

    private void renameDeskPack(final DeskPackManager.DeskPack p) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(4));

        final EditText name = new EditText(this);
        name.setSingleLine(true);
        name.setText(p.name);
        name.setSelection(name.getText().length());
        name.setHint("包名");
        box.addView(name);

        final EditText author = new EditText(this);
        author.setSingleLine(true);
        author.setText(p.author);
        author.setHint("作者（写进导出的压缩包）");
        box.addView(author);

        new AlertDialog.Builder(this)
                .setTitle("电脑图标包信息")
                .setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        String n = name.getText().toString().trim();
                        if (!TextUtils.isEmpty(n)) {
                            p.name = n;
                        }
                        p.author = author.getText().toString().trim();
                        deskManager.save();
                        refreshDeskPackList();
                        if (deskWorkspace != null) {
                            deskWorkspace.refresh();
                        }
                    }
                })
                .show();
    }

    private void confirmDeleteDeskPack() {
        final DeskPackManager.DeskPack p = deskManager.current();
        if (deskManager.packs().size() <= 1) {
            toast("至少留一套电脑图标包");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("删除电脑图标包")
                .setMessage("「" + p.name + "」里的勾选和设计会一起删掉，图片本身还在「图片」页。")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        deskManager.delete(p);
                        refreshDeskPackList();
                        if (deskWorkspace != null) {
                            deskWorkspace.refresh();
                        }
                        toast("已删除");
                    }
                })
                .show();
    }

    private void switchPack(PackManager.Pack p) {
        if (p == null || p.id.equals(packManager.current().id)) {
            return;
        }
        saveAssignments();
        persistPack();
        packManager.setCurrent(p);
        bindPack();
        toast(getString(R.string.pack_switched, p.name));
    }

    private void createPack(final boolean duplicate) {
        final PackManager.Pack cur = packManager.current();
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint(R.string.new_pack_hint);
        input.setText(duplicate ? cur.name + " 副本" : "图标包 " + (packManager.packs().size() + 1));
        input.setSelection(input.getText().length());
        FrameLayoutWrap wrap = new FrameLayoutWrap();
        View box = wrap.wrap(input);
        new AlertDialog.Builder(this)
                .setTitle(duplicate ? R.string.dup_pack_title : R.string.new_pack_title)
                .setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        String name = input.getText().toString().trim();
                        saveAssignments();
                        persistPack();
                        PackManager.Pack np = duplicate
                                ? packManager.duplicate(cur, name)
                                : packManager.create(name);
                        packManager.setCurrent(np);
                        bindPack();
                        setPage(3);
                        toast(getString(duplicate ? R.string.pack_duplicated : R.string.pack_created, np.name));
                    }
                })
                .show();
    }

    private void renamePack(final PackManager.Pack p) {
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(p.name);
        input.setSelection(input.getText().length());
        new AlertDialog.Builder(this)
                .setTitle("重命名图标包")
                .setView(new FrameLayoutWrap().wrap(input))
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        String name = input.getText().toString().trim();
                        if (TextUtils.isEmpty(name)) {
                            return;
                        }
                        packManager.rename(p, name);
                        if (p.id.equals(packManager.current().id)) {
                            binding = true;
                            packName.setText(p.name);
                            binding = false;
                        }
                        refreshPackList();
                        updateHeader();
                    }
                })
                .show();
    }

    private void confirmDeletePack() {
        final PackManager.Pack p = packManager.current();
        if (packManager.packs().size() <= 1) {
            toast(getString(R.string.del_pack_only));
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.del_pack_title)
                .setMessage(getString(R.string.del_pack_msg, p.name))
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        packManager.delete(p);
                        bindPack();
                        toast(getString(R.string.pack_deleted));
                    }
                })
                .show();
    }

    private void showPackIconMenu() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.btn_pack_icon)
                .setItems(new String[]{"从相册选一张", "恢复默认图标"}, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (which == 0) {
                            pickPackIcon();
                        } else {
                            clearPackIcon();
                        }
                    }
                })
                .show();
    }

    private void pickPackIcon() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        try {
            startActivityForResult(intent, REQ_PICK_PACK_ICON);
        } catch (Exception e) {
            toast("找不到可用的文件选择器");
        }
    }

    private void setPackIcon(final Uri uri) {
        final PackManager.Pack p = packManager.current();
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok = false;
                InputStream is = null;
                OutputStream os = null;
                try {
                    File dir = packManager.dirOf(p);
                    if (!dir.exists()) {
                        dir.mkdirs();
                    }
                    File dst = new File(dir, "icon.png");
                    is = getContentResolver().openInputStream(uri);
                    os = new java.io.FileOutputStream(dst);
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = is.read(buf)) > 0) {
                        os.write(buf, 0, n);
                    }
                    os.flush();
                    p.iconPath = dst.getAbsolutePath();
                    packManager.save();
                    ok = true;
                } catch (Throwable ignored) {
                } finally {
                    try {
                        if (is != null) {
                            is.close();
                        }
                    } catch (Exception ignored) {
                    }
                    try {
                        if (os != null) {
                            os.close();
                        }
                    } catch (Exception ignored) {
                    }
                }
                final boolean done = ok;
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        updatePackIconStatus();
                        refreshPackList();
                        toast(done ? "包图标已更新" : "这张图片读不出来，换一张试试");
                    }
                });
            }
        }).start();
    }

    private void clearPackIcon() {
        PackManager.Pack p = packManager.current();
        if (TextUtils.isEmpty(p.iconPath)) {
            return;
        }
        File f = new File(p.iconPath);
        if (f.exists()) {
            f.delete();
        }
        p.iconPath = "";
        packManager.save();
        updatePackIconStatus();
        refreshPackList();
        toast(getString(R.string.pack_icon_cleared));
    }

    // ================================================================== 未配图的兜底图

    private int countUnassigned() {
        int c = 0;
        for (AppEntry e : apps) {
            if (TextUtils.isEmpty(e.imageId)) {
                c++;
            }
        }
        return c;
    }

    private boolean hasFallbackImage() {
        PackManager.Pack p = packManager.current();
        return !TextUtils.isEmpty(p.fallbackPath) && new File(p.fallbackPath).exists();
    }

    private void updateFallbackUi() {
        if (fallbackStatus == null) {
            return;
        }
        PackManager.Pack p = packManager.current();
        boolean has = hasFallbackImage();
        btnFallbackToggle.setText(p.fallbackOn ? R.string.fallback_on : R.string.fallback_off);
        btnFallbackToggle.setBackgroundResource(p.fallbackOn ? R.drawable.bg_chip_on : R.drawable.bg_chip);
        btnFallbackToggle.setTextColor(getResources().getColor(p.fallbackOn ? R.color.on_brand : R.color.sub));
        if (!has) {
            fallbackStatus.setText(R.string.fallback_none);
        } else {
            fallbackStatus.setText(getString(p.fallbackOn ? R.string.fallback_set_on : R.string.fallback_set_off,
                    countUnassigned()));
        }
    }

    private void toggleFallback() {
        PackManager.Pack p = packManager.current();
        if (!hasFallbackImage()) {
            toast(getString(R.string.fallback_need_image));
            pickFallback();
            return;
        }
        p.fallbackOn = !p.fallbackOn;
        packManager.save();
        updateFallbackUi();
    }

    private void pickFallback() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        try {
            startActivityForResult(intent, REQ_PICK_FALLBACK);
        } catch (Exception e) {
            toast("找不到可用的文件选择器");
        }
    }

    private void setFallback(final Uri uri) {
        final PackManager.Pack p = packManager.current();
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok = false;
                InputStream is = null;
                OutputStream os = null;
                try {
                    File dir = packManager.dirOf(p);
                    if (!dir.exists()) {
                        dir.mkdirs();
                    }
                    File dst = new File(dir, "fallback.png");
                    is = getContentResolver().openInputStream(uri);
                    os = new java.io.FileOutputStream(dst);
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = is.read(buf)) > 0) {
                        os.write(buf, 0, n);
                    }
                    os.flush();
                    p.fallbackPath = dst.getAbsolutePath();
                    p.fallbackOn = true;
                    packManager.save();
                    ok = true;
                } catch (Throwable ignored) {
                } finally {
                    try {
                        if (is != null) {
                            is.close();
                        }
                    } catch (Exception ignored) {
                    }
                    try {
                        if (os != null) {
                            os.close();
                        }
                    } catch (Exception ignored) {
                    }
                }
                final boolean done = ok;
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        updateFallbackUi();
                        toast(done ? getString(R.string.fallback_picked) : getString(R.string.fallback_failed));
                    }
                });
            }
        }).start();
    }

    // ================================================================== 关于 / 反馈

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "?";
        }
    }

    private String diagnostics() {
        PackManager.Pack p = packManager.current();
        StringBuilder sb = new StringBuilder();
        sb.append("PigBun v").append(versionName()).append('\n');
        sb.append("机型：").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append("（Android ").append(Build.VERSION.RELEASE).append("）\n");
        sb.append("当前图标包：").append(p.name)
                .append(" / 作者：").append(TextUtils.isEmpty(p.author) ? "未填" : p.author)
                .append('\n');
        sb.append("形状：").append(shape == IconRenderer.SHAPE_CIRCLE ? "圆形"
                : shape == IconRenderer.SHAPE_ORIGIN ? "原图" : "圆角方形")
                .append("，圆角：").append(Math.round(radius * 100f)).append("%\n");
        sb.append("图片：").append(store.items().size()).append(" 张，已配 ")
                .append(assignedCount()).append(" 个 App，图标包共 ")
                .append(packManager.packs().size()).append(" 个\n");
        return sb.toString();
    }

    /** 给对话框里的 EditText 加统一内边距。 */
    private final class FrameLayoutWrap {
        View wrap(View child) {
            android.widget.FrameLayout box = new android.widget.FrameLayout(MainActivity.this);
            int pad = dp(20);
            box.setPadding(pad, dp(8), pad, 0);
            box.addView(child, new android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.WRAP_CONTENT));
            return box;
        }
    }
}

