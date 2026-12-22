package com.iconpack.studio.generated;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AlphaAnimation;
import android.view.animation.AnimationSet;
import android.view.animation.LayoutAnimationController;
import android.view.animation.TranslateAnimation;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 图标包安装后的说明页：包名、作者、备注，以及「包里的每一个图标」的缩略图和名字。
 * 缩略图直接用包里已经打好的 ic_000… 资源，名字来自 assets/icons.txt。
 */
public class PackInfoActivity extends Activity {

    private static final String COLOR_BG = "#F7FAFD";
    private static final String COLOR_INK = "#1B2A3A";
    private static final String COLOR_INK2 = "#6E8399";
    private static final String COLOR_INK3 = "#A7B7C7";
    private static final String COLOR_BRAND = "#2A7FBF";
    private static final String COLOR_SOFT = "#E9F2FA";

    private static final class Item {
        String label;
        String pkg;
        int resId;
    }

    private final List<Item> items = new ArrayList<Item>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        String name = "图标包";
        String author = "";
        String desc = "";
        int count = 0;

        try {
            String info = readAsset("pack_info.txt");
            for (String line : info.split("\n")) {
                int eq = line.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String k = line.substring(0, eq).trim();
                String v = line.substring(eq + 1).trim();
                if ("name".equals(k) && !v.isEmpty()) {
                    name = v;
                } else if ("author".equals(k)) {
                    author = v;
                } else if ("description".equals(k)) {
                    desc = v;
                } else if ("icons".equals(k)) {
                    try {
                        count = Integer.parseInt(v);
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }

        try {
            String list = readAsset("icons.txt");
            for (String line : list.split("\n")) {
                String s = line.trim();
                if (s.isEmpty()) {
                    continue;
                }
                int tab = s.indexOf('\t');
                Item it = new Item();
                it.label = tab > 0 ? s.substring(0, tab) : s;
                it.pkg = tab > 0 ? s.substring(tab + 1) : "";
                if (it.label.isEmpty()) {
                    continue;
                }
                it.resId = getResources().getIdentifier(
                        String.format(java.util.Locale.US, "ic_%03d", items.size()),
                        "drawable", getPackageName());
                items.add(it);
            }
        } catch (Throwable ignored) {
        }
        if (count <= 0) {
            count = items.size();
        }
        final int total = count;

        setTitle(name);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor(COLOR_BG));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(20), dp(26), dp(20), dp(4));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        int packIcon = getResources().getIdentifier("icon", "drawable", getPackageName());
        if (packIcon != 0) {
            ImageView avatar = new ImageView(this);
            avatar.setImageResource(packIcon);
            avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
            avatar.setBackground(round(Color.WHITE, dp(16), Color.parseColor(COLOR_SOFT)));
            LinearLayout.LayoutParams av = new LinearLayout.LayoutParams(dp(52), dp(52));
            av.rightMargin = dp(14);
            titleRow.addView(avatar, av);
        }

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(this);
        title.setText(name);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        title.setTextColor(Color.parseColor(COLOR_INK));
        titleBox.addView(title);

        TextView meta = new TextView(this);
        meta.setText((author.isEmpty() ? "未署名" : author) + "  ·  " + total + " 个图标");
        meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        meta.setTextColor(Color.parseColor(COLOR_BRAND));
        meta.setPadding(0, dp(4), 0, 0);
        titleBox.addView(meta);

        titleRow.addView(titleBox, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(titleRow);

        if (!desc.isEmpty()) {
            TextView note = new TextView(this);
            note.setText(desc);
            note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            note.setTextColor(Color.parseColor(COLOR_INK2));
            note.setLineSpacing(dp(4), 1f);
            note.setPadding(0, dp(12), 0, 0);
            header.addView(note);
        }

        TextView sectionTitle = new TextView(this);
        sectionTitle.setText("包里的图标");
        sectionTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        sectionTitle.setTextColor(Color.parseColor(COLOR_INK));
        sectionTitle.setPadding(0, dp(20), 0, 0);
        header.addView(sectionTitle);

        TextView sectionSub = new TextView(this);
        sectionSub.setText("下面每一个都是打包进去的图标，顺序和生成时一致");
        sectionSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        sectionSub.setTextColor(Color.parseColor(COLOR_INK3));
        sectionSub.setPadding(0, dp(4), 0, 0);
        header.addView(sectionSub);

        root.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final GridView grid = new GridView(this);
        grid.setNumColumns(3);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setHorizontalSpacing(dp(10));
        grid.setVerticalSpacing(dp(10));
        grid.setPadding(dp(16), dp(12), dp(16), dp(8));
        grid.setClipToPadding(false);
        grid.setVerticalScrollBarEnabled(false);
        grid.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        grid.setAdapter(new IconAdapter());

        if (items.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("这个包里没有图标");
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            empty.setTextColor(Color.parseColor(COLOR_INK2));
            empty.setPadding(dp(20), dp(20), dp(20), dp(20));
            root.addView(empty);
        } else {
            root.addView(grid, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        }

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setBackground(round(Color.WHITE, dp(18), 0));
        footer.setPadding(dp(18), dp(14), dp(18), dp(14));
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fp.leftMargin = dp(20);
        fp.rightMargin = dp(20);
        fp.topMargin = dp(4);
        fp.bottomMargin = dp(20);

        TextView howTitle = new TextView(this);
        howTitle.setText("怎么用");
        howTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        howTitle.setTextColor(Color.parseColor(COLOR_INK));
        footer.addView(howTitle);

        TextView how = new TextView(this);
        how.setText("OPPO / realme（ColorOS）：桌面长按任意图标 →「编辑」→ 弹窗里点「APP 当前图标」"
                + " → 展开图标包分组 → 选这里面的图标。想一次换全局，就长按桌面空白 →「图标」→ 选「"
                + name + "」\n"
                + "Nova / Lawnchair 等桌面：设置 →「图标包」→ 选「" + name + "」");
        how.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        how.setTextColor(Color.parseColor(COLOR_INK2));
        how.setLineSpacing(dp(5), 1f);
        how.setPadding(0, dp(8), 0, 0);
        footer.addView(how);

        root.addView(footer, fp);
        setContentView(root);

        header.setAlpha(0f);
        header.setTranslationY(dp(14));
        header.animate().alpha(1f).translationY(0f).setDuration(320).start();

        AnimationSet set = new AnimationSet(true);
        set.addAnimation(new AlphaAnimation(0f, 1f));
        set.addAnimation(new TranslateAnimation(0f, 0f, dp(16), 0f));
        set.setDuration(300);
        LayoutAnimationController lac = new LayoutAnimationController(set, 0.05f);
        lac.setOrder(LayoutAnimationController.ORDER_NORMAL);
        grid.setLayoutAnimation(lac);
        grid.post(new Runnable() {
            @Override
            public void run() {
                grid.scheduleLayoutAnimation();
            }
        });
    }

    private final class IconAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return items.size();
        }

        @Override
        public Object getItem(int position) {
            return items.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Item it = items.get(position);
            LinearLayout cell;
            ImageView icon;
            TextView label;
            if (convertView == null) {
                cell = new LinearLayout(PackInfoActivity.this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                cell.setBackground(round(Color.WHITE, dp(16), Color.parseColor(COLOR_SOFT)));
                cell.setPadding(dp(8), dp(12), dp(8), dp(10));
                cell.setLayoutParams(new AbsListView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

                icon = new ImageView(PackInfoActivity.this);
                int side = dp(54);
                cell.addView(icon, new LinearLayout.LayoutParams(side, side));

                label = new TextView(PackInfoActivity.this);
                label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                label.setTextColor(Color.parseColor(COLOR_INK));
                label.setGravity(Gravity.CENTER);
                label.setSingleLine(true);
                label.setEllipsize(android.text.TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.topMargin = dp(8);
                cell.addView(label, lp);

                cell.setTag(new View[]{icon, label});
            } else {
                cell = (LinearLayout) convertView;
                View[] holder = (View[]) cell.getTag();
                icon = (ImageView) holder[0];
                label = (TextView) holder[1];
            }

            if (it.resId != 0) {
                icon.setImageResource(it.resId);
            } else {
                icon.setImageDrawable(null);
            }
            label.setText(it.label);
            return cell;
        }
    }

    private GradientDrawable round(int color, int radius, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        if (strokeColor != 0) {
            d.setStroke(dp(1), strokeColor);
        }
        return d;
    }

    private String readAsset(String name) throws Exception {
        InputStream is = getAssets().open(name);
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            return new String(bos.toByteArray(), "UTF-8");
        } finally {
            is.close();
        }
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
