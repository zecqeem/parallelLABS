package org.example.proj1;

import javax.swing.*;
import java.awt.*;
import java.util.Arrays;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

public class BrownianMotionProject extends JFrame {
  private static final int GRID_SIZE = 30;
  private static final int PARTICLES_COUNT = 500;
  private static final int THREADS = Runtime.getRuntime().availableProcessors();

  private enum Mode { SAFE, RACE_CONDITION, DEADLOCK }
  private final Mode currentMode = Mode.SAFE;

  private final AtomicInteger[][] safeGrid = new AtomicInteger[GRID_SIZE][GRID_SIZE];
  private final int[][] unsafeGrid = new int[GRID_SIZE][GRID_SIZE];
  private final ReentrantLock[][] cellLocks = new ReentrantLock[GRID_SIZE][GRID_SIZE];

  private record Particle(int id, int x, int y) {}
  private volatile Particle[] particles = new Particle[PARTICLES_COUNT];

  private final ExecutorService workerPool = Executors.newFixedThreadPool(THREADS);
  private final ScheduledExecutorService gameLoop = Executors.newSingleThreadScheduledExecutor();

  public BrownianMotionProject() {
    for (int i = 0; i < GRID_SIZE; i++) {
      for (int j = 0; j < GRID_SIZE; j++) {
        safeGrid[i][j] = new AtomicInteger(0);
        cellLocks[i][j] = new ReentrantLock();
      }
    }

    for (int i = 0; i < PARTICLES_COUNT; i++) {
      int x = ThreadLocalRandom.current().nextInt(GRID_SIZE);
      int y = ThreadLocalRandom.current().nextInt(GRID_SIZE);
      particles[i] = new Particle(i, x, y);
      safeGrid[x][y].incrementAndGet();
      unsafeGrid[x][y]++;
    }

    setTitle("Brownian Motion | Mode: " + currentMode);
    setSize(800, 800);
    setDefaultCloseOperation(EXIT_ON_CLOSE);
    add(new Canvas());
    setVisible(true);

    startSimulation();
  }

  private void startSimulation() {
    gameLoop.scheduleAtFixedRate(this::tick, 0, 500, TimeUnit.MILLISECONDS);

    gameLoop.scheduleAtFixedRate(this::snapshotAndAudit, 1, 1, TimeUnit.SECONDS);
  }

  private void tick() {
    CountDownLatch latch = new CountDownLatch(THREADS);
    int chunkSize = PARTICLES_COUNT / THREADS;

    for (int t = 0; t < THREADS; t++) {
      final int start = t * chunkSize;
      final int end = (t == THREADS - 1) ? PARTICLES_COUNT : start + chunkSize;

      workerPool.submit(() -> {
        for (int i = start; i < end; i++) {
          processParticle(i);
        }
        latch.countDown();
      });
    }
    try { latch.await(); } catch (InterruptedException ignored) {}
    repaint();
  }

  private void processParticle(int index) {
    Particle p = particles[index];
    int dx = ThreadLocalRandom.current().nextInt(3) - 1;
    int dy = ThreadLocalRandom.current().nextInt(3) - 1;

    int nextX = Math.max(0, Math.min(GRID_SIZE - 1, p.x + dx));
    int nextY = Math.max(0, Math.min(GRID_SIZE - 1, p.y + dy));

    if (nextX == p.x && nextY == p.y) return;

    switch (currentMode) {
      case SAFE -> {
        safeGrid[p.x][p.y].decrementAndGet();
        safeGrid[nextX][nextY].incrementAndGet();
      }
      case RACE_CONDITION -> {
        unsafeGrid[p.x][p.y]--;
        unsafeGrid[nextX][nextY]++;
      }
      case DEADLOCK -> demonstrateDeadlock(p.x, p.y, nextX, nextY);
    }

    particles[index] = new Particle(p.id, nextX, nextY);
  }

  private void demonstrateDeadlock(int x1, int y1, int x2, int y2) {
    cellLocks[x1][y1].lock();
    try { Thread.sleep(1); } catch (InterruptedException ignored) {}
    cellLocks[x2][y2].lock();

    try {
      safeGrid[x1][y1].decrementAndGet();
      safeGrid[x2][y2].incrementAndGet();
    } finally {
      cellLocks[x2][y2].unlock();
      cellLocks[x1][y1].unlock();
    }
  }

  private void snapshotAndAudit() {
    Particle[] snapshot = Arrays.copyOf(particles, particles.length);

    int sumSafe = 0, sumUnsafe = 0;
    for (int i = 0; i < GRID_SIZE; i++) {
      for (int j = 0; j < GRID_SIZE; j++) {
        sumSafe += safeGrid[i][j].get();
        sumUnsafe += unsafeGrid[i][j];
      }
    }

    System.out.printf("[AUDIT] Particles Array size: %d | SafeGrid Sum: %d | UnsafeGrid Sum: %d%n",
            snapshot.length, sumSafe, sumUnsafe);

    if (currentMode == Mode.RACE_CONDITION && sumUnsafe != PARTICLES_COUNT) {
      System.err.println("!!! RACE CONDITION: Загублено частинки в масиві -> " + (PARTICLES_COUNT - sumUnsafe));
    }
  }

  private class Canvas extends JPanel {
    @Override
    protected void paintComponent(Graphics g) {
      super.paintComponent(g);
      int cellSize = Math.min(getWidth(), getHeight()) / GRID_SIZE;
      Particle[] renderSnapshot = particles;
      for (Particle p : renderSnapshot) {
        if (p == null) continue;
        g.setColor(new Color(41, 128, 185, 150));
        g.fillRect(p.x * cellSize, p.y * cellSize, cellSize - 1, cellSize - 1);
      }
    }
  }

  public static void main(String[] args) {
    SwingUtilities.invokeLater(BrownianMotionProject::new);
  }
}