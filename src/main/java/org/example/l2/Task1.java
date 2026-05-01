package org.example.l2;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.*;
import java.util.regex.*;

public class Task1 {

  interface BenchTask { void run() throws Exception; }

  record StatResult(double min, double max, double sum) {}

  public static void main(String[] args) throws Exception {
    Path dir = Paths.get("html_docs");
    genHtml(dir, 1000);
    List<Path> files = Files.walk(dir).filter(Files::isRegularFile).toList();

    System.out.println("--- HTML Tags ---");
    runBench(() -> wpTags(files, 8));
    runBench(() -> fjTags(files));
    runBench(() -> mrTags(files));

    System.out.println("--- Array Stats ---");
    double[] arr = new Random().doubles(5_000_000).toArray();
    runBench(() -> wpStats(arr, 8));
    runBench(() -> fjStats(arr));
    runBench(() -> mrStats(arr));

    System.out.println("--- Matrix Multiplication ---");
    int[][] a = genMatrix(1000), b = genMatrix(1000);
    runBench(() -> wpMatrix(a, b, 8));
    runBench(() -> fjMatrix(a, b));
    runBench(() -> mrMatrix(a, b));
  }

  private static void runBench(BenchTask r) throws Exception {
    for(int i = 0; i < 2; i++) r.run();
    long s = System.nanoTime();
    r.run();
    System.out.println((System.nanoTime() - s) / 1_000_000 + " ms");
  }

  private static void genHtml(Path d, int c) throws Exception {
    Files.createDirectories(d);
    for(int i = 0; i < c; i++) {
      Path f = d.resolve(i + ".html");
      if(!Files.exists(f)) Files.writeString(f, "<html><body><p>test</p><div></div></body></html>");
    }
  }

  private static int[][] genMatrix(int s) {
    int[][] m = new int[s][s];
    for(int[] r : m) Arrays.fill(r, 1);
    return m;
  }

  private static final Pattern TAG_P = Pattern.compile("<([a-zA-Z0-9]+)[^>]*>");
  private static Map<String, Integer> parseTags(Path p) {
    Map<String, Integer> m = new HashMap<>();
    try {
      Matcher mat = TAG_P.matcher(Files.readString(p));
      while(mat.find()) m.merge(mat.group(1), 1, Integer::sum);
    } catch(Exception ignored) {}
    return m;
  }

  private static Map<String, Integer> mergeMaps(Map<String, Integer> m1, Map<String, Integer> m2) {
    m2.forEach((k, v) -> m1.merge(k, v, Integer::sum));
    return m1;
  }

  private static Map<String, Integer> wpTags(List<Path> f, int t) throws Exception {
    ExecutorService ex = Executors.newFixedThreadPool(t);
    List<Future<Map<String, Integer>>> fut = new ArrayList<>();
    for (Path p : f) fut.add(ex.submit(() -> parseTags(p)));

    Map<String, Integer> res = new HashMap<>();
    for(Future<Map<String, Integer>> futObj : fut) mergeMaps(res, futObj.get());
    ex.shutdown();
    return res;
  }

  private static double[] wpStats(double[] arr, int t) throws Exception {
    ExecutorService ex = Executors.newFixedThreadPool(t);
    int chunk = arr.length / t;
    List<Callable<StatResult>> tasks = new ArrayList<>();
    for(int i = 0; i < t; i++) {
      int start = i * chunk;
      int end = (i == t - 1) ? arr.length : start + chunk;
      tasks.add(() -> {
        double min = Double.MAX_VALUE, max = -Double.MAX_VALUE, sum = 0;
        for(int j = start; j < end; j++) {
          if(arr[j] < min) min = arr[j];
          if(arr[j] > max) max = arr[j];
          sum += arr[j];
        }
        return new StatResult(min, max, sum);
      });
    }

    double min = Double.MAX_VALUE, max = -Double.MAX_VALUE, sum = 0;
    for(Future<StatResult> f : ex.invokeAll(tasks)) {
      StatResult r = f.get();
      min = Math.min(min, r.min());
      max = Math.max(max, r.max());
      sum += r.sum();
    }
    ex.shutdown();
    double[] sorted = arr.clone();
    Arrays.parallelSort(sorted);
    return new double[]{min, max, sum / arr.length, sorted[arr.length / 2]};
  }

