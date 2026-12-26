package dev.processplatform.process.core.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import dev.processplatform.process.graph.domain.model.CandidateLookup;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunKeyValue;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunProgress;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.process.graph.domain.model.RunStepData;
import dev.processplatform.process.graph.domain.model.RunStepStates;

/**
 * Onde a simulação parou: a trilha (os efeitos em ordem, com a regra que
 * escolheu cada saída), as etapas abertas que pedem ação, o estado de cada
 * etapa e as saídas percorridas para o diagrama, os dados produzidos, o
 * andamento de cada Laço em curso, o desfecho, os problemas por nó, o valor
 * das chaves de correlação, que diz quais mensagens são desta execução, e o
 * que as expressões dos candidatos deram em cada etapa aberta que os usa.
 *
 * <p>
 * NOTE: {@code applied} conta as respostas aceitas; a primeira recusada
 * vira um problema com o índice dela, e as seguintes não são aplicadas.
 * {@code outcome} só existe na simulação concluída.
 */
public record SimulationResult(Status status, RunStep.Outcome outcome,
    List<RunEffect> trail, List<RunOpenStep> open,
    Map<String, RunStepStates.State> states, List<String> takenExits,
    Map<String, RunStepData> data, Map<String, RunProgress> progress,
    int applied, List<Issue> issues, List<RunKeyValue> correlations,
    Map<String, List<CandidateLookup>> candidates) {

  public enum Status {
    /** O desenho não pôde começar; o motivo está nos problemas. */
    NOT_STARTED,
    RUNNING,
    COMPLETED
  }

  /**
   * Um problema da simulação: a resposta recusada ({@code answer}, a partir
   * de 0), a regra que não decidiu ou o dado que não pôde ser calculado. O
   * que não é de uma etapa fica sem {@code step} e sem {@code nodeId}.
   */
  public record Issue(String code, String step, String nodeId, Integer answer,
      String message) {

    public Issue {
      Objects.requireNonNull(code, "code");
      Objects.requireNonNull(message, "message");
    }
  }

  public SimulationResult {
    Objects.requireNonNull(status, "status");
    trail = List.copyOf(trail);
    open = List.copyOf(open);
    states = Collections.unmodifiableMap(new LinkedHashMap<>(states));
    takenExits = List.copyOf(takenExits);
    data = Collections.unmodifiableMap(new LinkedHashMap<>(data));
    progress = Collections.unmodifiableMap(new LinkedHashMap<>(progress));
    issues = List.copyOf(issues);
    correlations = List.copyOf(correlations);
    candidates = Map.copyOf(candidates);
  }

  static SimulationResult notStarted(Issue issue) {
    return new SimulationResult(Status.NOT_STARTED, null, List.of(),
        List.of(), Map.of(), List.of(), Map.of(), Map.of(), 0,
        List.of(issue), List.of(), Map.of());
  }

  public boolean finished() {
    return status == Status.COMPLETED;
  }
}
