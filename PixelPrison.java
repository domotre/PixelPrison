import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.util.ArrayList;
import java.util.Random;

public class PixelPrison extends JPanel implements ActionListener, KeyListener {
    // --- Window ---
    private static final int WIDTH = 800, HEIGHT = 600;

    // --- Player ---
    private double px, py;              // position (center)
    private final int PSIZE = 16;       // player square size
    private double speed = 3.0;         // move speed
    private boolean up, down, left, right;

    // --- Prison (shrinking box) ---
    private int leftBound, rightBound, topBound, bottomBound;
    private final int BORDER_THICK = 5;
    private final int START_MARGIN = 60;
    private final int SHRINK_ON_MOVE = 2;        // per side per press
    private final int AUTO_SHRINK_AMOUNT = 1;    // per side
    private final int AUTO_SHRINK_MS = 2000;     // every 2s
    private long lastAutoShrink = 0;

    // --- Bullets (moving circles) ---
    private static class Ball {
        double x, y, vx, vy, r;
        Color c;
        Ball(double x, double y, double vx, double vy, double r, Color c) {
            this.x = x; this.y = y; this.vx = vx; this.vy = vy; this.r = r; this.c = c;
        }
    }
    private final ArrayList<Ball> balls = new ArrayList<>();
    private final Random rng = new Random();
    private long lastSpawn = 0;
    private int spawnMs = 1400;     // spawn every X ms (speeds up over time)
    private final int MIN_SPAWN_MS = 500;
    private double speedScale = 1.0; // bullet speed grows slowly

    // --- Game loop ---
    private final Timer timer = new Timer(1000/60, this); // ~60 FPS
    private boolean paused = false;
    private boolean gameOver = false;

    // --- Scoring ---
    private long startTime;
    private long survivalMs;

    // --- Key press gating so holding a key doesn't spam-shrink ---
    private boolean pressU, pressD, pressL, pressR;

    public PixelPrison() {
        setPreferredSize(new Dimension(WIDTH, HEIGHT));
        setBackground(new Color(18, 18, 22));
        setFocusable(true);
        addKeyListener(this);
        resetGame();
        timer.start();
    }

    private void resetGame() {
        // Reset prison bounds
        leftBound   = START_MARGIN;
        rightBound  = WIDTH - START_MARGIN;
        topBound    = START_MARGIN;
        bottomBound = HEIGHT - START_MARGIN;

        // Reset player to center
        px = WIDTH / 2.0;
        py = HEIGHT / 2.0;

        // Reset keys/state
        up = down = left = right = false;
        pressU = pressD = pressL = pressR = false;
        paused = false;
        gameOver = false;

        // Reset timers/score/difficulty
        startTime = System.currentTimeMillis();
        survivalMs = 0;
        lastAutoShrink = System.currentTimeMillis();
        lastSpawn = System.currentTimeMillis();
        spawnMs = 1400;
        speedScale = 1.0;

        balls.clear();
        // start with 2 balls so it’s not empty
        spawnBall();
        spawnBall();
    }

    // --- Game tick ---
    @Override
    public void actionPerformed(ActionEvent e) {
        if (paused || gameOver) {
            repaint();
            return;
        }

        long now = System.currentTimeMillis();

        // Auto shrink over time
        if (now - lastAutoShrink >= AUTO_SHRINK_MS) {
            shrinkPrison(AUTO_SHRINK_AMOUNT);
            lastAutoShrink = now;
        }

        // Difficulty ramp: faster spawns + faster balls over time
        if (survivalMs % 3000 < 16) { // about every ~3s
            spawnMs = Math.max(MIN_SPAWN_MS, spawnMs - 50);
            speedScale = Math.min(2.2, speedScale + 0.05);
        }

        // Spawn balls
        if (now - lastSpawn >= spawnMs) {
            spawnBall();
            lastSpawn = now;
        }

        // Move player
        double vx = 0, vy = 0;
        if (up) vy -= speed;
        if (down) vy += speed;
        if (left) vx -= speed;
        if (right) vx += speed;

        px += vx;
        py += vy;

        // Clamp player to window (not prison yet; collision is separate)
        px = Math.max(PSIZE/2.0, Math.min(WIDTH - PSIZE/2.0, px));
        py = Math.max(PSIZE/2.0, Math.min(HEIGHT - PSIZE/2.0, py));

        // Move balls + bounce on prison walls
        moveBallsAndBounce();

        // Check collisions
        int half = PSIZE/2;
        if (px - half <= leftBound || px + half >= rightBound ||
                py - half <= topBound  || py + half >= bottomBound) {
            gameOver = true;
        }
        if (rightBound - leftBound <= PSIZE + BORDER_THICK*2 ||
                bottomBound - topBound <= PSIZE + BORDER_THICK*2) {
            gameOver = true;
        }
        for (Ball b : balls) {
            double dx = px - b.x;
            double dy = py - b.y;
            double dist = Math.hypot(dx, dy);
            if (dist <= b.r + half) {
                gameOver = true;
                break;
            }
        }

        // Update score
        survivalMs = now - startTime;

        repaint();
    }