  private static int[][] wpMatrix(int[][] a, int[][] b, int t) throws Exception {
    int s = a.length;
    int[][] res = new int[s][s];
    ExecutorService ex = Executors.newFixedThreadPool(t);
    List<Callable<Void>> tasks = new ArrayList<>();
    for(int i = 0; i < s; i++) {
      final int r = i;
      tasks.add(() -> {
        for(int j = 0; j < s; j++) {
          for(int k = 0; k < s; k++) res[r][j] += a[r][k] * b[k][j];
        }
        return null;
      });
    }
    ex.invokeAll(tasks);
    ex.shutdown();
    return res;
  }

  private static Map<String, Integer> fjTags(List<Path> files) {
    class Task extends RecursiveTask<Map<String, Integer>> {
      List<Path> f;
      Task(List<Path> f) { this.f = f; }
      protected Map<String, Integer> compute() {
        if(f.size() <= 10) {
          Map<String, Integer> m = new HashMap<>();
          for(Path p : f) mergeMaps(m, parseTags(p));
          return m;
        }
        int mid = f.size() / 2;
        Task t1 = new Task(f.subList(0, mid));
        Task t2 = new Task(f.subList(mid, f.size()));
        t1.fork();
        return mergeMaps(t2.compute(), t1.join());
      }
    }
    return ForkJoinPool.commonPool().invoke(new Task(files));
  }

  private static double[] fjStats(double[] arr) {
    class Task extends RecursiveTask<StatResult> {
      int start, end;
      Task(int s, int e) { start = s; end = e; }
      protected StatResult compute() {
        if(end - start <= 10000) {
          double min = Double.MAX_VALUE, max = -Double.MAX_VALUE, sum = 0;
          for(int j = start; j < end; j++) {
            if(arr[j] < min) min = arr[j];
            if(arr[j] > max) max = arr[j];
            sum += arr[j];
          }
          return new StatResult(min, max, sum);
        }
        int mid = start + (end - start) / 2;
        Task t1 = new Task(start, mid);
        Task t2 = new Task(mid, end);
        t1.fork();

        StatResult r2 = t2.compute();
        StatResult r1 = t1.join();

        return new StatResult(
                Math.min(r1.min(), r2.min()),
                Math.max(r1.max(), r2.max()),
                r1.sum() + r2.sum()
        );
      }
    }
    StatResult r = ForkJoinPool.commonPool().invoke(new Task(0, arr.length));
    double[] sorted = arr.clone();
    Arrays.parallelSort(sorted);
    return new double[]{r.min(), r.max(), r.sum() / arr.length, sorted[arr.length / 2]};
  }

  private static int[][] fjMatrix(int[][] a, int[][] b) {
    int s = a.length;
    int[][] res = new int[s][s];
    class Task extends RecursiveAction {
      int start, end;
      Task(int st, int en) { start = st; end = en; }
      protected void compute() {
        if(end - start <= 50) {
          for(int r = start; r < end; r++)
            for(int j = 0; j < s; j++)
              for(int k = 0; k < s; k++) res[r][j] += a[r][k] * b[k][j];
          return;
        }
        int mid = start + (end - start) / 2;
        invokeAll(new Task(start, mid), new Task(mid, end));
      }
    }
    ForkJoinPool.commonPool().invoke(new Task(0, s));
    return res;
  }

  private static Map<String, Integer> mrTags(List<Path> f) {
    return f.parallelStream()
            .map(Task1::parseTags)
            .flatMap(m -> m.entrySet().stream())
            .collect(Collectors.toConcurrentMap(Map.Entry::getKey, Map.Entry::getValue, Integer::sum));
  }

  private static double[] mrStats(double[] arr) {
    DoubleSummaryStatistics stat = Arrays.stream(arr).parallel().summaryStatistics();
    double[] sorted = arr.clone();
    Arrays.parallelSort(sorted);
    return new double[]{stat.getMin(), stat.getMax(), stat.getAverage(), sorted[arr.length / 2]};
  }

  private static int[][] mrMatrix(int[][] a, int[][] b) {
    int s = a.length;
    int[][] res = new int[s][s];
    IntStream.range(0, s).parallel().forEach(i -> {
      for(int j = 0; j < s; j++)
        for(int k = 0; k < s; k++) res[i][j] += a[i][k] * b[k][j];
    });
    return res;
  }
}