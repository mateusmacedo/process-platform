package dev.playground.access.core.access.domain.port.out;

import dev.playground.access.core.access.domain.model.Membership;
import dev.playground.access.core.access.domain.model.PersonId;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import java.util.List;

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
