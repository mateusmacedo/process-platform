package dev.processplatform.board.consumer;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import dev.processplatform.board.core.application.service.AdmitWaitingOccurrences;
import io.smallrye.mutiny.Uni;

/**
 * Um {@link AdmitWaitingOccurrences} sem ocorrência nenhuma na fila, para os
 * testes que não exercitam o Início por evento.
 */
public final class WaitingOccurrencesStub {

  private WaitingOccurrencesStub() {
  }

  public static AdmitWaitingOccurrences none() {
    AdmitWaitingOccurrences admit = mock(AdmitWaitingOccurrences.class);
    when(admit.execute(any())).thenReturn(
        Uni.createFrom().item(List.of()));
    return admit;
  }
}
