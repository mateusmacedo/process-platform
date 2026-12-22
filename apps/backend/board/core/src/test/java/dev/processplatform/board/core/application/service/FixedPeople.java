package dev.processplatform.board.core.application.service;

import java.util.HashMap;
import java.util.Map;

import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WorkspaceMember;
import dev.processplatform.board.core.domain.port.out.People;
import io.smallrye.mutiny.Uni;

/**
 * Quem participa de cada workspace, pelo que cada teste diz, com o nome; conta
 * as chamadas da porta, mesmo as que ninguém assinou, e pode falhar como o
 * {@code access} fora do ar.
 */
class FixedPeople implements People {

  private final Map<WorkspaceId, Map<PersonId, String>> members = new HashMap<>();
  private RuntimeException failure;
  private int queries;

  FixedPeople join(WorkspaceId workspace, PersonId person, String name) {
    members.computeIfAbsent(workspace, key -> new HashMap<>()).put(person,
        name);
    return this;
  }

  void leave(WorkspaceId workspace, PersonId person) {
    members.getOrDefault(workspace, new HashMap<>()).remove(person);
  }

  void failWith(RuntimeException next) {
    failure = next;
  }

  int queries() {
    return queries;
  }

  @Override
  public Uni<WorkspaceMember> member(WorkspaceId workspace, PersonId person) {
    queries++;
    return Uni.createFrom().item(() -> {
      if (failure != null) {
        throw failure;
      }
      String name = members.getOrDefault(workspace, Map.of()).get(person);
      if (name == null) {
        return null;
      }
      return new WorkspaceMember(workspace, person, name);
    });
  }
}
