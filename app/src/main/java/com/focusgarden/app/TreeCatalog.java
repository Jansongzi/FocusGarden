package com.focusgarden.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.SparseArray;

/**
 * Registry of 3D clay diorama tree species (`lemon`, `apple`), fruit anchors on mature crowns,
 * growth-stage captions, and a shared native-resolution bitmap cache for drawable-nodpi WebPs.
 */
final class TreeCatalog {
    record FruitAnchor(float xRatio, float yRatio, float scale, float rotDeg) {}

    record Species(
            String id,
            String name,
            String fruitName,
            String tag,
            int accentColor,
            int[] stageRes,
            int fruitRes,
            FruitAnchor[] anchors
    ) {}

    static final Species LEMON = new Species(
            "lemon",
            "青柠树",
            "青柠果",
            "1天小目标",
            0xFFE0B422,
            new int[]{
                    R.drawable.tree_lemon_s0,
                    R.drawable.tree_lemon_s1,
                    R.drawable.tree_lemon_s2,
                    R.drawable.tree_lemon_s3
            },
            R.drawable.fruit_lemon,
            new FruitAnchor[]{
                    new FruitAnchor(0.521f, 0.215f, 0.135f, -8f),
                    new FruitAnchor(0.355f, 0.371f, 0.142f, 10f),
                    new FruitAnchor(0.494f, 0.369f, 0.145f, -4f),
                    new FruitAnchor(0.660f, 0.395f, 0.140f, 12f),
                    new FruitAnchor(0.559f, 0.482f, 0.142f, -9f)
            }
    );

    static final Species APPLE = new Species(
            "apple",
            "红苹果树",
            "红苹果",
            "3天+阶段",
            0xFFD84B45,
            new int[]{
                    R.drawable.tree_apple_s0,
                    R.drawable.tree_apple_s1,
                    R.drawable.tree_apple_s2,
                    R.drawable.tree_apple_s3
            },
            R.drawable.fruit_apple,
            new FruitAnchor[]{
                    new FruitAnchor(0.357f, 0.469f, 0.145f, -10f),
                    new FruitAnchor(0.520f, 0.275f, 0.135f, 6f),
                    new FruitAnchor(0.445f, 0.508f, 0.148f, -5f),
                    new FruitAnchor(0.680f, 0.404f, 0.140f, 12f),
                    new FruitAnchor(0.613f, 0.535f, 0.145f, 7f)
            }
    );

    static final Species PEACH = new Species(
            "peach",
            "水蜜桃树",
            "水蜜桃",
            "温柔治愈",
            0xFFF07C98,
            new int[]{
                    R.drawable.tree_peach_s0,
                    R.drawable.tree_peach_s1,
                    R.drawable.tree_peach_s2,
                    R.drawable.tree_peach_s3
            },
            R.drawable.fruit_peach,
            new FruitAnchor[]{
                    new FruitAnchor(0.500f, 0.209f, 0.136f, -6f),
                    new FruitAnchor(0.312f, 0.334f, 0.144f, 9f),
                    new FruitAnchor(0.506f, 0.365f, 0.146f, -4f),
                    new FruitAnchor(0.686f, 0.330f, 0.142f, 11f),
                    new FruitAnchor(0.404f, 0.471f, 0.144f, -9f)
            }
    );

    static final Species ORANGE = new Species(
            "orange",
            "蜜橘树",
            "甜蜜橘",
            "元气活力",
            0xFFF28C28,
            new int[]{
                    R.drawable.tree_orange_s0,
                    R.drawable.tree_orange_s1,
                    R.drawable.tree_orange_s2,
                    R.drawable.tree_orange_s3
            },
            R.drawable.fruit_orange,
            new FruitAnchor[]{
                    new FruitAnchor(0.498f, 0.209f, 0.136f, -6f),
                    new FruitAnchor(0.348f, 0.334f, 0.144f, 9f),
                    new FruitAnchor(0.504f, 0.365f, 0.146f, -4f),
                    new FruitAnchor(0.648f, 0.330f, 0.142f, 11f),
                    new FruitAnchor(0.428f, 0.477f, 0.144f, -9f)
            }
    );

