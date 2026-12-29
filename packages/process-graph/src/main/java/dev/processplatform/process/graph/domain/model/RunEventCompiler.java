package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Resolve os eventos de erro, de escalação e de sinal do nó: o que a borda e a
 * espera capturam, o que o fim e o evento intermediário lançam, e a carga de
 * cada um. Os de mensagem ficam no {@link RunMessageCompiler}.
 */
final class RunEventCompiler {

  private RunEventCompiler() {
  }

  /**
   * Os erros que a borda captura: os das definições dela ou, sem definição,
   * qualquer um. A definição que refere um erro não declarado não captura.
   */
  static List<RunStep.Catch> errorCatchesOf(Declarations declarations,
      Node exception) {
    List<EventDefinition> definitions = EventDefinitions.of(exception,
        declarations);
    if (definitions.isEmpty()) {
      return List.of(RunStep.Catch.any());
    }
    List<RunStep.Catch> catches = new ArrayList<>();
    for (EventDefinition definition : definitions) {
      if (definition instanceof EventDefinition.ErrorDefinition caught) {
        Optional<ErrorDeclaration> error = declarations.errorOf(definition);
        if (caught.errorRef() == null || error.isPresent()) {
          String code = error.map(ErrorDeclaration::errorCode)
              .map(RunStep::filled).orElse(null);
          catches.add(new RunStep.Catch(caught.id(), code,
              capturedKey(exception, caught.id()),
              payloadOf(declarations, definition),
              error.map(ErrorDeclaration::name).orElse(null)));
        }
      }
    }
    return catches;
  }

  /**
   * As escalações que a borda captura, as das definições dela; sem definição, a
   * borda é a de erro ou a de prazo e não captura escalação.
   */
  static List<RunStep.Catch> escalationCatchesOf(
      Declarations declarations, Node exception) {
    List<RunStep.Catch> catches = new ArrayList<>();
    for (EventDefinition definition : EventDefinitions.of(exception,
        declarations)) {
      if (definition instanceof EventDefinition.EscalationDefinition caught) {
        Optional<EscalationDeclaration> escalation = declarations
            .escalationOf(definition);
        if (caught.escalationRef() == null || escalation.isPresent()) {
          String code = escalation.map(EscalationDeclaration::escalationCode)
              .map(RunStep::filled).orElse(null);
          catches.add(new RunStep.Catch(caught.id(), code,
              capturedKey(exception, caught.id()),
              payloadOf(declarations, definition),
              escalation.map(EscalationDeclaration::name).orElse(null)));
        }
      }
    }
    return catches;
  }

  /** As escalações que o fim ou o evento intermediário lança, na ordem. */
  static List<RunStep.ThrownEscalation> escalationsOf(Node node,
      Declarations declarations, Semantics semantics) {
    boolean throwing = node.kind() == NodeKind.END
        || node.kind() == NodeKind.THROW_EVENT;
    if (!throwing || !semantics.runsEscalationEvents()) {
      return List.of();
    }
    List<RunStep.ThrownEscalation> thrown = new ArrayList<>();
    for (EventDefinition definition : EventDefinitions.of(node,
        declarations)) {
      declarations.escalationOf(definition).ifPresent(escalation -> {
        List<ItemField> payload = payloadOf(declarations, definition);
        thrown.add(new RunStep.ThrownEscalation(definition.id(),
            RunStep.filled(escalation.escalationCode()), escalation.name(),
            payload, payloadMappings(node, definition.id(), payload)));
      });
    }
    return thrown;
  }

  /**
   * Os sinais que o nó captura, os das definições dele. A definição que refere
   * um sinal não declarado, ou sem nome, não captura.
   */
  static List<RunStep.Catch> signalCatchesOf(Declarations declarations,
      Node node) {
    List<RunStep.Catch> catches = new ArrayList<>();
    for (EventDefinition definition : EventDefinitions.of(node,
        declarations)) {
      if (definition instanceof EventDefinition.SignalDefinition caught) {
        String name = declarations.signalOf(definition)
            .map(SignalDeclaration::name).map(RunStep::filled).orElse(null);
        if (caught.signalRef() == null || name != null) {
          catches.add(new RunStep.Catch(caught.id(), name,
              capturedKey(node, caught.id()),
              payloadOf(declarations, definition)));
        }
      }
    }
    return catches;
  }

