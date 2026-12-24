package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Optional;

/**
 * As definições do processo, o que o {@code Definitions} do BPMN contém além
 * do fluxo: estruturas de dados, erros, escalações e definições de evento
 * reutilizáveis.
 * Ficam no documento do processo, na versão publicada, só no nível de cima.
 */
public record Declarations(List<ItemDeclaration> itemDefinitions,
    List<ErrorDeclaration> errors, List<EventDefinition> eventDefinitions,
    List<EscalationDeclaration> escalations) {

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
        && eventDefinitions.isEmpty() && escalations.isEmpty();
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

  public Optional<EventDefinition> eventDefinition(String id) {
    return find(eventDefinitions, id);
  }

  /** O erro que a definição refere, vazio sem referência declarada. */
  public Optional<ErrorDeclaration> errorOf(EventDefinition definition) {
    return switch (definition) {
      case EventDefinition.ErrorDefinition error ->
        Optional.ofNullable(error.errorRef()).flatMap(this::error);
      case EventDefinition.EscalationDefinition escalation -> Optional.empty();
    };
  }

  /** A escalação que a definição refere, vazio sem referência declarada. */
  public Optional<EscalationDeclaration> escalationOf(
      EventDefinition definition) {
    return switch (definition) {
      case EventDefinition.ErrorDefinition error -> Optional.empty();
      case EventDefinition.EscalationDefinition escalation -> Optional
          .ofNullable(escalation.escalationRef()).flatMap(this::escalation);
    };
  }

  /**
   * A estrutura da carga que a definição leva, vazia sem erro ou escalação
   * declarados ou sem {@code structureRef}.
   */
  public Optional<ItemDeclaration> structureOf(EventDefinition definition) {
    Optional<String> ref = switch (definition) {
      case EventDefinition.ErrorDefinition error ->
        errorOf(definition).map(ErrorDeclaration::structureRef);
      case EventDefinition.EscalationDefinition escalation ->
        escalationOf(definition).map(EscalationDeclaration::structureRef);
    };
    return ref.flatMap(this::item);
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
