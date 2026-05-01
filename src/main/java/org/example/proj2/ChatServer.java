package org.example.proj2;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public class ChatServer {
  private static final int PORT = 12345;
  private static final Map<String, ClientHandler> activeUsers = new ConcurrentHashMap<>();
  private static final Map<String, List<String>> offlineBuffers = new ConcurrentHashMap<>();

  public static void main(String[] args) throws IOException {
    ServerSocket serverSocket = new ServerSocket(PORT);
    System.out.println("[SERVER] Started on port " + PORT);

    while (true) {
      Socket clientSocket = serverSocket.accept();
      new Thread(new ClientHandler(clientSocket)).start();
    }
  }

  static class ClientHandler implements Runnable {
    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    private String username;

    public ClientHandler(Socket socket) { this.socket = socket; }

    @Override
    public void run() {
      try {
        in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        out = new PrintWriter(socket.getOutputStream(), true);

        out.println("Enter your username:");
        username = in.readLine();
        if (username == null || username.isEmpty()) return;

        activeUsers.put(username, this);
        System.out.println("[SERVER] User joined: " + username);
        broadcast("[SYSTEM] " + username + " joined the chat.");

        deliverOfflineMessages();

        String message;
        while ((message = in.readLine()) != null) {
          if (message.startsWith("@")) {
            sendPrivate(message);
          } else if (message.equalsIgnoreCase("/list")) {
            out.println("Online users: " + activeUsers.keySet());
          } else {
            broadcast("[" + username + "]: " + message);
          }
        }
      } catch (IOException e) {
        System.out.println("[SERVER] Connection lost with " + username);
      } finally {
        disconnect();
      }
    }

    private void deliverOfflineMessages() {
      List<String> messages = offlineBuffers.remove(username);
      if (messages != null) {
        out.println("[SYSTEM] You have offline messages:");
        messages.forEach(out::println);
      }
    }

    private void sendPrivate(String rawMessage) {
      try {
        int firstSpace = rawMessage.indexOf(" ");
        String target = rawMessage.substring(1, firstSpace);
        String msg = rawMessage.substring(firstSpace + 1);
        String fullMsg = "[PRIVATE from " + username + "]: " + msg;

        if (activeUsers.containsKey(target)) {
          activeUsers.get(target).out.println(fullMsg);
        } else {
          offlineBuffers.computeIfAbsent(target, k -> new CopyOnWriteArrayList<>()).add(fullMsg);
          out.println("[SYSTEM] User " + target + " is offline. Message buffered.");
        }
      } catch (Exception e) {
        out.println("[ERROR] Usage: @username message");
      }
    }

    private void broadcast(String msg) {
      activeUsers.values().forEach(handler -> handler.out.println(msg));
    }

    private void disconnect() {
      if (username != null) {
        activeUsers.remove(username);
        broadcast("[SYSTEM] " + username + " left the chat.");
      }
      try { socket.close(); } catch (IOException e) { e.printStackTrace(); }
    }
  }
}