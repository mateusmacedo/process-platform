package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.temporal.testing.WorkflowReplayer;

/**
 * O replay dos históricos gravados (ADR 0029): o código do workflow, a lib do
 * interpretador e a CEL de hoje refazem cada histórico sem acusar não
 * determinismo. Uma troca que mude o caminho de uma execução aberta falha
 * aqui antes da implantação.
 *
 * <p>
 * NOTE: os históricos saem do {@link SimulationEquivalenceTest} e, os de
 * marco, do cenário de marco do {@link InterpreterWorkflowTest}, rodados com
 * {@code RECORD_HISTORIES} apontando para {@code src/test/resources/histories}
 * (README do worker); eles só mudam junto de uma versão nova do worker. O
 * {@code milestone-blocking} foi gravado antes do {@code milestone-parking}
 * e prova a espera do marco dentro do passo; o {@code loops} prova os Laços e o
 * {@code for-each}, o "para cada" (ADR 0041). O {@code real-timers} sai do
 * cenário do temporizador da semântica 2 do {@link InterpreterWorkflowTest} e
 * prova o temporizador que vence sozinho (ADR 0043); o {@code person-steps},
 * gravado antes, prova o temporizador da semântica 1 como tarefa de pessoa. O
 * {@code signals} sai do cenário da espera por evento da semântica 2 do
 * {@link InterpreterWorkflowSignalsTest} e prova a espera que recebe o sinal
 * pelo update {@code signal} (ADR 0043). O {@code pause-gates} sai do cenário
 * principal do {@link InterpreterWorkflowPauseTest} e prova a pausa em duas
 * fases, com o portão (ADR 0043). O {@code incidents} sai do cenário principal
 * do {@link InterpreterWorkflowIncidentsTest} e prova a tarefa vencida que
 * para num incidente e reabre como ativação nova pela resolução
 * {@code retry} (ADR 0043). O {@code child-runs} sai do cenário principal do
 * {@link InterpreterWorkflowChildrenTest} e prova o subprocesso que chama
 * uma versão publicada como workflow filho, com a mãe aplicando a saída
 * mapeada da filha (ADR 0043). O {@code compensation} sai do cenário
 * principal do {@link InterpreterWorkflowCompensationTest} e prova o
 * cancelamento que desfaz as etapas concluídas em ordem inversa (ADR 0043).
 * O {@code activities} sai do cenário principal do
 * {@link InterpreterWorkflowActivitiesTest} e prova a atividade da semântica
 * 3 agendada na fila do worker Go, com a saída lida pela etapa seguinte
 * (ADR 0044). O {@code errors} sai do cenário
 * {@code theBoundaryCatchesTheFailureOfTheActivityAndKeepsItsData} do
 * {@link InterpreterWorkflowErrorsTest} e prova a falha da atividade capturada
 * pela borda de erro; o {@code escalations} sai do cenário
 * {@code theChildTellsTheMotherWhenItThrowsAndIsCancelledByTheBoundary} do
 * {@link InterpreterWorkflowEscalationsTest} e prova a escalação que a filha
 * entrega à mãe no lançamento; o {@code signal-broadcast} sai do cenário
 * {@code theInterruptingBoundaryCatchesTheBroadcastSignal} do
 * {@link InterpreterWorkflowSignalEventsTest} e prova o sinal difundido que a
 * borda captura (ADR 0057); o {@code messages} sai do cenário
 * {@code theRunReceivesSendsAndCancelsTheActivityByMessage} do
 * {@link InterpreterWorkflowMessagesTest} e prova a mensagem recebida, a
 * enviada e a atividade em curso que a borda cancela (ADR 0057); o
 * {@code correlation} sai do cenário
 * {@code theRetainedMessageOfTheSameKeyReachesTheWaitThatOpens} do
 * {@link InterpreterWorkflowCorrelationTest} e prova as chaves de correlação
 * projetadas e a mensagem guardada antes da espera (ADR 0057); o
 * {@code correlation-context} sai do cenário
 * {@code theKeyFollowsTheDataAndTheRetainedMessageReachesTheWaitOfItsValue} do
 * {@link InterpreterWorkflowContextCorrelationTest} e prova a chave calculada
 * pelos dados do processo, que muda com eles (ADR 0057). O
 * {@code decision-rejections} sai do cenário
 * {@code aDecisionOnItsWayWhenTheRunEndsIsRejectedAsClosed} do
 * {@link InterpreterWorkflowTest} e prova a recusa {@code run_closed} da
 * decisão que fica na fila quando outro passo encerra a execução; o
 * {@code decision-left-queued} é o mesmo cenário gravado antes da recusa e
 * prova a execução aberta que segue sem responder a essa decisão, porque o
 * marcador falta no histórico dela. O {@code ad-hoc-activity} sai do cenário
 * {@code theRunEndsOnlyAfterTheAdHocActivityIsAnswered} do
 * {@link InterpreterWorkflowAdHocTest} e prova a tarefa avulsa que segura o fim
 * da execução; o {@code projection-batches} sai do cenário
 * {@code openingAndCancellingAHundredItemsLeaveInBatchesWithALineEach} do
 * {@link InterpreterWorkflowBatchesTest} e prova a projeção de muitos itens em
 * lotes (ADR 0041); o {@code candidate-directory} sai do cenário
 * {@code oneQuestionGoesForTheCalculatedOnesAndTheUnionKeepsTheOrder} do
 * {@link InterpreterWorkflowDirectoryTest} e prova a tarefa oferecida a quem o
 * diretório do espaço diz (ADR 0058); o {@code script} e o
 * {@code script-incident} saem dos dois primeiros cenários do
 * {@link InterpreterWorkflowScriptsTest} e provam o script que conclui a etapa e
 * o que para num incidente (ADR 0019); o {@code task-repetition} é o cenário
 * {@code theConditionDismissesTheTasksThatNobodyAnswered} do
 * {@link InterpreterWorkflowRepetitionTest} e prova a etapa que se repete e
 * termina pela condição de conclusão (ADR 0041). Os quatro das bordas (semântica
 * 5) saem dos cenários que os citam: {@code boundaries}, {@code boundary-errors}
 * e {@code boundary-messages}, do {@link InterpreterWorkflowBoundariesTest}, e
 * {@code boundary-timers}, do {@link InterpreterWorkflowBoundaryTimersTest};
 * eles provam as bordas armadas na projeção, a atividade em curso que cada
 * gatilho cancela e o relógio que dispara sem interromper e interrompendo. O
 * {@code boundary-cycles} sai do cenário
 * {@code eachOccurrenceFiresAtItsInstantWithItsNumberUntilTheLastOne} do
 * {@link InterpreterWorkflowBoundaryCyclesTest} e prova a borda que se repete,
 * com o número de cada ocorrência. O {@code history-renewal} sai do cenário
 * {@code theSuggestionOfTheServerRenewsTheHistory} do
 * {@link InterpreterWorkflowRenewalTest}: é o segundo histórico de uma execução
 * que recomeçou, e prova o estado, as esperas e o relógio que vieram do
 * primeiro. Os quatro dos eventos do fluxo (semântica 6) saem dos cenários que
 * os citam: o {@code intermediate-messages}, do
 * {@link InterpreterWorkflowFlowEventsTest}, prova a mensagem recebida e a
 * enviada por eventos dentro de um laço; o {@code intermediate-timers}, do
 * {@link InterpreterWorkflowIntermediateTimersTest}, prova a duração, a
 * repetição e a data já passada numa etapa; o {@code terminate}, do
 * {@link InterpreterWorkflowTerminateTest}, prova o Fim de término que cancela
 * a atividade em curso e retira as etapas; e o {@code end-results}, do
 * {@link InterpreterWorkflowEndResultsTest}, prova a mensagem, o sinal, a
 * escalação e o erro que saem de um Fim. O {@code start-points} sai do cenário
 * {@code theMessageThatStartsTheRunIsToldFirstAndLeavesItsData} do
 * {@link InterpreterWorkflowStartsTest} e prova a execução que começa pelo
 * Início da mensagem; o {@code event-gateway}, do cenário
 * {@code theMessageThatComesFirstClosesTheOtherWaits} do
 * {@link InterpreterWorkflowEventGatewayTest}, prova a corrida entre a mensagem,
 * o sinal e o prazo; e o {@code call-inputs}, do cenário
 * {@code theChildReadsTheInputsAndTheMotherReadsTheOutput} do
 * {@link InterpreterWorkflowCallInputsTest}, é o da filha que lê o que a mãe
 * mandou. O {@code start-timer} não é do interpretador, e sim do
 * {@link StartTimer}: sai do cenário
 * {@code theNewVersionOfTheBindingGoesOnWithTheSameCount} do
 * {@link StartTimerTest} e prova o agendamento de um Início por tempo, com a
 * troca da versão do vínculo, o disparo e o fim.
 */
