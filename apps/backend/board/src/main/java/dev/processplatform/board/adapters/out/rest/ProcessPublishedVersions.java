package dev.processplatform.board.adapters.out.rest;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.logging.Logger;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.ProcessVersionRef;
import dev.processplatform.board.core.domain.model.PublishedVersion;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.ProcessVersions;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.RequestScoped;
import jakarta.ws.rs.WebApplicationException;

/**
 * Consulta o {@code process} com o {@code Bearer} da pessoa (ADR 0033). WHY:
 * o {@code 404} é a versão não publicada, o {@code 403}, quem não lê o
 * processo, e a outra falha vira {@code process_unavailable}, com a causa no
 * log, para o status do {@code process} não chegar a quem chamou o board.
 */
@RequestScoped
public class ProcessPublishedVersions implements ProcessVersions {

  private static final Logger LOG = Logger
      .getLogger(ProcessPublishedVersions.class);
  private static final int FORBIDDEN = 403;
  private static final int NOT_FOUND = 404;

  private final ProcessClient process;
  private final JsonWebToken token;

  ProcessPublishedVersions(@RestClient ProcessClient process,
      JsonWebToken token) {
    this.process = process;
    this.token = token;
  }

  @Override
  public Uni<PublishedVersion> find(WorkspaceId workspace,
      ProcessVersionRef ref) {
    return process
        .version("Bearer " + token.getRawToken(), workspace.value(),
            ref.processId(), ref.number())
        .map(version -> new PublishedVersion(ref, version.active(),
            DocumentMilestones.of(version.document()),
            DocumentStarts.of(version.document())))
        .onFailure(failure -> hasStatus(failure, NOT_FOUND)).recoverWithNull()
        .onFailure(failure -> hasStatus(failure, FORBIDDEN))
        .transform(failure -> BoardError.forbidden("Você não tem permissão"
            + " para ler as versões do processo neste espaço de trabalho"))
        .onFailure(failure -> !(failure instanceof BoardError))
        .transform(failure -> unavailable(ref, failure));
  }

  private static boolean hasStatus(Throwable failure, int status) {
    return failure instanceof WebApplicationException rejected
        && rejected.getResponse().getStatus() == status;
  }

  private static BoardError unavailable(ProcessVersionRef ref,
      Throwable failure) {
    LOG.warnf(failure,
        "Process service did not describe the version processId=%s"
            + " version=%d",
        ref.processId(), ref.number());
    return BoardError.processUnavailable("O serviço de processos não"
        + " respondeu. Tente ativar o vínculo de novo em instantes.");
  }
}
