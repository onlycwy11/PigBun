package com.iconpack.studio.generated;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;
import android.view.animation.AnimationSet;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LayoutAnimationController;
import android.view.animation.OvershootInterpolator;
import android.view.animation.ScaleAnimation;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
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
 *
 * <p>视觉规则（和「图匠」主机一致）：白底 + 一层很淡的天青，主色只出现在该被点到的地方。
 * 顶部是一段从上往下变淡的 hero 区，包图标后面压一圈会呼吸的淡蓝光晕，
 * 下面的图标墙用三列白卡片，进页时逐个「弹」出来；页面本身没有任何黑色色块。
 *
 * <p>缩略图直接用包里已经打好的 ic_000… 资源，名字来自 assets/icons.txt。
 */
public class PackInfoActivity extends Activity {

    private static final String COLOR_BG = "#F7FAFD";
    private static final String COLOR_HERO_TOP = "#E9F4FE";
    private static final String COLOR_INK = "#1B2A3A";
    private static final String COLOR_INK2 = "#6E8399";
    private static final String COLOR_INK3 = "#A7B7C7";
    private static final String COLOR_BRAND = "#2A7FBF";
    private static final String COLOR_BRAND_SOFT = "#E3F1FB";
    private static final String COLOR_LINE = "#E9F2FA";
    private static final String COLOR_LINE_STRONG = "#D8E8F4";

    private static final class Item {
        String label;
        String pkg;
        int resId;
    }

    private final List<Item> items = new ArrayList<Item>();

