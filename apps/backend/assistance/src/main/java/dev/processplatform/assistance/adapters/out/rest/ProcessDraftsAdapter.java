package dev.processplatform.assistance.adapters.out.rest;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.WebApplicationException;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.rest.client.inject.RestClient;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.DraftSnapshot;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.ProcessDrafts;
import dev.processplatform.process.document.GraphDocument;
import dev.processplatform.process.document.InvalidDocument;
import dev.processplatform.rest.errors.UnansweredQueries;
import io.smallrye.mutiny.Uni;

/** Lê o rascunho no {@code process} com o token de quem fez o pedido. */
@ApplicationScoped
public class ProcessDraftsAdapter implements ProcessDrafts {

  private static final int FORBIDDEN = 403;
  private static final int NOT_FOUND = 404;

  private final ProcessClient client;
  private final JsonWebToken token;

  ProcessDraftsAdapter(@RestClient ProcessClient client, JsonWebToken token) {
    this.client = client;
    this.token = token;
  }

  @Override
  public Uni<DraftSnapshot> read(WorkspaceId workspace, String processId) {
    String caller = "Bearer " + token.getRawToken();
    return UnansweredQueries
        .askedAgain("process",
            () -> client.draft(caller, workspace.value(), processId))
        .onFailure(WebApplicationException.class)
        .transform(failure -> translated((WebApplicationException) failure))
        .map(ProcessDraftsAdapter::snapshotOf);
  }

  private static Throwable translated(WebApplicationException failure) {
    return switch (failure.getResponse().getStatus()) {
      case FORBIDDEN -> AssistanceError.forbidden();
      case NOT_FOUND -> AssistanceError.notFound();
      default -> failure;
    };
  }

  private static DraftSnapshot snapshotOf(ProcessClient.Draft draft) {
    try {
      return new DraftSnapshot(draft.revision().number(),
          GraphDocument.read(draft.document()).graph());
    } catch (InvalidDocument unreadable) {
      throw new IllegalStateException("Rascunho ilegível", unreadable);
    }
  }
}
