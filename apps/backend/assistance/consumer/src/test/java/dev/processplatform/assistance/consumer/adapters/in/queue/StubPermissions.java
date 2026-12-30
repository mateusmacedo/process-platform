package dev.processplatform.assistance.consumer.adapters.in.queue;

import java.util.EnumSet;

import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.MemberAccess;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.MemberPermissions;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/** O que o access responde sobre a pessoa do pedido, a cada pergunta. */
@Mock
@ApplicationScoped
public class StubPermissions implements MemberPermissions {

  private MemberAccess answer = everything();

  public void clear() {
    answer = everything();
  }

  public void answer(MemberAccess next) {
    answer = next;
  }

  @Override
  public Uni<MemberAccess> of(WorkspaceId workspace, PersonId person) {
    return Uni.createFrom().item(() -> answer);
  }

  private static MemberAccess everything() {
    return new MemberAccess.Granted(
        EnumSet.allOf(AssistancePermission.class));
  }
}
