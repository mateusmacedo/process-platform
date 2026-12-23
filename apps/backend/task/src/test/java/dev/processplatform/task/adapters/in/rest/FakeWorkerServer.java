package dev.processplatform.task.adapters.in.rest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Um {@code activity-worker} de mentira, por HTTP, com o que o {@code task}
 * precisa para chegar a ele: o segredo do client de máquina, como o Secrets
 * Manager o devolve, e o token. Só {@link #REFUSED_VALUE} é recusado, e a
 * conferência sem o token recebe 401.
 *
 * <p>
 * WHY: o token dura menos que a folga de renovação do {@code task}, para cada
 * conferência pedir outro, como a primeira de uma instância.
 */
final class FakeWorkerServer {

  static final String REFUSED_VALUE = "00";
  private static final String JSON = "application/json";
  private static final String TOKEN = "machine-token";

  private FakeWorkerServer() {
  }

  /** Sobe o servidor numa porta livre e devolve o endereço dele. */
  static String serve() {
    try {
      HttpServer server = HttpServer.create(
          new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
      server.createContext("/", exchange -> FakeAccessServer.reply(exchange,
          "application/x-amz-json-1.1",
          "{\"SecretString\":\"{\\\"client_secret\\\":\\\"s\\\"}\"}"));
      server.createContext("/oauth2/token",
          exchange -> FakeAccessServer.reply(exchange, JSON,
              "{\"access_token\":\"" + TOKEN
                  + "\",\"token_type\":\"Bearer\",\"expires_in\":30}"));
      server.createContext("/v1/workspaces/w-1/field-checks",
          FakeWorkerServer::check);
      server.start();
      return "http://localhost:" + server.getAddress().getPort();
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  private static void check(HttpExchange exchange) throws IOException {
    String authorization = exchange.getRequestHeaders()
        .getFirst("Authorization");
    if (!("Bearer " + TOKEN).equals(authorization)) {
      exchange.sendResponseHeaders(401, -1);
      exchange.close();
      return;
    }
    String body = new String(exchange.getRequestBody().readAllBytes(),
        StandardCharsets.UTF_8);
    boolean refused = body.contains("\"value\":\"" + REFUSED_VALUE + "\"");
    String result = refused ? "refused" : "accepted";
    FakeAccessServer.reply(exchange, JSON, "{\"result\":\"" + result + "\"}");
  }
}
