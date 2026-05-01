package org.example.proj1;

import javax.swing.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.StampedLock;

public class BrownianMotionProject extends JFrame {
  private static final int GRID_SIZE = 30;
  private static final int PARTICLES_COUNT = 500;
  private static final int SNAPSHOT_INTERVAL_MS = 1000;

  private final AtomicInteger[][] grid = new AtomicInteger[GRID_SIZE][GRID_SIZE];
  private final Particle[] particles = new Particle[PARTICLES_COUNT];
  private final ExecutorService threadPool = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors());
  private final StampedLock snapshotLock = new StampedLock();

  public BrownianMotionProject() {
    for (int i = 0; i < GRID_SIZE; i++) {
      for (int j = 0; j < GRID_SIZE; j++) grid[i][j] = new AtomicInteger(0);
    }

    Random rnd = new Random();
    for (int i = 0; i < PARTICLES_COUNT; i++) {
      int x = rnd.nextInt(GRID_SIZE);
      int y = rnd.nextInt(GRID_SIZE);
      particles[i] = new Particle(i, x, y);
      grid[x][y].incrementAndGet();
    }

    setTitle("Brownian Motion Simulation | Audit Active");
    setSize(800, 800);
    setDefaultCloseOperation(EXIT_ON_CLOSE);

    JPanel canvas = new JPanel() {
      @Override
      protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        drawGrid(g);
      }
    };
    add(canvas);
    setVisible(true);

    startSimulation();
  }

  class Particle implements Runnable {
    int id, x, y;
    final Random random = new Random();

    Particle(int id, int x, int y) { this.id = id; this.x = x; this.y = y; }

    @Override
    public void run() {
      while (!Thread.currentThread().isInterrupted()) {
        int dx = random.nextInt(3) - 1;
        int dy = random.nextInt(3) - 1;

        long stamp = snapshotLock.readLock();
        try {
          int nextX = Math.max(0, Math.min(GRID_SIZE - 1, x + dx));
          int nextY = Math.max(0, Math.min(GRID_SIZE - 1, y + dy));

          if (nextX != x || nextY != y) {
            grid[x][y].decrementAndGet();
            grid[nextX][nextY].incrementAndGet();
            x = nextX;
            y = nextY;
          }
        } finally {
          snapshotLock.unlockRead(stamp);
        }

        try { Thread.sleep(1 + random.nextInt(30)); } catch (InterruptedException e) { break; }
      }
    }
  }

  private void startSimulation() {
    System.out.println("[SYSTEM] Simulation started on " + Runtime.getRuntime().availableProcessors() + " cores");
    for (Particle p : particles) threadPool.submit(p);

    new Thread(() -> {
      while (!Thread.currentThread().isInterrupted()) {
        repaint();
        checkConsistency();
        try { Thread.sleep(SNAPSHOT_INTERVAL_MS); } catch (InterruptedException e) { break; }
      }
    }).start();
  }

  private void checkConsistency() {
    long stamp = snapshotLock.writeLock();
    try {
      int currentSum = 0;
      int occupiedCells = 0;
      for (int i = 0; i < GRID_SIZE; i++) {
        for (int j = 0; j < GRID_SIZE; j++) {
          int val = grid[i][j].get();
          if (val > 0) {
            currentSum += val;
            occupiedCells++;
          }
        }
      }

      String status = (currentSum == PARTICLES_COUNT) ? "OK ✅" : "ERROR ❌";
      System.out.printf("[AUDIT] Particles: %d | Occupied: %d | Status: %s%n",
              currentSum, occupiedCells, status);

      if (currentSum != PARTICLES_COUNT) {
        System.err.println("!!! RACE CONDITION DETECTED !!!");
      }
    } finally {
      snapshotLock.unlockWrite(stamp);
    }
  }

  private void drawGrid(Graphics g) {
    int cellSize = Math.min(getWidth(), getHeight()) / GRID_SIZE;
    for (int i = 0; i < GRID_SIZE; i++) {
      for (int j = 0; j < GRID_SIZE; j++) {
        int val = grid[i][j].get();
        if (val > 0) {
          g.setColor(new Color(41, 128, 185, Math.min(255, 100 + val * 50)));
          g.fillRect(i * cellSize, j * cellSize, cellSize - 1, cellSize - 1);
        }
      }
    }
  }

  public static void main(String[] args) {
    SwingUtilities.invokeLater(BrownianMotionProject::new);
  }
}