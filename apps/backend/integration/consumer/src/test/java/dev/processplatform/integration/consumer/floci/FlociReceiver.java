package dev.processplatform.integration.consumer.floci;

import java.io.Closeable;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpServer;

/**
 * O receptor local: um servidor HTTP do JDK em porta livre, no loopback, que
 * guarda cada pedido e responde com o código que o teste escolheu.
 */
final class FlociReceiver implements Closeable {

  record Request(String method, Map<String, String> headers, String body) {
  }

  private final HttpServer server;
  private final List<Request> requests = new CopyOnWriteArrayList<>();
  private final AtomicInteger status = new AtomicInteger(200);

  FlociReceiver() throws IOException {
    server = HttpServer.create(
        new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext("/", exchange -> {
      byte[] received = exchange.getRequestBody().readAllBytes();
      Map<String, String> headers = new HashMap<>();
      exchange.getRequestHeaders().forEach((name, values) -> headers
          .put(name.toLowerCase(Locale.ROOT), values.get(0)));
      requests.add(new Request(exchange.getRequestMethod(), headers,
          new String(received, StandardCharsets.UTF_8)));
      byte[] reply = "recebido".getBytes(StandardCharsets.UTF_8);
      exchange.sendResponseHeaders(status.get(), reply.length);
      try (OutputStream out = exchange.getResponseBody()) {
        out.write(reply);
      }
    });
    server.start();
  }

  int port() {
    return server.getAddress().getPort();
  }

  String url(String path) {
    return "http://127.0.0.1:" + port() + path;
  }

  void respondWith(int code) {
    status.set(code);
  }

  List<Request> requests() {
    return List.copyOf(requests);
  }

  @Override
  public void close() {
    server.stop(0);
  }
}
