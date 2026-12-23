package io.github.rohitspeakshere.voicenotes;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** The same dot field forms a loop on first run and a microphone envelope in session. */
final class Signal extends View {
    static final int LOOP = 0, LIVE = 1, DISC = 2, STOP = 3, TRACE = 4;
    private final int mode;
    private LinearGradient face;

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        float r = Math.min(w, h) * .5f;
        if (r > 0)
            face = new LinearGradient(0, -r, 0, r, 0xffff6047, 0xffe22a17, Shader.TileMode.CLAMP);
    }

    public Signal(Context c) {
        this(c, LOOP);
    }

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] history = new float[67];

    Signal(Context c, int kind) {
        super(c);
        mode = kind;
    }

    void sample(float level) {
        System.arraycopy(history, 1, history, 0, history.length - 1);
        history[history.length - 1] = Math.min(1, level);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), z = Math.min(w, h);
        if (z == 0) return;
        c.translate(w / 2, h / 2);
        if (mode == DISC || mode == STOP) {
            float r = z * .5f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(z * .012f);
            p.setColor(0xff666663);
            c.drawCircle(0, 0, .964f * r, p);
            p.setStyle(Paint.Style.FILL);
            p.setShader(face);
            c.drawCircle(0, 0, .84f * r, p);
            p.setShader(null);
            if (mode == STOP) {
                p.setColor(Color.WHITE);
                float a = r * .27f;
                c.drawRoundRect(-a, -a, a, a, r * .065f, r * .065f, p);
            } else {
                p.setColor(0x20000000);
                p.setStrokeWidth(.008f * z);
                for (int n = -19; n <= 19; n++) {
                    float x = n * r * .04f, y = (float) Math.sqrt(r * r * .62f - x * x);
                    c.drawLine(x, -y, x, y, p);
                }
            }
        } else if (mode == LOOP) {
            c.rotate(-26);
            float s = Math.min(h * .53f, w * .44f);
            for (int i = 0; i < 180; i++) {
                double u = i * Math.PI / 90;
                float a = (float) Math.cos(u), b = (float) Math.sin(u);
                float twist = (float) Math.sin(2 * u + .54);
                for (int j = 0; j < 26; j++) {
                    float v = (j - 12.5f) / 12.5f;
                    float r = .756f + .226f * v;
                    float x = a * r, y = b * r * .71f + twist * (.221f - .126f * v) + .108f * v;
                    float size = (.0105f + .0035f * twist + .002f * v) * s;
                    p.setColor(i >= 87 && i < 150 ? 0xfff03922 : 0xff181817);
                    p.setAlpha((int) (195 + 59 * twist));
                    c.drawCircle(x * s, y * s, size, p);
                }
            }
        } else {
            float pitch = w / history.length;
            for (int i = 0; i < history.length; i++) {
                float x = (i - 33) * pitch;
                float a =
                        mode == LIVE
                                ? history[i]
                                : .14f
                                        + .65f
                                                * (float) Math.pow(Math.sin(i * .157), 2)
                                                * (.64f + .34f * (float) Math.cos(.74 * i));
                int dots = (int) (a * Math.min(h * .43f, w * .23f) / pitch);
                for (int k = -dots; k <= dots; k++) {
                    p.setColor(dots == 0 ? 0xff858588 : 0xffff4a32);
                    p.setAlpha(252 - 136 * Math.abs(k) / (1 + dots));
                    c.drawCircle(x, k * pitch, pitch * .36f, p);
                }
            }
        }
    }
}
