package dev.processplatform.access.core.domain.port.out;

import java.util.List;

import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: {@code save} emite o papel com a versão nova e falha com o erro de
 * domínio {@code conflict} quando a versão lida já não é a gravada.
 * {@code delete} apaga o papel de fato, com a mesma recusa por versão.
 */
public interface Roles {

  Uni<List<Role>> in(WorkspaceId workspace);

  Uni<Role> save(WorkspaceId workspace, Role role);

  Uni<Void> delete(WorkspaceId workspace, Role role);
}
