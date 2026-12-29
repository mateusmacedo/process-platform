package dev.processplatform.board.adapters.out.rest;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.rest.client.inject.RestClient;

import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WorkspaceMember;
import dev.processplatform.board.core.domain.port.out.People;
import dev.processplatform.rest.errors.UnansweredQueries;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.RequestScoped;
import jakarta.ws.rs.WebApplicationException;

/**
 * Consulta o {@code access} se a pessoa participa do workspace, com o
 * {@code Bearer} de quem fez o pedido (ADR 0033), sem guardar a resposta.
 *
 * <p>
 * WHY: o {@code 404} do {@code access} é a resposta "não participa"; a outra
 * falha vira erro interno, com a causa no log, para o status do {@code access}
 * não chegar a quem chamou o board como se fosse dele.
 */
@RequestScoped
public class AccessPeople implements People {

  private static final int NOT_FOUND = 404;

  private final AccessClient access;
  private final JsonWebToken token;

  AccessPeople(@RestClient AccessClient access, JsonWebToken token) {
    this.access = access;
    this.token = token;
  }

  @Override
  public Uni<WorkspaceMember> member(WorkspaceId workspace, PersonId person) {
    String caller = "Bearer " + token.getRawToken();
    return UnansweredQueries
        .askedAgain("access",
            () -> access.member(caller, workspace.value(), person.value()))
        .map(found -> new WorkspaceMember(workspace, person, found.name()))
        .onFailure(AccessPeople::isNotAMember).recoverWithNull().onFailure()
        .transform(failure -> new IllegalStateException(
            "o access não respondeu se a pessoa participa do workspace",
            failure));
  }

  private static boolean isNotAMember(Throwable failure) {
    return failure instanceof WebApplicationException rejected
        && rejected.getResponse().getStatus() == NOT_FOUND;
  }
}
