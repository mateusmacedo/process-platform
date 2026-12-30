package dev.processplatform.assistance.adapters.out.rest;

import java.util.EnumSet;
import java.util.Set;

import jakarta.enterprise.context.RequestScoped;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.rest.client.inject.RestClient;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.WorkspaceGrants;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.Grants;
import dev.processplatform.rest.errors.AccessFailures;
import dev.processplatform.rest.errors.UnansweredQueries;
import io.smallrye.mutiny.Uni;

/**
 * As permissões de quem fez o pedido, lidas uma vez por requisição. O espaço em
 * que a pessoa não está responde como se não existisse.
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
          .onFailure().transform(AccessFailures::translated)
          .memoize().indefinitely();
    }
    return me;
  }

  private static WorkspaceGrants grantsIn(AccessClient.Me me,
      WorkspaceId workspace) {
    for (AccessClient.JoinedWorkspace joined : me.workspaces()) {
      if (joined.id().equals(workspace.value())) {
        return new WorkspaceGrants(workspace, new PersonId(me.id()),
            permissionsOf(joined));
      }
    }
    throw AssistanceError.notFound();
  }

  private static Set<AssistancePermission> permissionsOf(
      AccessClient.JoinedWorkspace joined) {
    Set<AssistancePermission> permissions = EnumSet
        .noneOf(AssistancePermission.class);
    for (String code : joined.permissions()) {
      AssistancePermission.of(code).ifPresent(permissions::add);
    }
    return permissions;
  }
}
