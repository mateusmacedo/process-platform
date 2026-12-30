package dev.processplatform.assistance.adapters.in.rest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Um SQS de mentira no protocolo JSON do SDK, que guarda o corpo de cada
 * mensagem enviada e o entrega em {@code /sent}.
 *
 * <p>
 * WHY: o perfil e o teste são carregados por class loaders diferentes, e o
 * teste lê o que foi enviado por HTTP. O SDK confere o MD5 devolvido.
 */
final class FakeSqs {

  private static final ObjectMapper JSON = new ObjectMapper();

  private final List<String> sent = new CopyOnWriteArrayList<>();

  private FakeSqs() {
  }

  static String serve() {
    FakeSqs queue = new FakeSqs();
    try {
      HttpServer server = HttpServer.create(
          new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
      server.createContext("/sent", queue::tell);
      server.createContext("/", queue::accept);
      server.start();
      return "http://localhost:" + server.getAddress().getPort();
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  private void accept(HttpExchange exchange) throws IOException {
    JsonNode call = JSON.readTree(exchange.getRequestBody().readAllBytes());
    String body = call.path("MessageBody").asText();
    sent.add(body);
    reply(exchange, "{\"MessageId\":\"m-1\",\"MD5OfMessageBody\":\""
        + md5(body) + "\"}");
  }

  private void tell(HttpExchange exchange) throws IOException {
    reply(exchange, JSON.writeValueAsString(sent));
    sent.clear();
  }

  private static String md5(String text) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("MD5")
          .digest(text.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException missing) {
      throw new IllegalStateException(missing);
    }
  }

  private static void reply(HttpExchange exchange, String body)
      throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type",
        "application/x-amz-json-1.0");
    exchange.sendResponseHeaders(200, bytes.length);
    exchange.getResponseBody().write(bytes);
    exchange.close();
  }
}
