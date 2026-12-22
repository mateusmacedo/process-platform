package dev.processplatform.access.core.domain.port.out;

import java.util.List;

import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: {@code find} emite {@code null} quando a pessoa não participa do
 * workspace. {@code save} emite o vínculo com a versão nova; {@code save} e
 * {@code remove} falham com o erro de domínio {@code conflict} quando a versão
 * lida já não é a gravada.
 */
public interface Memberships {

  Uni<Membership> find(WorkspaceId workspace, PersonId person);

  Uni<List<Membership>> in(WorkspaceId workspace);

  Uni<List<Membership>> of(PersonId person);

  Uni<Membership> save(Membership membership);

  Uni<Void> remove(Membership membership);
}
