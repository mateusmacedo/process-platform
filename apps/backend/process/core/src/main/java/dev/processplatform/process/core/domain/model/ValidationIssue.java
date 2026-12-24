package dev.processplatform.process.core.domain.model;

import java.util.Objects;

import dev.processplatform.process.graph.domain.model.ActivityProblem;
import dev.processplatform.process.graph.domain.model.NodeField;

/**
 * Um problema do grafo, preso a um nó, a uma ligação, a uma raia ou ao
 * processo inteiro.
 *
 * <p>
 * NOTE: {@code key} é o contrato com a tela, igual à {@code key} do editor:
 * na maioria das regras {@code <code>:<nodeId>[:<itemId>]}, e em algumas,
 * herdadas do editor, {@code <code>:<itemId>:<nodeId>} (saída rotulada e
 * campos a preencher). {@code code} é o primeiro trecho da chave, estável.
 * {@code itemId} identifica o item do nó (ramo, porta, campo, entrada ou
 * saída) ou, sem nó, a definição do processo, e {@code field} o campo de
 * configuração ({@link NodeField}); os dois, como os alvos que não se
 * aplicam, podem faltar ({@code null}). A mensagem é a do painel, em PT-BR.
 */
public record ValidationIssue(String key, String code, Severity severity,
    String nodeId, String edgeId, String laneId, String itemId, String field,
    String message) {

  private static final String SEPARATOR = ":";

  public ValidationIssue {
    Objects.requireNonNull(key, "key");
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(severity, "severity");
    Objects.requireNonNull(message, "message");
  }

  /** Problema do processo inteiro, sem alvo. */
  public static ValidationIssue ofProcess(String code, String message) {
    return new ValidationIssue(code, code, Severity.ERROR, null, null, null,
        null, null, message);
  }

  /** Problema de uma definição do processo, pelo id dela. */
  public static ValidationIssue ofDeclaration(String code, String itemId,
      String message) {
    return new ValidationIssue(code + SEPARATOR + itemId, code,
        Severity.ERROR, null, null, null, itemId, null, message);
  }

  public static ValidationIssue ofNode(String code, String nodeId,
      String message) {
    return new ValidationIssue(code + SEPARATOR + nodeId, code,
        Severity.ERROR, nodeId, null, null, null, null, message);
  }

  /** Problema de um item do nó, com a chave {@code <code>:<nó>:<item>}. */
  public static ValidationIssue ofNodeItem(String code, String nodeId,
      String itemId, String message) {
    String key = code + SEPARATOR + nodeId + SEPARATOR + itemId;
    return new ValidationIssue(key, code, Severity.ERROR, nodeId, null, null,
        itemId, null, message);
  }

  /**
   * Problema de um item do nó com a chave na ordem antiga do editor,
   * {@code <code>:<item>:<nó>}.
   */
  public static ValidationIssue ofItemOfNode(String code, String itemId,
      String nodeId, String message) {
    String key = code + SEPARATOR + itemId + SEPARATOR + nodeId;
    return new ValidationIssue(key, code, Severity.ERROR, nodeId, null, null,
        itemId, null, message);
  }

  /**
   * O problema de um bloco de atividade da lib (ADR 0044): o do bloco
   * inteiro com a chave {@code <code>:<nó>}, e o de um campo da entrada com
   * {@code <code>:<nó>:<campo>}, sempre preso ao campo do nó do código.
   */
  public static ValidationIssue ofActivity(ActivityProblem problem) {
    String code = problem.code().value();
    ValidationIssue issue = problem.itemId() == null
        ? ofNode(code, problem.nodeId(), problem.message())
        : ofNodeItem(code, problem.nodeId(), problem.itemId(),
            problem.message());
    return issue.about(problem.code().field());
  }

  public static ValidationIssue ofEdge(String code, String edgeId,
      String message) {
    return new ValidationIssue(code + SEPARATOR + edgeId, code,
        Severity.ERROR, null, edgeId, null, null, null, message);
  }

  public static ValidationIssue ofLane(String code, String laneId,
      String message) {
    return new ValidationIssue(code + SEPARATOR + laneId, code,
        Severity.ERROR, null, null, laneId, null, null, message);
  }

  public ValidationIssue withSeverity(Severity newSeverity) {
    return new ValidationIssue(key, code, newSeverity, nodeId, edgeId, laneId,
        itemId, field, message);
  }

  public ValidationIssue warning() {
    return withSeverity(Severity.WARNING);
  }

  public ValidationIssue about(NodeField newField) {
    return new ValidationIssue(key, code, severity, nodeId, edgeId, laneId,
        itemId, newField.jsonName(), message);
  }

  public boolean isError() {
    return severity == Severity.ERROR;
  }
}
