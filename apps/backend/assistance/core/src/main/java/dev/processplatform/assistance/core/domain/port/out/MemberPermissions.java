package dev.processplatform.assistance.core.domain.port.out;

import dev.processplatform.assistance.core.domain.model.MemberAccess;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * A permissão atual de uma pessoa, consultada com a credencial do serviço.
 *
 * <p>
 * INVARIANT: o adaptador responde {@code Unavailable} no prazo dele, em vez de
 * falhar.
 */
public interface MemberPermissions {

  Uni<MemberAccess> of(WorkspaceId workspace, PersonId person);
}