  /** Os sinais que o início ou o evento intermediário espera. */
  static List<RunStep.Catch> awaitedSignalsOf(Node node,
      Declarations declarations, Semantics semantics) {
    boolean catching = node.kind() == NodeKind.WAIT_EVENT
        || node.kind() == NodeKind.START;
    if (!catching || !semantics.runsSignalEvents()) {
      return List.of();
    }
    return signalCatchesOf(declarations, node);
  }

  /** Os sinais que o fim ou o evento intermediário difunde, na ordem. */
  static List<RunStep.ThrownSignal> signalsOf(Node node,
      Declarations declarations, Semantics semantics) {
    boolean throwing = node.kind() == NodeKind.END
        || node.kind() == NodeKind.THROW_EVENT;
    if (!throwing || !semantics.runsSignalEvents()) {
      return List.of();
    }
    List<RunStep.ThrownSignal> thrown = new ArrayList<>();
    for (EventDefinition definition : EventDefinitions.of(node,
        declarations)) {
      declarations.signalOf(definition).ifPresent(signal -> {
        String name = RunStep.filled(signal.name());
        if (name != null) {
          List<ItemField> payload = payloadOf(declarations, definition);
          thrown.add(new RunStep.ThrownSignal(definition.id(), name, payload,
              payloadMappings(node, definition.id(), payload)));
        }
      });
    }
    return thrown;
  }

  /** A chave em que a saída da definição guarda a carga, quando serve. */
  static String capturedKey(Node exception, String definitionId) {
    for (EventOutput output : exception.data().eventOutputs()) {
      String key = Names.trim(output.key());
      if (output.definitionId().equals(definitionId)
          && DataKeys.isDataKey(key)) {
        return key;
      }
    }
    return null;
  }

  private static List<ItemField> payloadOf(Declarations declarations,
      EventDefinition definition) {
    return declarations.structureOf(definition)
        .map(ItemDeclaration::fields).orElse(List.of());
  }

  /** Os erros que o fim lança, na ordem das definições. */
  static List<RunStep.Thrown> errorsOf(Node node,
      Declarations declarations, Semantics semantics) {
    if (node.kind() != NodeKind.END
        || !semantics.runsErrorEvents()) {
      return List.of();
    }
    List<RunStep.Thrown> thrown = new ArrayList<>();
    for (EventDefinition definition : EventDefinitions.of(node,
        declarations)) {
      declarations.errorOf(definition).ifPresent(error -> {
        List<ItemField> payload = payloadOf(declarations, definition);
        thrown.add(new RunStep.Thrown(definition.id(),
            RunStep.filled(error.errorCode()), error.name(), payload,
            payloadMappings(node, definition.id(), payload)));
      });
    }
    return thrown;
  }

  /** As expressões dos campos da carga da definição. */
  static List<RunStep.Mapping> payloadMappings(Node node, String definitionId,
      List<ItemField> payload) {
    List<DataMapping> written = new ArrayList<>();
    for (EventInput input : node.data().eventInputs()) {
      if (input.definitionId().equals(definitionId)) {
        written.addAll(input.mappings());
      }
    }
    return payloadMappings(written, payload);
  }

  /** As expressões dos campos da carga, sem campo desconhecido nem repetido. */
  static List<RunStep.Mapping> payloadMappings(List<DataMapping> written,
      List<ItemField> payload) {
    Set<String> names = new HashSet<>();
    for (ItemField field : payload) {
      names.add(field.name());
    }
    List<RunStep.Mapping> kept = new ArrayList<>();
    Set<String> mapped = new HashSet<>();
    for (DataMapping mapping : written) {
      String expression = Names.trim(mapping.expression());
      if (names.contains(mapping.key()) && !expression.isEmpty()
          && mapped.add(mapping.key())) {
        kept.add(new RunStep.Mapping(mapping.key(), expression));
      }
    }
    return kept;
  }
}
