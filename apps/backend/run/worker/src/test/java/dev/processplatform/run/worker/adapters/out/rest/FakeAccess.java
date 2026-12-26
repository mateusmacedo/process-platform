package dev.processplatform.run.worker.adapters.out.rest;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.run.worker.adapters.out.rest.DirectoryResolutions.Resolution;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.WebApplicationException;

/**
 * O diretório do {@code access} em memória, como o REST Client o vê: a mesma
 * resposta a qualquer pedido, ou falha quando mandado.
 */
public final class FakeAccess implements AccessClient {

  /** O que chegou num pedido. */
  public record Asked(String workspaceId, DirectoryReferences references,
      String requestId) {
  }

  private static final int UNAVAILABLE = 503;

  private final List<Asked> asked = new ArrayList<>();
  private final List<Resolution> answer = new ArrayList<>();
  private boolean down;

  public void answer(Resolution resolution) {
    answer.add(resolution);
  }

  public void goDown() {
    down = true;
  }

  public List<Asked> asked() {
    return List.copyOf(asked);
  }

  @Override
  public Uni<DirectoryResolutions> resolve(String workspaceId,
      DirectoryReferences references, String requestId) {
    asked.add(new Asked(workspaceId, references, requestId));
    return down
        ? Uni.createFrom().failure(new WebApplicationException(UNAVAILABLE))
        : Uni.createFrom().item(new DirectoryResolutions(answer));
  }
}
