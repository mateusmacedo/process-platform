package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.DataKeys;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.ErrorDeclaration;
import dev.processplatform.process.graph.domain.model.EscalationDeclaration;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.EventDefinitions;
import dev.processplatform.process.graph.domain.model.EventInput;
import dev.processplatform.process.graph.domain.model.EventOutput;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

/**
 * As definições de evento de um nó: a posição que as aceita, a captura de erro
 * só interruptiva, o erro, a escalação, o sinal ou a mensagem e o código
 * exigidos no lançamento e a correspondência entre as definições e os dados
 * lançados ou capturados.
 */
final class EventRules {

  private static final String ERROR_TRIGGER = "error";

  private EventRules() {
  }

  /** {@code level} é o nível do nó, com as definições do processo. */
  static List<ValidationIssue> of(Graph level, Node node) {
    Declarations declarations = level.declarations();
    List<EventDefinition> definitions = EventDefinitions.of(node,
        declarations);
    List<ValidationIssue> issues = new ArrayList<>(
        referenceIssues(node, declarations));
    issues.addAll(MessageRules.unknownIssues(node, declarations));
    issues.addAll(positionIssues(node, definitions));
    if (node.kind() == NodeKind.EXCEPTION) {
      issues.addAll(boundaryIssues(node, definitions));
      issues.addAll(BoundaryRules.of(level, node, definitions));
    }
    if (throwsEvents(node)) {
      issues.addAll(throwIssues(node, declarations, definitions));
    }
    if (catchesEvents(node)) {
      issues.addAll(MessageRules.awaitedIssues(node, definitions));
    }
    issues.addAll(FlowCatchRules.of(node, definitions));
    issues.addAll(inputIssues(node, declarations, definitions));
    issues.addAll(outputIssues(node, declarations, definitions));
    return issues;
  }

  private static boolean throwsEvents(Node node) {
    return node.kind() == NodeKind.END || node.kind() == NodeKind.THROW_EVENT;
  }

  private static boolean catchesEvents(Node node) {
    return node.kind() == NodeKind.EXCEPTION
        || node.kind() == NodeKind.WAIT_EVENT
        || node.kind() == NodeKind.START;
  }

  /** O gatilho da definição, como os textos dos problemas o nomeiam. */
  static String nounOf(EventDefinition definition) {
    return switch (definition) {
      case EventDefinition.ErrorDefinition error -> "erro";
      case EventDefinition.EscalationDefinition escalation -> "escalação";
      case EventDefinition.SignalDefinition signal -> "sinal";
      case EventDefinition.MessageDefinition message -> "mensagem";
      case EventDefinition.TimerDefinition timer -> "tempo";
      case EventDefinition.TerminateDefinition terminate -> "término";
    };
  }

  private static String oneOf(EventDefinition definition) {
    return switch (definition) {
      case EventDefinition.ErrorDefinition error -> "um erro";
      case EventDefinition.EscalationDefinition escalation -> "uma escalação";
      case EventDefinition.SignalDefinition signal -> "um sinal";
      case EventDefinition.MessageDefinition message -> "uma mensagem";
      case EventDefinition.TimerDefinition timer -> "um evento";
      case EventDefinition.TerminateDefinition terminate -> "um evento";
    };
  }

  private static String theNoun(EventDefinition definition) {
    return switch (definition) {
      case EventDefinition.ErrorDefinition error -> "o erro";
      case EventDefinition.EscalationDefinition escalation -> "a escalação";
      case EventDefinition.SignalDefinition signal -> "o sinal";
      case EventDefinition.MessageDefinition message -> "a mensagem";
      case EventDefinition.TimerDefinition timer -> "o tempo";
      case EventDefinition.TerminateDefinition terminate -> "o término";
    };
  }

  static String ofNoun(EventDefinition definition) {
    return switch (definition) {
      case EventDefinition.ErrorDefinition error -> "do erro";
      case EventDefinition.EscalationDefinition escalation -> "da escalação";
      case EventDefinition.SignalDefinition signal -> "do sinal";
      case EventDefinition.MessageDefinition message -> "da mensagem";
      case EventDefinition.TimerDefinition timer -> "do tempo";
      case EventDefinition.TerminateDefinition terminate -> "do término";
    };
  }

