package dev.processplatform.assistance.core.application.service;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;

import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.MemberAccess;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.MemberPermissions;
import io.smallrye.mutiny.Uni;

/** O que o {@code access} diz da Ana; o teste muda no meio do caminho. */
final class FakePermissions implements MemberPermissions {

  private final Deque<MemberAccess> first = new ArrayDeque<>();
  private MemberAccess answer = granted(AssistancePermission.READ_PROCESSES,
      AssistancePermission.CREATE_PROCESSES,
      AssistancePermission.UPDATE_PROCESSES);
  private int asked;

  static MemberAccess granted(AssistancePermission... permissions) {
    return new MemberAccess.Granted(Set.of(permissions));
  }

  void answer(MemberAccess next) {
    answer = next;
  }

  void once(MemberAccess next) {
    first.add(next);
  }

  int asked() {
    return asked;
  }

  @Override
  public Uni<MemberAccess> of(WorkspaceId workspace, PersonId person) {
    return Uni.createFrom().item(() -> {
      asked++;
      return first.isEmpty() ? answer : first.poll();
    });
  }
}
