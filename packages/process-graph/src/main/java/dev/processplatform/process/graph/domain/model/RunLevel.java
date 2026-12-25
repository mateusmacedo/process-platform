package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.port.out.ActivityTypes;

/**
 * Um nível do desenho como o interpretador o executa: o processo principal
 * ou o canvas interno de um subprocesso, com as etapas na ordem do desenho e
 * o Início por onde a execução começa.
 *
 * <p>
 * NOTE: {@code startId} é {@code null} só no nível de um desenho sem Início
 * ({@link #empty}), que não tem por onde começar. {@code semantics} é a da
 * versão executada, e o canvas interno de um subprocesso tem a do nível de
 * fora (ADR 0043). {@code called} marca o nível raiz de uma execução filha, em
 * que o erro sem captura do evento de Fim ou de uma filha dela sobe para quem
 * a chamou, e {@code caughtByCaller} diz quais falhas de atividade a cadeia de
 * chamada captura, para também subirem. {@code messageTerms} são o prazo e as
 * chaves de correlação das mensagens do processo, e é {@code null} no canvas
 * que usa as definições do nível de fora. {@code keySubscriptions} são as
 * chaves que o processo calcula pelos dados dele, e fica vazio nesse canvas.
 */
public record RunLevel(String startId, List<RunStep> steps,
    Semantics semantics, boolean called, CaughtByCaller caughtByCaller,
    List<RunMessageTerms> messageTerms,
    List<RunKeySubscription> keySubscriptions) {

  public RunLevel {
    steps = List.copyOf(steps);
    Objects.requireNonNull(semantics, "semantics");
    caughtByCaller = caughtByCaller == null
        ? CaughtByCaller.NONE
        : caughtByCaller;
    messageTerms = messageTerms == null ? null : List.copyOf(messageTerms);
    keySubscriptions = List.copyOf(keySubscriptions);
  }

  /** O nível sem chave calculada pelos dados do processo. */
  public RunLevel(String startId, List<RunStep> steps, Semantics semantics,
      boolean called, CaughtByCaller caughtByCaller,
      List<RunMessageTerms> messageTerms) {
    this(startId, steps, semantics, called, caughtByCaller, messageTerms,
        List.of());
  }

  /** O nível sem os termos das mensagens. */
  public RunLevel(String startId, List<RunStep> steps, Semantics semantics,
      boolean called, CaughtByCaller caughtByCaller) {
    this(startId, steps, semantics, called, caughtByCaller, null);
  }

  /** O nível sem o resumo do que captura quem o chamou. */
  public RunLevel(String startId, List<RunStep> steps, Semantics semantics,
      boolean called) {
    this(startId, steps, semantics, called, CaughtByCaller.NONE);
  }

  /** O nível de uma execução iniciada por uma pessoa ou de um canvas. */
  public RunLevel(String startId, List<RunStep> steps, Semantics semantics) {
    this(startId, steps, semantics, false);
  }

  /**
   * O mesmo nível como o de uma execução filha (ADR 0043) cuja cadeia de
   * chamada não captura erro nenhum.
   */
  public RunLevel asCalled() {
    return asCalled(CaughtByCaller.NONE);
  }

  /**
   * O mesmo nível como o de uma execução filha, com o que captura quem a
   * chamou.
   */
  public RunLevel asCalled(CaughtByCaller caught) {
    return new RunLevel(startId, steps, semantics, true, caught,
        messageTerms, keySubscriptions);
  }

  /** O mesmo nível, com as definições de mensagem do próprio processo. */
  RunLevel withMessageTerms(List<RunMessageTerms> terms) {
    return new RunLevel(startId, steps, semantics, called, caughtByCaller,
        terms, keySubscriptions);
  }

  /** O mesmo nível, com as chaves que o próprio processo calcula. */
  RunLevel withKeySubscriptions(List<RunKeySubscription> subscriptions) {
    return new RunLevel(startId, steps, semantics, called, caughtByCaller,
        messageTerms, subscriptions);
  }

  /**
   * O prazo em que a mensagem que chega antes da espera fica guardada, na
   * declaração deste processo; vazio sem um ou sem a mensagem.
   */
  public Optional<String> retentionOf(String message) {
    return Optional.ofNullable(
        RunCorrelations.retentionOf(this, null, message));
  }

  /** O desenho sem Início: nenhuma etapa, porque não há o que executar. */
  public static RunLevel empty(Semantics semantics) {
    return new RunLevel(null, List.of(), semantics);
  }

  /**
   * O processo principal do desenho pronto para executar na semântica dada;
   * o subprocesso que chama uma versão publicada sem trazer a cópia do
   * desenho dela usa a de {@code published}.
   */
  public static RunLevel of(Graph graph, PublishedGraphs published,
      Semantics semantics) {
    return of(graph, published, semantics, ActivityTypes.none());
  }

  /**
   * O processo principal pronto para executar na semântica dada, com os
   * campos do resultado de cada bloco que executa uma atividade lidos da
   * saída dela no catálogo (ADR 0044).
   */
  public static RunLevel of(Graph graph, PublishedGraphs published,
      Semantics semantics, ActivityTypes activities) {
    return RunCompiler.compile(graph, published, semantics, false,
        activities);
  }

  /**
   * O processo principal pronto para o workflow, com o subprocesso que chama
   * uma versão publicada executado como execução filha (ADR 0043): a etapa
   * espera a filha, sem canvas interno.
   */
  public static RunLevel withChildRuns(Graph graph, PublishedGraphs published,
      Semantics semantics) {
    return withChildRuns(graph, published, semantics, ActivityTypes.none());
  }

  /**
   * O processo principal pronto para o workflow, com as execuções filhas e
   * os campos do resultado das atividades lidos do catálogo (ADR 0044).
   */
  public static RunLevel withChildRuns(Graph graph, PublishedGraphs published,
      Semantics semantics, ActivityTypes activities) {
    return RunCompiler.compile(graph, published, semantics, true, activities);
  }

  /**
   * A etapa do endereço ({@code <subprocesso>/<nó>}), também dentro de um
   * canvas interno, ou vazio quando ele não leva a uma.
   */
  public Optional<RunStep> stepAt(String ref) {
    RunPlace place = RunPlace.locate(this, ref);
    return place == null ? Optional.empty() : Optional.of(place.step());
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
