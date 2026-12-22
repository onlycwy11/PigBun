package com.iconpack.studio;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 电脑侧工作台：批量 .ico + 一整套鼠标指针。
 *
 * <p>两条子页：
 * <ul>
 *   <li>图标 ICO —— 图片库里勾选任意几张，每张可以单独设计（形状 / 底色 / 边距），
 *       也可以「随机挑一张的设计应用到全部」，最后一键导成一个 zip（每张一个 .ico）。</li>
 *   <li>鼠标指针 —— 一行三个排开 Windows 的 15 个状态，每个状态各挑一张图，
 *       导出一整套 .cur + 一个 install.inf（右键安装即可在系统里出现这套指针）。</li>
 * </ul>
 *
 * <p>导出都走系统下载目录，zip 里额外塞一份作者信息，和手机图标包保持一致。
 */
public class DeskWorkspace {

    public interface Listener {
        void toast(String msg);

        /** 「我的」页的电脑包列表需要跟着刷新。 */
        void onDeskPacksChanged();
    }

    private static final int[] ICO_SIZES = {16, 24, 32, 48, 64, 128, 256};
    private static final int[] CUR_SIZES = {32, 48, 64};

    private static final int BG_TRANSPARENT = 0;
    private static final int BG_WHITE = 1;
    private static final int BG_SKY = 2;

    private static final String[] SHAPE_NAME = {"圆角方形", "圆形", "原图"};
    private static final String[] BG_NAME = {"透明", "白色", "浅蓝"};

    private final Activity act;
    private final FrameLayout host;
    private final DeskPackManager mgr;
    private final Listener listener;

    /** 0 = 图标 ICO，1 = 鼠标指针 */
    private int sub = 0;

    private final java.util.HashMap<String, Bitmap> thumbs = new java.util.HashMap<String, Bitmap>();

    public DeskWorkspace(Activity act, FrameLayout host, DeskPackManager mgr, Listener listener) {
        this.act = act;
        this.host = host;
        this.mgr = mgr;
        this.listener = listener;
    }

    /** 图片库不在这个类里持有，用的时候现取，避免和「图片」页换包时错位。 */
    private ImageStore store() {
        return ((MainActivity) act).images();
    }

    public void show() {
        refresh();
    }

    public void refresh() {
        host.removeAllViews();
        host.addView(build());
    }

    // ================================================================== 骨架

