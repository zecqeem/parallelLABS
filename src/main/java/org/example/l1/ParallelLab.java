package org.example.l1;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

public class ParallelLab {

  public static void main(String[] args) throws Exception {
    long iterations = 100_000_000L;
    runBenchmark(() -> cpuBound(iterations), t -> cpuBoundPar(iterations, t));

    int[][] matrix = generateMatrix(10000);
    runBenchmark(() -> memBound(matrix), t -> memBoundPar(matrix, t));

    Path dir = Paths.get("io_data");
    genIoData(dir, 1000);
    runBenchmark(() -> ioBound(dir), t -> ioBoundPar(dir, t));
  }

  private static void runBenchmark(Runnable seq, java.util.function.Consumer<Integer> par) {
    for (int i = 0; i < 2; i++) seq.run();

    long s = System.nanoTime();
    seq.run();
    long seqTime = (System.nanoTime() - s) / 1_000_000;
    System.out.println("Seq: " + seqTime + " ms");

    for (int t : new int[]{2, 4, 8, 16, 64}) {
      long p = System.nanoTime();
      par.accept(t);
      long parTime = (System.nanoTime() - p) / 1_000_000;
      System.out.printf("Par (T=%d): %d ms (%.2fx)\n", t, parTime, (double) seqTime / Math.max(1, parTime));
    }
  }

  private static void cpuBound(long it) {
    long c = 0;
    ThreadLocalRandom r = ThreadLocalRandom.current();
    for (long i = 0; i < it; i++) {
      if (Math.pow(r.nextDouble(), 2) + Math.pow(r.nextDouble(), 2) <= 1) c++;
    }
  }

  private static void cpuBoundPar(long it, int threads) {
    ExecutorService ex = Executors.newFixedThreadPool(threads);
    long chunk = it / threads;
    List<Callable<Long>> tasks = new ArrayList<>();

    for (int i = 0; i < threads; i++) {
      tasks.add(() -> {
        long c = 0;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (long j = 0; j < chunk; j++) {
          if (Math.pow(r.nextDouble(), 2) + Math.pow(r.nextDouble(), 2) <= 1) c++;
        }
        return c;
      });
    }
    try {
      for (Future<Long> f : ex.invokeAll(tasks)) f.get();
    } catch (Exception ignored) {}
    ex.shutdown();
  }

  private static int[][] generateMatrix(int s) {
    int[][] m = new int[s][s];
    for (int i = 0; i < s; i++) Arrays.fill(m[i], 1);
    return m;
  }

  private static void memBound(int[][] m) {
    int s = m.length;
    int[][] t = new int[s][s];
    for (int i = 0; i < s; i++) {
      for (int j = 0; j < s; j++) t[j][i] = m[i][j];
    }
  }

  private static void memBoundPar(int[][] m, int threads) {
    int s = m.length;
    int[][] res = new int[s][s];
    ExecutorService ex = Executors.newFixedThreadPool(threads);
    int chunk = Math.max(1, s / threads);
    List<Callable<Void>> tasks = new ArrayList<>();

    for (int t = 0; t < threads; t++) {
      int start = t * chunk;
      int end = (t == threads - 1) ? s : start + chunk;
      tasks.add(() -> {
        for (int i = start; i < end; i++) {
          for (int j = 0; j < s; j++) res[j][i] = m[i][j];
        }
        return null;
      });
    }
    try { ex.invokeAll(tasks); } catch (Exception ignored) {}
    ex.shutdown();
  }

  private static void genIoData(Path d, int c) throws IOException {
    if (!Files.exists(d)) Files.createDirectory(d);
    for (int i = 0; i < c; i++) {
      Path f = d.resolve(i + ".txt");
      if (!Files.exists(f)) Files.writeString(f, "test data " + i);
    }
  }

  private static void ioBound(Path d) {
    AtomicLong w = new AtomicLong(0);
    try (var p = Files.walk(d)) {
      p.filter(Files::isRegularFile).forEach(f -> {
        try { w.addAndGet(Files.readString(f).split("\\s+").length); }
        catch (IOException ignored) {}
      });
    } catch (IOException ignored) {}
  }

  private static void ioBoundPar(Path d, int threads) {
    AtomicLong w = new AtomicLong(0);
    ExecutorService ex = Executors.newFixedThreadPool(threads);
    try (var p = Files.walk(d)) {
      List<Callable<Void>> tasks = new ArrayList<>();
      p.filter(Files::isRegularFile).forEach(f -> tasks.add(() -> {
        w.addAndGet(Files.readString(f).split("\\s+").length);
        return null;
      }));
      ex.invokeAll(tasks);
    } catch (Exception ignored) {}
    ex.shutdown();
  }
}