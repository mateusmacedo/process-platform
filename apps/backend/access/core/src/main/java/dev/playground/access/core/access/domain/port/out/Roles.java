package dev.playground.access.core.access.domain.port.out;

import dev.playground.access.core.access.domain.model.Role;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import java.util.List;

/**
 * NOTE: {@code save} emite o papel com a versão nova e falha com o erro de
 * domínio {@code conflict} quando a versão lida já não é a gravada.
 */
public interface Roles {

  Uni<List<Role>> in(WorkspaceId workspace);

  Uni<Role> save(WorkspaceId workspace, Role role);
}
