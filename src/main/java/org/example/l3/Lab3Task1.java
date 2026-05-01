package org.example.l3;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.ReentrantLock;

public class Lab3Task1 {
  static class Account {
    int id;
    int balance;
    ReentrantLock lock = new ReentrantLock();
    Account(int id, int b) { this.id = id; this.balance = b; }
  }

  public static void main(String[] args) throws Exception {
    int n = 100;
    Account[] accounts = new Account[n];
    for (int i = 0; i < n; i++) accounts[i] = new Account(i, 1000);

    System.out.println("Start Total: 100000");

    runTest("RACE CONDITION", accounts, (f, t, amt) -> {
      if (f.balance >= amt) {
        f.balance -= amt;
        t.balance += amt;
      }
    });

    for (int i = 0; i < n; i++) accounts[i].balance = 1000;

    runTest("FIXED (ORDERED LOCKS)", accounts, (f, t, amt) -> {
      Account first = f.id < t.id ? f : t;
      Account second = f.id < t.id ? t : f;
      first.lock.lock();
      second.lock.lock();
      try {
        if (f.balance >= amt) {
          f.balance -= amt;
          t.balance += amt;
        }
      } finally {
        second.lock.unlock();
        first.lock.unlock();
      }
    });
  }

  private static void runTest(String label, Account[] accounts, TransferOp op) throws Exception {
    ExecutorService ex = Executors.newFixedThreadPool(100);
    for (int i = 0; i < 10000; i++) {
      ex.submit(() -> {
        Random r = new Random();
        Account a = accounts[r.nextInt(accounts.length)];
        Account b = accounts[r.nextInt(accounts.length)];
        if (a != b) op.execute(a, b, 10);
      });
    }
    ex.shutdown();
    ex.awaitTermination(10, TimeUnit.SECONDS);
    int total = 0;
    for (Account a : accounts) total += a.balance;
    System.out.println(label + " Total: " + total);
  }

  interface TransferOp { void execute(Account f, Account t, int amt); }
}
