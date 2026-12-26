package dev.processplatform.process.graph.domain.model;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * O estado de uma execução entre dois acontecimentos, imutável: as fichas
 * paradas, as saídas já percorridas, o que cada etapa produziu, o desfecho,
 * o último marco do quadro alcançado e as passagens contadas em cada Laço.
 *
 * <p>
 * NOTE: {@code takenExits} guarda as chaves {@code <endereço>:<saída>} sem
 * repetição, na ordem em que foram percorridas pela primeira vez;
 * {@code data} guarda os dados pelo endereço da etapa. {@code outcome} só
 * existe na execução concluída, e {@code milestone} pode faltar.
 * {@code passes} guarda, pelo endereço do Laço ou da Convergência que fecha um
 * ciclo sem Laço, as passagens contadas desde a última vez que o contador dela
 * voltou a zero; a etapa zerada fica fora (ADR 0041). {@code collections}
 * guarda, pelo endereço do "para cada", os itens dele enquanto há item por
 * terminar. {@code keys} são os valores das chaves de correlação, cada um com
 * o dono (ADR 0057). {@code boundaryTimers} são os relógios das bordas que
 * estão correndo: o que não está na lista não vence, e quem executa a versão
 * desarma o dele. {@code stepTimers} são os das etapas que esperam um tempo no
 * meio do fluxo, e faltam ({@code null}) no estado gravado antes deles.
 */
public record RunState(Status status, List<RunToken> tokens, int nextToken,
    List<String> takenExits, Map<String, RunStepData> data,
    RunStep.Outcome outcome, Milestone milestone,
    Map<String, Integer> passes, Map<String, RunCollection> collections,
    List<RunKeyValue> keys, List<RunBoundaryTimer> boundaryTimers,
    List<RunStepTimer> stepTimers) {

  public enum Status {
    RUNNING,
    COMPLETED
  }

  /**
   * O último marco do quadro alcançado e quantos marcos a execução já
   * alcançou, para separar o mesmo marco alcançado de novo numa volta.
   */
  public record Milestone(String name, int count) {

    public Milestone {
      Objects.requireNonNull(name, "name");
    }
  }

  /** Número da primeira ficha de uma execução. */
  static final int FIRST_TOKEN = 1;

  public RunState {
    Objects.requireNonNull(status, "status");
    tokens = List.copyOf(tokens);
    takenExits = List.copyOf(takenExits);
    data = Collections.unmodifiableMap(new LinkedHashMap<>(data));
    passes = Collections.unmodifiableMap(new LinkedHashMap<>(passes));
    collections = Collections
        .unmodifiableMap(new LinkedHashMap<>(collections));
    keys = List.copyOf(keys);
    boundaryTimers = List.copyOf(boundaryTimers);
    stepTimers = stepTimers == null ? List.of() : List.copyOf(stepTimers);
  }

  /** O estado sem nenhuma etapa à espera do tempo da definição dela. */
  public RunState(Status status, List<RunToken> tokens, int nextToken,
      List<String> takenExits, Map<String, RunStepData> data,
      RunStep.Outcome outcome, Milestone milestone,
      Map<String, Integer> passes, Map<String, RunCollection> collections,
      List<RunKeyValue> keys, List<RunBoundaryTimer> boundaryTimers) {
    this(status, tokens, nextToken, takenExits, data, outcome, milestone,
        passes, collections, keys, boundaryTimers, List.of());
  }

  /** O estado sem nenhum relógio de borda correndo. */
  public RunState(Status status, List<RunToken> tokens, int nextToken,
      List<String> takenExits, Map<String, RunStepData> data,
      RunStep.Outcome outcome, Milestone milestone,
      Map<String, Integer> passes, Map<String, RunCollection> collections,
      List<RunKeyValue> keys) {
    this(status, tokens, nextToken, takenExits, data, outcome, milestone,
        passes, collections, keys, List.of());
  }

  /** O estado sem nenhuma chave de correlação. */
  public RunState(Status status, List<RunToken> tokens, int nextToken,
      List<String> takenExits, Map<String, RunStepData> data,
      RunStep.Outcome outcome, Milestone milestone,
      Map<String, Integer> passes, Map<String, RunCollection> collections) {
    this(status, tokens, nextToken, takenExits, data, outcome, milestone,
        passes, collections, List.of());
  }

  /** O estado sem nenhum "para cada" em curso. */
  public RunState(Status status, List<RunToken> tokens, int nextToken,
      List<String> takenExits, Map<String, RunStepData> data,
      RunStep.Outcome outcome, Milestone milestone,
      Map<String, Integer> passes) {
    this(status, tokens, nextToken, takenExits, data, outcome, milestone,
        passes, Map.of());
  }

  /** O estado sem nenhum Laço contado. */
  public RunState(Status status, List<RunToken> tokens, int nextToken,
      List<String> takenExits, Map<String, RunStepData> data,
      RunStep.Outcome outcome, Milestone milestone) {
    this(status, tokens, nextToken, takenExits, data, outcome, milestone,
        Map.of());
  }

  /**
   * O estado com {@code now} como começo da contagem dos relógios que ainda não
   * têm o deles, os que o último passo armou.
   *
   * <p>
   * WHY: o interpretador não sabe a hora. Quem executa a versão chama isto a
   * cada passo aceito, com o mesmo instante em que arma os relógios, e o estado
   * passa a dizer sozinho quando cada um vence ({@link RunTimer#dueAt}) e de
   * onde o ciclo conta a ocorrência seguinte.
   */
  public RunState clocksStartedAt(Instant now) {
    Objects.requireNonNull(now, "now");
    return new RunState(status, tokens, nextToken, takenExits, data, outcome,
        milestone, passes, collections, keys,
        boundaryTimers.stream()
            .map(armed -> armed.with(armed.timer().startedFrom(now))).toList(),
        stepTimers.stream()
            .map(armed -> armed.with(armed.timer().startedFrom(now)))
            .toList());
  }

  /** A execução antes do início: sem ficha, sem dado. */
  static RunState initial() {
    return new RunState(Status.RUNNING, List.of(), FIRST_TOKEN, List.of(),
        Map.of(), null, null);
  }
}
