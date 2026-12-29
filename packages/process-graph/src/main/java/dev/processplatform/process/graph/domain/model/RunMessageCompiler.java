package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * As mensagens que uma etapa envia e as que ela ou uma borda esperam, na parte
 * do {@link RunCompiler} que trata delas. A definição ou a tarefa que refere
 * uma mensagem não declarada, ou sem nome, não envia nem espera.
 */
final class RunMessageCompiler {

  /** A mensagem que dá para usar: com nome, e os campos da carga dela. */
  private record Usable(String name, List<ItemField> payload) {
  }

  private RunMessageCompiler() {
  }

  /** As que o fim, o evento intermediário ou a tarefa de envio envia. */
  static List<RunStep.SentMessage> sentBy(Node node, Declarations declarations,
      Semantics semantics) {
    if (!semantics.runsMessageEvents()) {
      return List.of();
    }
    return switch (node.kind()) {
      case SEND_MESSAGE -> sentByTask(node, declarations);
      case END, THROW_EVENT -> thrownBy(node, declarations);
      default -> List.of();
    };
  }

  private static List<RunStep.SentMessage> sentByTask(Node node,
      Declarations declarations) {
    return MessageTasks.sentBy(node, declarations)
        .flatMap(message -> usable(message, declarations))
        .map(message -> List.of(new RunStep.SentMessage(message.name(),
            message.payload(),
            RunEventCompiler.payloadMappings(node.data().inputMappings(),
                message.payload()),
            MessageTasks.sentByPlatform(node))))
        .orElse(List.of());
  }

  private static List<RunStep.SentMessage> thrownBy(Node node,
      Declarations declarations) {
    List<RunStep.SentMessage> sent = new ArrayList<>();
    for (EventDefinition definition : EventDefinitions.of(node,
        declarations)) {
      ofDefinition(definition, declarations)
          .ifPresent(message -> sent.add(new RunStep.SentMessage(
              message.name(), message.payload(),
              RunEventCompiler.payloadMappings(
                  node, definition.id(), message.payload()))));
    }
    return sent;
  }

  /**
   * As que a espera por evento ou a tarefa de recebimento espera, e as que
   * disparam o Início.
   */
  static List<RunStep.Catch> awaitedBy(Node node, Declarations declarations,
      Semantics semantics) {
    if (!semantics.runsMessageEvents()) {
      return List.of();
    }
    return switch (node.kind()) {
      case RECEIVE_TASK -> receivedByTask(node, declarations);
      case START, WAIT_EVENT -> catchesOf(node, declarations);
      default -> List.of();
    };
  }

  private static List<RunStep.Catch> receivedByTask(Node node,
      Declarations declarations) {
    return ofTask(node, declarations)
        .map(message -> List.of(new RunStep.Catch(null, message.name(),
            MessageTasks.outputKeyOf(node).orElse(null), message.payload())))
        .orElse(List.of());
  }

  /** As que o Início, a espera ou a borda captura, as das definições dele. */
  static List<RunStep.Catch> catchesOf(Node node, Declarations declarations) {
    List<RunStep.Catch> catches = new ArrayList<>();
    for (EventDefinition definition : EventDefinitions.of(node,
        declarations)) {
      ofDefinition(definition, declarations)
          .ifPresent(message -> catches.add(new RunStep.Catch(definition.id(),
              message.name(),
              RunEventCompiler.capturedKey(node, definition.id()),
              message.payload())));
    }
    return catches;
  }

  private static Optional<Usable> ofTask(Node node,
      Declarations declarations) {
    return MessageTasks.messageOf(node, declarations)
        .flatMap(message -> usable(message, declarations));
  }

  private static Optional<Usable> ofDefinition(EventDefinition definition,
      Declarations declarations) {
    return declarations.messageOf(definition)
        .flatMap(message -> usable(message, declarations));
  }

  private static Optional<Usable> usable(MessageDeclaration message,
      Declarations declarations) {
    String name = RunStep.filled(message.name());
    if (name == null) {
      return Optional.empty();
    }
    return Optional.of(new Usable(name, declarations.structureOf(message)
        .map(ItemDeclaration::fields).orElse(List.of())));
  }
}
