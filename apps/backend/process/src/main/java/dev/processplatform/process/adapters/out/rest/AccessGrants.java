package dev.processplatform.process.adapters.out.rest;

import java.util.EnumSet;
import java.util.Set;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.rest.client.inject.RestClient;

import dev.processplatform.process.adapters.in.rest.TokenClients;
import dev.processplatform.process.core.domain.model.PersonId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.WorkspaceGrants;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Grants;
import dev.processplatform.rest.errors.UnansweredQueries;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.RequestScoped;

/**
 * Consulta o {@code access} com o {@code Bearer} da pessoa que fez o pedido
 * (ADR 0033). Uma instância por requisição: a resposta vale só para ela, e a
 * permissão retirada vale no pedido seguinte.
 *
 * <p>
 * WHY: a falha da consulta vira erro interno, com a causa no log. Sem isso, o
 * status que o {@code access} respondeu (um 401, por exemplo) chegaria a quem
 * chamou o process como se fosse dele.
 *
 * <p>
 * NOTE: o client de máquina do {@code run} não é pessoa nem membro de
 * workspace: ele não vai ao {@code access}, e a permissão dele é o escopo que
 * o token traz, só de leitura (ADR 0033). O id dele, no lugar da pessoa, não
 * chega a nenhuma gravação, porque as rotas de escrita o recusam
 * ({@code MachineCallers}).
 */
@RequestScoped
public class AccessGrants implements Grants {

  private final AccessClient access;
  private final JsonWebToken token;
  private final TokenClients clients;
  private Uni<AccessClient.Me> me;

  AccessGrants(@RestClient AccessClient access, JsonWebToken token,
      TokenClients clients) {
    this.access = access;
    this.token = token;
    this.clients = clients;
  }

  @Override
  public Uni<WorkspaceGrants> in(WorkspaceId workspace) {
    if (clients.isMachine(token)) {
      return Uni.createFrom().item(machineGrants(workspace));
    }
    return me().map(found -> grantsIn(found, workspace));
  }

  private WorkspaceGrants machineGrants(WorkspaceId workspace) {
    Set<ProcessPermission> permissions = clients.readsVersions(token)
        ? EnumSet.of(ProcessPermission.READ)
        : EnumSet.noneOf(ProcessPermission.class);
    return new WorkspaceGrants(workspace, new PersonId(token.getName()),
        permissions);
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
    Set<ProcessPermission> permissions = EnumSet
        .noneOf(ProcessPermission.class);
    for (AccessClient.JoinedWorkspace joined : me.workspaces()) {
      if (joined.id().equals(workspace.value())) {
        for (String code : joined.permissions()) {
          ProcessPermission.of(code).ifPresent(permissions::add);
        }
      }
    }
    return new WorkspaceGrants(workspace, new PersonId(me.id()), permissions);
  }
}
