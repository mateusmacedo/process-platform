package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.List;

/** As definições de um evento, na ordem em que valem. */
public final class EventDefinitions {

  private EventDefinitions() {
  }

  /**
   * As contidas no evento e depois as referidas, na ordem do documento; a
   * referência a uma definição que o processo não declara fica de fora.
   */
  public static List<EventDefinition> of(Node node,
      Declarations declarations) {
    List<EventDefinition> definitions = new ArrayList<>(
        node.data().eventDefinitions());
    for (String ref : node.data().eventDefinitionRefs()) {
      declarations.eventDefinition(ref).ifPresent(definitions::add);
    }
    return definitions;
  }
}
