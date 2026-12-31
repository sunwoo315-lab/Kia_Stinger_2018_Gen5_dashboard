package android.graphics;
public class Path {
    public enum Direction { CW, CCW }
    final java.awt.geom.Path2D.Float p = new java.awt.geom.Path2D.Float();
    public void reset() { p.reset(); }
    public void moveTo(float x, float y) { p.moveTo(x, y); }
    public void lineTo(float x, float y) { p.lineTo(x, y); }
    public void quadTo(float a, float b, float x, float y) { p.quadTo(a, b, x, y); }
    public void addCircle(float x, float y, float r, Direction d) { p.append(new java.awt.geom.Ellipse2D.Float(x - r, y - r, r * 2, r * 2), false); }
    public void cubicTo(float a, float b, float c2, float d2, float e, float f) { p.curveTo(a, b, c2, d2, e, f); }
    public void addArc(RectF o, float start, float sweep) { p.append(new java.awt.geom.Arc2D.Float(o.left, o.top, o.right - o.left, o.bottom - o.top, start, sweep, java.awt.geom.Arc2D.OPEN), false); }
    public void close() { p.closePath(); }
}
