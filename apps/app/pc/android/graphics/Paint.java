package android.graphics;
import java.awt.Font;
import java.awt.font.FontRenderContext;
public class Paint {
    public static final int ANTI_ALIAS_FLAG = 1, SUBPIXEL_TEXT_FLAG = 128, FILTER_BITMAP_FLAG = 4;
    public enum Align { LEFT, CENTER, RIGHT } public enum Style { FILL, STROKE } public enum Cap { BUTT, ROUND, SQUARE } public enum Join { MITER, ROUND, BEVEL }
    public void setStrokeCap(Cap c) {} public void setStrokeJoin(Join j) {}
    static final FontRenderContext FRC = new FontRenderContext(null, true, true);
    Typeface t = Typeface.DEFAULT; float size = 12, sw; int col; Style st = Style.FILL; boolean fake;
    public Paint(int f) {}
    public Typeface setTypeface(Typeface x) { return t = x; } public void setTextSize(float s) { size = s; } public void setTextAlign(Align a) {} public void setStyle(Style s) { st = s; } public void setColor(int c) { col = c; } public void setStrokeWidth(float w) { sw = w; } public void setFakeBoldText(boolean b) { fake = b; }
    /** 마지막으로 그린 글자의 실제 모양 크기. */ java.awt.geom.Rectangle2D box;
    float each(String s, float x, float y, java.awt.Graphics2D g) {
        box = null;
        float x0 = x;
        for (int i = 0; i < s.length();) {
            Font f = t.of(s.charAt(i)); int j = i + 1; while (j < s.length() && t.of(s.charAt(j)) == f) j++;
            java.awt.font.GlyphVector v = f.deriveFont(size).createGlyphVector(FRC, s.substring(i, j));
            if (g != null) { java.awt.Shape o = v.getOutline(x, y); java.awt.geom.Rectangle2D q = o.getBounds2D(); if (!q.isEmpty()) box = box == null ? q : box.createUnion(q); g.fill(o); if (fake) { g.setStroke(new java.awt.BasicStroke(size / 24)); g.draw(o); } }
            x += (float) v.getGlyphPosition(v.getNumGlyphs()).getX(); i = j;
        }
        return x - x0;
    }
    public float measureText(String s) { if (s == null) throw new IllegalArgumentException("text cannot be null"); return each(s, 0, 0, null); }
}
