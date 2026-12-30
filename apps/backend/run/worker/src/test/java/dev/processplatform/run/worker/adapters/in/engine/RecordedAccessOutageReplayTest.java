package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import org.junit.jupiter.api.Test;

import io.temporal.testing.WorkflowReplayer;

/**
 * O histórico de uma execução que desistiu do diretório e abriu a tarefa sem
 * candidatos, gravado antes de o worker passar a esperar pelo {@code access}.
 *
 * <p>
 * NOTE: sai do cenário
 * {@code theDirectoryOutOfReachOpensTheTaskAfterFiveAttempts} do
 * {@link InterpreterWorkflowDirectoryTest}, com {@code RECORD_HISTORIES}
 * (README do worker); só muda junto de uma versão nova do worker.
 */
class RecordedAccessOutageReplayTest {

  @Test
  void theRunThatGaveUpOnTheDirectoryStillReplays() {
    assertDoesNotThrow(
        () -> WorkflowReplayer.replayWorkflowExecutionFromResource(
            "histories/candidate-directory-unreachable.json",
            InterpreterWorkflow.class, StartTimer.class));
  }

  // NOTE: o histórico acima com a mensagem e o tipo da falha trocados à mão,
  // como o grava o workflow antigo quando a atividade já é a nova.
  @Test
  void theRunThatGaveUpOnAnUnavailableAccessDoesNotStartWaitingOnReplay() {
    assertDoesNotThrow(
        () -> WorkflowReplayer.replayWorkflowExecutionFromResource(
            "histories/candidate-directory-unavailable-before-wait.json",
            InterpreterWorkflow.class, StartTimer.class));
  }
}
