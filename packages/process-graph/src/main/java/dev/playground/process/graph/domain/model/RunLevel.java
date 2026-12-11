package dev.playground.process.graph.domain.model;

import java.util.List;
import java.util.Optional;

/**
 * Um nível do desenho como o interpretador o executa: o processo principal
 * ou o canvas interno de um subprocesso, com as etapas na ordem do desenho e
 * o Início por onde a execução começa.
 *
 * <p>
 * NOTE: {@code startId} é {@code null} só em {@link #EMPTY}, o nível de um
 * desenho sem Início, que não tem por onde começar.
 */
public record RunLevel(String startId, List<RunStep> steps) {

  /** O desenho sem Início: nenhuma etapa, porque não há o que executar. */
  public static final RunLevel EMPTY = new RunLevel(null, List.of());

  public RunLevel {
    steps = List.copyOf(steps);
  }

  /**
   * O processo principal do desenho pronto para executar; o subprocesso que
   * chama uma versão publicada sem trazer a cópia do desenho dela usa a de
   * {@code published}.
   */
  public static RunLevel of(Graph graph, PublishedGraphs published) {
    return RunCompiler.compile(graph, published);
  }

  /** A primeira etapa com o id, como o motor do navegador acha a etapa. */
  public Optional<RunStep> step(String id) {
    for (RunStep step : steps) {
      if (step.id().equals(id)) {
        return Optional.of(step);
      }
    }
    return Optional.empty();
  }
}
