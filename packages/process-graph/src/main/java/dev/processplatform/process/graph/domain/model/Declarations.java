package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Optional;

/**
 * As definições do processo, o que o {@code Definitions} do BPMN contém além
 * do fluxo: estruturas de dados, erros, escalações, sinais, mensagens,
 * propriedades, chaves e assinaturas de correlação, interfaces de serviço,
 * colaboração e definições de evento reutilizáveis. Ficam no documento do
 * processo, na versão publicada, só no nível de cima.
 *
 * <p>
 * NOTE: {@code supportedInterfaceRefs} diz que interfaces o próprio processo
 * oferece a quem o chama; é só declaração, e não muda a execução. A
 * colaboração sem conteúdo conta como nenhuma: o processo que não diz com quem
 * conversa continua sem o membro. {@code endPoints} e {@code serviceContracts}
 * são o ponto de acesso e o contrato de cada serviço importado de um arquivo.
 */
public record Declarations(List<ItemDeclaration> itemDefinitions,
    List<ErrorDeclaration> errors, List<EventDefinition> eventDefinitions,
    List<EscalationDeclaration> escalations, List<SignalDeclaration> signals,
    List<MessageDeclaration> messages,
    List<CorrelationProperty> correlationProperties,
    List<CorrelationKey> correlationKeys,
    List<CorrelationSubscription> correlationSubscriptions,
    List<InterfaceDeclaration> interfaces,
    List<String> supportedInterfaceRefs,
    Optional<Collaboration> collaboration,
    List<EndPointDeclaration> endPoints,
    List<ServiceContract> serviceContracts) {

  /**
   * A linguagem das estruturas ({@code typeLanguage} do BPMN) que o documento
   * grava (ADR 0035).
   */
  public static final String TYPE_LANGUAGE = "https://json-schema.org/draft/2020-12/schema";

  private static final Declarations EMPTY = new Declarations(List.of(),
      List.of(), List.of());

  public Declarations {
    itemDefinitions = List.copyOf(itemDefinitions);
    errors = List.copyOf(errors);
    eventDefinitions = List.copyOf(eventDefinitions);
    escalations = List.copyOf(escalations);
    signals = List.copyOf(signals);
    messages = List.copyOf(messages);
    correlationProperties = List.copyOf(correlationProperties);
    correlationKeys = List.copyOf(correlationKeys);
    correlationSubscriptions = List.copyOf(correlationSubscriptions);
    interfaces = List.copyOf(interfaces);
    supportedInterfaceRefs = List.copyOf(supportedInterfaceRefs);
    collaboration = collaboration.filter(Collaboration::hasContent);
    endPoints = List.copyOf(endPoints);
    serviceContracts = List.copyOf(serviceContracts);
  }

  /** As definições de um processo sem contrato importado. */
  public Declarations(List<ItemDeclaration> itemDefinitions,
      List<ErrorDeclaration> errors, List<EventDefinition> eventDefinitions,
      List<EscalationDeclaration> escalations, List<SignalDeclaration> signals,
      List<MessageDeclaration> messages,
      List<CorrelationProperty> correlationProperties,
      List<CorrelationKey> correlationKeys,
      List<CorrelationSubscription> correlationSubscriptions,
      List<InterfaceDeclaration> interfaces,
      List<String> supportedInterfaceRefs,
      Optional<Collaboration> collaboration) {
    this(itemDefinitions, errors, eventDefinitions, escalations, signals,
        messages, correlationProperties, correlationKeys,
        correlationSubscriptions, interfaces, supportedInterfaceRefs,
        collaboration, List.of(), List.of());
  }

  /** As definições de um processo sem colaboração. */
  public Declarations(List<ItemDeclaration> itemDefinitions,
      List<ErrorDeclaration> errors, List<EventDefinition> eventDefinitions,
      List<EscalationDeclaration> escalations, List<SignalDeclaration> signals,
      List<MessageDeclaration> messages,
      List<CorrelationProperty> correlationProperties,
      List<CorrelationKey> correlationKeys,
      List<CorrelationSubscription> correlationSubscriptions,
      List<InterfaceDeclaration> interfaces,
      List<String> supportedInterfaceRefs) {
    this(itemDefinitions, errors, eventDefinitions, escalations, signals,
        messages, correlationProperties, correlationKeys,
        correlationSubscriptions, interfaces, supportedInterfaceRefs,
        Optional.empty());
  }

  /** As definições de um processo sem interface de serviço. */
  public Declarations(List<ItemDeclaration> itemDefinitions,
      List<ErrorDeclaration> errors, List<EventDefinition> eventDefinitions,
      List<EscalationDeclaration> escalations, List<SignalDeclaration> signals,
      List<MessageDeclaration> messages,
      List<CorrelationProperty> correlationProperties,
      List<CorrelationKey> correlationKeys,
      List<CorrelationSubscription> correlationSubscriptions) {
    this(itemDefinitions, errors, eventDefinitions, escalations, signals,
        messages, correlationProperties, correlationKeys,
        correlationSubscriptions, List.of(), List.of());
  }

  /** As definições de um processo sem assinatura de correlação. */
  public Declarations(List<ItemDeclaration> itemDefinitions,
      List<ErrorDeclaration> errors, List<EventDefinition> eventDefinitions,
      List<EscalationDeclaration> escalations, List<SignalDeclaration> signals,
      List<MessageDeclaration> messages,
      List<CorrelationProperty> correlationProperties,
      List<CorrelationKey> correlationKeys) {
    this(itemDefinitions, errors, eventDefinitions, escalations, signals,
        messages, correlationProperties, correlationKeys, List.of());
  }

  /** As definições de um processo sem correlação por chave. */
  public Declarations(List<ItemDeclaration> itemDefinitions,
      List<ErrorDeclaration> errors, List<EventDefinition> eventDefinitions,
      List<EscalationDeclaration> escalations, List<SignalDeclaration> signals,
      List<MessageDeclaration> messages) {
    this(itemDefinitions, errors, eventDefinitions, escalations, signals,
        messages, List.of(), List.of());
  }

  /** As definições de um processo sem mensagens. */
  public Declarations(List<ItemDeclaration> itemDefinitions,
      List<ErrorDeclaration> errors, List<EventDefinition> eventDefinitions,
      List<EscalationDeclaration> escalations,
      List<SignalDeclaration> signals) {
    this(itemDefinitions, errors, eventDefinitions, escalations, signals,
        List.of());
  }

  /** As definições de um processo sem sinais. */
  public Declarations(List<ItemDeclaration> itemDefinitions,
      List<ErrorDeclaration> errors, List<EventDefinition> eventDefinitions,
      List<EscalationDeclaration> escalations) {
    this(itemDefinitions, errors, eventDefinitions, escalations, List.of());
  }

  /** As definições de um processo sem escalações. */
  public Declarations(List<ItemDeclaration> itemDefinitions,
      List<ErrorDeclaration> errors, List<EventDefinition> eventDefinitions) {
    this(itemDefinitions, errors, eventDefinitions, List.of());
  }

  public static Declarations empty() {
    return EMPTY;
  }

  public boolean isEmpty() {
    return itemDefinitions.isEmpty() && errors.isEmpty()
        && eventDefinitions.isEmpty() && escalations.isEmpty()
        && signals.isEmpty() && messages.isEmpty()
        && correlationProperties.isEmpty() && correlationKeys.isEmpty()
        && correlationSubscriptions.isEmpty() && interfaces.isEmpty()
        && supportedInterfaceRefs.isEmpty() && collaboration.isEmpty()
        && endPoints.isEmpty() && serviceContracts.isEmpty();
  }

  public Optional<ItemDeclaration> item(String id) {
    return find(itemDefinitions, id);
  }

  public Optional<ErrorDeclaration> error(String id) {
    return find(errors, id);
  }

  public Optional<EscalationDeclaration> escalation(String id) {
    return find(escalations, id);
  }

  public Optional<SignalDeclaration> signal(String id) {
    return find(signals, id);
  }

  public Optional<MessageDeclaration> message(String id) {
    return find(messages, id);
  }

  public Optional<CorrelationProperty> correlationProperty(String id) {
    return find(correlationProperties, id);
  }

  public Optional<CorrelationKey> correlationKey(String id) {
    return find(correlationKeys, id);
  }

  public Optional<InterfaceDeclaration> declaredInterface(String id) {
    return find(interfaces, id);
  }

  /** A operação com o id, em qualquer interface declarada. */
  public Optional<OperationDeclaration> operation(String id) {
    return interfaces.stream()
        .flatMap(declared -> declared.operations().stream())
        .filter(operation -> operation.id().equals(id)).findFirst();
  }

  public Optional<EndPointDeclaration> endPoint(String id) {
    return find(endPoints, id);
  }

  public Optional<ServiceContract> serviceContract(String id) {
    return find(serviceContracts, id);
  }

  /** O contrato que tem o vínculo da operação, vazio sem um declarado. */
  public Optional<ServiceContract> contractOf(OperationDeclaration operation) {
    return serviceContracts.stream()
        .filter(contract -> contract.bindingOf(operation).isPresent())
        .findFirst();
  }

  /** Como a operação chama o serviço, vazio sem um vínculo declarado. */
  public Optional<ServiceBinding> bindingOf(OperationDeclaration operation) {
    return contractOf(operation)
        .flatMap(contract -> contract.bindingOf(operation));
  }

  public Optional<EventDefinition> eventDefinition(String id) {
    return find(eventDefinitions, id);
  }

  /** O erro que a definição refere, vazio sem referência declarada. */
  public Optional<ErrorDeclaration> errorOf(EventDefinition definition) {
    return switch (definition) {
      case EventDefinition.ErrorDefinition error ->
        Optional.ofNullable(error.errorRef()).flatMap(this::error);
      case EventDefinition.EscalationDefinition escalation -> Optional.empty();
      case EventDefinition.SignalDefinition signal -> Optional.empty();
      case EventDefinition.MessageDefinition message -> Optional.empty();
      case EventDefinition.TimerDefinition timer -> Optional.empty();
      case EventDefinition.TerminateDefinition terminate -> Optional.empty();
    };
  }

  /** A escalação que a definição refere, vazio sem referência declarada. */
  public Optional<EscalationDeclaration> escalationOf(
      EventDefinition definition) {
    return switch (definition) {
      case EventDefinition.ErrorDefinition error -> Optional.empty();
      case EventDefinition.EscalationDefinition escalation -> Optional
          .ofNullable(escalation.escalationRef()).flatMap(this::escalation);
      case EventDefinition.SignalDefinition signal -> Optional.empty();
      case EventDefinition.MessageDefinition message -> Optional.empty();
      case EventDefinition.TimerDefinition timer -> Optional.empty();
      case EventDefinition.TerminateDefinition terminate -> Optional.empty();
    };
  }

  /** O sinal que a definição refere, vazio sem referência declarada. */
  public Optional<SignalDeclaration> signalOf(EventDefinition definition) {
    return switch (definition) {
      case EventDefinition.ErrorDefinition error -> Optional.empty();
      case EventDefinition.EscalationDefinition escalation -> Optional.empty();
      case EventDefinition.SignalDefinition signal ->
        Optional.ofNullable(signal.signalRef()).flatMap(this::signal);
      case EventDefinition.MessageDefinition message -> Optional.empty();
      case EventDefinition.TimerDefinition timer -> Optional.empty();
      case EventDefinition.TerminateDefinition terminate -> Optional.empty();
    };
  }

  /** A mensagem que a definição refere, vazio sem referência declarada. */
  public Optional<MessageDeclaration> messageOf(EventDefinition definition) {
    return definition instanceof EventDefinition.MessageDefinition message
        ? Optional.ofNullable(message.messageRef()).flatMap(this::message)
        : Optional.empty();
  }

  /** A estrutura da carga da mensagem, vazia sem {@code itemRef} declarado. */
  public Optional<ItemDeclaration> structureOf(MessageDeclaration message) {
    return Optional.ofNullable(message.itemRef()).flatMap(this::item);
  }

  /** Os campos da carga da mensagem com o id, nenhum sem ela declarada. */
  public List<ItemField> messageFields(String messageRef) {
    return message(messageRef).flatMap(this::structureOf)
        .map(ItemDeclaration::fields).orElse(List.of());
  }

  /**
   * A estrutura da carga que a definição leva, vazia sem erro, escalação, sinal
   * ou mensagem declarados ou sem a referência deles à estrutura.
   */
  public Optional<ItemDeclaration> structureOf(EventDefinition definition) {
    Optional<String> ref = switch (definition) {
      case EventDefinition.ErrorDefinition error ->
        errorOf(definition).map(ErrorDeclaration::structureRef);
      case EventDefinition.EscalationDefinition escalation ->
        escalationOf(definition).map(EscalationDeclaration::structureRef);
      case EventDefinition.SignalDefinition signal ->
        signalOf(definition).map(SignalDeclaration::structureRef);
      case EventDefinition.MessageDefinition message ->
        messageOf(definition).map(MessageDeclaration::itemRef);
      case EventDefinition.TimerDefinition timer -> Optional.empty();
      case EventDefinition.TerminateDefinition terminate -> Optional.empty();
    };
    return ref.flatMap(this::item);
  }

  /** As mesmas definições, com a colaboração dada. */
  public Declarations withCollaboration(Collaboration newCollaboration) {
    return new Declarations(itemDefinitions, errors, eventDefinitions,
        escalations, signals, messages, correlationProperties, correlationKeys,
        correlationSubscriptions, interfaces, supportedInterfaceRefs,
        Optional.of(newCollaboration), endPoints, serviceContracts);
  }

  private static <T extends BaseElement> Optional<T> find(List<T> elements,
      String id) {
    for (T element : elements) {
      if (element.id().equals(id)) {
        return Optional.of(element);
      }
    }
    return Optional.empty();
  }
}
