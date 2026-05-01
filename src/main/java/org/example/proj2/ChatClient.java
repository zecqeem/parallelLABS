package org.example.proj2;

import java.io.*;
import java.net.*;
import java.util.Scanner;

public class ChatClient {
  public static void main(String[] args) {
    try (Socket socket = new Socket("localhost", 12345);
         PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
         BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {

      System.out.println("[CLIENT] Connected to server.");

      Thread readerThread = new Thread(() -> {
        try {
          String serverMsg;
          while ((serverMsg = in.readLine()) != null) {
            System.out.println(serverMsg);
          }
        } catch (IOException e) {
          System.out.println("[CLIENT] Connection closed.");
        }
      });
      readerThread.start();

      Scanner scanner = new Scanner(System.in);
      while (scanner.hasNextLine()) {
        out.println(scanner.nextLine());
      }

    } catch (IOException e) {
      e.printStackTrace();
    }
  }
}