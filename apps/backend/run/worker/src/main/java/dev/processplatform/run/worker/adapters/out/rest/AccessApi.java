package dev.processplatform.run.worker.adapters.out.rest;

import org.eclipse.microprofile.rest.client.inject.RestClient;

import io.smallrye.mutiny.Uni;
import io.vertx.core.Vertx;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Consulta ao diretório do {@code access} com a credencial de máquina do
 * {@code run} (ADR 0033), para a tarefa cujo candidato sai de uma expressão.
 *
 * <p>
 * NOTE: toda falha chega como falha do {@code Uni}, e a atividade que chamou
 * tenta de novo. A {@code correlationId} vai no cabeçalho em que os serviços
 * esperam o id do pedido.
 */
@ApplicationScoped
public class AccessApi {

  private final AccessClient client;
  private final Vertx vertx;

  public AccessApi(@RestClient AccessClient client, Vertx vertx) {
    this.client = client;
    this.vertx = vertx;
  }

  public Uni<DirectoryResolutions> resolve(String workspaceId,
      DirectoryReferences references, String correlationId) {
    return CallerTrace.keeping(vertx,
        () -> client.resolve(workspaceId, references, correlationId));
  }
}
