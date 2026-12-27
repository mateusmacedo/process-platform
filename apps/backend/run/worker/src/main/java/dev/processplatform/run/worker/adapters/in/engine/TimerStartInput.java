package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.process.graph.domain.model.StartSchedule;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.StartBinding;
import dev.processplatform.run.core.domain.model.StartClock;
import dev.processplatform.run.core.domain.model.StartOccurrence;
import dev.processplatform.run.core.domain.model.StartSubscription;

/**
 * O Início por tempo armado: o vínculo que o inscreveu, o agendamento dele,
 * quantas ocorrências já houve ({@code occurrences}) e até qual delas o atraso
 * já foi avisado ({@code told}).
 *
 * <p>
 * NOTE: é a entrada do workflow, a do histórico seguinte e a de cada disparo. A
 * execução ainda não existe, e por isso {@link #runId()} falta.
 */
public record TimerStartInput(String workspaceId, String boardId,
    String bindingKey, int bindingVersion, String processId,
    int processVersion, String nodeId, String timeDate, String timeCycle,
    String timeZone, String since, int occurrences, int told,
    String correlationId) implements CorrelatedInput {

  /** O Início do vínculo, com as ocorrências que ele já teve. */
  public static TimerStartInput of(StartBinding binding,
      StartSubscription timer, int occurrences, String correlationId) {
    StartClock clock = timer.clock().orElseThrow();
    return new TimerStartInput(binding.workspace().value(),
        binding.board().value(), binding.binding().key(),
        binding.binding().version(), binding.process().processId(),
        binding.process().version(), timer.node(), clock.schedule().timeDate(),
        clock.schedule().timeCycle(), clock.schedule().timeZone(),
        clock.since().toString(), occurrences, 0, correlationId);
  }

  @Override
  public String runId() {
    return null;
  }

  @Override
  public Map<String, String> logFields() {
    Map<String, String> fields = new HashMap<>(
        CorrelatedInput.super.logFields());
    fields.put(LogContext.BOARD_ID, boardId);
    fields.put(LogContext.PROCESS_ID, processId);
    return fields;
  }

  StartClock clock() {
    return new StartClock(new StartSchedule(timeDate, timeCycle, timeZone),
        Instant.parse(since));
  }

  /** O instante da ocorrência seguinte, ou vazio depois da última. */
  Optional<Instant> next() {
    return clock().next(occurrences);
  }

  /** O id da ocorrência do instante, o mesmo que ela terá ao ser gravada. */
  String occurrenceIdAt(Instant at) {
    return StartOccurrence.idOf(new BoardId(boardId), bindingKey, nodeId,
        at.toString());
  }

  /**
   * De onde se conta o atraso do disparo. WHY: a data que já tinha passado na
   * ativação não é um atraso do worker; o dela começa na ativação.
   */
  Instant lateFrom(Instant at) {
    Instant activated = Instant.parse(since);
    return at.isBefore(activated) ? activated : at;
  }

  /**
   * A entrada do disparo do instante. NOTE: nenhum pedido causa a ocorrência do
   * tempo, e a operação das linhas dela é ela mesma.
   */
  TimerStartInput firingAt(Instant at) {
    return with(occurrences, told, occurrenceIdAt(at));
  }

  /** O Início depois de mais uma ocorrência. */
  TimerStartInput fired() {
    return with(occurrences + 1, told, correlationId);
  }

  /** O Início com o atraso avisado até a ocorrência dada. */
  TimerStartInput toldUntil(int occurrence) {
    return with(occurrences, occurrence, correlationId);
  }

  /**
   * A versão nova do vínculo no lugar desta: com o mesmo agendamento, ela segue
   * a contagem; com outro, começa a dela.
   */
  TimerStartInput replacedBy(TimerStartInput newer) {
    return newer.clock().equals(clock())
        ? newer.with(Math.max(occurrences, newer.occurrences), told,
            newer.correlationId)
        : newer;
  }

  private TimerStartInput with(int occurred, int announced, String operation) {
    return new TimerStartInput(workspaceId, boardId, bindingKey,
        bindingVersion, processId, processVersion, nodeId, timeDate, timeCycle,
        timeZone, since, occurred, announced, operation);
  }
}