    static final Species CHERRY = new Species(
            "cherry",
            "甜樱桃树",
            "红樱桃",
            "精致陪伴",
            0xFFD63B5C,
            new int[]{
                    R.drawable.tree_cherry_s0,
                    R.drawable.tree_cherry_s1,
                    R.drawable.tree_cherry_s2,
                    R.drawable.tree_cherry_s3
            },
            R.drawable.fruit_cherry,
            new FruitAnchor[]{
                    new FruitAnchor(0.500f, 0.209f, 0.136f, -6f),
                    new FruitAnchor(0.316f, 0.334f, 0.144f, 9f),
                    new FruitAnchor(0.506f, 0.365f, 0.146f, -4f),
                    new FruitAnchor(0.682f, 0.330f, 0.142f, 11f),
                    new FruitAnchor(0.383f, 0.438f, 0.144f, -9f)
            }
    );

    static final Species PEAR = new Species(
            "pear",
            "黄金梨树",
            "黄金梨",
            "沉静远行",
            0xFFC6A92E,
            new int[]{
                    R.drawable.tree_pear_s0,
                    R.drawable.tree_pear_s1,
                    R.drawable.tree_pear_s2,
                    R.drawable.tree_pear_s3
            },
            R.drawable.fruit_pear,
            new FruitAnchor[]{
                    new FruitAnchor(0.498f, 0.209f, 0.136f, -6f),
                    new FruitAnchor(0.369f, 0.334f, 0.144f, 9f),
                    new FruitAnchor(0.504f, 0.365f, 0.146f, -4f),
                    new FruitAnchor(0.604f, 0.344f, 0.142f, 11f),
                    new FruitAnchor(0.439f, 0.477f, 0.144f, -9f)
            }
    );

    static final Species[] ALL = {LEMON, APPLE, PEACH, ORANGE, CHERRY, PEAR};

    private static final String[] STAGE_NAMES = {"嫩芽苗", "小树苗", "繁茂成树", "花期挂果"};
    private static final SparseArray<Bitmap> BITMAP_CACHE = new SparseArray<>();

    private TreeCatalog() {}

    static Species of(String id) {
        if (id != null) {
            for (Species sp : ALL) {
                if (sp.id().equals(id)) return sp;
            }
        }
        return APPLE;
    }

    static int stageIndexForProgress(float progress) {
        if (progress < 0.25f) return 0;
        if (progress < 0.60f) return 1;
        if (progress < 0.90f) return 2;
        return 3;
    }

    static String stageName(int stageIdx) {
        int clamped = Math.max(0, Math.min(STAGE_NAMES.length - 1, stageIdx));
        return STAGE_NAMES[clamped];
    }

    static String stageCaption(Species sp, float progress, AbstinenceTreeView.FruitState fruitState) {
        Species resolved = sp == null ? APPLE : sp;
        String suffix;
        if (fruitState == AbstinenceTreeView.FruitState.GUARDED) {
            suffix = "果实护盾中";
        } else if (fruitState == AbstinenceTreeView.FruitState.RIPE) {
            suffix = "硕果可采摘";
        } else if (fruitState == AbstinenceTreeView.FruitState.HARVESTED) {
            suffix = "本阶已丰收";
        } else {
            suffix = stageName(stageIndexForProgress(progress));
        }
        return resolved.name() + " · " + suffix;
    }

    static Bitmap orchardHill(Context context, boolean dark) {
        return bitmap(context, dark ? R.drawable.orchard_hill_night : R.drawable.orchard_hill_day);
    }

    static Bitmap islandStage(Context context) {
        return bitmap(context, R.drawable.orchard_island_stage);
    }

    static Bitmap propWateringCan(Context context) {
        return bitmap(context, R.drawable.orchard_prop_watering_can);
    }

    static Bitmap propSignpost(Context context) {
        return bitmap(context, R.drawable.orchard_prop_signpost);
    }

    static Bitmap bitmap(Context context, int resId) {
        if (context == null || resId == 0) return null;
        synchronized (BITMAP_CACHE) {
            Bitmap cached = BITMAP_CACHE.get(resId);
            if (cached != null && !cached.isRecycled()) return cached;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inScaled = false;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap decoded = BitmapFactory.decodeResource(context.getApplicationContext().getResources(), resId, opts);
            if (decoded != null) {
                BITMAP_CACHE.put(resId, decoded);
            }
            return decoded;
        }
    }
}
