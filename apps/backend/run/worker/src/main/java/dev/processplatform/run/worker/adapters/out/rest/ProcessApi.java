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
      ProcessRef version) {
    return document(workspace.value(), version.processId(), version.version())
        .map(found -> found == null
            ? null
            : new PublishedVersion(version, found.processName(),
                found.active()));
  }

  /** O documento da versão, ou {@code null} quando ela não existe. */
  public Uni<VersionDocument> document(String workspaceId, String processId,
      int version) {
    return CallerTrace.keeping(vertx,
        () -> client.version(workspaceId, processId, version)).onFailure(
            ProcessApi::isNotFound)
        .recoverWithNull();
  }

  /** A conexão do espaço, ou {@code null} quando ela não existe. */
  public Uni<ConnectionDocument> connection(String workspaceId,
      String connectionId) {
    return CallerTrace.keeping(vertx,
        () -> client.connection(workspaceId, connectionId)).onFailure(
            ProcessApi::isNotFound)
        .recoverWithNull();
  }

  private static boolean isNotFound(Throwable failure) {
    return failure instanceof WebApplicationException rejected
        && rejected.getResponse().getStatus() == NOT_FOUND;
  }
}
