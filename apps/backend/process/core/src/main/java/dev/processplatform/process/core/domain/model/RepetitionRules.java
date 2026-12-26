package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.Candidate;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;
import dev.processplatform.process.graph.domain.model.RepeatedSteps;
import dev.processplatform.process.graph.domain.model.Repetition;
import dev.processplatform.process.graph.domain.model.StepRepetition;

/**
 * A repetição da tarefa humana e da aprovação (ADR 0041): modo e origem
 * conhecidos, a expressão que a origem pede, o teto de instâncias abertas, os
 * candidatos da repetição por candidato e a saída única da etapa. As
 * expressões ficam com o {@link RepetitionDataRules}.
 */
final class RepetitionRules {

  private static final String OPEN_LIMIT = "o número de instâncias ao mesmo "
      + "tempo precisa ser um número inteiro de 1 a "
      + StepRepetition.MAX_INSTANCES;
  private static final String APPROVAL_EXITS = "a aprovação que se repete tem "
      + "uma saída só; desligue as saídas Aprovado e Rejeitado e decida "
      + "depois dela, numa Decisão exclusiva que lê a lista dos pareceres em "
      + "etapas.<bloco>.saida";
  private static final String TASK_EXITS = "a tarefa que se repete tem uma "
      + "saída só; desligue a saída do prazo, porque a instância vencida "
      + "termina sem resposta e deixa a posição dela vazia";

  private RepetitionRules() {
  }

  static List<ValidationIssue> issues(Node node) {
    if (!RepeatedSteps.isRepeated(node)) {
      return List.of();
    }
    Repetition written = node.data().repetition();
    Optional<StepRepetition.Origin> origin = StepRepetition.Origin
        .fromValue(written.source().kind());
    List<ValidationIssue> issues = new ArrayList<>();
    if (origin.isEmpty()
        || StepRepetition.Mode.fromValue(written.mode()).isEmpty()) {
      issues.add(issue("invalid-repetition", node,
          "o modo ou a origem da repetição é desconhecido"));
    }
    if (!written.hasValidConcurrency()) {
      issues.add(issue("invalid-repetition-concurrency", node, OPEN_LIMIT));
    }
    origin.flatMap(known -> originIssue(node, written, known))
        .ifPresent(issues::add);
    return issues;
  }

  /** A ligação que ficou de uma saída que a etapa que se repete não tem. */
  static Optional<ValidationIssue> exitIssue(Node node, List<Edge> outgoing) {
    boolean single = outgoing.stream()
        .allMatch(edge -> Ports.SINGLE_OUTPUT.equals(edge.outputPort()));
    if (single || !RepeatedSteps.isRepeated(node)) {
      return Optional.empty();
    }
    return Optional.of(issue("repetition-exits-connected", node,
        node.kind() == NodeKind.APPROVAL ? APPROVAL_EXITS : TASK_EXITS));
  }

  private static Optional<ValidationIssue> originIssue(Node node,
      Repetition written, StepRepetition.Origin origin) {
    if (origin == StepRepetition.Origin.CANDIDATES) {
      return candidateIssue(node);
    }
    if (written.hasSourceExpression()) {
      return Optional.empty();
    }
    return Optional.of(issue("empty-repetition-source", node,
        origin == StepRepetition.Origin.COUNT
            ? "indique o número de instâncias da repetição"
            : "indique a lista dos itens da repetição"));
  }

  /** A lista de candidatos vazia já é um problema dos candidatos. */
  private static Optional<ValidationIssue> candidateIssue(Node node) {
    if (!node.data().has(NodeField.CANDIDATES)) {
      return Optional.of(issue("repetition-without-candidates", node,
          "a repetição por candidato precisa dos candidatos da tarefa"));
    }
    boolean computed = node.data().candidates().stream()
        .filter(Candidate::isValid).map(Candidate::interpreted)
        .anyMatch(candidate -> !candidate.hasFixedId());
    return computed
        ? Optional.of(issue("repetition-with-computed-candidates", node,
            "a repetição por candidato só aceita candidato escolhido no "
                + "desenho; para um candidato calculado, repita por uma lista"))
        : Optional.empty();
  }

  private static ValidationIssue issue(String code, Node node, String text) {
    return ValidationIssue
        .ofNode(code, node.id(), node.name() + ": " + text + ".")
        .about(NodeField.REPETITION);
  }
}
