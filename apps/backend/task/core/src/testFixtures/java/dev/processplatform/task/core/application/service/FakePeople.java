package dev.processplatform.task.core.application.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.task.core.domain.model.GroupRef;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.RoleId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.model.WorkspaceMember;
import dev.processplatform.task.core.domain.port.out.People;
import io.smallrye.mutiny.Uni;

/**
 * Os membros de cada workspace, com os papéis e os agrupamentos deles, como o
 * {@code access} diria na hora; os dois podem mudar entre dois pedidos. Conta
 * as leituras, para os testes saberem quando o {@code access} foi consultado.
 */
public class FakePeople implements People {

  private final Map<WorkspaceId, Map<PersonId, WorkspaceMember>> members = new HashMap<>();
  private int reads;

  /**
   * A pessoa passa a participar do workspace só com esses papéis, sem
   * agrupamento.
   */
  public FakePeople join(WorkspaceId workspace, PersonId person,
      RoleId... roles) {
    return put(new WorkspaceMember(workspace, person,
        Set.copyOf(List.of(roles)), Set.of()));
  }

  /**
   * A pessoa passa a participar do workspace só com esses agrupamentos, sem
   * papel.
   */
  public FakePeople joinGroups(WorkspaceId workspace, PersonId person,
      GroupRef... groups) {
    return put(new WorkspaceMember(workspace, person, Set.of(),
        Set.copyOf(List.of(groups))));
  }

  private FakePeople put(WorkspaceMember member) {
    members.computeIfAbsent(member.workspace(), key -> new HashMap<>())
        .put(member.person(), member);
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
      return members.getOrDefault(workspace, Map.of()).get(person);
    });
  }
}