  private static List<ValidationIssue> referenceIssues(Node node,
      Declarations declarations) {
    List<ValidationIssue> issues = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    for (String ref : node.data().eventDefinitionRefs()) {
      if (!seen.add(ref)) {
        issues.add(issue("repeated-event-definition", node, ref,
            "a mesma definição de evento é referida mais de uma vez",
            NodeField.EVENT_DEFINITION_REFS));
      } else if (declarations.eventDefinition(ref).isEmpty()) {
        issues.add(issue("unknown-event-definition", node, ref,
            "a definição de evento referida não existe",
            NodeField.EVENT_DEFINITION_REFS));
      }
    }
    for (EventDefinition definition : node.data().eventDefinitions()) {
      if (definition instanceof EventDefinition.ErrorDefinition error
          && error.errorRef() != null
          && declarations.error(error.errorRef()).isEmpty()) {
        issues.add(issue("unknown-error", node, error.id(),
            "o erro escolhido não existe", NodeField.EVENT_DEFINITIONS));
      }
      if (definition instanceof EventDefinition.EscalationDefinition escalation
          && escalation.escalationRef() != null
          && declarations.escalation(escalation.escalationRef()).isEmpty()) {
        issues.add(issue("unknown-escalation", node, escalation.id(),
            "a escalação escolhida não existe", NodeField.EVENT_DEFINITIONS));
      }
      if (definition instanceof EventDefinition.SignalDefinition signal
          && signal.signalRef() != null
          && declarations.signal(signal.signalRef()).isEmpty()) {
        issues.add(issue("unknown-signal", node, signal.id(),
            "o sinal escolhido não existe", NodeField.EVENT_DEFINITIONS));
      }
    }
    return issues;
  }

  private static List<ValidationIssue> positionIssues(Node node,
      List<EventDefinition> definitions) {
    List<ValidationIssue> issues = new ArrayList<>();
    for (EventDefinition definition : definitions) {
      if (!node.type().eventDefinitionTypes().contains(definition.type())) {
        issues.add(issue("event-definition-not-allowed", node,
            definition.id(),
            "este bloco não aceita definição de " + nounOf(definition),
            NodeField.EVENT_DEFINITIONS));
      }
    }
    return issues;
  }

  private static List<ValidationIssue> boundaryIssues(Node node,
      List<EventDefinition> definitions) {
    String trigger = node.data().text(NodeField.EXCEPTION_TRIGGER);
    boolean errorTrigger = trigger == null || ERROR_TRIGGER.equals(trigger);
    boolean interrupting = !Boolean.FALSE
        .equals(node.data().flag(NodeField.INTERRUPTING));
    if (definitions.isEmpty()) {
      if (errorTrigger && !interrupting) {
        return List.of(nodeIssue("non-interrupting-error-exception", node,
            "a exceção de erro que não interrompe a atividade não captura "
                + "erros; só é acionada por uma pessoa",
            NodeField.INTERRUPTING).warning());
      }
      return List.of();
    }
    List<ValidationIssue> issues = new ArrayList<>();
    if (!errorTrigger) {
      issues.add(nodeIssue("conflicting-exception-trigger", node,
          "com um evento capturado, o gatilho não pode ser o prazo",
          NodeField.EXCEPTION_TRIGGER));
    }
    boolean catchesError = definitions.stream()
        .anyMatch(EventDefinition.ErrorDefinition.class::isInstance);
    if (!interrupting && catchesError) {
      issues.add(nodeIssue("non-interrupting-error-boundary", node,
          "a captura de erro sempre interrompe a atividade",
          NodeField.INTERRUPTING));
    }
    return issues;
  }

  private static List<ValidationIssue> throwIssues(Node node,
      Declarations declarations, List<EventDefinition> definitions) {
    List<ValidationIssue> issues = new ArrayList<>();
    for (EventDefinition definition : definitions) {
      issues.addAll(thrownIssues(node, declarations, definition));
    }
    return issues;
  }