class RecordedHistoriesReplayTest {

  private static final List<String> HISTORIES = List.of("person-steps",
      "gateways", "exception-subprocess", "milestone-blocking",
      "milestone-parking", "loops", "for-each", "real-timers", "signals",
      "pause-gates", "incidents", "child-runs", "compensation",
      "activities", "decision-left-queued", "decision-rejections", "errors",
      "escalations", "signal-broadcast", "messages", "correlation",
      "correlation-context", "ad-hoc-activity", "projection-batches",
      "candidate-directory", "script", "script-incident",
      "task-repetition", "structured-payload",
      "boundaries", "boundary-timers",
      "boundary-errors", "boundary-messages", "boundary-cycles",
      "history-renewal", "intermediate-messages", "intermediate-timers",
      "terminate", "end-results", "start-points", "event-gateway",
      "call-inputs", "start-timer");

  /**
   * WHY: os históricos gravados com a forma de hoje da projeção. O
   * {@code person-steps}, o {@code gateways} e o
   * {@code exception-subprocess} são anteriores ao estado das etapas, ao
   * responsável, ao vencimento e aos valores iniciais, e o JSON deles já não
   * é o de hoje.
   */
  private static final List<String> CURRENT_SHAPE = List.of(
      "milestone-blocking", "milestone-parking", "loops", "for-each",
      "real-timers", "signals", "pause-gates", "incidents", "child-runs",
      "compensation", "activities", "decision-left-queued",
      "decision-rejections", "errors", "escalations", "signal-broadcast",
      "messages", "correlation", "correlation-context", "ad-hoc-activity",
      "projection-batches", "candidate-directory", "script",
      "script-incident", "task-repetition", "structured-payload",
      "boundaries",
      "boundary-timers", "boundary-errors", "boundary-messages",
      "boundary-cycles", "history-renewal", "intermediate-messages",
      "intermediate-timers", "terminate", "end-results", "start-points",
      "event-gateway", "call-inputs");
  private static final String PROJECT_ACTIVITY = "Project";
  private static final ObjectMapper JSON = new ObjectMapper();