    private void shrinkPrison(int amountPerSide) {
        leftBound   += amountPerSide;
        rightBound  -= amountPerSide;
        topBound    += amountPerSide;
        bottomBound -= amountPerSide;

        // Safety clamp to avoid negative bounds
        int minSpan = PSIZE + BORDER_THICK*2 + 10;
        if (rightBound - leftBound < minSpan) {
            int midX = (leftBound + rightBound) / 2;
            leftBound  = midX - minSpan/2;
            rightBound = midX + minSpan/2;
        }
        if (bottomBound - topBound < minSpan) {
            int midY = (topBound + bottomBound) / 2;
            topBound    = midY - minSpan/2;
            bottomBound = midY + minSpan/2;
        }
    }

    // --- Bullets helpers ---
    private void spawnBall() {
        // random spot inside prison
        int w = rightBound - leftBound;
        int h = bottomBound - topBound;
        double r = 8 + rng.nextInt(10); // radius 8..17
        double x = leftBound + r + rng.nextDouble() * (w - 2*r);
        double y = topBound  + r + rng.nextDouble() * (h - 2*r);

        // random velocity (not too slow)
        double ang = rng.nextDouble() * Math.PI * 2;
        double spd = (1.5 + rng.nextDouble() * 1.8) * speedScale; // ~1.5..3.3 scaled
        double vx = Math.cos(ang) * spd;
        double vy = Math.sin(ang) * spd;

        // color
        Color c = new Color(rng.nextInt(256), rng.nextInt(256), rng.nextInt(256));
        if (balls.size() >= 13) return; // stop spawning if already 13 balls
        balls.add(new Ball(x, y, vx, vy, r, c));
    }

    private void moveBallsAndBounce() {
        for (Ball b : balls) {
            b.x += b.vx;
            b.y += b.vy;

            // Bounce on inner prison box
            double left  = leftBound + b.r;
            double right = rightBound - b.r;
            double top   = topBound + b.r;
            double bot   = bottomBound - b.r;

            if (b.x < left)  { b.x = left;  b.vx = Math.abs(b.vx); }
            if (b.x > right) { b.x = right; b.vx = -Math.abs(b.vx); }
            if (b.y < top)   { b.y = top;   b.vy = Math.abs(b.vy); }
            if (b.y > bot)   { b.y = bot;   b.vy = -Math.abs(b.vy); }
        }
    }

    // --- Render ---
    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D gg = (Graphics2D) g;
        gg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Dim outside the prison to make the box pop
        gg.setColor(new Color(0, 0, 0, 120));
        gg.fillRect(0, 0, WIDTH, topBound);                  // top
        gg.fillRect(0, bottomBound, WIDTH, HEIGHT - bottomBound); // bottom
        gg.fillRect(0, topBound, leftBound, bottomBound - topBound); // left
        gg.fillRect(rightBound, topBound, WIDTH - rightBound, bottomBound - topBound); // right

        // Draw prison border
        gg.setStroke(new BasicStroke(BORDER_THICK));
        gg.setColor(new Color(120, 200, 255));
        gg.drawRect(leftBound, topBound, rightBound - leftBound, bottomBound - topBound);

