package dev.processplatform.access.core.domain.port.out;

import java.util.List;

import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceDeleted;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.idempotency.NewReceipt;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: {@code find} emite {@code null} quando o workspace não existe.
 * {@code create} grava o workspace e o papel de administrador de uma vez, para
 * nunca existir um workspace que ninguém consegue administrar. {@code all} e
 * {@code list} emitem os workspaces por nome, sem diferenciar maiúsculas, com
 * desempate pelo id; {@code list} devolve até {@code limit} por página, o
 * cursor da página seguinte é {@code null} na última, e um cursor que ela não
 * emitiu é entrada inválida. {@code save} regrava o workspace que já existe e
 * emite o workspace com a versão nova; falha com o erro de domínio
 * {@code conflict} quando a versão lida já não é a gravada. {@code delete} é
 * a exclusão lógica: grava o workspace marcado com {@code deleted} e o fato
 * da exclusão numa gravação só, com a mesma conferência de versão do
 * {@code save}, e nunca um sem o outro. Depois dela, {@code find} emite
 * {@code null} e {@code all} e {@code list} não o trazem. Essa regra vale no
 * repositório, num ponto só, para todas as leituras.
 */
public interface Workspaces {

  Uni<Workspace> find(WorkspaceId id);

  Uni<List<Workspace>> all();

  Uni<Results> list(Listing listing);

  /**
   * NOTE: toda gravação leva o {@link NewReceipt} na mesma gravação da
   * mudança, ou nenhum dos dois: recibo já gravado ou transação disputada
   * falham com {@link ReceiptContended}.
   */
  Uni<Void> create(Workspace workspace, Role administrator,
      NewReceipt receipt);

  Uni<Workspace> save(Workspace workspace, NewReceipt receipt);

  Uni<Workspace> delete(Workspace deleted, WorkspaceDeleted fact,
      NewReceipt receipt);

  /** NOTE: {@code cursor} é {@code null} na primeira página. */
  record Listing(String cursor, int limit) {
  }

  record Results(List<Workspace> workspaces, String nextCursor) {

    public Results {
      workspaces = List.copyOf(workspaces);
    }
  }
}