  @Test
  void replaysEveryRecordedHistoryWithoutNonDeterminism() {
    for (String history : HISTORIES) {
      String resource = "histories/" + history + ".json";
      assertDoesNotThrow(() -> WorkflowReplayer
          .replayWorkflowExecutionFromResource(resource,
              InterpreterWorkflow.class, StartTimer.class),
          history);
    }
  }

  /**
   * A atividade tira o hash do pedido do JSON da projeção: um campo novo que
   * não sai do JSON quando falta mudaria o hash da projeção que a execução
   * aberta pede de novo, e a gravação falharia por
   * {@code idempotency_key_reused}.
   */
  @Test
  void theProjectionsOfTheRecordedHistoriesKeepTheirJson() throws IOException {
    for (String history : CURRENT_SHAPE) {
      List<JsonNode> recorded = projectionsIn(history);

      assertFalse(recorded.isEmpty(), history);
      for (JsonNode projection : recorded) {
        JsonNode rewritten = JSON
            .valueToTree(JSON.treeToValue(projection, Projection.class));
        assertEquals(projection, rewritten, history);
      }
    }
  }

  /** O pedido de cada projeção agendada no histórico, como foi gravado. */
  private static List<JsonNode> projectionsIn(String history)
      throws IOException {
    List<JsonNode> projections = new ArrayList<>();
    for (JsonNode event : read(history).path("events")) {
      JsonNode scheduled = event.path("activityTaskScheduledEventAttributes");
      boolean projects = PROJECT_ACTIVITY
          .equals(scheduled.path("activityType").path("name").asText());
      if (projects) {
        String data = scheduled.path("input").path("payloads").get(0)
            .path("data").asText();
        projections.add(JSON.readTree(Base64.getDecoder().decode(data)));
      }
    }
    return projections;
  }

  private static JsonNode read(String history) throws IOException {
    try (InputStream stream = RecordedHistoriesReplayTest.class
        .getResourceAsStream("/histories/" + history + ".json")) {
      return JSON.readTree(stream);
    }
  }
}