        // Draw balls
        for (Ball b : balls) {
            gg.setColor(b.c);
            int d = (int)(b.r * 2);
            gg.fillOval((int)(b.x - b.r), (int)(b.y - b.r), d, d);
        }

        // Draw player
        gg.setColor(Color.WHITE);
        gg.fillRect((int)(px - PSIZE/2), (int)(py - PSIZE/2), PSIZE, PSIZE);

        // HUD
        gg.setFont(new Font("Consolas", Font.PLAIN, 16));
        gg.setColor(new Color(230, 230, 230));
        String timeStr = String.format("Time: %.2f s", survivalMs / 1000.0);
        gg.drawString(timeStr, 12, 22);

        String tip = "WASD/Arrows move. Moving shrinks prison/Avoid circles. Pause (P)  Restart (R)";
        gg.drawString(tip, 12, HEIGHT - 14);

        if (paused) {
            drawCenterText(gg, "PAUSED", new Font("Consolas", Font.BOLD, 28), Color.YELLOW, 0);
        }

        if (gameOver) {
            String over = "GAME OVER";
            String sub  = "Press R to restart";
            drawCenterText(gg, over, new Font("Consolas", Font.BOLD, 34), new Color(255, 120, 120), -16);
            drawCenterText(gg, sub,  new Font("Consolas", Font.PLAIN, 18), Color.WHITE, 16);
        }
    }

    private void drawCenterText(Graphics2D gg, String s, Font f, Color c, int dy) {
        gg.setFont(f);
        FontMetrics fm = gg.getFontMetrics();
        int x = (WIDTH - fm.stringWidth(s)) / 2;
        int y = (HEIGHT - fm.getHeight()) / 2 + fm.getAscent() + dy;
        gg.setColor(c);
        gg.drawString(s, x, y);
    }

    // --- Input ---
    @Override
    public void keyPressed(KeyEvent e) {
        if (gameOver) {
            if (e.getKeyCode() == KeyEvent.VK_R) resetGame();
            return;
        }

        switch (e.getKeyCode()) {
            case KeyEvent.VK_P:
                paused = !paused;
                break;
            case KeyEvent.VK_R:
                resetGame();
                break;
            case KeyEvent.VK_W:
            case KeyEvent.VK_UP:
                if (!up && !pressU) { shrinkPrison(SHRINK_ON_MOVE); pressU = true; }
                up = true;
                break;
            case KeyEvent.VK_S:
            case KeyEvent.VK_DOWN:
                if (!down && !pressD) { shrinkPrison(SHRINK_ON_MOVE); pressD = true; }
                down = true;
                break;
            case KeyEvent.VK_A:
            case KeyEvent.VK_LEFT:
                if (!left && !pressL) { shrinkPrison(SHRINK_ON_MOVE); pressL = true; }
                left = true;
                break;
            case KeyEvent.VK_D:
            case KeyEvent.VK_RIGHT:
                if (!right && !pressR) { shrinkPrison(SHRINK_ON_MOVE); pressR = true; }
                right = true;
                break;
        }
    }

    @Override
    public void keyReleased(KeyEvent e) {
        switch (e.getKeyCode()) {
            case KeyEvent.VK_W:
            case KeyEvent.VK_UP:    up = false;    pressU = false; break;
            case KeyEvent.VK_S:
            case KeyEvent.VK_DOWN:  down = false;  pressD = false; break;
            case KeyEvent.VK_A:
            case KeyEvent.VK_LEFT:  left = false;  pressL = false; break;
            case KeyEvent.VK_D:
            case KeyEvent.VK_RIGHT: right = false; pressR = false; break;
        }
    }

    @Override public void keyTyped(KeyEvent e) {}

    // --- Bootstrap ---
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame f = new JFrame("Pixel Prison — single class");
            PixelPrison game = new PixelPrison();
            f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            f.setResizable(false);
            f.setContentPane(game);
            f.pack();
            f.setLocationRelativeTo(null);
            f.setVisible(true);
            game.requestFocusInWindow();
        });
    }
}