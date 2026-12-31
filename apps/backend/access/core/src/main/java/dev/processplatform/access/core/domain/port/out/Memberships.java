package dev.processplatform.access.core.domain.port.out;

import java.util.List;
import java.util.Set;

import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.idempotency.NewReceipt;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: {@code find} emite {@code null} quando a pessoa não participa do
 * workspace. {@code save} emite o vínculo com a versão nova; {@code save} e
 * {@code remove} falham com o erro de domínio {@code conflict} quando a versão
 * lida já não é a gravada. {@code remove} apaga o vínculo e grava, na mesma
 * gravação, os agrupamentos que a pessoa deixou, já sem ela; nunca um sem o
 * outro, e a versão velha de qualquer um deles é o mesmo {@code conflict}.
 */
public interface Memberships {

  Uni<Membership> find(WorkspaceId workspace, PersonId person);

  Uni<List<Membership>> in(WorkspaceId workspace);

  Uni<List<Membership>> of(PersonId person);

  Uni<Membership> save(Membership membership);

  /**
   * NOTE: as formas com {@link NewReceipt} gravam o recibo na mesma gravação
   * da mudança, ou nenhum dos dois: recibo já gravado ou transação disputada
   * falham com {@link ReceiptContended}.
   */
  Uni<Membership> save(Membership membership, NewReceipt receipt);

  /**
   * NOTE: o {@code save} que também marca, na mesma gravação, cada papel de
   * {@code granted} como atribuído, para a exclusão dele em curso ser recusada.
   * Papel que deixou de existir falha com {@code conflict}.
   */
  Uni<Membership> saveGranting(Membership membership, Set<RoleId> granted,
      NewReceipt receipt);

  Uni<Void> remove(Membership membership, List<DirectoryGroup> left,
      NewReceipt receipt);
}
