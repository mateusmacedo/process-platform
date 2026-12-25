package dev.processplatform.process.graph.domain.model;

import java.util.Optional;

/**
 * A operação que um nó ou uma definição de mensagem refere, e a que vale
 * quando o desenho não escolhe uma: toda atividade do catálogo é uma operação
 * da interface {@link #CATALOG_INTERFACE}, e toda mensagem declarada tem uma
 * operação na interface {@link #PLATFORM_INTERFACE}, que a própria plataforma
 * executa (ADR 0044).
 *
 * <p>
 * NOTE: o id diz de onde a operação vem. A forma {@code <nome>.v<versão>}, a
 * mesma de {@link ActivityRef}, é reservada às interfaces e às operações
 * embutidas, e por isso nenhuma declaração a usa.
 */
public final class OperationRefs {

  /** A interface embutida das atividades do catálogo. */
  public static final String CATALOG_INTERFACE = "catalog.activities.v1";
  /** A interface embutida que envia e recebe as mensagens declaradas. */
  public static final String PLATFORM_INTERFACE = "platform.messages.v1";

  private static final String MESSAGE_PREFIX = "platform.message.";
  private static final String MESSAGE_SUFFIX = ".v1";

  /** De onde a operação vem. */
  public enum Origin {
    /** De uma interface declarada no processo. */
    DECLARED,
    /** De uma atividade do catálogo. */
    CATALOG,
    /** Da plataforma, para uma mensagem declarada. */
    PLATFORM
  }

  private OperationRefs() {
  }

  public static Origin originOf(String operationRef) {
    if (messageOf(operationRef).isPresent()) {
      return Origin.PLATFORM;
    }
    return ActivityRef.parse(operationRef).isPresent()
        ? Origin.CATALOG
        : Origin.DECLARED;
  }

  /** O id que uma interface ou uma operação declarada não pode usar. */
  public static boolean isReserved(String id) {
    return originOf(id) != Origin.DECLARED;
  }

  /** A operação da plataforma para a mensagem com o id. */
  public static String ofMessage(String messageId) {
    return MESSAGE_PREFIX + messageId + MESSAGE_SUFFIX;
  }

  /** O id da mensagem de uma operação da plataforma, vazio nas demais. */
  public static Optional<String> messageOf(String operationRef) {
    boolean ofPlatform = operationRef.startsWith(MESSAGE_PREFIX)
        && operationRef.endsWith(MESSAGE_SUFFIX) && operationRef
            .length() > MESSAGE_PREFIX.length() + MESSAGE_SUFFIX.length();
    return ofPlatform
        ? Optional.of(operationRef.substring(MESSAGE_PREFIX.length(),
            operationRef.length() - MESSAGE_SUFFIX.length()))
        : Optional.empty();
  }

  /**
   * A operação que a pessoa escolheu no nó; vazio sem escolha e no tipo de nó
   * que não chama operação.
   */
  public static Optional<String> chosenBy(Node node) {
    return node.type().uses(NodeField.OPERATION_REF)
        ? Optional.ofNullable(
            RunStep.filled(node.data().text(NodeField.OPERATION_REF)))
        : Optional.empty();
  }

  /** A operação escolhida no nó, quando é a de uma interface do processo. */
  public static Optional<String> declaredBy(Node node) {
    return chosenBy(node).filter(ref -> originOf(ref) == Origin.DECLARED);
  }

  /** A operação que a pessoa escolheu na definição, vazio sem escolha. */
  public static Optional<String> chosenBy(
      EventDefinition.MessageDefinition definition) {
    return Optional.ofNullable(RunStep.filled(definition.operationRef()));
  }

  /**
   * A operação que vale no nó: a escolhida, a da plataforma para a mensagem
   * dele ou a da atividade; vazio no nó que não chama uma.
   */
  public static Optional<String> inForce(Node node) {
    return chosenBy(node)
        .or(() -> MessageTasks.messageRefOf(node).map(OperationRefs::ofMessage))
        .or(() -> activityOperationOf(node));
  }

  private static Optional<String> activityOperationOf(Node node) {
    return ActivityBlocks.isActivityBlock(node)
        ? ActivityBlocks.activityOf(node).map(ActivityRef::text)
        : Optional.empty();
  }

  /**
   * A operação que vale na definição: a escolhida ou a da plataforma para a
   * mensagem dela; vazio sem mensagem.
   */
  public static Optional<String> inForce(
      EventDefinition.MessageDefinition definition) {
    return chosenBy(definition).or(() -> Optional
        .ofNullable(RunStep.filled(definition.messageRef()))
        .map(OperationRefs::ofMessage));
  }
}
