package dev.processplatform.run.worker.adapters.out.rest;

import org.eclipse.microprofile.rest.client.inject.RestClient;

import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.ProcessVersions;
import io.smallrye.mutiny.Uni;
import io.vertx.core.Vertx;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.WebApplicationException;

/**
 * Consulta ao {@code process} com a credencial de máquina do {@code run}
 * (ADR 0030 e ADR 0033): a versão publicada, para o registro do início, o
 * documento dela, para a atividade que carrega o grafo, e a conexão do
 * espaço, para a atividade que o worker Go executa (ADR 0044).
 *
 * <p>
 * NOTE: a versão e a conexão que não existem no workspace (404) voltam
 * vazias; outra falha do {@code process} chega como falha do {@code Uni}, e
 * quem chamou tenta de novo (a fila ou a atividade).
 *
 * <p>
 * NOTE: a {@code correlationId} de cada leitura vai no cabeçalho em que os
 * serviços esperam o id do pedido, e a busca por ele acha também a linha do
 * {@code process}. Falta ({@code null}) na atividade agendada por um workflow
 * anterior a ela, e então o {@code process} gera um id.
 */
@ApplicationScoped
public class ProcessApi implements ProcessVersions {

  private static final int NOT_FOUND = 404;

  private final ProcessClient client;
  private final Vertx vertx;

  public ProcessApi(@RestClient ProcessClient client, Vertx vertx) {
    this.client = client;
    this.vertx = vertx;
  }

  @Override
  public Uni<PublishedVersion> find(WorkspaceId workspace,
      ProcessRef version, String correlationId) {
    return document(workspace.value(), version.processId(), version.version(),
        correlationId)
        .map(found -> found == null
            ? null
            : new PublishedVersion(version, found.processName(),
                found.active()));
  }

  /** O documento da versão, ou {@code null} quando ela não existe. */
  public Uni<VersionDocument> document(String workspaceId, String processId,
      int version, String correlationId) {
    return CallerTrace.keeping(vertx,
        () -> client.version(workspaceId, processId, version, correlationId))
        .onFailure(ProcessApi::isNotFound)
        .recoverWithNull();
  }

  /** A conexão do espaço, ou {@code null} quando ela não existe. */
  public Uni<ConnectionDocument> connection(String workspaceId,
      String connectionId, String correlationId) {
    return CallerTrace.keeping(vertx,
        () -> client.connection(workspaceId, connectionId, correlationId))
        .onFailure(ProcessApi::isNotFound)
        .recoverWithNull();
  }

  private static boolean isNotFound(Throwable failure) {
    return failure instanceof WebApplicationException rejected
        && rejected.getResponse().getStatus() == NOT_FOUND;
  }
}
