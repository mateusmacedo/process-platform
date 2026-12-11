package dev.playground.process.graph.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * O estado de uma execução entre dois acontecimentos, imutável: as fichas
 * paradas, as saídas já percorridas, o que cada etapa produziu, o desfecho e
 * o último marco do quadro alcançado.
 *
 * <p>
 * NOTE: {@code takenExits} guarda as chaves {@code <endereço>:<saída>} sem
 * repetição, na ordem em que foram percorridas pela primeira vez;
 * {@code data} guarda os dados pelo endereço da etapa. {@code outcome} só
 * existe na execução concluída, e {@code milestone} pode faltar.
 */
public record RunState(Status status, List<RunToken> tokens, int nextToken,
    List<String> takenExits, Map<String, RunStepData> data,
    RunStep.Outcome outcome, Milestone milestone) {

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
  }

  /** A execução antes do início: sem ficha, sem dado. */
  static RunState initial() {
    return new RunState(Status.RUNNING, List.of(), FIRST_TOKEN, List.of(),
        Map.of(), null, null);
  }
}