  /**
   * O tempo não é lançado, e a posição dele já foi recusada; o término não
   * refere nada.
   */
  private static List<ValidationIssue> thrownIssues(Node node,
      Declarations declarations, EventDefinition definition) {
    return switch (definition) {
      case EventDefinition.ErrorDefinition error ->
        thrownErrorIssues(node, declarations, error);
      case EventDefinition.EscalationDefinition escalation ->
        thrownEscalationIssues(node, declarations, escalation);
      case EventDefinition.SignalDefinition signal ->
        thrownSignalIssues(node, signal);
      case EventDefinition.MessageDefinition message ->
        MessageRules.sentIssues(node, message);
      case EventDefinition.TimerDefinition timer -> List.of();
      case EventDefinition.TerminateDefinition terminate -> List.of();
    };
  }

  private static List<ValidationIssue> thrownErrorIssues(Node node,
      Declarations declarations, EventDefinition.ErrorDefinition definition) {
    if (node.kind() != NodeKind.END) {
      return List.of();
    }
    if (definition.errorRef() == null) {
      return List.of(issue("missing-error-reference", node, definition.id(),
          "escolha o erro que o fim lança", NodeField.EVENT_DEFINITIONS));
    }
    Optional<ErrorDeclaration> error = declarations
        .error(definition.errorRef());
    if (error.isPresent() && Names.isBlank(error.get().errorCode())) {
      return List.of(issue("missing-error-code", node, definition.id(),
          "o erro " + error.get().name() + " precisa de um código para ser "
              + "lançado",
          NodeField.EVENT_DEFINITIONS));
    }
    return List.of();
  }

  private static List<ValidationIssue> thrownEscalationIssues(Node node,
      Declarations declarations,
      EventDefinition.EscalationDefinition definition) {
    if (definition.escalationRef() == null) {
      return List.of(issue("missing-escalation-reference", node,
          definition.id(), "escolha a escalação que o bloco lança",
          NodeField.EVENT_DEFINITIONS));
    }
    Optional<EscalationDeclaration> escalation = declarations
        .escalation(definition.escalationRef());
    if (escalation.isPresent()
        && Names.isBlank(escalation.get().escalationCode())) {
      return List.of(issue("missing-escalation-code", node, definition.id(),
          "a escalação " + escalation.get().name() + " precisa de um código "
              + "para ser lançada",
          NodeField.EVENT_DEFINITIONS));
    }
    return List.of();
  }

  private static List<ValidationIssue> thrownSignalIssues(Node node,
      EventDefinition.SignalDefinition definition) {
    if (definition.signalRef() != null) {
      return List.of();
    }
    return List.of(issue("missing-signal-reference", node, definition.id(),
        "escolha o sinal que o bloco lança", NodeField.EVENT_DEFINITIONS));
  }

  private static List<ValidationIssue> inputIssues(Node node,
      Declarations declarations, List<EventDefinition> definitions) {
    boolean throwing = throwsEvents(node);
    List<String> order = idsOf(definitions);
    Set<String> seen = new HashSet<>();
    List<ValidationIssue> issues = new ArrayList<>();
    int last = -1;
    for (EventInput input : node.data().eventInputs()) {
      String id = input.definitionId();
      int index = order.indexOf(id);
      if (!throwing || index < 0) {
        issues.add(issue("unknown-event-input", node, id,
            "há dados lançados para uma definição que o bloco não lança",
            NodeField.EVENT_INPUTS));
      } else if (!seen.add(id)) {
        issues.add(issue("repeated-event-input", node, id,
            "os dados de uma definição aparecem mais de uma vez",
            NodeField.EVENT_INPUTS));
      } else {
        if (index < last) {
          issues.add(issue("event-input-order", node, id,
              "os dados lançados precisam seguir a ordem das definições",
              NodeField.EVENT_INPUTS));
        }
        last = index;
        issues.addAll(payloadIssues(node, declarations, definitions.get(index),
            input));
      }
    }
    if (throwing) {
      issues.addAll(missingEntries(node, declarations, definitions, seen,
          "missing-event-input", "os dados lançados",
          NodeField.EVENT_INPUTS));
    }
    return issues;
  }

