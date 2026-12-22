package dev.processplatform.run.adapters.out.rest;

import java.util.Optional;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.rest.client.inject.RestClient;

import dev.processplatform.process.document.GraphDocument;
import dev.processplatform.process.document.InvalidDocument;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.MigrationError;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.ProcessGraphs;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.WebApplicationException;

/**
 * Lê o grafo de uma versão no {@code process} e o lê com a mesma lib do
 * documento do editor que o worker usa ({@code process-document}). A chamada
 * repassa o token da pessoa, como a consulta ao {@code access}.
 */
@ApplicationScoped
public class ProcessGraphsAdapter implements ProcessGraphs {

  private static final int NOT_FOUND = 404;
  private static final int FORBIDDEN = 403;

  private final ProcessClient client;
  private final JsonWebToken token;

  public ProcessGraphsAdapter(@RestClient ProcessClient client,
      JsonWebToken token) {
    this.client = client;
    this.token = token;
  }

  @Override
  public Uni<Optional<Graph>> find(WorkspaceId workspace, ProcessRef version) {
    return client.version("Bearer " + token.getRawToken(), workspace.value(),
        version.processId(), version.version())
        .map(document -> Optional.of(graphOf(document.document())))
        .onFailure(ProcessGraphsAdapter::isNotFound)
        .recoverWithItem(Optional.<Graph>empty())
        .onFailure(ProcessGraphsAdapter::isForbidden)
        .transform(failure -> RunError.forbidden(
            "Sem permissão para ler as versões de processo."));
  }

  private static Graph graphOf(
      com.fasterxml.jackson.databind.JsonNode document) {
    try {
      return GraphDocument.read(document).graph();
    } catch (InvalidDocument unreadable) {
      throw MigrationError.planInvalid("O documento da versão não é legível.");
    }
  }

  private static boolean isNotFound(Throwable failure) {
    return statusOf(failure) == NOT_FOUND;
  }

  private static boolean isForbidden(Throwable failure) {
    return statusOf(failure) == FORBIDDEN;
  }

  private static int statusOf(Throwable failure) {
    return failure instanceof WebApplicationException rejected
        ? rejected.getResponse().getStatus()
        : -1;
  }
}
