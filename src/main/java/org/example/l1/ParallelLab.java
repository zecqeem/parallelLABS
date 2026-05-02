package org.example.l1;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

public class ParallelLab {

  public static void main(String[] args) throws Exception {
    System.out.println("--- CPU Bound: Monte Carlo ---");
    long iterations = 100_000_000L;
    runBenchmark(() -> cpuBoundMC(iterations), t -> cpuBoundMCPar(iterations, t));

    System.out.println("\n--- CPU Bound: Primes ---");
    long primeLimit = 5_000_000L;
    runBenchmark(() -> cpuBoundPrimes(primeLimit), t -> cpuBoundPrimesPar(primeLimit, t));

    System.out.println("\n--- CPU Bound: Factorization ---");
    long[] numbersToFactorize = generateLargeNumbers(50_000);
    runBenchmark(() -> cpuBoundFactor(numbersToFactorize), t -> cpuBoundFactorPar(numbersToFactorize, t));

    System.out.println("\n--- Memory Bound: Matrix Transpose ---");
    int[][] matrix = generateMatrix(10000);
    runBenchmark(() -> memBound(matrix), t -> memBoundPar(matrix, t));

    System.out.println("\n--- I/O Bound: Word Count ---");
    Path dir = Paths.get("io_data");
    genIoData(dir, 1000);
    runBenchmark(() -> ioBound(dir), t -> ioBoundPar(dir, t));
  }

  private static void runBenchmark(Runnable seq, java.util.function.Consumer<Integer> par) {
    for (int i = 0; i < 2; i++) seq.run(); // Warmup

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

  private static void cpuBoundMC(long it) {
    long c = 0;
    ThreadLocalRandom r = ThreadLocalRandom.current();
    for (long i = 0; i < it; i++) {
      if (Math.pow(r.nextDouble(), 2) + Math.pow(r.nextDouble(), 2) <= 1) c++;
    }
  }

  private static void cpuBoundMCPar(long it, int threads) {
    ExecutorService ex = Executors.newFixedThreadPool(threads);
    long chunk = it / threads;
    List<Callable<Void>> tasks = new ArrayList<>();
    for (int i = 0; i < threads; i++) {
      tasks.add(() -> {
        long c = 0;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (long j = 0; j < chunk; j++) {
          if (Math.pow(r.nextDouble(), 2) + Math.pow(r.nextDouble(), 2) <= 1) c++;
        }
        return null;
      });
    }
    try { ex.invokeAll(tasks); } catch (Exception ignored) {}
    ex.shutdown();
  }

  private static boolean isPrime(long n) {
    if (n <= 1) return false;
    if (n <= 3) return true;
    if (n % 2 == 0 || n % 3 == 0) return false;
    for (long i = 5; i * i <= n; i += 6) {
      if (n % i == 0 || n % (i + 2) == 0) return false;
    }
    return true;
  }

  private static void cpuBoundPrimes(long limit) {
    long c = 0;
    for (long i = 2; i <= limit; i++) if (isPrime(i)) c++;
  }

  private static void cpuBoundPrimesPar(long limit, int threads) {
    ExecutorService ex = Executors.newFixedThreadPool(threads);
    long chunk = limit / threads;
    List<Callable<Void>> tasks = new ArrayList<>();
    for (int i = 0; i < threads; i++) {
      long start = i * chunk + (i == 0 ? 2 : 1);
      long end = (i == threads - 1) ? limit : (i + 1) * chunk;
      tasks.add(() -> {
        long c = 0;
        for (long j = start; j <= end; j++) if (isPrime(j)) c++;
        return null;
      });
    }
    try { ex.invokeAll(tasks); } catch (Exception ignored) {}
    ex.shutdown();
  }

  private static long[] generateLargeNumbers(int size) {
    long[] arr = new long[size];
    ThreadLocalRandom r = ThreadLocalRandom.current();
    for (int i = 0; i < size; i++) arr[i] = r.nextLong(1_000_000_000L, 100_000_000_000L);
    return arr;
  }

  private static void factorize(long n) {
    while (n % 2 == 0) n /= 2;
    for (long i = 3; i * i <= n; i += 2) {
      while (n % i == 0) n /= i;
    }
  }

  private static void cpuBoundFactor(long[] nums) {
    for (long n : nums) factorize(n);
  }

  private static void cpuBoundFactorPar(long[] nums, int threads) {
    ExecutorService ex = Executors.newFixedThreadPool(threads);
    int chunk = nums.length / threads;
    List<Callable<Void>> tasks = new ArrayList<>();
    for (int i = 0; i < threads; i++) {
      int start = i * chunk;
      int end = (i == threads - 1) ? nums.length : start + chunk;
      tasks.add(() -> {
        for (int j = start; j < end; j++) factorize(nums[j]);
        return null;
      });
    }
    try { ex.invokeAll(tasks); } catch (Exception ignored) {}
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
        try { w.addAndGet(Files.readString(f).split("\\s+").length); }
        catch (IOException ignored) {}
        return null;
      }));
      ex.invokeAll(tasks);
    } catch (Exception ignored) {}
    ex.shutdown();
  }
}