  private static List<ValidationIssue> outputIssues(Node node,
      Declarations declarations, List<EventDefinition> definitions) {
    boolean catching = catchesEvents(node);
    List<String> order = idsOf(definitions);
    Set<String> seen = new HashSet<>();
    List<ValidationIssue> issues = new ArrayList<>();
    int last = -1;
    for (EventOutput output : node.data().eventOutputs()) {
      String id = output.definitionId();
      int index = order.indexOf(id);
      if (!catching || index < 0) {
        issues.add(issue("unknown-event-output", node, id,
            "há dados capturados para uma definição que o bloco não captura",
            NodeField.EVENT_OUTPUTS));
      } else if (!seen.add(id)) {
        issues.add(issue("repeated-event-output", node, id,
            "os dados de uma definição aparecem mais de uma vez",
            NodeField.EVENT_OUTPUTS));
      } else {
        if (index < last) {
          issues.add(issue("event-output-order", node, id,
              "os dados capturados precisam seguir a ordem das definições",
              NodeField.EVENT_OUTPUTS));
        }
        last = index;
        issues.addAll(capturedDataIssues(node, declarations, definitions,
            output));
      }
    }
    if (catching) {
      issues.addAll(missingEntries(node, declarations, definitions, seen,
          "missing-event-output", "os dados capturados",
          NodeField.EVENT_OUTPUTS));
    }
    return issues;
  }

  private static List<ValidationIssue> capturedDataIssues(Node node,
      Declarations declarations, List<EventDefinition> definitions,
      EventOutput output) {
    List<ValidationIssue> issues = new ArrayList<>();
    if (!DataKeys.isDataKey(Names.trim(output.key()))) {
      issues.add(issue("event-output-key", node, output.definitionId(),
          "a chave dos dados capturados usa letras minúsculas, números e "
              + "\"_\", começando por letra",
          NodeField.EVENT_OUTPUTS));
    }
    if (definitions.size() == 1
        && declarations.structureOf(definitions.get(0)).isEmpty()) {
      issues.add(issue("event-output-without-structure", node,
          output.definitionId(),
          "sem " + oneOf(definitions.get(0))
              + " com estrutura de dados, nada é capturado",
          NodeField.EVENT_OUTPUTS).warning());
    }
    return issues;
  }

  /**
   * Com mais de uma definição e alguma com estrutura de dados, cada definição
   * tem a sua entrada de dados (BPMN, DataInput e DataOutput de eventos).
   */
  private static List<ValidationIssue> missingEntries(Node node,
      Declarations declarations, List<EventDefinition> definitions,
      Set<String> present, String code, String noun, NodeField field) {
    boolean structured = definitions.stream()
        .anyMatch(definition -> declarations.structureOf(definition)
            .isPresent());
    if (definitions.size() < 2 || !structured) {
      return List.of();
    }
    List<ValidationIssue> issues = new ArrayList<>();
    for (EventDefinition definition : definitions) {
      if (!present.contains(definition.id())) {
        issues.add(issue(code, node, definition.id(),
            "com mais de uma definição, cada uma precisa de " + noun, field));
      }
    }
    return issues;
  }

  private static List<ValidationIssue> payloadIssues(Node node,
      Declarations declarations, EventDefinition definition, EventInput input) {
    Optional<ItemDeclaration> item = declarations.structureOf(definition);
    if (item.isEmpty() || item.get().structure() == null) {
      if (input.mappings().isEmpty()) {
        return List.of();
      }
      return List.of(issue("event-input-without-structure", node,
          input.definitionId(),
          theNoun(definition) + " " + thrown(definition)
              + " não tem estrutura de dados a preencher",
          NodeField.EVENT_INPUTS));
    }
    return PayloadRules.of(node, NodeField.EVENT_INPUTS, item.get(),
        input.mappings(), input.definitionId() + ".", ofNoun(definition));
  }

  private static String thrown(EventDefinition definition) {
    return switch (definition.type()) {
      case ERROR, SIGNAL, TIMER, TERMINATE -> "lançado";
      case ESCALATION, MESSAGE -> "lançada";
    };
  }

  private static List<String> idsOf(List<EventDefinition> definitions) {
    List<String> ids = new ArrayList<>();
    for (EventDefinition definition : definitions) {
      ids.add(definition.id());
    }
    return ids;
  }

  static ValidationIssue issue(String code, Node node, String itemId,
      String text, NodeField field) {
    return ValidationIssue.ofNodeItem(code, node.id(), itemId,
        node.name() + ": " + text + ".").about(field);
  }

  static ValidationIssue nodeIssue(String code, Node node, String text,
      NodeField field) {
    return ValidationIssue.ofNode(code, node.id(),
        node.name() + ": " + text + ".").about(field);
  }
}
