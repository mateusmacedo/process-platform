package dev.processplatform.board.core.domain.port.out;

import java.time.Instant;
import java.util.List;

import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.ScheduledAutomation;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * As automações de um quadro. A escrita leva o contexto do comando, para
 * que a gravação e o recibo da chave de idempotência saiam na mesma transação
 * (como nos tipos de cartão).
 */
public interface Automations {

  Uni<List<Automation>> of(WorkspaceId workspace, BoardId board);

  Uni<Automation> find(WorkspaceId workspace, BoardId board,
      AutomationId id);

  Uni<Automation> create(WorkspaceId workspace, Change<Automation> creation,
      CommandContext context);

  Uni<Automation> save(WorkspaceId workspace, Change<Automation> change,
      CommandContext context);

  Uni<Void> delete(WorkspaceId workspace, Change<Automation> removal,
      CommandContext context);

  /**
   * As agendas ligadas cujo próximo disparo já passou, em ordem de disparo e
   * até {@code limit}. Quem chama confere a ordem e o limite na varredura.
   */
  Uni<List<ScheduledAutomation>> dueSchedules(Instant now, int limit);

  /**
   * Avança o próximo disparo só se ele ainda for o que a varredura leu. Devolve
   * {@code false} quando outra tentativa avançou antes, e não grava nada.
   */
  Uni<Boolean> advanceSchedule(ScheduledAutomation due, Instant nextFireAt);

  /**
   * Grava o desligamento feito pelo encerramento do workspace, a única gravação
   * que vale depois da marca de excluído: {@link #create} e {@link #save} são
   * recusados com ela.
   */
  Uni<Automation> saveForShutdown(WorkspaceId workspace,
      Change<Automation> change, CommandContext context);
}
