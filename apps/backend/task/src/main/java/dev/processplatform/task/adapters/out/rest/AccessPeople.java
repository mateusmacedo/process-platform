package dev.processplatform.task.adapters.out.rest;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.rest.client.inject.RestClient;

import dev.processplatform.rest.errors.UnansweredQueries;
import dev.processplatform.task.core.domain.model.GroupId;
import dev.processplatform.task.core.domain.model.GroupKind;
import dev.processplatform.task.core.domain.model.GroupRef;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.RoleId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.model.WorkspaceMember;
import dev.processplatform.task.core.domain.port.out.People;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.RequestScoped;
import jakarta.ws.rs.WebApplicationException;

/**
 * Consulta o {@code access} se a pessoa participa do workspace e com quais
 * papéis e agrupamentos, com o {@code Bearer} de quem fez o pedido (ADR 0033).
 * Uma instância por requisição: a resposta vale só para ela, e o papel ou o
 * agrupamento ganho ou perdido vale no pedido seguinte.
 *
 * <p>
 * WHY: o {@code 404} do {@code access} é a resposta "não participa"; a outra
 * falha vira erro interno, com a causa no log, para o status do {@code access}
 * não chegar a quem chamou o task como se fosse dele. A mesma pessoa é lida uma
 * vez por requisição, porque a gravação que perde a disputa relê a tarefa e
 * confere de novo quem responde por ela.
 */
@RequestScoped
public class AccessPeople implements People {

  private static final int NOT_FOUND = 404;

  private final AccessClient access;
  private final JsonWebToken token;
  private final Map<Asked, Uni<WorkspaceMember>> asked = new HashMap<>();

  private record Asked(WorkspaceId workspace, PersonId person) {
  }

  AccessPeople(@RestClient AccessClient access, JsonWebToken token) {
    this.access = access;
    this.token = token;
  }

  @Override
  public Uni<WorkspaceMember> member(WorkspaceId workspace, PersonId person) {
    return asked.computeIfAbsent(new Asked(workspace, person),
        key -> lookup(workspace, person).memoize().indefinitely());
  }

  private Uni<WorkspaceMember> lookup(WorkspaceId workspace,
      PersonId person) {
    String caller = "Bearer " + token.getRawToken();
    return UnansweredQueries
        .askedAgain("access",
            () -> access.member(caller, workspace.value(), person.value()))
        .map(found -> new WorkspaceMember(workspace, person,
            rolesOf(found.roles()), groupsOf(found.groups())))
        .onFailure(AccessPeople::isNotAMember).recoverWithNull().onFailure()
        .transform(failure -> new IllegalStateException(
            "o access não respondeu se a pessoa participa do workspace",
            failure));
  }

  private static Set<RoleId> rolesOf(List<String> roles) {
    Set<RoleId> read = new HashSet<>();
    if (roles == null) {
      return read;
    }
    for (String role : roles) {
      read.add(new RoleId(role));
    }
    return read;
  }

  /**
   * WHY: o tipo que o task não conhece fica de fora porque nenhuma tarefa pode
   * citá-lo; recusar a resposta por ele pararia a caixa inteira da pessoa.
   */
  private static Set<GroupRef> groupsOf(
      List<AccessClient.MemberGroup> groups) {
    Set<GroupRef> read = new HashSet<>();
    if (groups == null) {
      return read;
    }
    for (AccessClient.MemberGroup group : groups) {
      GroupKind.of(group.kind()).ifPresent(
          kind -> read.add(new GroupRef(kind, new GroupId(group.id()))));
    }
    return read;
  }

  private static boolean isNotAMember(Throwable failure) {
    return failure instanceof WebApplicationException rejected
        && rejected.getResponse().getStatus() == NOT_FOUND;
  }
}
