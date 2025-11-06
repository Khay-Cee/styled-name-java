import javax.swing.*;
import java.awt.*;
import java.awt.font.*;
import java.awt.geom.*;
import java.util.ArrayList;
import java.util.List;

public class AnimatedApp {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("Small 'g' Drawing Big 'g'");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setSize(800, 800);

            AnimationPanel panel = new AnimationPanel();
            frame.add(panel);
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);

            // Start the animation loop at ~60 FPS
            panel.startAnimation();
        });
    }

    // Inner panel that does all drawing and houses the animation loop
    static class AnimationPanel extends JPanel implements Runnable {
        private volatile boolean running = false;
        private Thread animator;
        private final int fps = 60;

        // Animation state: path-based drawing of the big 'g'
        private final List<Point2D.Double> pathPoints = new ArrayList<>();
        private int pathCursor = 0;          // current position index on path
        private int drawnUpTo = 0;           // how many points have been drawn
        private int lastW = -1, lastH = -1; // track size changes to recompute path
        private final int stepsPerFrame = 1; // how many path points to advance per frame

        public AnimationPanel() {
            setBackground(Color.WHITE);
            setDoubleBuffered(true);
            setPreferredSize(new Dimension(800, 800));
        }

        public void startAnimation() {
            if (running) return;
            running = true;
            animator = new Thread(this, "AnimationThread");
            animator.start();
        }

        public void stopAnimation() {
            running = false;
            if (animator != null) animator.interrupt();
        }

        @Override
        public void run() {
            final double frameTimeMs = 1000.0 / fps;

            while (running) {
                long start = System.currentTimeMillis();

                // update animation state
                updateState();

                // request a repaint (Swing will coalesce paints)
                repaint();

                // frame timing
                long elapsed = System.currentTimeMillis() - start;
                long sleep = (long) frameTimeMs - elapsed;
                if (sleep > 0) {
                    try {
                        Thread.sleep(sleep);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                } else {
                    // If we're running behind, yield a bit to avoid pegging CPU
                    Thread.yield();
                }
            }
        }

        private void updateState() {
            if (pathPoints.isEmpty()) return;

            // advance the cursor along the path
            pathCursor += stepsPerFrame;
            if (pathCursor >= pathPoints.size()) pathCursor -= pathPoints.size();

            // grow the drawn portion until the entire path is drawn
            if (drawnUpTo < pathPoints.size()) {
                drawnUpTo = Math.min(pathPoints.size(), drawnUpTo + stepsPerFrame);
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

                int w = getWidth();
                int h = getHeight();

                // Recompute the path if size changed
                if (w != lastW || h != lastH) {
                    lastW = w; lastH = h;
                    computeGlyphPath(g2, w, h);
                }

                // Draw the portion of the big 'g' that has been traced so far
                g2.setColor(new Color(200, 200, 200));
                Stroke oldStroke = g2.getStroke();
                g2.setStroke(new BasicStroke(Math.max(6, Math.min(w, h) / 50), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                if (!pathPoints.isEmpty()) {
                    Path2D.Double drawn = new Path2D.Double();
                    Point2D.Double p0 = pathPoints.get(0);
                    drawn.moveTo(p0.x, p0.y);
                    for (int i = 1; i < drawnUpTo; i++) {
                        Point2D.Double p = pathPoints.get(i);
                        drawn.lineTo(p.x, p.y);
                    }
                    g2.draw(drawn);
                }

                // If the path is fully drawn, show it slightly darker to indicate completion
                if (drawnUpTo >= pathPoints.size() && !pathPoints.isEmpty()) {
                    g2.setColor(new Color(180, 180, 180));
                    // redraw fully to darken
                    Path2D.Double full = new Path2D.Double();
                    Point2D.Double p0 = pathPoints.get(0);
                    full.moveTo(p0.x, p0.y);
                    for (int i = 1; i < pathPoints.size(); i++) {
                        Point2D.Double p = pathPoints.get(i);
                        full.lineTo(p.x, p.y);
                    }
                    g2.draw(full);
                }

                // Position the small blue moving circle at the current path cursor
                double cx = w / 2.0, cy = h / 2.0;
                if (!pathPoints.isEmpty()) {
                    Point2D.Double pc = pathPoints.get(Math.max(0, Math.min(pathPoints.size() - 1, pathCursor % pathPoints.size())));
                    cx = pc.x; cy = pc.y;
                }

                int smallR = Math.max(8, Math.min(w, h) / 40);
                g2.setColor(new Color(30, 120, 220));
                g2.fillOval((int) (cx - smallR), (int) (cy - smallR), smallR * 2, smallR * 2);

                // Draw a white 'g' inside the circle
                g2.setColor(Color.WHITE);
                Font smallFont = new Font("SansSerif", Font.BOLD, Math.max(12, smallR));
                g2.setFont(smallFont);
                FontMetrics sfm = g2.getFontMetrics();
                String small = "g";
                int sw = sfm.stringWidth(small);
                int sh = sfm.getAscent();
                g2.drawString(small, (int) (cx - sw / 2.0), (int) (cy + sh / 2.0) - 2);

                // restore stroke
                g2.setStroke(oldStroke);

                // Optional: draw simple FPS indicator (approx)
                g2.setColor(new Color(0, 0, 0, 140));
                g2.setFont(new Font("SansSerif", Font.PLAIN, 12));
                g2.drawString("60 FPS target", 8, h - 10);
            } finally {
                g2.dispose();
            }
        }

        private void computeGlyphPath(Graphics2D g2, int w, int h) {
            pathPoints.clear();

            int fontSize = Math.min(w, h) / 2;
            Font bigFont = new Font("SansSerif", Font.BOLD, fontSize);
            FontRenderContext frc = g2.getFontRenderContext();
            GlyphVector gv = bigFont.createGlyphVector(frc, "g");
            Shape glyph = gv.getOutline();

            // Center the glyph in the panel
            Rectangle2D bounds = glyph.getBounds2D();
            double tx = (w - bounds.getWidth()) / 2.0 - bounds.getX();
            double ty = (h - bounds.getHeight()) / 2.0 - bounds.getY();
            AffineTransform at = AffineTransform.getTranslateInstance(tx, ty);
            Shape placed = at.createTransformedShape(glyph);

            // Flatten the outline and sample points along it
            FlatteningPathIterator fpi = new FlatteningPathIterator(placed.getPathIterator(null), 0.5);
            double[] coords = new double[6];
            double lastX = 0, lastY = 0;
            boolean haveLast = false;
            double sampleSpacing = Math.max(1.5, Math.min(w, h) / 150.0);

            while (!fpi.isDone()) {
                int seg = fpi.currentSegment(coords);
                if (seg == PathIterator.SEG_MOVETO) {
                    lastX = coords[0]; lastY = coords[1];
                    pathPoints.add(new Point2D.Double(lastX, lastY));
                    haveLast = true;
                } else if (seg == PathIterator.SEG_LINETO && haveLast) {
                    double x = coords[0], y = coords[1];
                    double dx = x - lastX, dy = y - lastY;
                    double dist = Math.hypot(dx, dy);
                    int steps = Math.max(1, (int) Math.ceil(dist / sampleSpacing));
                    for (int i = 1; i <= steps; i++) {
                        double t = (double) i / steps;
                        double px = lastX + dx * t;
                        double py = lastY + dy * t;
                        pathPoints.add(new Point2D.Double(px, py));
                    }
                    lastX = x; lastY = y;
                } else if (seg == PathIterator.SEG_CLOSE) {
                    // nothing special
                }
                fpi.next();
            }

            // reset animation progress when recomputing path
            pathCursor = 0;
            drawnUpTo = 0;
        }

        // Ensure the animation stops if the panel is removed or the UI is torn down
        @Override
        public void addNotify() {
            super.addNotify();
        }

        @Override
        public void removeNotify() {
            stopAnimation();
            super.removeNotify();
        }
    }
}