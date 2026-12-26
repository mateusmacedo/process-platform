package dev.processplatform.process.graph.domain.model;

import java.util.Optional;

/**
 * Os 25 tipos de nó do editor de processos, com o nome que o documento grava
 * e o rótulo que as mensagens usam quando o nó não tem título.
 */
public enum NodeKind {
  START("start", "Início"),
  TASK("task", "Etapa"),
  HUMAN_TASK("human-task", "Tarefa humana"),
  APPROVAL("approval", "Aprovação"),
  AUTOMATED_TASK("automated-task", "Tarefa automatizada"),
  SCRIPT_TASK("script-task", "Script"),
  SEND_MESSAGE("send-message", "Enviar mensagem"),
  RECEIVE_TASK("receive-task", "Receber mensagem"),
  WAIT_EVENT("wait-event", "Aguardar evento"),
  THROW_EVENT("throw-event", "Lançar evento"),
  TIMER("timer", "Temporizador"),
  DECISION("decision", "Decisão exclusiva"),
  EVENT_GATEWAY("event-gateway", "Decisão por evento"),
  MERGE("merge", "Convergência de alternativas"),
  INCLUSIVE_SPLIT("inclusive-split", "Decisão inclusiva"),
  INCLUSIVE_JOIN("inclusive-join", "Junção inclusiva"),
  PARALLEL_SPLIT("parallel-split", "Abertura paralela"),
  PARALLEL_JOIN("parallel-join", "Sincronização paralela"),
  LOOP("loop", "Laço"),
  FOR_EACH("for-each", "Para cada"),
  EXCEPTION("exception", "Evento de borda"),
  SUBPROCESS("subprocess", "Subprocesso"),
  END("end", "Fim"),
  ANNOTATION("annotation", "Anotação"),
  DATA_OBJECT("data-object", "Objeto de dados");

  private final String value;
  private final String label;

  NodeKind(String value, String label) {
    this.value = value;
    this.label = label;
  }

  public String value() {
    return value;
  }

  public String label() {
    return label;
  }

  public static Optional<NodeKind> fromValue(String value) {
    for (NodeKind kind : values()) {
      if (kind.value.equals(value)) {
        return Optional.of(kind);
      }
    }
    return Optional.empty();
  }

  /**
   * O tipo de um nó gravado: sem tipo, ou com um tipo que o catálogo não
   * conhece, o nó conta como Etapa, o tipo padrão do editor.
   */
  public static NodeKind of(String value) {
    return fromValue(value).orElse(TASK);
  }
}
