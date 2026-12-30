package dev.processplatform.process.core.domain.port.out;

import java.util.List;

import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.Partner;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.PartnerType;
import dev.processplatform.process.core.domain.model.PartnerUse;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * Os parceiros de cada workspace.
 *
 * <p>
 * NOTE: {@code find} emite {@code null} quando o parceiro não existe no
 * workspace. {@code add} recusa com {@code conflict} o nome que outro parceiro
 * do mesmo tipo já tem no workspace (sem diferenciar maiúsculas).
 * {@code replace} e {@code remove} gravam só se a revisão gravada ainda for a
 * de {@code read} (senão, {@code precondition_failed}); {@code replace} recusa
 * o nome tomado como {@code add}, e {@code remove} recusa o parceiro que alguma
 * versão publicada cita com {@code partner_in_use}, conferido na própria
 * gravação (ADR 0059).
 */
public interface Partners {

  /** Os parceiros do workspace, por tipo e nome. */
  Uni<List<Partner>> list(WorkspaceId workspace);

  /** Os parceiros de um tipo no workspace, por nome. */
  Uni<List<Partner>> list(WorkspaceId workspace, PartnerType type);

  Uni<Partner> find(WorkspaceId workspace, PartnerId id);

  /** As versões publicadas que citam o parceiro; vazia quando nenhuma cita. */
  Uni<List<PartnerUse>> uses(WorkspaceId workspace, PartnerId id);

  /** NOTE: as três escritas gravam o recibo da chave na mesma transação. */
  Uni<Void> add(Partner partner, CommandContext context);

  Uni<Void> replace(Partner read, Partner changed, CommandContext context);

  Uni<Void> remove(Partner read, CommandContext context);
}
