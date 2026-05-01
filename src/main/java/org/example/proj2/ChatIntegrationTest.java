package org.example.proj2;

import java.io.*;
import java.net.Socket;
import java.util.concurrent.TimeUnit;

public class ChatIntegrationTest {

  public static void main(String[] args) throws Exception {
    new Thread(() -> {
      try { ChatServer.main(new String[]{}); } catch (Exception ignored) {}
    }).start();

    TimeUnit.SECONDS.sleep(1);
    System.out.println("[TEST] Server is up. Starting clients...");

    System.out.println("[TEST] Scenario 1: Offline delivery...");
    sendAndForget("Ilya", "@Gena Yo, Gena! Where are you?");

    TimeUnit.SECONDS.sleep(1);

    System.out.println("[TEST] Scenario 2: Login and receive");
    String received = loginAndRead("Gena", 2);

    if (received.contains("Yo, Gena!")) {
      System.out.println("[TEST] SUCCESS: Offline message delivered!");
    } else {
      System.out.println("[TEST] FAILED: Message lost ");
    }

    System.out.println("[TEST] All tests finished. Kill the process manually.");
    System.exit(0);
  }

  private static void sendAndForget(String nick, String msg) throws Exception {
    try (Socket s = new Socket("localhost", 12345);
         PrintWriter out = new PrintWriter(s.getOutputStream(), true);
         BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream()))) {
      in.readLine();
      out.println(nick);
      out.println(msg);
      TimeUnit.MILLISECONDS.sleep(500);
    }
  }

  private static String loginAndRead(String nick, int linesToRead) throws Exception {
    StringBuilder sb = new StringBuilder();
    try (Socket s = new Socket("localhost", 12345);
         PrintWriter out = new PrintWriter(s.getOutputStream(), true);
         BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream()))) {
      in.readLine();
      out.println(nick);

      for (int i = 0; i < linesToRead + 2; i++) {
        if (in.ready()) {
          String line = in.readLine();
          System.out.println("[CLIENT " + nick + " RECV]: " + line);
          sb.append(line);
        }
        TimeUnit.MILLISECONDS.sleep(200);
      }
    }
    return sb.toString();
  }
}