    private View build() {
        ScrollView sv = new ScrollView(act);
        sv.setFillViewport(true);
        sv.setClipToPadding(false);

        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(0, 0, 0, dp(24));
        sv.addView(root);

        DeskPackManager.DeskPack pack = mgr.current();
        List<ImageStore.ImageItem> images = store().items();
        // 新包第一次进来默认全选：大多数人是「导进来几张就全导出」
        if (!pack.icosInited && !images.isEmpty()) {
            List<String> all = new ArrayList<String>();
            for (ImageStore.ImageItem it : images) {
                all.add(it.id);
            }
            mgr.setIcoSelection(pack, all);
        }

        root.addView(headerCard(pack, images));

        LinearLayout tabs = new LinearLayout(act);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setBackgroundResource(R.drawable.bg_chip);
        tabs.setPadding(dp(3), dp(3), dp(3), dp(3));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(38));
        tlp.topMargin = dp(12);
        tabs.setLayoutParams(tlp);
        tabs.addView(subTab("图标 ICO", sub == 0, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sub = 0;
                refresh();
            }
        }));
        tabs.addView(subTab("鼠标指针", sub == 1, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sub = 1;
                refresh();
            }
        }));
        root.addView(tabs);

        if (sub == 0) {
            buildIco(root, pack, images);
        } else {
            buildCursor(root, pack, images);
        }
        return sv;
    }

    private View headerCard(DeskPackManager.DeskPack pack, List<ImageStore.ImageItem> images) {
        LinearLayout card = card();
        LinearLayout top = new LinearLayout(act);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout texts = new LinearLayout(act);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView name = new TextView(act);
        name.setText(pack.name);
        name.setTextSize(16);
        name.setTextColor(color(R.color.ink));
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(name);

        TextView meta = new TextView(act);
        meta.setText(act.getString(R.string.desk_meta,
                TextUtils.isEmpty(pack.author) ? "未署名" : pack.author,
                images.size(), pack.icos.length(), mgr.cursorCount(pack)));
        meta.setTextSize(11);
        meta.setTextColor(color(R.color.sub));
        texts.addView(meta);
        top.addView(texts);

        TextView edit = new TextView(act);
        edit.setText("改名字 / 作者");
        edit.setTextSize(12);
        edit.setTextColor(color(R.color.primary));
        edit.setPadding(dp(10), dp(6), dp(6), dp(6));
        edit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                editPackInfo();
            }
        });
        top.addView(edit);
        card.addView(top);
        return card;
    }

    private TextView subTab(String text, boolean on, View.OnClickListener click) {
        TextView v = new TextView(act);
        v.setText(text);
        v.setTextSize(14);
        v.setGravity(Gravity.CENTER);
        v.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        v.setBackgroundResource(on ? R.drawable.bg_mode_on : 0);
        v.setTextColor(color(on ? R.color.on_brand : R.color.sub));
        v.setOnClickListener(click);
        return v;
    }

    // ================================================================== 图标 ICO

    private void buildIco(LinearLayout root, final DeskPackManager.DeskPack pack,
                          List<ImageStore.ImageItem> images) {

        LinearLayout card = card();
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(12);
        card.setLayoutParams(clp);

        TextView tip = new TextView(act);
        tip.setText(images.isEmpty()
                ? act.getString(R.string.desk_no_image)
                : act.getString(R.string.desk_ico_tip));
        tip.setTextSize(12);
        tip.setTextColor(color(R.color.sub));
        tip.setLineSpacing(dp(2), 1f);
        card.addView(tip);

        if (!images.isEmpty()) {
            LinearLayout row = null;
            for (int i = 0; i < images.size(); i++) {
                if (i % 3 == 0) {
                    row = new LinearLayout(act);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT);
                    rlp.topMargin = dp(10);
                    row.setLayoutParams(rlp);
                    card.addView(row);
                }
                row.addView(icoCell(pack, images.get(i)));
            }
            // 最后一行不满三格时补占位，避免被拉伸
            if (images.size() % 3 != 0) {
                for (int k = images.size() % 3; k < 3; k++) {
                    View filler = new View(act);
                    filler.setLayoutParams(new LinearLayout.LayoutParams(0, dp(1), 1f));
                    ((LinearLayout) card.getChildAt(card.getChildCount() - 1)).addView(filler);
                }
            }
        }

        LinearLayout ops = new LinearLayout(act);
        ops.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        olp.topMargin = dp(12);
        ops.setLayoutParams(olp);
        ops.addView(smallBtn("全选", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                List<String> all = new ArrayList<String>();
                for (ImageStore.ImageItem it : store().items()) {
                    all.add(it.id);
                }
                mgr.setIcoSelection(pack, all);
                refresh();
            }
        }), weight());
        ops.addView(smallBtn("取消全选", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mgr.setIcoSelection(pack, new ArrayList<String>());
                refresh();
            }
        }), weight());
        ops.addView(smallBtn("随机统一设计", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                randomizeDesign(pack);
            }
        }), weight());
        card.addView(ops);

        TextView export = bigBtn(act.getString(R.string.desk_export_ico, pack.icos.length()),
                true, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        exportIco(pack);
                    }
                });
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
        elp.topMargin = dp(12);
        export.setLayoutParams(elp);
        card.addView(export);

        root.addView(card);
    }

    private View icoCell(final DeskPackManager.DeskPack pack, final ImageStore.ImageItem item) {
        final boolean on = mgr.isIcoSelected(pack, item.id);
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(6), dp(8), dp(6), dp(8));
        box.setBackgroundResource(on ? R.drawable.bg_tile_on : R.drawable.bg_tile);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(3);
        lp.rightMargin = dp(3);
        box.setLayoutParams(lp);

        ImageView iv = new ImageView(act);
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(52)));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        Bitmap thumb = previewThumb(pack, item, 52);
        if (thumb != null) {
            iv.setImageBitmap(thumb);
        }
        box.addView(iv);

        TextView nm = new TextView(act);
        nm.setText(item.name);
        nm.setTextSize(10);
        nm.setSingleLine(true);
        nm.setEllipsize(TextUtils.TruncateAt.END);
        nm.setGravity(Gravity.CENTER);
        nm.setTextColor(color(on ? R.color.on_brand : R.color.ink_2));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(4);
        nm.setLayoutParams(nlp);
        box.addView(nm);

        TextView flag = new TextView(act);
        flag.setText(on ? "已选 · 长按设计" : "未选 · 长按设计");
        flag.setTextSize(9);
        flag.setGravity(Gravity.CENTER);
        flag.setTextColor(color(on ? R.color.on_brand : R.color.ink_3));
        flag.setAlpha(on ? 0.9f : 1f);
        box.addView(flag);

        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mgr.setIcoSelected(pack, item.id, !on);
                refresh();
            }
        });
        box.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                openDesignDialog(pack, item);
                return true;
            }
        });
        return box;
    }

    // ================================================================== 鼠标指针

    private void buildCursor(LinearLayout root, final DeskPackManager.DeskPack pack,
                             List<ImageStore.ImageItem> images) {

        LinearLayout card = card();
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(12);
        card.setLayoutParams(clp);

        TextView tip = new TextView(act);
        tip.setText(images.isEmpty()
                ? act.getString(R.string.desk_no_image)
                : act.getString(R.string.desk_cur_tip));
        tip.setTextSize(12);
        tip.setTextColor(color(R.color.sub));
        tip.setLineSpacing(dp(2), 1f);
        card.addView(tip);

        if (!images.isEmpty()) {
            LinearLayout row = null;
            for (int i = 0; i < CursorSpec.count(); i++) {
                if (i % 3 == 0) {
                    row = new LinearLayout(act);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT);
                    rlp.topMargin = dp(10);
                    row.setLayoutParams(rlp);
                    card.addView(row);
                }
                row.addView(cursorCell(pack, i));
            }
            if (CursorSpec.count() % 3 != 0) {
                for (int k = CursorSpec.count() % 3; k < 3; k++) {
                    View filler = new View(act);
                    filler.setLayoutParams(new LinearLayout.LayoutParams(0, dp(1), 1f));
                    ((LinearLayout) card.getChildAt(card.getChildCount() - 1)).addView(filler);
                }
            }

            LinearLayout ops = new LinearLayout(act);
            ops.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            olp.topMargin = dp(12);
            ops.setLayoutParams(olp);
            ops.addView(smallBtn("随机分配", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    randomCursors(pack);
                }
            }), weight());
            ops.addView(smallBtn("统一一张", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    pickImageForAllCursors(pack);
                }
            }), weight());
            ops.addView(smallBtn("清空", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    for (int i = 0; i < CursorSpec.count(); i++) {
                        mgr.setCursor(pack, i, null);
                    }
                    refresh();
                }
            }), weight());
            card.addView(ops);
        }

        TextView export = bigBtn(act.getString(R.string.desk_export_cur, mgr.cursorCount(pack)),
                true, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        exportCursor(pack);
                    }
                });
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
        elp.topMargin = dp(12);
        export.setLayoutParams(elp);
        card.addView(export);

        root.addView(card);
    }

    private View cursorCell(final DeskPackManager.DeskPack pack, final int state) {
        final String imgId = mgr.cursorOf(pack, state);
        final ImageStore.ImageItem item = imgId == null ? null : store().byId(imgId);
        final int[] design = mgr.cursorDesignOf(pack);

        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(6), dp(8), dp(6), dp(8));
        box.setBackgroundResource(item != null ? R.drawable.bg_tile_on : R.drawable.bg_tile);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(3);
        lp.rightMargin = dp(3);
        box.setLayoutParams(lp);

        ImageView iv = new ImageView(act);
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (item != null) {
            Bitmap b = cursorThumb(item, 44, design);
            if (b != null) {
                iv.setImageBitmap(b);
            }
        } else {
            iv.setImageResource(R.drawable.ic_pick_plus);
        }
        box.addView(iv);

        TextView nm = new TextView(act);
        nm.setText(CursorSpec.NAME[state]);
        nm.setTextSize(11);
        nm.setGravity(Gravity.CENTER);
        nm.setSingleLine(true);
        nm.setTextColor(color(item != null ? R.color.on_brand : R.color.ink));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(4);
        nm.setLayoutParams(nlp);
        box.addView(nm);

        TextView flag = new TextView(act);
        flag.setText(item == null ? "点一下选图" : shortName(item.name));
        flag.setTextSize(9);
        flag.setGravity(Gravity.CENTER);
        flag.setSingleLine(true);
        flag.setEllipsize(TextUtils.TruncateAt.END);
        flag.setTextColor(color(item != null ? R.color.on_brand : R.color.ink_3));
        box.addView(flag);

        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickImageForCursor(pack, state);
            }
        });
        box.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                openCursorDesign(pack, state);
                return true;
            }
        });
        return box;
    }

    /** 长按任意一格进设计；清空某个状态改用设计对话框里的「清掉这一格」。 */
    private void openCursorDesign(final DeskPackManager.DeskPack pack, final int state) {
        final int[] d = mgr.cursorDesignOf(pack);
        final int[] shape = {d[0]};
        final int[] bg = {d[1]};
        final int[] margin = {d[2]};
        final int[] cut = {d[3]};

        String imgId = mgr.cursorOf(pack, state);
        ImageStore.ImageItem probe = imgId == null ? null : store().byId(imgId);
        if (probe == null && !store().items().isEmpty()) {
            probe = store().items().get(0);
        }
        final Bitmap src = probe == null ? null : load(probe, 256);

        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), dp(4));

        final ImageView pv = new ImageView(act);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(72), dp(72));
        plp.gravity = Gravity.CENTER_HORIZONTAL;
        pv.setLayoutParams(plp);
        pv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        box.addView(pv);

        LinearLayout shapeRow = new LinearLayout(act);
        shapeRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams srlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srlp.topMargin = dp(10);
        shapeRow.setLayoutParams(srlp);
        final TextView[] shapeChips = new TextView[3];
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            shapeChips[i] = chip(SHAPE_NAME[i], new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    shape[0] = idx;
                    styleChips(shapeChips, idx);
                    if (src != null) {
                        pv.setImageBitmap(cursorFrame(src, 144, shape[0], bg[0], margin[0], cut[0] == 1));
                    }
                }
            });
            shapeRow.addView(shapeChips[i], weight());
        }
        box.addView(shapeRow);

        LinearLayout bgRow = new LinearLayout(act);
        bgRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brlp.topMargin = dp(8);
        bgRow.setLayoutParams(brlp);
        final TextView[] bgChips = new TextView[3];
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            bgChips[i] = chip(BG_NAME[i], new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    bg[0] = idx;
                    styleChips(bgChips, idx);
                    if (src != null) {
                        pv.setImageBitmap(cursorFrame(src, 144, shape[0], bg[0], margin[0], cut[0] == 1));
                    }
                }
            });
            bgRow.addView(bgChips[i], weight());
        }
        box.addView(bgRow);

        final TextView cutChip = chip("去白底：开", null);
        cutChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cut[0] = cut[0] == 1 ? 0 : 1;
                cutChip.setText(cut[0] == 1 ? "去白底：开" : "去白底：关");
                cutChip.setBackgroundResource(cut[0] == 1 ? R.drawable.bg_chip_on : R.drawable.bg_chip);
                cutChip.setTextColor(color(cut[0] == 1 ? R.color.on_brand : R.color.sub));
                if (src != null) {
                    pv.setImageBitmap(cursorFrame(src, 144, shape[0], bg[0], margin[0], cut[0] == 1));
                }
            }
        });
        LinearLayout.LayoutParams clp2 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp2.topMargin = dp(8);
        cutChip.setLayoutParams(clp2);
        cutChip.setBackgroundResource(cut[0] == 1 ? R.drawable.bg_chip_on : R.drawable.bg_chip);
        cutChip.setTextColor(color(cut[0] == 1 ? R.color.on_brand : R.color.sub));
        box.addView(cutChip);

        LinearLayout marginRow = new LinearLayout(act);
        marginRow.setOrientation(LinearLayout.HORIZONTAL);
        marginRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams mrpl = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mrpl.topMargin = dp(10);
        marginRow.setLayoutParams(mrpl);

        TextView label = new TextView(act);
        label.setText("边距");
        label.setTextSize(12);
        label.setTextColor(color(R.color.sub));
        marginRow.addView(label);

        final TextView value = new TextView(act);
        value.setText(margin[0] + "%");
        value.setTextSize(12);
        value.setTextColor(color(R.color.primary));
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(dp(44),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.leftMargin = dp(8);
        value.setLayoutParams(vlp);
        marginRow.addView(value);

        SeekBar bar = new SeekBar(act);
        bar.setMax(20);
        bar.setProgress(margin[0]);
        bar.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                margin[0] = progress;
                value.setText(progress + "%");
                if (src != null) {
                    pv.setImageBitmap(cursorFrame(src, 144, shape[0], bg[0], margin[0], cut[0] == 1));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });
        marginRow.addView(bar);
        box.addView(marginRow);

        TextView hint = new TextView(act);
        hint.setText("这套样式对 15 个指针状态统一生效；每个状态用哪张图还是点格子单独选。");
        hint.setTextSize(11);
        hint.setTextColor(color(R.color.ink_3));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = dp(10);
        hint.setLayoutParams(hlp);
        box.addView(hint);

        styleChips(shapeChips, shape[0]);
        styleChips(bgChips, bg[0]);
        if (src != null) {
            pv.setImageBitmap(cursorFrame(src, 144, shape[0], bg[0], margin[0], cut[0] == 1));
        }

        new AlertDialog.Builder(act)
                .setTitle("指针样式：" + CursorSpec.NAME[state])
                .setView(box)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        mgr.setCursorDesign(pack, shape[0], bg[0], margin[0], cut[0]);
                        thumbs.clear();
                        refresh();
                    }
                })
                .setNeutralButton("清掉这一格", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        mgr.setCursor(pack, state, null);
                        refresh();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ================================================================== 设计对话框

    private void openDesignDialog(final DeskPackManager.DeskPack pack,
                                  final ImageStore.ImageItem item) {
        final int[] d = mgr.designOf(pack, item.id);
        final int[] shape = {d[0]};
        final int[] bg = {d[1]};
        final int[] margin = {d[2]};

        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), dp(4));

        final ImageView pv = new ImageView(act);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(96), dp(96));
        plp.gravity = Gravity.CENTER_HORIZONTAL;
        pv.setLayoutParams(plp);
        box.addView(pv);

        final Bitmap src = load(item, 512);

        LinearLayout shapeRow = new LinearLayout(act);
        shapeRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams srlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srlp.topMargin = dp(14);
        shapeRow.setLayoutParams(srlp);
        final TextView[] shapeChips = new TextView[3];
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            shapeChips[i] = chip(SHAPE_NAME[i], new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    shape[0] = idx;
                    styleChips(shapeChips, idx);
                    pv.setImageBitmap(frame(src, 192, shape[0], bg[0], margin[0]));
                }
            });
            shapeRow.addView(shapeChips[i], weight());
        }
        box.addView(shapeRow);

        LinearLayout bgRow = new LinearLayout(act);
        bgRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brlp.topMargin = dp(8);
        bgRow.setLayoutParams(brlp);
        final TextView[] bgChips = new TextView[3];
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            bgChips[i] = chip(BG_NAME[i], new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    bg[0] = idx;
                    styleChips(bgChips, idx);
                    pv.setImageBitmap(frame(src, 192, shape[0], bg[0], margin[0]));
                }
            });
            bgRow.addView(bgChips[i], weight());
        }
        box.addView(bgRow);

        LinearLayout marginRow = new LinearLayout(act);
        marginRow.setOrientation(LinearLayout.HORIZONTAL);
        marginRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams mrpl = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mrpl.topMargin = dp(14);
        marginRow.setLayoutParams(mrpl);

        TextView label = new TextView(act);
        label.setText("边距");
        label.setTextSize(12);
        label.setTextColor(color(R.color.sub));
        marginRow.addView(label);

        final TextView value = new TextView(act);
        value.setText(margin[0] + "%");
        value.setTextSize(12);
        value.setTextColor(color(R.color.primary));
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(dp(44),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.leftMargin = dp(8);
        value.setLayoutParams(vlp);
        marginRow.addView(value);

        SeekBar bar = new SeekBar(act);
        bar.setMax(25);
        bar.setProgress(margin[0]);
        bar.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                margin[0] = progress;
                value.setText(progress + "%");
                pv.setImageBitmap(frame(src, 192, shape[0], bg[0], margin[0]));
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });
        marginRow.addView(bar);
        box.addView(marginRow);

        TextView hint = new TextView(act);
        hint.setText("改完只影响这一张；想让所有图都用这套，点下面的「应用到全部」。");
        hint.setTextSize(11);
        hint.setTextColor(color(R.color.ink_3));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = dp(10);
        hint.setLayoutParams(hlp);
        box.addView(hint);

        styleChips(shapeChips, shape[0]);
        styleChips(bgChips, bg[0]);
        pv.setImageBitmap(frame(src, 192, shape[0], bg[0], margin[0]));

        new AlertDialog.Builder(act)
                .setTitle("设计：" + shortName(item.name))
                .setView(box)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        mgr.setDesign(pack, item.id, shape[0], bg[0], margin[0]);
                        if (!mgr.isIcoSelected(pack, item.id)) {
                            mgr.setIcoSelected(pack, item.id, true);
                        }
                        refresh();
                    }
                })
                .setNeutralButton("应用到全部", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        for (ImageStore.ImageItem it : store().items()) {
                            mgr.setDesign(pack, it.id, shape[0], bg[0], margin[0]);
                        }
                        refresh();
                        listener.toast("已把这一套设计应用到全部图片");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void randomizeDesign(DeskPackManager.DeskPack pack) {
        List<ImageStore.ImageItem> images = store().items();
        if (images.isEmpty()) {
            listener.toast(act.getString(R.string.desk_no_image));
            return;
        }
        ImageStore.ImageItem pick = images.get((int) (Math.random() * images.size()));
        int[] d = mgr.designOf(pack, pick.id);
        for (ImageStore.ImageItem it : store().items()) {
            mgr.setDesign(pack, it.id, d[0], d[1], d[2]);
        }
        if (!pack.icosInited) {
            List<String> all = new ArrayList<String>();
            for (ImageStore.ImageItem it : images) {
                all.add(it.id);
            }
            mgr.setIcoSelection(pack, all);
        }
        refresh();
        listener.toast("已随机取「" + shortName(pick.name) + "」的设计应用到全部");
    }

    // ================================================================== 指针选图

    private interface OnPick {
        void onPick(ImageStore.ImageItem item);
    }

    private void pickImageForCursor(final DeskPackManager.DeskPack pack, final int state) {
        pickImageDialog("给「" + CursorSpec.NAME[state] + "」选一张图", new OnPick() {
            @Override
            public void onPick(ImageStore.ImageItem item) {
                mgr.setCursor(pack, state, item.id);
                thumbs.clear();
                refresh();
            }
        });
    }

    private void pickImageForAllCursors(final DeskPackManager.DeskPack pack) {
        pickImageDialog("15 个状态都用这一张", new OnPick() {
            @Override
            public void onPick(ImageStore.ImageItem item) {
                for (int i = 0; i < CursorSpec.count(); i++) {
                    mgr.setCursor(pack, i, item.id);
                }
                thumbs.clear();
                refresh();
            }
        });
    }

    /** 带缩略图的选图弹窗：三列网格，点一下就选中（原来只有文件名，等于看不见图）。 */
    private void pickImageDialog(String title, final OnPick cb) {
        final List<ImageStore.ImageItem> images = store().items();
        if (images.isEmpty()) {
            listener.toast(act.getString(R.string.desk_no_image));
            return;
        }
        ScrollView sv = new ScrollView(act);
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(12), dp(4), dp(12), dp(10));
        sv.addView(col);

        final AlertDialog[] holder = new AlertDialog[1];
        LinearLayout row = null;
        for (int i = 0; i < images.size(); i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(act);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
                rlp.topMargin = dp(6);
                row.setLayoutParams(rlp);
                col.addView(row);
            }
            final ImageStore.ImageItem it = images.get(i);
            LinearLayout cell = new LinearLayout(act);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(dp(6), dp(6), dp(6), dp(6));
            cell.setBackgroundResource(R.drawable.bg_tile);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            clp.leftMargin = dp(3);
            clp.rightMargin = dp(3);
            cell.setLayoutParams(clp);

            ImageView iv = new ImageView(act);
            iv.setLayoutParams(new LinearLayout.LayoutParams(dp(56), dp(56)));
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            Bitmap thumb = plainThumb(it, 56);
            if (thumb != null) {
                iv.setImageBitmap(thumb);
            }
            cell.addView(iv);

            TextView nm = new TextView(act);
            nm.setText(shortName(it.name));
            nm.setTextSize(9);
            nm.setSingleLine(true);
            nm.setEllipsize(TextUtils.TruncateAt.END);
            nm.setGravity(Gravity.CENTER);
            nm.setTextColor(color(R.color.ink_2));
            cell.addView(nm);

            cell.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (holder[0] != null) {
                        holder[0].dismiss();
                    }
                    cb.onPick(it);
                }
            });
            row.addView(cell);
        }

        holder[0] = new AlertDialog.Builder(act)
                .setTitle(title)
                .setView(sv)
                .setNegativeButton("取消", null)
                .create();
        holder[0].show();
    }

    private void randomCursors(DeskPackManager.DeskPack pack) {
        List<ImageStore.ImageItem> images = store().items();
        if (images.isEmpty()) {
            listener.toast(act.getString(R.string.desk_no_image));
            return;
        }
        for (int i = 0; i < CursorSpec.count(); i++) {
            ImageStore.ImageItem pick = images.get((int) (Math.random() * images.size()));
            mgr.setCursor(pack, i, pick.id);
        }
        refresh();
        listener.toast("已随机分配 15 个状态");
    }

    // ================================================================== 包信息

    private void editPackInfo() {
        final DeskPackManager.DeskPack pack = mgr.current();
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(4));

        final EditText name = new EditText(act);
        name.setText(pack.name);
        name.setHint("包名");
        name.setSingleLine(true);
        name.setInputType(InputType.TYPE_CLASS_TEXT);
        box.addView(name);

        final EditText author = new EditText(act);
        author.setText(pack.author);
        author.setHint("作者（写进导出的压缩包）");
        author.setSingleLine(true);
        author.setInputType(InputType.TYPE_CLASS_TEXT);
        box.addView(author);

        new AlertDialog.Builder(act)
                .setTitle("电脑图标包信息")
                .setView(box)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String n = name.getText().toString().trim();
                        pack.name = TextUtils.isEmpty(n) ? pack.name : n;
                        pack.author = author.getText().toString().trim();
                        mgr.save();
                        refresh();
                        listener.onDeskPacksChanged();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ================================================================== 导出：ICO

    private void exportIco(final DeskPackManager.DeskPack pack) {
        final List<ImageStore.ImageItem> chosen = new ArrayList<ImageStore.ImageItem>();
        for (int i = 0; i < pack.icos.length(); i++) {
            ImageStore.ImageItem it = store().byId(pack.icos.optString(i));
            if (it != null) {
                chosen.add(it);
            }
        }
        if (chosen.isEmpty()) {
            listener.toast("先至少勾选一张图");
            return;
        }
        listener.toast("正在打包 " + chosen.size() + " 个 .ico…");
        final String folder = baseName(pack.name) + "-图标/";
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    List<Zip.Item> items = new ArrayList<Zip.Item>();
                    for (ImageStore.ImageItem it : chosen) {
                        Bitmap src = load(it, 512);
                        if (src == null) {
                            continue;
                        }
                        int[] d = mgr.designOf(pack, it.id);
                        Bitmap[] frames = new Bitmap[ICO_SIZES.length];
                        for (int i = 0; i < ICO_SIZES.length; i++) {
                            frames[i] = frame(src, ICO_SIZES[i], d[0], d[1], d[2]);
                        }
                        byte[] data = IcoWriter.ico(frames);
                        for (Bitmap b : frames) {
                            b.recycle();
                        }
                        src.recycle();
                        items.add(new Zip.Item(folder + uniqueName(items, baseName(it.name), ".ico"),
                                data, false));
                    }
                    items.add(new Zip.Item(folder + "作者信息.txt", authorBytes(pack).getBytes("UTF-8"), false));
                    items.add(new Zip.Item(folder + "用法说明.txt", icoHelp().getBytes("UTF-8"), false));
                    Zip.write(tempZip(), items);
                    final String out = writeToDownloads(baseName(pack.name) + "-ICO-"
                            + stamp() + ".zip", "application/zip", tempZip());
                    act.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            listener.toast("已导出 " + chosen.size() + " 个 .ico：" + out);
                        }
                    });
                } catch (final Throwable t) {
                    act.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            listener.toast("导出失败：" + t.getClass().getSimpleName()
                                    + (TextUtils.isEmpty(t.getMessage()) ? "" : " " + t.getMessage()));
                        }
                    });
                }
            }
        }).start();
    }

    // ================================================================== 导出：指针

    private void exportCursor(final DeskPackManager.DeskPack pack) {
        final List<Zip.Item> items = new ArrayList<Zip.Item>();
        // 全部塞进一个同名文件夹：直接解压到桌面/下载目录也不会散落一地
        final String folder = baseName(pack.name) + "-指针/";
        final List<Integer> states = new ArrayList<Integer>();
        for (int i = 0; i < CursorSpec.count(); i++) {
            if (mgr.cursorOf(pack, i) != null) {
                states.add(i);
            }
        }
        if (states.isEmpty()) {
            listener.toast("先给指针挑几张图");
            return;
        }
        listener.toast("正在生成 " + states.size() + " 个 .cur…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final int[] cd = mgr.cursorDesignOf(pack);
                    for (int state : states) {
                        String id = mgr.cursorOf(pack, state);
                        ImageStore.ImageItem it = store().byId(id);
                        if (it == null) {
                            continue;
                        }
                        Bitmap src = load(it, 256);
                        if (src == null) {
                            continue;
                        }
                        Bitmap[] frames = new Bitmap[CUR_SIZES.length];
                        for (int i = 0; i < CUR_SIZES.length; i++) {
                            frames[i] = cursorFrame(src, CUR_SIZES[i], cd[0], cd[1], cd[2], cd[3] == 1);
                        }
                        byte[] data = IcoWriter.cur(frames,
                                CursorSpec.HOT[state][0], CursorSpec.HOT[state][1]);
                        for (Bitmap b : frames) {
                            b.recycle();
                        }
                        src.recycle();
                        items.add(new Zip.Item(folder + CursorSpec.FILE[state], data, false));
                    }
                    items.add(new Zip.Item(folder + "install.inf", inf(pack).getBytes("UTF-8"), false));
                    items.add(new Zip.Item(folder + "一键安装指针.cmd", applyCmd().getBytes("UTF-8"), false));
                    items.add(new Zip.Item(folder + "恢复默认指针.cmd", resetCmd().getBytes("UTF-8"), false));
                    items.add(new Zip.Item(folder + "打开指针设置.cmd", openMouseCmd().getBytes("UTF-8"), false));
                    items.add(new Zip.Item(folder + "apply-cursor.ps1",
                            bom(cursorPs1(pack, false)), false));
                    items.add(new Zip.Item(folder + "reset-cursor.ps1",
                            bom(cursorPs1(pack, true)), false));
                    items.add(new Zip.Item(folder + "作者信息.txt", authorBytes(pack).getBytes("UTF-8"), false));
                    items.add(new Zip.Item(folder + "用法说明.txt", curHelp().getBytes("UTF-8"), false));
                    Zip.write(tempZip(), items);
                    final String out = writeToDownloads(baseName(pack.name) + "-指针-"
                            + stamp() + ".zip", "application/zip", tempZip());
                    act.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            listener.toast("已导出指针包（" + states.size() + " 个状态）：" + out);
                        }
                    });
                } catch (final Throwable t) {
                    act.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            listener.toast("导出失败：" + t.getClass().getSimpleName()
                                    + (TextUtils.isEmpty(t.getMessage()) ? "" : " " + t.getMessage()));
                        }
                    });
                }
            }
        }).start();
    }

    private String inf(DeskPackManager.DeskPack pack) {
        String dir = "Cursors\\" + baseName(pack.name);
        String scheme = baseName(pack.name);
        StringBuilder sb = new StringBuilder();
        sb.append("[Version]\n");
        sb.append("signature=\"$CHICAGO$\"\n\n");
        sb.append("[DefaultInstall]\n");
        sb.append("CopyFiles = Scheme.Cur\n");
        sb.append("AddReg    = Scheme.Reg\n\n");
        sb.append("[DestinationDirs]\n");
        sb.append("Scheme.Cur = 10,\"%CUR_DIR%\"\n\n");
        sb.append("[Scheme.Reg]\n");
        sb.append("HKCU,\"Control Panel\\Cursors\\Schemes\",\"%SCHEME_NAME%\",0x00020000,");
        sb.append("\"%10%\\%CUR_DIR%\\%pointer%,%10%\\%CUR_DIR%\\%help%,%10%\\%CUR_DIR%\\%work%,")
                .append("%10%\\%CUR_DIR%\\%busy%,%10%\\%CUR_DIR%\\%cross%,%10%\\%CUR_DIR%\\%text%,")
                .append("%10%\\%CUR_DIR%\\%hand%,%10%\\%CUR_DIR%\\%unavail%,%10%\\%CUR_DIR%\\%vert%,")
                .append("%10%\\%CUR_DIR%\\%horz%,%10%\\%CUR_DIR%\\%dgn1%,%10%\\%CUR_DIR%\\%dgn2%,")
                .append("%10%\\%CUR_DIR%\\%move%,%10%\\%CUR_DIR%\\%alternate%,%10%\\%CUR_DIR%\\%link%\"\n\n");
        sb.append("[Scheme.Cur]\n");
        for (String f : CursorSpec.FILE) {
            sb.append('"').append(f).append("\"\n");
        }
        sb.append("\n[Strings]\n");
        sb.append("CUR_DIR     = \"").append(dir).append("\"\n");
        sb.append("SCHEME_NAME = \"").append(scheme).append("\"\n");
        sb.append("pointer     = \"Normal Select.cur\"\n");
        sb.append("help        = \"Help Select.cur\"\n");
        sb.append("work        = \"Working in Background.cur\"\n");
        sb.append("busy        = \"Busy.cur\"\n");
        sb.append("cross       = \"Precision Select.cur\"\n");
        sb.append("text        = \"Text Select.cur\"\n");
        sb.append("hand        = \"Handwriting.cur\"\n");
        sb.append("unavail     = \"Unavailable.cur\"\n");
        sb.append("vert        = \"Vertical Resize.cur\"\n");
        sb.append("horz        = \"Horizontal Resize.cur\"\n");
        sb.append("dgn1        = \"Diagonal Resize 1.cur\"\n");
        sb.append("dgn2        = \"Diagonal Resize 2.cur\"\n");
        sb.append("move        = \"Move.cur\"\n");
        sb.append("alternate   = \"Alternate Select.cur\"\n");
        sb.append("link        = \"Link Select.cur\"\n");
        return sb.toString();
    }

    /**
     * 一键安装脚本：本体只负责调用 PowerShell，保持纯 ASCII。
     * 以前把中文直接写进 .cmd，cmd 按 936 代码页解码 UTF-8 字节，窗口里全是乱码。
     */
    private String applyCmd() {
        return "@echo off\r\n"
                + "title PigBun cursor install\r\n"
                + "powershell -NoProfile -ExecutionPolicy Bypass -File \"%~dp0apply-cursor.ps1\"\r\n"
                + "if errorlevel 1 echo [!] PowerShell failed to run.\r\n"
                + "pause\r\n";
    }

    private String resetCmd() {
        return "@echo off\r\n"
                + "title PigBun cursor restore\r\n"
                + "powershell -NoProfile -ExecutionPolicy Bypass -File \"%~dp0reset-cursor.ps1\"\r\n"
                + "if errorlevel 1 echo [!] PowerShell failed to run.\r\n"
                + "pause\r\n";
    }

    /** 直接打开系统「鼠标 → 指针」页。 */
    private String openMouseCmd() {
        return "@echo off\r\n"
                + "rundll32.exe shell32.dll,Control_RunDLL main.cpl @0,1\r\n"
                + "start \"\" ms-settings:mousetouchpad\r\n";
    }

    /** UTF-8 + BOM，否则 PowerShell 5.1 会按 GBK 读，中文提示变乱码。 */
    private static byte[] bom(String s) throws java.io.UnsupportedEncodingException {
        byte[] body = s.getBytes("UTF-8");
        byte[] out = new byte[body.length + 3];
        out[0] = (byte) 0xEF;
        out[1] = (byte) 0xBB;
        out[2] = (byte) 0xBF;
        System.arraycopy(body, 0, out, 3, body.length);
        return out;
    }

    /**
     * 真正的安装/还原逻辑。
     *
     * <p>只写当前用户的 HKCU\Control Panel\Cursors，值指向解压目录里的 .cur，不复制文件、不需要管理员。
     * 写完必须调 SystemParametersInfo(SPI_SETCURSORS) 让系统重新加载——光改注册表当前指针不会变，
     * 这也是「点了安装却没反应」的原因；那个 API 的 winIni 要传 0，带 SPIF_UPDATEINIFILE 会返回失败。
     */
    private String cursorPs1(DeskPackManager.DeskPack pack, boolean reset) {
        String scheme = baseName(pack.name);
        StringBuilder sb = new StringBuilder();
        sb.append("# 由 PigBun 生成：").append(reset ? "恢复 Windows 默认指针" : "套用本套指针").append("\r\n");
        sb.append("$ErrorActionPreference = 'Continue'\r\n");
        sb.append("$dir = Split-Path -Parent $MyInvocation.MyCommand.Path\r\n");
        sb.append("$key = 'HKCU:\\Control Panel\\Cursors'\r\n");
        sb.append("$names = @('Arrow','Help','AppStarting','Wait','Crosshair','IBeam','NWPen',")
                .append("'No','SizeNS','SizeWE','SizeNWSE','SizeNESW','SizeAll','UpArrow','Hand')\r\n");
        sb.append("$files = @('Normal Select.cur','Help Select.cur','Working in Background.cur',")
                .append("'Busy.cur','Precision Select.cur','Text Select.cur','Handwriting.cur',")
                .append("'Unavailable.cur','Vertical Resize.cur','Horizontal Resize.cur',")
                .append("'Diagonal Resize 1.cur','Diagonal Resize 2.cur','Move.cur',")
                .append("'Alternate Select.cur','Link Select.cur')\r\n");
        if (reset) {
            sb.append("foreach ($n in $names) {\r\n");
            sb.append("    Remove-ItemProperty -LiteralPath $key -Name $n -ErrorAction SilentlyContinue\r\n");
            sb.append("}\r\n");
            sb.append("Set-ItemProperty -LiteralPath $key -Name '(default)' -Value ''\r\n");
        } else {
            sb.append("$missing = @()\r\n");
            sb.append("for ($i = 0; $i -lt $files.Count; $i++) {\r\n");
            sb.append("    $p = Join-Path $dir $files[$i]\r\n");
            sb.append("    if (Test-Path -LiteralPath $p) {\r\n");
            sb.append("        New-ItemProperty -LiteralPath $key -Name $names[$i] ")
                    .append("-PropertyType ExpandString -Value $p -Force | Out-Null\r\n");
            sb.append("    } else {\r\n");
            sb.append("        $missing += $files[$i]\r\n");
            sb.append("    }\r\n");
            sb.append("}\r\n");
            sb.append("Set-ItemProperty -LiteralPath $key -Name '(default)' -Value '")
                    .append(scheme).append("'\r\n");
            sb.append("New-ItemProperty -LiteralPath $key -Name 'Scheme Source' ")
                    .append("-PropertyType DWord -Value 1 -Force | Out-Null\r\n");
        }
        sb.append("$sig = '[DllImport(\"user32.dll\")] public static extern int SystemParametersInfo(int a, int b, System.IntPtr c, int d);'\r\n");
        sb.append("try {\r\n");
        sb.append("    $api = Add-Type -MemberDefinition $sig -Name 'PigBunSpi' ")
                .append("-Namespace 'PigBun' -PassThru\r\n");
        sb.append("    [void]$api::SystemParametersInfo(0x57, 0, [System.IntPtr]::Zero, 0)\r\n");
        sb.append("} catch {\r\n");
        sb.append("    Start-Process -FilePath 'rundll32.exe' ")
                .append("-ArgumentList 'user32.dll,UpdatePerUserSystemParameters' -NoNewWindow -Wait\r\n");
        sb.append("}\r\n");
        if (!reset) {
            sb.append("if ($missing.Count -gt 0) {\r\n");
            sb.append("    Write-Host ('[!] 缺少文件：' + ($missing -join '、')) -ForegroundColor Yellow\r\n");
            sb.append("}\r\n");
        }
        sb.append("Write-Host ''\r\n");
        if (reset) {
            sb.append("Write-Host '已恢复 Windows 默认指针。' -ForegroundColor Green\r\n");
        } else {
            sb.append("Write-Host ('已套用指针方案：").append(scheme)
                    .append("') -ForegroundColor Green\r\n");
            sb.append("Write-Host '指针应当立刻变化；若没变，注销后重新登录即可。'\r\n");
        }
        return sb.toString();
    }
    private String authorBytes(DeskPackManager.DeskPack pack) {
        return "名称：" + pack.name + "\n"
                + "作者：" + (TextUtils.isEmpty(pack.author) ? "未署名" : pack.author) + "\n"
                + "生成：" + new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(new Date()) + "\n"
                + "由 PigBun 导出\n";
    }

    private String icoHelp() {
        return "一、给快捷方式换图标\n"
                + "1. 右键桌面/开始菜单里的快捷方式 →「属性」→「更改图标」；\n"
                + "2. 点「浏览」，选中这里的 .ico 文件，确定即可。\n\n"
                + "二、给文件夹换图标（效果最接近桌面图标）\n"
                + "1. 右键文件夹 →「属性」→「自定义」→「更改图标」；\n"
                + "2. 选中 .ico 后确定。\n\n"
                + "三、关于尺寸\n"
                + "每个 .ico 里已经含 16/24/32/48/64/128/256 七个尺寸，任务栏、桌面、大图标视图都能自动挑合适的那个。\n";
    }

    private String curHelp() {
        return "一、一键安装（推荐，不需要管理员权限）\n"
                + "1. 压缩包里就是一个文件夹，整个解压出来（别把里面的文件单独拖出来）；\n"
                + "2. 双击文件夹里的「一键安装指针.cmd」；\n"
                + "3. 窗口里显示「已套用指针方案」后，指针就换好了，直接关窗口即可。\n"
                + "4. 想还原：双击「恢复默认指针.cmd」。\n\n"
                + "注意：.cur 必须留在这个文件夹里，别删别挪——注册表里记的是它们的绝对路径。\n"
                + "如果双击 .cmd 弹「Windows 已保护你的电脑」：点「更多信息」→「仍要运行」，\n"
                + "或右键 .cmd →「属性」→ 勾「解除锁定」→ 确定后再双击。\n\n"
                + "二、装成系统里的「指针方案」（会复制到 C:\\Windows\\Cursors，需要管理员）\n"
                + "1. 右键 install.inf →「安装」（有提示就选「仍要安装」）；\n"
                + "2. 打开「设置 → 蓝牙和其他设备 → 鼠标 → 其他鼠标设置 → 指针」，\n"
                + "   在「方案」下拉里选中本套指针，确定。\n\n"
                + "三、手动逐个换\n"
                + "同上进到「指针」页，双击某个状态 →「浏览」，选对应的 .cur 文件即可。\n\n"
                + "四、状态与文件对应\n"
                + "正常选择 = Normal Select.cur，帮助选择 = Help Select.cur，\n"
                + "后台运行 = Working in Background.cur，忙碌 = Busy.cur，\n"
                + "精确定位 = Precision Select.cur，文本选择 = Text Select.cur，\n"
                + "手写 = Handwriting.cur，不可用 = Unavailable.cur，\n"
                + "垂直/水平/两个对角 = Vertical / Horizontal / Diagonal Resize 1|2.cur，\n"
                + "移动 = Move.cur，候选 = Alternate Select.cur，链接选择 = Link Select.cur。\n";
    }
    // ================================================================== 渲染

    /** 套上「形状 + 底色 + 边距」画一帧。 */
    private Bitmap frame(Bitmap src, int size, int shapeIdx, int bgIdx, int marginPct) {
        if (src == null) {
            return Bitmap.createBitmap(Math.max(1, size), Math.max(1, size), Bitmap.Config.ARGB_8888);
        }
        float margin = marginPct / 100f;
        int inner = Math.max(4, Math.round(size * (1f - 2f * margin)));
        Bitmap shaped = IconRenderer.render(src, inner, shapeOf(shapeIdx),
                IconRenderer.DEFAULT_RADIUS, 1f, 0f, 0f, 0f, 0);
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        int bg = bgColorOf(bgIdx);
        if ((bg >>> 24) != 0) {
            c.drawColor(bg);
        }
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        c.drawBitmap(shaped, (size - inner) / 2f, (size - inner) / 2f, p);
        shaped.recycle();
        return out;
    }

    /** 指针：套统一设计（形状 / 底色 / 边距）+ 可选白底转透明。 */
    private Bitmap cursorFrame(Bitmap src, int size, int shapeIdx, int bgIdx,
                               int marginPct, boolean cutWhite) {
        if (src == null) {
            return Bitmap.createBitmap(Math.max(1, size), Math.max(1, size), Bitmap.Config.ARGB_8888);
        }
        float margin = marginPct / 100f;
        int inner = Math.max(4, Math.round(size * (1f - 2f * margin)));
        Bitmap shaped = IconRenderer.render(src, inner, shapeOf(shapeIdx),
                IconRenderer.DEFAULT_RADIUS, 1f, 0f, 0f, 0f, 0);
        if (cutWhite) {
            shaped = cutWhite(shaped);
        }
        if (shaped.getWidth() != inner) {
            inner = shaped.getWidth();
        }
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        int bg = bgColorOf(bgIdx);
        if ((bg >>> 24) != 0) {
            c.drawColor(bg);
        }
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        c.drawBitmap(shaped, (size - shaped.getWidth()) / 2f, (size - shaped.getHeight()) / 2f, p);
        shaped.recycle();
        return out;
    }

    /**
     * 白底抠透明：只清掉「和图像边缘连通的近白区域」。
     *
     * <p>旧做法按亮度逐像素算 alpha（(235-bright)*255/35），浅色插画会整体发虚、
     * 浅色块被抹成半透明。现在从四边向内做连通填充：只有一路连到边上的白才算背景，
     * 画面内部的白色（白兔、高光）和彩色块原样保留，抠完是硬边，不会再半透明。
     */
    private Bitmap cutWhite(Bitmap src) {
        int w = src.getWidth();
        int h = src.getHeight();
        int[] px = new int[w * h];
        src.getPixels(px, 0, w, 0, 0, w, h);

        // 原图本身带透明通道（PNG 去底图）就完全不动：用户已经抠好了，再抠会伤到纯白主体
        for (int i = 0; i < px.length; i++) {
            if (((px[i] >>> 24) & 0xFF) < 250) {
                return src;
            }
        }

        int[] stack = new int[w * h];
        int top = 0;
        boolean[] seen = new boolean[w * h];

        // 只有四边上够白的像素才能当种子
        for (int x = 0; x < w; x++) {
            int i0 = x;
            if (!seen[i0] && nearWhite(px[i0])) {
                seen[i0] = true;
                stack[top++] = i0;
            }
            int i1 = (h - 1) * w + x;
            if (!seen[i1] && nearWhite(px[i1])) {
                seen[i1] = true;
                stack[top++] = i1;
            }
        }
        for (int y = 0; y < h; y++) {
            int i0 = y * w;
            if (!seen[i0] && nearWhite(px[i0])) {
                seen[i0] = true;
                stack[top++] = i0;
            }
            int i1 = y * w + w - 1;
            if (!seen[i1] && nearWhite(px[i1])) {
                seen[i1] = true;
                stack[top++] = i1;
            }
        }
        if (top == 0) {
            return src;                    // 四边都不白，没有可抠的背景
        }

        int cleared = 0;
        while (top > 0) {
            int idx = stack[--top];
            px[idx] = px[idx] & 0x00FFFFFF;
            cleared++;
            int x = idx % w;
            int y = idx / w;
            if (x > 0 && !seen[idx - 1] && nearWhite(px[idx - 1])) {
                seen[idx - 1] = true;
                stack[top++] = idx - 1;
            }
            if (x + 1 < w && !seen[idx + 1] && nearWhite(px[idx + 1])) {
                seen[idx + 1] = true;
                stack[top++] = idx + 1;
            }
            if (y > 0 && !seen[idx - w] && nearWhite(px[idx - w])) {
                seen[idx - w] = true;
                stack[top++] = idx - w;
            }
            if (y + 1 < h && !seen[idx + w] && nearWhite(px[idx + w])) {
                seen[idx + w] = true;
                stack[top++] = idx + w;
            }
        }
        if (cleared * 200 < px.length) {   // 清掉不到 0.5%，等于本来就没白底
            return src;
        }
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setPixels(px, 0, w, 0, 0, w, h);
        src.recycle();
        return out;
    }

    /** 近白判定：三个通道都要够亮，偏色的浅块（浅粉、浅黄）不算背景。 */
    private static boolean nearWhite(int c) {
        int r = (c >> 16) & 0xFF;
        int g = (c >> 8) & 0xFF;
        int b = c & 0xFF;
        return Math.min(r, Math.min(g, b)) >= 232;
    }

    private Bitmap previewThumb(DeskPackManager.DeskPack pack, ImageStore.ImageItem it, int dpSize) {
        int[] d = mgr.designOf(pack, it.id);
        String key = "i" + it.id + "-" + d[0] + "-" + d[1] + "-" + d[2] + "-" + dpSize;
        Bitmap cached = thumbs.get(key);
        if (cached != null && !cached.isRecycled()) {
            return cached;
        }
        Bitmap src = load(it, 192);
        if (src == null) {
            return null;
        }
        Bitmap out = frame(src, dp(dpSize) * 2, d[0], d[1], d[2]);
        src.recycle();
        put(key, out);
        return out;
    }

    private Bitmap cursorThumb(ImageStore.ImageItem it, int dpSize, int[] d) {
        String key = "c" + it.id + "-" + dpSize + "-" + d[0] + "-" + d[1] + "-" + d[2] + "-" + d[3];
        Bitmap cached = thumbs.get(key);
        if (cached != null && !cached.isRecycled()) {
            return cached;
        }
        Bitmap src = load(it, 128);
        if (src == null) {
            return null;
        }
        Bitmap out = cursorFrame(src, dp(dpSize) * 2, d[0], d[1], d[2], d[3] == 1);
        src.recycle();
        put(key, out);
        return out;
    }

    /** 选图弹窗里的原样缩略图，垫一层浅格纹，透明的地方也看得见。 */
    private Bitmap plainThumb(ImageStore.ImageItem it, int dpSize) {
        String key = "p" + it.id + "-" + dpSize;
        Bitmap cached = thumbs.get(key);
        if (cached != null && !cached.isRecycled()) {
            return cached;
        }
        Bitmap src = load(it, 160);
        if (src == null) {
            return null;
        }
        int size = dp(dpSize) * 2;
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint fill = new Paint();
        fill.setColor(0xFFFFFFFF);
        c.drawRect(0, 0, size, size, fill);
        fill.setColor(0xFFEDF3FA);
        int cell = Math.max(4, size / 8);
        for (int y = 0; y < size; y += cell) {
            for (int x = 0; x < size; x += cell) {
                if (((x / cell) + (y / cell)) % 2 == 0) {
                    c.drawRect(x, y, Math.min(size, x + cell), Math.min(size, y + cell), fill);
                }
            }
        }
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        float k = Math.min(size / (float) src.getWidth(), size / (float) src.getHeight());
        int w = Math.max(1, Math.round(src.getWidth() * k));
        int h = Math.max(1, Math.round(src.getHeight() * k));
        c.drawBitmap(src, new Rect(0, 0, src.getWidth(), src.getHeight()),
                new Rect((size - w) / 2, (size - h) / 2, (size - w) / 2 + w, (size - h) / 2 + h), p);
        src.recycle();
        put(key, out);
        return out;
    }

    /** 缩略图缓存：每次点选都会整页重建，不缓存的话每点一下都要重新解码十几张图。 */
    private void put(String key, Bitmap bmp) {
        if (thumbs.size() > 80) {
            for (Bitmap b : thumbs.values()) {
                if (b != null && !b.isRecycled() && b != bmp) {
                    b.recycle();
                }
            }
            thumbs.clear();
        }
        thumbs.put(key, bmp);
    }

    private Bitmap load(ImageStore.ImageItem it, int maxSide) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(it.file.getAbsolutePath(), bounds);
            int sample = 1;
            int longer = Math.max(bounds.outWidth, bounds.outHeight);
            while (longer / (sample * 2) >= maxSide) {
                sample *= 2;
            }
            BitmapFactory.Options opt = new BitmapFactory.Options();
            opt.inSampleSize = sample;
            opt.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeFile(it.file.getAbsolutePath(), opt);
        } catch (Throwable t) {
            return null;
        }
    }

    private static int shapeOf(int idx) {
        if (idx == 1) {
            return IconRenderer.SHAPE_CIRCLE;
        }
        if (idx == 2) {
            return IconRenderer.SHAPE_ORIGIN;
        }
        return IconRenderer.SHAPE_ROUND;
    }

    private static int bgColorOf(int idx) {
        if (idx == BG_WHITE) {
            return 0xFFFFFFFF;
        }
        if (idx == BG_SKY) {
            return 0xFFEAF6FF;
        }
        return 0x00000000;
    }

    // ================================================================== 落盘

    private File tempFile;

    private File tempZip() throws Exception {
        if (tempFile == null) {
            tempFile = new File(act.getCacheDir(), "desk-export.zip");
        }
        return tempFile;
    }

    /** 把临时 zip 复制到系统下载目录，返回给用户看的文件名。 */
    private String writeToDownloads(String fileName, String mime, File src) throws Exception {
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
            cv.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            cv.put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/PigBun");
            Uri uri = act.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            if (uri == null) {
                throw new Exception("无法创建文件");
            }
            OutputStream os = act.getContentResolver().openOutputStream(uri);
            try {
                copy(src, os);
            } finally {
                os.close();
            }
            return fileName;
        }
        File dir = new File(act.getExternalFilesDir(null), "PigBun");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        File dst = new File(dir, fileName);
        FileOutputStream fos = new FileOutputStream(dst);
        try {
            copy(src, fos);
        } finally {
            fos.close();
        }
        return dst.getAbsolutePath();
    }

    private void copy(File src, OutputStream os) throws Exception {
        java.io.FileInputStream in = new java.io.FileInputStream(src);
        try {
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) {
                os.write(buf, 0, n);
            }
        } finally {
            in.close();
        }
    }

    // ================================================================== 小工具

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(act);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        return card;
    }

    private TextView chip(String text, View.OnClickListener click) {
        TextView v = new TextView(act);
        v.setText(text);
        v.setTextSize(12);
        v.setGravity(Gravity.CENTER);
        v.setPadding(0, dp(9), 0, dp(9));
        v.setBackgroundResource(R.drawable.bg_chip);
        v.setTextColor(color(R.color.sub));
        v.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(2);
        lp.rightMargin = dp(2);
        v.setLayoutParams(lp);
        return v;
    }

    private void styleChips(TextView[] chips, int on) {
        for (int i = 0; i < chips.length; i++) {
            boolean sel = i == on;
            chips[i].setBackgroundResource(sel ? R.drawable.bg_chip_on : R.drawable.bg_chip);
            chips[i].setTextColor(color(sel ? R.color.on_brand : R.color.sub));
        }
    }

    private TextView smallBtn(String text, View.OnClickListener click) {
        TextView v = new TextView(act);
        v.setText(text);
        v.setTextSize(12);
        v.setGravity(Gravity.CENTER);
        v.setPadding(0, dp(9), 0, dp(9));
        v.setBackgroundResource(R.drawable.bg_chip);
        v.setTextColor(color(R.color.primary));
        v.setOnClickListener(click);
        return v;
    }

    private TextView bigBtn(String text, boolean primary, View.OnClickListener click) {
        TextView v = new TextView(act);
        v.setText(text);
        v.setTextSize(15);
        v.setGravity(Gravity.CENTER);
        v.setBackgroundResource(primary ? R.drawable.bg_btn_primary : R.drawable.bg_btn_ghost);
        v.setTextColor(color(primary ? R.color.btn_primary_text : R.color.primary));
        v.setOnClickListener(click);
        return v;
    }

    private LinearLayout.LayoutParams weight() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(3);
        lp.rightMargin = dp(3);
        return lp;
    }

    private static String baseName(String name) {
        if (TextUtils.isEmpty(name)) {
            return "图标";
        }
        String n = name.trim();
        int dot = n.lastIndexOf('.');
        if (dot > 0) {
            n = n.substring(0, dot);
        }
        n = n.replaceAll("[\\\\/:*?\"<>|]", "_");
        return TextUtils.isEmpty(n) ? "图标" : n;
    }

    private static String shortName(String name) {
        if (name == null) {
            return "";
        }
        return name.length() > 10 ? name.substring(0, 10) + "…" : name;
    }

    private static String uniqueName(List<Zip.Item> items, String base, String ext) {
        String name = base + ext;
        int n = 2;
        while (true) {
            boolean clash = false;
            for (Zip.Item it : items) {
                if (it.name.equals(name)) {
                    clash = true;
                    break;
                }
            }
            if (!clash) {
                return name;
            }
            name = base + "-" + (n++) + ext;
        }
    }

    private String stamp() {
        return new SimpleDateFormat("MMdd-HHmm", Locale.US).format(new Date());
    }

    private int color(int id) {
        return act.getResources().getColor(id);
    }

    private int dp(int v) {
        return Math.round(v * act.getResources().getDisplayMetrics().density);
    }
}
