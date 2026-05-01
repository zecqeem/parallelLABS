package org.example.l2;

import java.util.concurrent.*;
import java.util.concurrent.atomic.DoubleAdder;
import java.util.stream.IntStream;

public class Task2 {
  record Tx(int id, double amount, String curr, String type) {}
  static final Tx POISON = new Tx(-1, 0, "", "");

  public static void main(String[] args) throws Exception {
    int txCount = 1_000_000;

    long s1 = System.currentTimeMillis();
    producerConsumer(txCount);
    System.out.println("Producer-Consumer: " + (System.currentTimeMillis() - s1) + " ms");

    long s2 = System.currentTimeMillis();
    pipeline(txCount);
    System.out.println("Pipeline: " + (System.currentTimeMillis() - s2) + " ms");
  }

  private static void producerConsumer(int count) throws Exception {
    BlockingQueue<Tx> q = new ArrayBlockingQueue<>(10000);
    DoubleAdder total = new DoubleAdder();
    int threads = Runtime.getRuntime().availableProcessors();
    ExecutorService ex = Executors.newFixedThreadPool(threads + 1);

    ex.submit(() -> {
      try {
        for (int i = 0; i < count; i++) q.put(new Tx(i, 100, i % 2 == 0 ? "USD" : "EUR", "GOODS"));
        for (int i = 0; i < threads; i++) q.put(POISON);
      } catch (Exception ignored) {}
    });

    for (int i = 0; i < threads; i++) {
      ex.submit(() -> {
        try {
          while (true) {
            Tx t = q.take();
            if (t == POISON) break;
            double amt = t.curr().equals("EUR") ? t.amount() * 1.1 : t.amount();
            if (t.id() > count / 2) amt *= 0.8;
            total.add(amt);
          }
        } catch (Exception ignored) {}
      });
    }
    ex.shutdown();
    ex.awaitTermination(1, TimeUnit.MINUTES);
  }

  private static void pipeline(int count) throws Exception {
    BlockingQueue<Tx> q1 = new ArrayBlockingQueue<>(10000);
    BlockingQueue<Tx> q2 = new ArrayBlockingQueue<>(10000);
    DoubleAdder total = new DoubleAdder();
    ExecutorService ex = Executors.newFixedThreadPool(4);

    ex.submit(() -> {
      try {
        for (int i = 0; i < count; i++) q1.put(new Tx(i, 100, i % 2 == 0 ? "USD" : "EUR", "GOODS"));
        q1.put(POISON);
      } catch (Exception ignored) {}
    });

    ex.submit(() -> {
      try {
        while (true) {
          Tx t = q1.take();
          if (t == POISON) { q2.put(POISON); break; }
          q2.put(new Tx(t.id(), t.curr().equals("EUR") ? t.amount() * 1.1 : t.amount(), "USD", t.type()));
        }
      } catch (Exception ignored) {}
    });

    ex.submit(() -> {
      try {
        while (true) {
          Tx t = q2.take();
          if (t == POISON) break;
          total.add(t.id() > count / 2 ? t.amount() * 0.8 : t.amount());
        }
      } catch (Exception ignored) {}
    });

    ex.shutdown();
    ex.awaitTermination(1, TimeUnit.MINUTES);
  }
}