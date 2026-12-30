package dev.processplatform.board.consumer;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import dev.processplatform.board.core.application.service.RunAutomations;
import io.smallrye.mutiny.Uni;

/**
 * Um {@link RunAutomations} sem automação nenhuma: para os testes que não
 * exercitam as regras do quadro, o resultado é o mesmo de um quadro sem
 * automações.
 */
public final class AutomationRunsStub {

  private AutomationRunsStub() {
  }

  public static RunAutomations none() {
    RunAutomations runs = mock(RunAutomations.class);
    when(runs.execute(any(), any())).thenReturn(
        Uni.createFrom().item(List.of()));
    when(runs.delegatedCard(any(), any())).thenReturn(
        Uni.createFrom().item(Optional.empty()));
    return runs;
  }
}
