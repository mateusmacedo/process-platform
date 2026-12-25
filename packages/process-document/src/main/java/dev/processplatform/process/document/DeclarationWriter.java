package dev.processplatform.process.document;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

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
 * Escreve as definições do processo e as definições de evento por cima das que
 * o documento já trazia, achadas pelo id, no formato que o
 * {@link DeclarationReader} lê.
 */
final class DeclarationWriter {

  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static final String PROPERTIES = "properties";
  private static final String FORMAT = "format";
  private static final String ENUM = "enum";
  private static final String TITLE = "title";
  private static final String ESCALATIONS = "escalations";
  private static final String SIGNALS = "signals";
  private static final String STRUCTURE = "structure";
  private static final String STRUCTURE_REF = "structureRef";

  private DeclarationWriter() {
  }

  static ObjectNode write(Declarations declarations, JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    written.put("typeLanguage", Declarations.TYPE_LANGUAGE);
    Map<String, JsonNode> items = DocumentWriter
        .byId(written.get("itemDefinitions"));
    ArrayNode itemsWritten = written.putArray("itemDefinitions");
    for (ItemDeclaration item : declarations.itemDefinitions()) {
      itemsWritten.add(item(item, items.get(item.id())));
    }
    Map<String, JsonNode> errors = DocumentWriter.byId(written.get("errors"));
    ArrayNode errorsWritten = written.putArray("errors");
    for (ErrorDeclaration error : declarations.errors()) {
      errorsWritten.add(error(error, errors.get(error.id())));
    }
    Map<String, JsonNode> events = DocumentWriter
        .byId(written.get("eventDefinitions"));
    ArrayNode eventsWritten = written.putArray("eventDefinitions");
    for (EventDefinition definition : declarations.eventDefinitions()) {
      eventsWritten
          .add(eventDefinition(definition, events.get(definition.id())));
    }
    writeEscalations(written, declarations.escalations());
    writeSignals(written, declarations.signals());
    MessageDeclarationWriter.write(written, declarations.messages());
    InterfaceDeclarationWriter.write(written, declarations);
    CorrelationDeclarationWriter.write(written, declarations);
    CollaborationWriter.write(written, declarations.collaboration());
    return written;
  }

  /**
   * WHY: sem escalações, o membro não é criado, para o documento que não o
   * trazia voltar igual.
   */
  private static void writeEscalations(ObjectNode written,
      List<EscalationDeclaration> escalations) {
    Map<String, JsonNode> old = DocumentWriter
        .byId(written.get(ESCALATIONS));
    if (escalations.isEmpty() && !written.has(ESCALATIONS)) {
      return;
    }
    ArrayNode escalationsWritten = written.putArray(ESCALATIONS);
    for (EscalationDeclaration escalation : escalations) {
      escalationsWritten
          .add(escalation(escalation, old.get(escalation.id())));
    }
  }

  /**
   * WHY: sem sinais, o membro não é criado, para o documento que não o trazia
   * voltar igual.
   */
  private static void writeSignals(ObjectNode written,
      List<SignalDeclaration> signals) {
    Map<String, JsonNode> old = DocumentWriter.byId(written.get(SIGNALS));
    if (signals.isEmpty() && !written.has(SIGNALS)) {
      return;
    }
    ArrayNode signalsWritten = written.putArray(SIGNALS);
    for (SignalDeclaration signal : signals) {
      signalsWritten.add(signal(signal, old.get(signal.id())));
    }
  }

  static ObjectNode eventDefinition(EventDefinition definition,
      JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    written.put("id", definition.id());
    written.put("type", definition.type().value());
    switch (definition) {
      case EventDefinition.ErrorDefinition error ->
        DocumentWriter.putOrRemove(written, "errorRef", error.errorRef());
      case EventDefinition.EscalationDefinition escalation -> DocumentWriter
          .putOrRemove(written, "escalationRef", escalation.escalationRef());
      case EventDefinition.SignalDefinition signal -> DocumentWriter
          .putOrRemove(written, "signalRef", signal.signalRef());
      case EventDefinition.MessageDefinition message -> {
        DocumentWriter.putOrRemove(written, "messageRef",
            message.messageRef());
        DocumentWriter.putOrRemove(written, "operationRef",
            message.operationRef());
      }
      case EventDefinition.TimerDefinition timer ->
        TimerDefinitionJson.write(timer, written);
    }
    baseElement(written, definition);
    return written;
  }

