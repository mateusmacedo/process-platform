package dev.playground.access.core.access.domain.port.out;

import dev.playground.access.core.access.domain.model.Role;
import dev.playground.access.core.access.domain.model.Workspace;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import java.util.List;

/**
 * NOTE: {@code find} emite {@code null} quando o workspace não existe.
 * {@code create} grava o workspace e o papel de administrador de uma vez, para
 * nunca existir um workspace que ninguém consegue administrar.
 */
public interface Workspaces {

  Uni<Void> create(Workspace workspace, Role administrator);

  Uni<Workspace> find(WorkspaceId id);

  Uni<List<Workspace>> all();
}
