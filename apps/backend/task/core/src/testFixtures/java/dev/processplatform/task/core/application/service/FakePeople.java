package dev.processplatform.task.core.application.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.RoleId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.model.WorkspaceMember;
import dev.processplatform.task.core.domain.port.out.People;
import io.smallrye.mutiny.Uni;

/**
 * Os membros de cada workspace e os papéis deles, como o {@code access} diria
 * na hora; os papéis podem mudar entre dois pedidos. Conta as leituras, para
 * os testes saberem quando o {@code access} foi consultado.
 */
public class FakePeople implements People {

  private final Map<WorkspaceId, Map<PersonId, Set<RoleId>>> members = new HashMap<>();
  private int reads;

  /** A pessoa passa a participar do workspace só com esses papéis. */
  public FakePeople join(WorkspaceId workspace, PersonId person,
      RoleId... roles) {
    members.computeIfAbsent(workspace, key -> new HashMap<>()).put(person,
        Set.copyOf(List.of(roles)));
    return this;
  }

  public FakePeople leave(WorkspaceId workspace, PersonId person) {
    members.getOrDefault(workspace, Map.of()).remove(person);
    return this;
  }

  public int reads() {
    return reads;
  }

  @Override
  public Uni<WorkspaceMember> member(WorkspaceId workspace, PersonId person) {
    return Uni.createFrom().item(() -> {
      reads++;
      Set<RoleId> roles = members.getOrDefault(workspace, Map.of())
          .get(person);
      if (roles == null) {
        return null;
      }
      return new WorkspaceMember(workspace, person, roles);
    });
  }
}