  private static ObjectNode item(ItemDeclaration item, JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    written.put("id", item.id());
    written.put("kind", item.kind().value());
    written.put("collection", item.collection());
    if (item.structure() == null) {
      written.remove(STRUCTURE);
    } else {
      written.set(STRUCTURE,
          structure(item.structure(), written.get(STRUCTURE)));
    }
    baseElement(written, item);
    return written;
  }

  private static ObjectNode structure(ItemDeclaration.Structure structure,
      JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    written.put("type", "object");
    ObjectNode old = DocumentWriter.copyOf(written.get(PROPERTIES));
    ObjectNode properties = written.putObject(PROPERTIES);
    ArrayNode required = DocumentWriter.JSON.arrayNode();
    for (ActivityField field : structure.properties()) {
      properties.set(field.name(), property(field, old.get(field.name())));
      if (field.required()) {
        required.add(field.name());
      }
    }
    if (required.isEmpty()) {
      written.remove("required");
    } else {
      written.set("required", required);
    }
    return written;
  }

  private static ObjectNode property(ActivityField field, JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    written.put("type", schemaType(field.type()));
    DocumentWriter.putOrRemove(written, TITLE,
        field.title().isEmpty() ? null : field.title());
    DocumentWriter.putOrRemove(written, FORMAT,
        field.type() == ActivityField.Type.DATE ? "date" : null);
    if (field.type() == ActivityField.Type.CHOICE) {
      written.set(ENUM, texts(field.options()));
    } else {
      written.remove(ENUM);
    }
    return written;
  }

  private static String schemaType(ActivityField.Type type) {
    return switch (type) {
      case TEXT, DATE, CHOICE -> "string";
      case NUMBER -> "number";
      case BOOLEAN -> "boolean";
    };
  }

  private static ObjectNode error(ErrorDeclaration error, JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    written.put("id", error.id());
    written.put("name", error.name());
    DocumentWriter.putOrRemove(written, "errorCode", error.errorCode());
    DocumentWriter.putOrRemove(written, STRUCTURE_REF, error.structureRef());
    baseElement(written, error);
    return written;
  }

  private static ObjectNode signal(SignalDeclaration signal,
      JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    written.put("id", signal.id());
    written.put("name", signal.name());
    DocumentWriter.putOrRemove(written, STRUCTURE_REF, signal.structureRef());
    baseElement(written, signal);
    return written;
  }

  private static ObjectNode escalation(EscalationDeclaration escalation,
      JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    written.put("id", escalation.id());
    written.put("name", escalation.name());
    DocumentWriter.putOrRemove(written, "escalationCode",
        escalation.escalationCode());
    DocumentWriter.putOrRemove(written, STRUCTURE_REF,
        escalation.structureRef());
    baseElement(written, escalation);
    return written;
  }

  static void baseElement(ObjectNode target, BaseElement element) {
    if (element.documentation().isEmpty()) {
      target.remove("documentation");
    } else {
      ArrayNode documented = target.putArray("documentation");
      for (Documentation entry : element.documentation()) {
        ObjectNode written = documented.addObject().put("text", entry.text());
        if (!Documentation.PLAIN_TEXT.equals(entry.textFormat())) {
          written.put("textFormat", entry.textFormat());
        }
      }
    }
    if (element.extensionElements().isEmpty()) {
      target.remove("extensionElements");
    } else {
      target.set("extensionElements",
          MAPPER.valueToTree(element.extensionElements()));
    }
  }

  static ArrayNode texts(List<String> texts) {
    ArrayNode written = DocumentWriter.JSON.arrayNode();
    for (String text : texts) {
      written.add(text);
    }
    return written;
  }
}
