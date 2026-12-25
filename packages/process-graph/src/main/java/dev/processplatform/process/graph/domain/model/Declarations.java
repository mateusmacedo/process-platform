package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Optional;

/**
 * As definições do processo, o que o {@code Definitions} do BPMN contém além
 * do fluxo: estruturas de dados, erros, escalações, sinais e definições de
 * evento reutilizáveis.
 * Ficam no documento do processo, na versão publicada, só no nível de cima.
 *
 * <p>
 * NOTE: a colaboração sem conteúdo conta como nenhuma: o processo que não diz
 * com quem conversa continua sem o membro.
 */
public record Declarations(List<ItemDeclaration> itemDefinitions,
    List<ErrorDeclaration> errors, List<EventDefinition> eventDefinitions,
    List<EscalationDeclaration> escalations, List<SignalDeclaration> signals,
    Optional<Collaboration> collaboration) {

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
    collaboration = collaboration.filter(Collaboration::hasContent);
  }

  /** As definições de um processo sem colaboração. */
  public Declarations(List<ItemDeclaration> itemDefinitions,
      List<ErrorDeclaration> errors, List<EventDefinition> eventDefinitions,
      List<EscalationDeclaration> escalations,
      List<SignalDeclaration> signals) {
    this(itemDefinitions, errors, eventDefinitions, escalations, signals,
        Optional.empty());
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
        && signals.isEmpty() && collaboration.isEmpty();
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
    };
  }

  /** O sinal que a definição refere, vazio sem referência declarada. */
  public Optional<SignalDeclaration> signalOf(EventDefinition definition) {
    return switch (definition) {
      case EventDefinition.ErrorDefinition error -> Optional.empty();
      case EventDefinition.EscalationDefinition escalation -> Optional.empty();
      case EventDefinition.SignalDefinition signal ->
        Optional.ofNullable(signal.signalRef()).flatMap(this::signal);
    };
  }

  /**
   * A estrutura da carga que a definição leva, vazia sem erro, escalação ou
   * sinal declarados ou sem {@code structureRef}.
   */
  public Optional<ItemDeclaration> structureOf(EventDefinition definition) {
    Optional<String> ref = switch (definition) {
      case EventDefinition.ErrorDefinition error ->
        errorOf(definition).map(ErrorDeclaration::structureRef);
      case EventDefinition.EscalationDefinition escalation ->
        escalationOf(definition).map(EscalationDeclaration::structureRef);
      case EventDefinition.SignalDefinition signal ->
        signalOf(definition).map(SignalDeclaration::structureRef);
    };
    return ref.flatMap(this::item);
  }

  /** As mesmas definições, com a colaboração dada. */
  public Declarations withCollaboration(Collaboration newCollaboration) {
    return new Declarations(itemDefinitions, errors, eventDefinitions,
        escalations, signals, Optional.of(newCollaboration));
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
