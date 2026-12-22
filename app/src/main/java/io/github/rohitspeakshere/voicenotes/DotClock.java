package io.github.rohitspeakshere.voicenotes;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** A 5 by 7 display with a readable text equivalent for assistive technology. */
final class DotClock extends View {
    private static final int[][] MASK = {
        {14,17,19,21,25,17,14}, {4,12,4,4,4,4,14}, {14,17,1,2,4,8,31},
        {30,1,1,14,1,1,30}, {2,6,10,18,31,2,2}, {31,16,16,30,1,17,14},
        {6,8,16,30,17,17,14}, {31,1,2,4,8,8,8}, {14,17,17,14,17,17,14},
        {14,17,17,15,1,2,12}, {0,4,4,0,4,4,0}, {17,17,2,4,8,17,17}
    };
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private String value = "";
    DotClock(Context context) { super(context); }
    void show(String next) {
        if (value.equals(next)) return;
        value = next;
        setContentDescription(next);
        invalidate();
    }
    @Override protected void onDraw(Canvas canvas) {
        int width = value.length() * 6 - 1 - (value.contains(":") ? 2 : 0);
        float step = Math.min(getWidth() / (width + 1f), getHeight() / 8f);
        float x = (getWidth() - step * (width - 1)) / 2;
        float y = getHeight() / 2f;
        for (char ch : value.toCharArray()) {
            int glyph = ch == ':' ? 10 : ch == '%' ? 11 : ch - '0';
            boolean separator = ch == ':';
            if (glyph < 0 || glyph >= MASK.length) continue;
            for (int row = 0; row < 7; row++) {
                for (int col = 0; col < 5; col++) {
                    if ((MASK[glyph][row] & (16 >> col)) == 0) continue;
                    paint.setColor(separator ? 0xffdd382a : 0xff1a1a1a);
                    canvas.drawCircle(x + step * (col - (separator ? 1 : 0)),
                            y + step * (row - 3), step * .405f, paint);
                }
            }
            x += step * (separator ? 4 : 6);
        }
    }
}
