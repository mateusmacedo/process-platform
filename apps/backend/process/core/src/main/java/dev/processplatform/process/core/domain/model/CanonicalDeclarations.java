package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.CanonicalGraph.array;
import static dev.processplatform.process.core.domain.model.CanonicalGraph.number;
import static dev.processplatform.process.core.domain.model.CanonicalGraph.object;
import static dev.processplatform.process.core.domain.model.CanonicalGraph.putText;
import static dev.processplatform.process.core.domain.model.CanonicalGraph.string;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.BaseElement;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.Documentation;
import dev.processplatform.process.graph.domain.model.ErrorDeclaration;
import dev.processplatform.process.graph.domain.model.EscalationDeclaration;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.SignalDeclaration;

/**
 * A forma canônica das definições do processo, na mesma regra do
 * {@link CanonicalGraph}: membros em ordem do nome e listas na ordem do
 * documento.
 */
final class CanonicalDeclarations {

  private static final String STRUCTURE_REF = "structureRef";

  private CanonicalDeclarations() {
  }

  static String text(Declarations declarations) {
    List<String> items = new ArrayList<>();
    for (ItemDeclaration item : declarations.itemDefinitions()) {
      items.add(item(item));
    }
    List<String> errors = new ArrayList<>();
    for (ErrorDeclaration error : declarations.errors()) {
      errors.add(error(error));
    }
    List<String> events = new ArrayList<>();
    for (EventDefinition definition : declarations.eventDefinitions()) {
      events.add(eventDefinition(definition));
    }
    Map<String, String> members = new TreeMap<>();
    members.put("errors", array(errors));
    members.put("eventDefinitions", array(events));
    members.put("itemDefinitions", array(items));
    putEscalations(members, declarations.escalations());
    putSignals(members, declarations.signals());
    CanonicalMessages.put(members, declarations.messages());
    CanonicalCorrelations.put(members, declarations);
    CanonicalInterfaces.put(members, declarations);
    CanonicalCollaboration.put(members, declarations.collaboration());
    return object(members);
  }

  /**
   * WHY: sem escalações, o membro fica de fora, para o resumo das versões já
   * publicadas não mudar.
   */
  private static void putEscalations(Map<String, String> members,
      List<EscalationDeclaration> declared) {
    if (declared.isEmpty()) {
      return;
    }
    List<String> escalations = new ArrayList<>();
    for (EscalationDeclaration escalation : declared) {
      escalations.add(escalation(escalation));
    }
    members.put("escalations", array(escalations));
  }

  /**
   * WHY: sem sinais, o membro fica de fora, para o resumo das versões já
   * publicadas não mudar.
   */
  private static void putSignals(Map<String, String> members,
      List<SignalDeclaration> declared) {
    if (declared.isEmpty()) {
      return;
    }
    List<String> signals = new ArrayList<>();
    for (SignalDeclaration signal : declared) {
      signals.add(signal(signal));
    }
    members.put("signals", array(signals));
  }

  static String eventDefinition(EventDefinition definition) {
    Map<String, String> members = base(definition);
    members.put("type", string(definition.type().value()));
    switch (definition) {
      case EventDefinition.ErrorDefinition error ->
        putText(members, "errorRef", error.errorRef());
      case EventDefinition.EscalationDefinition escalation ->
        putText(members, "escalationRef", escalation.escalationRef());
      case EventDefinition.SignalDefinition signal ->
        putText(members, "signalRef", signal.signalRef());
      case EventDefinition.MessageDefinition message -> {
        putText(members, "messageRef", message.messageRef());
        putText(members, "operationRef", message.operationRef());
      }
      case EventDefinition.TimerDefinition timer -> {
        putText(members, "timeCycle", timer.timeCycle());
        putText(members, "timeDate", timer.timeDate());
        putText(members, "timeDuration", timer.timeDuration());
      }
    }
    return object(members);
  }

  private static String item(ItemDeclaration item) {
    Map<String, String> members = base(item);
    members.put("collection", String.valueOf(item.collection()));
    members.put("kind", string(item.kind().value()));
    if (item.structure() != null) {
      List<String> properties = new ArrayList<>();
      for (ActivityField field : item.properties()) {
        properties.add(property(field));
      }
      members.put("properties", array(properties));
    }
    return object(members);
  }

  private static String property(ActivityField field) {
    Map<String, String> members = new TreeMap<>();
    members.put("name", string(field.name()));
    List<String> options = new ArrayList<>();
    for (String option : field.options()) {
      options.add(string(option));
    }
    members.put("options", array(options));
    members.put("required", String.valueOf(field.required()));
    members.put("title", string(field.title()));
    members.put("type", string(field.type().stepFieldType()));
    return object(members);
  }

  private static String error(ErrorDeclaration error) {
    Map<String, String> members = base(error);
    putText(members, "errorCode", error.errorCode());
    members.put("name", string(error.name()));
    putText(members, STRUCTURE_REF, error.structureRef());
    return object(members);
  }

  private static String escalation(EscalationDeclaration escalation) {
    Map<String, String> members = base(escalation);
    putText(members, "escalationCode", escalation.escalationCode());
    members.put("name", string(escalation.name()));
    putText(members, STRUCTURE_REF, escalation.structureRef());
    return object(members);
  }

  private static String signal(SignalDeclaration signal) {
    Map<String, String> members = base(signal);
    members.put("name", string(signal.name()));
    putText(members, STRUCTURE_REF, signal.structureRef());
    return object(members);
  }

  static Map<String, String> base(BaseElement element) {
    Map<String, String> members = new TreeMap<>();
    putText(members, "id", element.id());
    if (!element.documentation().isEmpty()) {
      List<String> documented = new ArrayList<>();
      for (Documentation entry : element.documentation()) {
        documented.add(documentation(entry));
      }
      members.put("documentation", array(documented));
    }
    if (!element.extensionElements().isEmpty()) {
      members.put("extensionElements", value(element.extensionElements()));
    }
    return members;
  }

  private static String documentation(Documentation documentation) {
    Map<String, String> members = new TreeMap<>();
    members.put("text", string(documentation.text()));
    members.put("textFormat", string(documentation.textFormat()));
    return object(members);
  }

  private static String value(Object value) {
    if (value instanceof Map<?, ?> map) {
      Map<String, String> members = new TreeMap<>();
      map.forEach((name, item) -> members.put((String) name, value(item)));
      return object(members);
    }
    if (value instanceof List<?> list) {
      List<String> items = new ArrayList<>();
      for (Object item : list) {
        items.add(value(item));
      }
      return array(items);
    }
    if (value instanceof String text) {
      return string(text);
    }
    if (value instanceof Double amount) {
      return number(amount);
    }
    return String.valueOf(value);
  }
}
