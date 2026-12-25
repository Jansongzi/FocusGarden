package com.focusgarden.app;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** Local illustration coordinates: 150 wide, 210 high, root on the meadow edge. */
final class OrchardAppleTree {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF oval = new RectF();
    private static final float[][] LEAVES = {
            {3,30,16}, {23,17,-32}, {60,22,18}, {78,25,-40}, {93,40,-26}, {114,64,22},
            {27,65,25}, {48,47,-27}, {11,85,-18}, {80,74,-32}, {120,86,25}, {62,90,13}
    };
    private int ink;

    OrchardAppleTree() {
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    void draw(Canvas c, float width, float height, float bottom, OrchardLockTime.Palette pal, float sway) {
        float scale = Math.min(width * .38f / 150f, height / 210f);
        c.save();
        c.translate(0, bottom);
        c.scale(scale, scale);
        c.translate(0, -210);
        ink = pal.ink;
        // The fork is visible through the gaps between the lower leaf clusters.
        path.rewind();
        path.moveTo(-8,216);
        path.cubicTo(12,181, 23,142, 15,119);
        path.quadTo(10,109,-8,91);
        path.lineTo(-6,72);
        path.quadTo(14,84,23,104);
        path.quadTo(45,90,42,57);
        path.lineTo(56,61);
        path.quadTo(55,88,43,104);
        path.quadTo(69,98,91,71);
        path.lineTo(114,73);
        path.cubicTo(92,102,57,110,47,121);
        path.cubicTo(35,135,28,185,43,205);
        path.quadTo(22,196,17,205);
        path.lineTo(9,216);
        shape(c, pal.treeTrunk, 1.8f);
        path.rewind();
        path.moveTo(28,201);
        path.quadTo(18,175,36,127);
        path.quadTo(27,177,39,202);
        shape(c, 0x380f1822, 0);
        curve(c, 3,204,25,158,21,126,0x89ffe1ac,2);
        curve(c, 12,204,23,164,25,146,ink,1);
        curve(c, 29,137,27,112,60,100,ink,1.1f);
        curve(c, 45,115,59,106,79,97,0x99ffdfa1,1.6f);
        curve(c, 19,117,15,110,5,103,ink,1);
        curve(c, 26,181,22,173,27,164,ink,1);
        curve(c, 27,165,31,173,26,181,ink,1);

        c.save();
        c.rotate(sway * 2, 75, 98);
        curve(c,75,99,74,111,75,122,ink,1.5f);
        paint.setColor(0xffcfa573);
        oval.set(62,132,88,158);
        c.drawRoundRect(oval,2,2,paint);
        outline(1.5f);
        c.drawRoundRect(oval,2,2,paint);
        path.rewind();
        path.moveTo(58,132);
        path.lineTo(75,119);
        path.lineTo(92,132);
        path.lineTo(90,136);
        path.lineTo(75,125);
        path.lineTo(60,136);
        shape(c,0xffa16b46,1.6f);
        paint.setColor(ink);
        c.drawCircle(75,141,4.6f,paint);
        curve(c,73,150,76,150,80,151,ink,1.6f);
        curve(c,61,158,75,159,89,158,ink,2);
        c.restore();

        c.save();
        c.rotate(sway,28,104);
        path.rewind();
        path.moveTo(-8,22);
        path.quadTo(4,6,17,13);
        path.cubicTo(21,-1,40,1,44,10);
        path.quadTo(58,-2,69,12);
        path.quadTo(90,2,93,24);
        path.quadTo(115,16,117,40);
        path.quadTo(136,34,134,56);
        path.cubicTo(155,62,147,79,140,81);
        path.quadTo(145,106,121,101);
        path.quadTo(101,109,96,91);
        path.quadTo(77,101,71,85);
        path.quadTo(54,102,42,89);
        path.quadTo(39,107,24,98);
        path.quadTo(16,117,-8,108);
        shape(c,pal.foliageMain,1.8f);
        c.save();
        c.clipPath(path);
        path.rewind();
        path.moveTo(-5,47);
        path.quadTo(15,54,29,38);
        path.quadTo(50,52,64,33);
        path.quadTo(85,47,95,32);
        path.quadTo(110,42,135,36);
        path.lineTo(125,-5);
        path.lineTo(-6,-5);
        shape(c,pal.foliageLight,0);
        path.rewind();
        path.moveTo(-5,76);
        path.quadTo(9,85,24,69);
        path.quadTo(43,87,55,64);
        path.quadTo(77,75,91,65);
        path.quadTo(111,85,128,76);
        path.quadTo(135,87,151,63);
        path.lineTo(155,121);
        path.lineTo(-5,121);
        shape(c,pal.foliageDark,0);
        c.restore();
        for (float[] leaf : LEAVES) {
            c.save();
            c.translate(leaf[0],leaf[1]);
            c.rotate(leaf[2]);
            curve(c,-4,0,1,5,6,-1,0x82333c26,1.3f);
            curve(c,6,-1,8,2,12,0,0x82333c26,1.1f);
            curve(c,-1,-4,2,-3,4,-6,0x55fff7bf,1.8f);
            c.restore();
        }
        apple(c,34,35,1.05f);
        apple(c,12,68,.89f);
        apple(c,78,51,.94f);
        apple(c,110,81,.92f);
        c.restore();
        c.restore();
    }

    private void apple(Canvas c,float x,float y,float size) {
        c.save();
        c.translate(x,y);
        c.scale(size,size);
        curve(c,0,-5,-1,-13,2,-15,ink,1.7f);
        path.rewind();
        path.moveTo(1,-11);
        path.quadTo(6,-20,13,-14);
        path.quadTo(9,-7,1,-11);
        shape(c,0xff9eb95b,1.2f);
        path.rewind();
        path.moveTo(0,-8);
        path.cubicTo(-17,-16,-12,15,0,10);
        path.cubicTo(12,14,17,-16,0,-8);
        shape(c,0xffe77658,1.4f);
        curve(c,9,0,7,10,0,8,0xffb74e42,2.5f);
        curve(c,-7,-2,-7,-5,-4,-5,0xffffc4a5,2.3f);
        c.restore();
    }

    private void shape(Canvas c,int color,float width) {
        path.close();
        paint.setColor(color);
        paint.setStyle(Paint.Style.FILL);
        c.drawPath(path,paint);
        if (width > 0) {
            outline(width);
            c.drawPath(path,paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    private void outline(float width) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(ink);
        paint.setStrokeWidth(width);
    }

    private void curve(Canvas c,float x,float y,float a,float b,float u,float v,int color,float width) {
        path.rewind();
        path.moveTo(x,y);
        path.quadTo(a,b,u,v);
        outline(width);
        paint.setColor(color);
        c.drawPath(path,paint);
        paint.setStyle(Paint.Style.FILL);
    }
}
