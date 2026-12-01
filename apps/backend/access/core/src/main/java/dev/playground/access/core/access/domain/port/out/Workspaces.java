package dev.playground.access.core.access.domain.port.out;

import dev.playground.access.core.access.domain.model.Role;
import dev.playground.access.core.access.domain.model.Workspace;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import java.util.List;

/**
 * NOTE: {@code find} emite {@code null} quando o workspace não existe.
 * {@code create} grava o workspace e o papel de administrador de uma vez, para
 * nunca existir um workspace que ninguém consegue administrar. {@code all} e
 * {@code list} emitem os workspaces por nome, sem diferenciar maiúsculas, com
 * desempate pelo id; {@code list} devolve até {@code limit} por página, o
 * cursor da página seguinte é {@code null} na última, e um cursor que ela não
 * emitiu é entrada inválida.
 */
public interface Workspaces {

  Uni<Void> create(Workspace workspace, Role administrator);

  Uni<Workspace> find(WorkspaceId id);

  Uni<List<Workspace>> all();

  Uni<Results> list(Listing listing);

  /** NOTE: {@code cursor} é {@code null} na primeira página. */
  record Listing(String cursor, int limit) {
  }

  record Results(List<Workspace> workspaces, String nextCursor) {

    public Results {
      workspaces = List.copyOf(workspaces);
    }
  }
}
