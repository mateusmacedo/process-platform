package dev.processplatform.run.core.domain.port.out;

import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.StartBinding;
import dev.processplatform.run.core.domain.model.StartSubscription;
import dev.processplatform.run.core.domain.model.TimerEnd;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * Os agendamentos dos Inícios por tempo no motor, um por Início do vínculo.
 */
public interface StartTimers {

  /**
   * Arma o Início, com {@code occurrences} já ocorridas, ou troca o agendamento
   * que ele tinha. Repetir a mesma versão do vínculo não muda nada, e o mesmo
   * agendamento segue a contagem.
   */
  Uni<Void> arm(StartBinding binding, StartSubscription timer,
      int occurrences, String correlationId);

  /**
   * Encerra o agendamento armado até a versão dada do vínculo; o de uma versão
   * mais nova segue, e o que já acabou é sucesso sem efeito.
   */
  Uni<Void> close(WorkspaceId workspace, BoardId board, BindingRef binding,
      String node, TimerEnd reason);
}