    /**
     * 图标墙的入场动画是否已经播过。
     *
     * <p>false 的时候，adapter 造出来的格子直接是「透明 + 缩小」的，
     * 这样第一帧就不会先画出完整内容再被动画吃掉 —— 之前那下「闪」就是这么来的。
     */
    private boolean gridEnterPlayed;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 关掉窗口自身的开/关动画：系统那段（尤其 Android 12+ 的开屏图标）和页面里的
        // 入场动画叠起来，看起来就是「先出来一次、闪一下、再动一次」。
        try {
            getWindow().setWindowAnimations(0);
        } catch (Throwable ignored) {
        }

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
        lightSystemBars();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor(COLOR_BG));

        final LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(20), dp(28), dp(20), dp(16));
        GradientDrawable heroBg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.parseColor(COLOR_HERO_TOP), Color.parseColor(COLOR_BG)});
        float r = dp(26);
        heroBg.setCornerRadii(new float[]{0, 0, 0, 0, r, r, r, r});
        hero.setBackground(heroBg);

        // ---------- 包图标：白底板 + 背后一圈会呼吸的淡蓝光晕 ----------
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        final View glow = new View(this);
        GradientDrawable glowBg = new GradientDrawable();
        glowBg.setShape(GradientDrawable.OVAL);
        glowBg.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        glowBg.setColors(new int[]{0x4D3B9BE8, 0x003B9BE8});
        glowBg.setGradientRadius(dp(58));
        glow.setBackground(glowBg);

        final ImageView avatar = new ImageView(this);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable plate = round(Color.WHITE, dp(20), Color.parseColor(COLOR_LINE_STRONG));
        avatar.setBackground(plate);
        avatar.setClipToOutline(true);

        int packIcon = getResources().getIdentifier("icon", "drawable", getPackageName());
        if (packIcon != 0) {
            avatar.setImageResource(packIcon);
        } else {
            avatar.setBackground(round(Color.parseColor(COLOR_BRAND_SOFT), dp(20), 0));
        }

        FrameLayout iconBox = new FrameLayout(this);
        FrameLayout.LayoutParams glowLp = new FrameLayout.LayoutParams(dp(96), dp(96));
        glowLp.gravity = Gravity.CENTER;
        iconBox.addView(glow, glowLp);
        FrameLayout.LayoutParams avatarLp = new FrameLayout.LayoutParams(dp(74), dp(74));
        avatarLp.gravity = Gravity.CENTER;
        iconBox.addView(avatar, avatarLp);
        LinearLayout.LayoutParams boxLp = new LinearLayout.LayoutParams(dp(96), dp(96));
        boxLp.rightMargin = dp(14);
        titleRow.addView(iconBox, boxLp);

        // ---------- 名称 / 作者 / 图标数 ----------
        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(this);
        title.setText(name);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        title.setTextColor(Color.parseColor(COLOR_INK));
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleBox.addView(title);

        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        chipRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams chipRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chipRowLp.topMargin = dp(8);

        final TextView countChip = chip("0 个图标");
        chipRow.addView(countChip);

        TextView authorChip = chip(author.isEmpty() ? "匿名作者" : author);
        LinearLayout.LayoutParams authorLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        authorLp.leftMargin = dp(6);
        chipRow.addView(authorChip, authorLp);
        titleBox.addView(chipRow, chipRowLp);

        // 中文 slogan：只在说明页出现一行小字，不抢标题
        TextView slogan = new TextView(this);
        slogan.setText("把图标包成小猪");
        slogan.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        slogan.setTextColor(Color.parseColor(COLOR_INK3));
        slogan.setPadding(0, dp(4), 0, 0);
        titleBox.addView(slogan);

        titleRow.addView(titleBox, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        hero.addView(titleRow);

        if (!desc.isEmpty()) {
            TextView note = new TextView(this);
            note.setText(desc);
            note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            note.setTextColor(Color.parseColor(COLOR_INK2));
            note.setLineSpacing(dp(4), 1f);
            note.setPadding(0, dp(14), 0, 0);
            hero.addView(note);
        }

        // ---------- 小标题 ----------
        LinearLayout sectionRow = new LinearLayout(this);
        sectionRow.setOrientation(LinearLayout.HORIZONTAL);
        sectionRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams sectionLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sectionLp.topMargin = dp(22);

        TextView sectionTitle = new TextView(this);
        sectionTitle.setText("包里的图标");
        sectionTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        sectionTitle.setTextColor(Color.parseColor(COLOR_INK));
        sectionRow.addView(sectionTitle, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView sectionTag = new TextView(this);
        sectionTag.setText("按生成顺序");
        sectionTag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        sectionTag.setTextColor(Color.parseColor(COLOR_INK3));
        sectionRow.addView(sectionTag);

        hero.addView(sectionRow, sectionLp);

        TextView sectionSub = new TextView(this);
        sectionSub.setText("以下已罗列展示包内所含图标，装包以后桌面将从这里取图");
        sectionSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        sectionSub.setTextColor(Color.parseColor(COLOR_INK3));
        sectionSub.setPadding(0, dp(5), 0, 0);
        hero.addView(sectionSub);

        root.addView(hero, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final WaveGrid grid = new WaveGrid(this);
        grid.setNumColumns(3);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setHorizontalSpacing(dp(10));
        grid.setVerticalSpacing(dp(10));
        grid.setPadding(dp(16), dp(10), dp(16), dp(8));
        grid.setClipToPadding(false);
        grid.setVerticalScrollBarEnabled(false);
        grid.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        grid.setAdapter(new IconAdapter());

        if (items.isEmpty()) {
            LinearLayout emptyCard = new LinearLayout(this);
            emptyCard.setOrientation(LinearLayout.VERTICAL);
            emptyCard.setGravity(Gravity.CENTER);
            emptyCard.setBackground(round(Color.WHITE, dp(18), Color.parseColor(COLOR_LINE)));
            emptyCard.setPadding(dp(20), dp(28), dp(20), dp(28));
            LinearLayout.LayoutParams ecLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ecLp.leftMargin = dp(20);
            ecLp.rightMargin = dp(20);
            ecLp.topMargin = dp(6);

            TextView empty = new TextView(this);
            empty.setText("这个包里还没有图标");
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            empty.setTextColor(Color.parseColor(COLOR_INK));
            emptyCard.addView(empty);

            TextView emptySub = new TextView(this);
            emptySub.setText("回「PigBun」给 App 配几张图，重新生成一次即可");
            emptySub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            emptySub.setTextColor(Color.parseColor(COLOR_INK3));
            emptySub.setPadding(0, dp(6), 0, 0);
            emptyCard.addView(emptySub);

            root.addView(emptyCard, ecLp);
        } else {
            root.addView(grid, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        }

        // ---------- 怎么用 ----------
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setBackground(round(Color.WHITE, dp(18), Color.parseColor(COLOR_LINE)));
        footer.setPadding(dp(18), dp(15), dp(18), dp(15));
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fp.leftMargin = dp(20);
        fp.rightMargin = dp(20);
        fp.topMargin = dp(6);
        fp.bottomMargin = dp(22);

        TextView howTitle = new TextView(this);
        howTitle.setText("怎么用");
        howTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        howTitle.setTextColor(Color.parseColor(COLOR_INK));
        footer.addView(howTitle);

        TextView how = new TextView(this);
        how.setText("部分支持更换图标包的操作系统（如 ColorOS 16）：桌面长按任意图标 →「（更多）编辑」→ 弹窗里点「APP 当前图标」"
                + " → 展开图标包分组 → 选这里面的图标。想一次换全局，部分机型可长按桌面空白 →「图标」→ 选「"
                + name + "」\n"
                + "Nova / Lawnchair 等桌面：设置 →「图标包」→ 选「" + name + "」");
        how.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        how.setTextColor(Color.parseColor(COLOR_INK2));
        how.setLineSpacing(dp(5), 1f);
        how.setPadding(0, dp(8), 0, 0);
        footer.addView(how);

        root.addView(footer, fp);
        setContentView(root);

        // ================= 动画 =================

        // 1. hero 从下往上浮出来，带一点点放大（放慢一点，看得清）
        hero.setAlpha(0f);
        hero.setTranslationY(dp(22));
        hero.setScaleX(0.97f);
        hero.setScaleY(0.97f);
        hero.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                .setStartDelay(80).setDuration(640)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        // 入场结束才挂滚动监听：AbsListView 首次布局就会回调一次 onScroll，
                        // 若这时直接 setAlpha(1 - 0.5t)，会把正在淡入的 hero 一把拉到 1，
                        // 下一帧动画又把它按回 0.x —— 看着就是「出现、闪一下、再出现」。
                        if (items.isEmpty()) {
                            return;
                        }
                        grid.setOnScrollListener(new AbsListView.OnScrollListener() {
                            @Override
                            public void onScrollStateChanged(AbsListView v, int state) {
                            }

                            @Override
                            public void onScroll(AbsListView v, int first, int visible, int totalItems) {
                                float t = Math.max(0f, Math.min(1f, first / 3f));
                                hero.setAlpha(1f - 0.5f * t);
                                hero.setTranslationY(-dp(8) * t);
                            }
                        });
                    }
                })
                .start();

        // 2. 包图标：背后光晕一呼一吸，图标本身极轻微地共振
        if (packIcon != 0) {
            ObjectAnimator pulse = ObjectAnimator.ofFloat(glow, "alpha", 0.4f, 0.95f);
            pulse.setDuration(1700);
            pulse.setRepeatCount(ValueAnimator.INFINITE);
            pulse.setRepeatMode(ValueAnimator.REVERSE);
            pulse.setInterpolator(new AccelerateDecelerateInterpolator());
            pulse.start();

            ObjectAnimator breath = ObjectAnimator.ofPropertyValuesHolder(avatar,
                    PropertyValuesHolder.ofFloat("scaleX", 1f, 1.04f),
                    PropertyValuesHolder.ofFloat("scaleY", 1f, 1.04f));
            breath.setDuration(2300);
            breath.setStartDelay(120);
            breath.setRepeatCount(ValueAnimator.INFINITE);
            breath.setRepeatMode(ValueAnimator.REVERSE);
            breath.setInterpolator(new AccelerateDecelerateInterpolator());
            breath.start();
        }

        // 3. 图标数从 0 数到 N
        ValueAnimator counter = ValueAnimator.ofInt(0, total);
        counter.setDuration(1040);
        counter.setStartDelay(260);
        counter.setInterpolator(new DecelerateInterpolator());
        counter.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                countChip.setText(a.getAnimatedValue() + " 个图标");
            }
        });
        counter.start();

        // 4. 图标墙一格一格弹出来（缩放 + 淡入，带一点点回弹；节奏放慢）
        //    注意：这里不用 LayoutAnimationController —— 它会在 GridView 每次重新布局时重播一遍，
        //    表现就是「先弹出来、又整体消失、再弹一次」的闪。改成手动给当前可见的每一格排队。
        if (!items.isEmpty()) {
            playGridEnter(grid);
        }

        // 6. 底部说明稍晚一点浮上来
        footer.setAlpha(0f);
        footer.setTranslationY(dp(20));
        footer.animate().alpha(1f).translationY(0f)
                .setStartDelay(460).setDuration(600)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    /**
     * 图标墙入场：只播一次。
     *
     * <p>手动给「当前可见的每一格」排一个延迟，而不是交给 LayoutAnimationController。
     * 后者绑在 view 上，GridView 之后任何一次重新布局（测量、滚动条出现、监听器挂着触发重排）
     * 都会把整套动画再播一遍，看起来就是闪了一下、动画重来。这里一次性播完就结束，不再复播。
     */
    private void playGridEnter(final WaveGrid grid) {
        grid.postDelayed(new Runnable() {
            private int tries = 0;

            @Override
            public void run() {
                int n = grid.getChildCount();
                if (n == 0 && tries++ < 10) {
                    // 还在测量，等下一帧再来，避免动画整段跳过
                    grid.postDelayed(this, 100);
                    return;
                }
                gridEnterPlayed = true;
                for (int i = 0; i < n; i++) {
                    View cell = grid.getChildAt(i);
                    if (cell == null) {
                        continue;
                    }
                    cell.animate().cancel();
                    cell.setScaleX(0.88f);
                    cell.setScaleY(0.88f);
                    cell.animate()
                            .alpha(1f).scaleX(1f).scaleY(1f)
                            .setStartDelay(i * 95L)
                            .setDuration(560)
                            .setInterpolator(new OvershootInterpolator(1.05f))
                            .start();
                }
                if (n == 0) {
                    // 极端情况（没量出来）：直接把内容显出来，不要留一堵透明墙
                    grid.setAlpha(1f);
                    for (int i = 0; i < grid.getChildCount(); i++) {
                        View cell = grid.getChildAt(i);
                        if (cell != null) {
                            cell.setAlpha(1f);
                            cell.setScaleX(1f);
                            cell.setScaleY(1f);
                        }
                    }
                }
            }
        }, 240);
    }

    // ================================================================== 工具

    private void lightSystemBars() {
        try {
            getWindow().setStatusBarColor(Color.parseColor(COLOR_HERO_TOP));
            getWindow().setNavigationBarColor(Color.parseColor(COLOR_BG));
            int flags = 0;
            if (Build.VERSION.SDK_INT >= 23) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            }
            if (Build.VERSION.SDK_INT >= 26) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            if (flags != 0) {
                getWindow().getDecorView().setSystemUiVisibility(flags);
            }
        } catch (Throwable ignored) {
        }
    }

    private TextView chip(String text) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        v.setTextColor(Color.parseColor(COLOR_BRAND));
        v.setBackground(round(Color.parseColor(COLOR_BRAND_SOFT), dp(99), 0));
        v.setPadding(dp(10), dp(4), dp(10), dp(4));
        v.setSingleLine(true);
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        v.setMaxWidth(dp(150));
        return v;
    }

    /**
     * 会「起伏」的图标墙：手指划过哪一格，那一格先弹一下，
     * 上下左右的邻居晚 40~85ms 跟着起伏，连起来就是一道从指尖往外传的波。
     *
     * <p>只有格子本身的缩放/位移，不画任何圆形水波环。
     * 不改 GridView 的滚动行为：只是在拦截/消费事件时顺手算一下落在哪一格。
     */
    private class WaveGrid extends GridView {

        private int lastPos = INVALID_POSITION;

        WaveGrid(Context context) {
            super(context);
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            handleWave(ev);
            return super.onInterceptTouchEvent(ev);
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            handleWave(ev);
            return super.onTouchEvent(ev);
        }

        private void handleWave(MotionEvent ev) {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
                waveAt(ev.getX(), ev.getY());
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                lastPos = INVALID_POSITION;
            }
        }

        private void waveAt(float x, float y) {
            int pos = pointToPosition((int) x, (int) y);
            if (pos == INVALID_POSITION || pos == lastPos) {
                return;
            }
            lastPos = pos;
            // 正中间最明显，同排邻居次之，上下两排最轻、最晚
            bump(pos, 1.13f, -7, 0);
            bump(pos - 1, 1.06f, -4, 40);
            bump(pos + 1, 1.06f, -4, 40);
            bump(pos - 3, 1.04f, -2, 85);
            bump(pos + 3, 1.04f, -2, 85);
        }

        /** 弹起 → 回弹落回原位。scale 由调用方决定，dy 用 dp。 */
        private void bump(int pos, final float scale, int dyDp, long delay) {
            int index = pos - getFirstVisiblePosition();
            if (index < 0 || index >= getChildCount()) {
                return;
            }
            final View cell = getChildAt(index);
            if (cell == null) {
                return;
            }
            cell.animate().cancel();
            cell.setScaleX(1f);
            cell.setScaleY(1f);
            cell.setTranslationY(0f);
            cell.animate()
                    .scaleX(scale).scaleY(scale).translationY(dp(dyDp))
                    .setDuration(150)
                    .setStartDelay(delay)
                    .setInterpolator(new DecelerateInterpolator())
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            cell.animate().scaleX(1f).scaleY(1f).translationY(0f)
                                    .setDuration(360)
                                    .setInterpolator(new OvershootInterpolator(1.25f))
                                    .start();
                        }
                    })
                    .start();
        }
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
                cell.setBackground(round(Color.WHITE, dp(16), Color.parseColor(COLOR_LINE)));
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
                // 复用之前先把上一格的起伏动画清掉，免得留下一个被放大/半透明的格子
                cell.animate().cancel();
                cell.setAlpha(1f);
                cell.setScaleX(1f);
                cell.setScaleY(1f);
                cell.setTranslationY(0f);
            }

            if (it.resId != 0) {
                icon.setImageResource(it.resId);
            } else {
                icon.setImageDrawable(null);
            }
            label.setText(it.label);

            // 入场动画还没开始的这段时间里，格子必须是「看不见」的，
            // 否则第一帧会先把整墙画出来，再被动画从 0 拉一遍，看起来就是闪。
            if (!gridEnterPlayed) {
                cell.setAlpha(0f);
                cell.setScaleX(0.88f);
                cell.setScaleY(0.88f);
            }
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
