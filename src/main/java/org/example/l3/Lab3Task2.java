package org.example.l3;

import java.io.*;
import java.net.*;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

public class Lab3Task2 {

  public static void main(String[] args) {
    try {
      if (args.length > 0 && "worker".equalsIgnoreCase(args[0])) {
        runWorker();
      } else {
        runMaster();
      }
    } catch (Exception e) {
      e.printStackTrace();
      System.exit(1);
    }
  }

  private static void runMaster() throws Exception {
    System.out.println("[MASTER] Starting worker process...");

    String fullClassName = Lab3Task2.class.getName();
    ProcessBuilder pb = new ProcessBuilder("java", "-cp", System.getProperty("java.class.path"), fullClassName, "worker");
    pb.inheritIO();
    Process workerProcess = pb.start();

    Thread.sleep(2000);

    int num = new Random().nextInt(100) + 1;
    System.out.println("[MASTER] Generated number: " + num);

    // 1. SOCKETS (Message Passing)
    try (Socket s = new Socket("localhost", 5005);
         DataOutputStream out = new DataOutputStream(s.getOutputStream());
         DataInputStream in = new DataInputStream(s.getInputStream())) {
      out.writeInt(num);
      System.out.println("[MASTER] Socket response from worker: " + in.readInt());
    }

    // 2 SHARED MEMORY (Mapped File)
    try (RandomAccessFile raf = new RandomAccessFile("shared.mem", "rw");
         FileChannel fc = raf.getChannel()) {
      MappedByteBuffer mem = fc.map(FileChannel.MapMode.READ_WRITE, 0, 1024);
      mem.putInt(0, num);
      System.out.println("[MASTER] Wrote to Shared Memory.");
    }

    // 3 SHARED FILE
    Files.writeString(Path.of("shared_file.txt"), "Data: " + num);
    System.out.println("[MASTER] Wrote to Shared File.");

    Thread.sleep(2000);
    workerProcess.destroy();
    System.out.println("[MASTER] Done.");
    System.exit(0);
  }

  private static void runWorker() throws Exception {
    System.out.println("[WORKER] Alive and waiting...");

    // 1 SOCKETS
    try (ServerSocket ss = new ServerSocket(5005);
         Socket s = ss.accept();
         DataInputStream in = new DataInputStream(s.getInputStream());
         DataOutputStream out = new DataOutputStream(s.getOutputStream())) {
      int num = in.readInt();
      System.out.println("[WORKER] Socket received: " + num);
      out.writeInt(num * 10);
    }

    // 2 SHARED MEMORY
    try (RandomAccessFile raf = new RandomAccessFile("shared.mem", "rw");
         FileChannel fc = raf.getChannel()) {
      MappedByteBuffer mem = fc.map(FileChannel.MapMode.READ_WRITE, 0, 1024);
      long start = System.currentTimeMillis();
      while (System.currentTimeMillis() - start < 5000) {
        int val = mem.getInt(0);
        if (val != 0) {
          System.out.println("[WORKER] Shared Memory received: " + val);
          mem.putInt(0, 0);
          break;
        }
        Thread.sleep(100);
      }
    }

    // 3 SHARED FILE
    Path p = Path.of("shared_file.txt");
    if (Files.exists(p)) {
      System.out.println("[WORKER] Shared File content: " + Files.readString(p));
    }

    System.out.println("[WORKER] Finished.");
    System.exit(0);
  }
}