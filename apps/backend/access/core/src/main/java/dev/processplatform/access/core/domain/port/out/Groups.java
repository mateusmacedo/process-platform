package dev.processplatform.access.core.domain.port.out;

import java.util.List;

import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.GroupId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.idempotency.NewReceipt;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: {@code find} emite {@code null} quando o workspace não tem o
 * agrupamento. {@code add} e {@code replace} emitem o agrupamento com a versão
 * nova e falham com o erro de domínio {@code group_name_taken} quando outro do
 * mesmo tipo já tem o nome, sem diferenciar maiúsculas; o nome é reservado na
 * mesma gravação, então dois pedidos simultâneos não passam juntos.
 * {@code replace}, com o agrupamento lido e o alterado, e {@code delete} falham
 * com {@code conflict} quando a versão lida já não é a gravada. {@code delete}
 * apaga o agrupamento de fato e solta o nome.
 */
public interface Groups {

  Uni<List<DirectoryGroup>> in(WorkspaceId workspace);

  Uni<DirectoryGroup> find(WorkspaceId workspace, GroupId id);

  /**
   * NOTE: toda gravação leva o {@link NewReceipt} na mesma gravação da
   * mudança, ou nenhum dos dois: recibo já gravado ou transação disputada
   * falham com {@link ReceiptContended}.
   */
  Uni<DirectoryGroup> add(WorkspaceId workspace, DirectoryGroup group,
      NewReceipt receipt);

  Uni<DirectoryGroup> replace(WorkspaceId workspace,
      DirectoryGroup read, DirectoryGroup changed, NewReceipt receipt);

  Uni<Void> delete(WorkspaceId workspace, DirectoryGroup group,
      NewReceipt receipt);
}
