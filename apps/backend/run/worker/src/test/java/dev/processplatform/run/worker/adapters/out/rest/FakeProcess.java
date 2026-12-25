package dev.processplatform.run.worker.adapters.out.rest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;

import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.WebApplicationException;

/**
 * O {@code process} em memória, como o REST Client o vê: a versão publicada
 * pelo workspace, pelo processo e pelo número, 404 para a que não existe e
 * falha de rede quando mandado.
 */
public final class FakeProcess implements ProcessClient {

  private static final int NOT_FOUND = 404;
  private static final int UNAVAILABLE = 503;

  private final Map<String, VersionDocument> versions = new HashMap<>();
  private final Map<String, ConnectionDocument> connections = new HashMap<>();
  private final List<String> reads = new ArrayList<>();
  private final List<String> requestIds = new ArrayList<>();
  private boolean down;

  public void publish(String workspaceId, String processId,
      VersionDocument version) {
    versions.put(keyOf(workspaceId, processId, version.number()), version);
  }

  /** A versão publicada antes da semântica, sem o atributo. */
  public static VersionDocument version(int number, boolean active,
      JsonNode document) {
    return new VersionDocument(number, active, "Compras", document, null);
  }

  public static VersionDocument version(int number, boolean active,
      JsonNode document, int semantics) {
    return new VersionDocument(number, active, "Compras", document,
        semantics);
  }

  public void connect(String workspaceId, ConnectionDocument connection) {
    connections.put(workspaceId + "/" + connection.connectionId(),
        connection);
  }

  @Override
  public Uni<ConnectionDocument> connection(String workspaceId,
      String connectionId, String requestId) {
    String key = workspaceId + "/" + connectionId;
    reads.add(key);
    requestIds.add(requestId);
    if (down) {
      return Uni.createFrom()
          .failure(new WebApplicationException(UNAVAILABLE));
    }
    ConnectionDocument found = connections.get(key);
    if (found == null) {
      return Uni.createFrom().failure(new WebApplicationException(NOT_FOUND));
    }
    return Uni.createFrom().item(found);
  }

  public void goDown() {
    down = true;
  }

  public List<String> reads() {
    return List.copyOf(reads);
  }

  /** O id do pedido de cada leitura, na ordem; {@code null} sem ele. */
  public List<String> requestIds() {
    return new ArrayList<>(requestIds);
  }

  @Override
  public Uni<VersionDocument> version(String workspaceId, String processId,
      int number, String requestId) {
    String key = keyOf(workspaceId, processId, number);
    reads.add(key);
    requestIds.add(requestId);
    if (down) {
      return Uni.createFrom()
          .failure(new WebApplicationException(UNAVAILABLE));
    }
    VersionDocument found = versions.get(key);
    if (found == null) {
      return Uni.createFrom().failure(new WebApplicationException(NOT_FOUND));
    }
    return Uni.createFrom().item(found);
  }

  private static String keyOf(String workspaceId, String processId,
      int number) {
    return workspaceId + "/" + processId + "/" + number;
  }
}
