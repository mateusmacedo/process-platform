package dev.processplatform.integration.adapters.out.rest;

import java.util.EnumSet;
import java.util.Set;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.rest.client.inject.RestClient;

import dev.processplatform.integration.core.domain.model.IntegrationPermission;
import dev.processplatform.integration.core.domain.model.PersonId;
import dev.processplatform.integration.core.domain.model.WorkspaceGrants;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.Grants;
import dev.processplatform.rest.errors.UnansweredQueries;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.RequestScoped;

/**
 * Consulta o {@code access} com o {@code Bearer} da pessoa que fez o pedido
 * (ADR 0033). Uma instância por requisição: a resposta vale só para ela, e uma
 * permissão retirada vale no pedido seguinte.
 *
 * <p>
 * WHY: a falha da consulta vira erro interno, com a causa no log. Sem isso, o
 * status que o {@code access} respondeu (um 401, por exemplo) chegaria a quem
 * chamou como se fosse deste serviço.
 */
@RequestScoped
public class AccessGrants implements Grants {

  private final AccessClient access;
  private final JsonWebToken token;
  private Uni<AccessClient.Me> me;

  AccessGrants(@RestClient AccessClient access, JsonWebToken token) {
    this.access = access;
    this.token = token;
  }

  @Override
  public Uni<WorkspaceGrants> in(WorkspaceId workspace) {
    return me().map(found -> grantsIn(found, workspace));
  }

  private Uni<AccessClient.Me> me() {
    if (me == null) {
      String caller = "Bearer " + token.getRawToken();
      me = UnansweredQueries.askedAgain("access", () -> access.me(caller))
          .onFailure().transform(failure -> new IllegalStateException(
              "o access não respondeu com as permissões da pessoa", failure))
          .memoize().indefinitely();
    }
    return me;
  }

  private static WorkspaceGrants grantsIn(AccessClient.Me me,
      WorkspaceId workspace) {
    Set<IntegrationPermission> permissions = EnumSet
        .noneOf(IntegrationPermission.class);
    for (AccessClient.JoinedWorkspace joined : me.workspaces()) {
      if (joined.id().equals(workspace.value())) {
        for (String code : joined.permissions()) {
          IntegrationPermission.of(code).ifPresent(permissions::add);
        }
      }
    }
    return new WorkspaceGrants(workspace, new PersonId(me.id()), permissions);
  }
}
