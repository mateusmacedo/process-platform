package dev.processplatform.process.document;

import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.SoapBinding;

/**
 * Lê e grava o vínculo SOAP de uma operação, com a mesma leitura estrita do
 * {@link DeclarationReader}: só nome e lugar, e nenhum membro de valor.
 */
final class SoapBindingJson {

  private static final String VERSION = "version";
  private static final String ACTION = "action";
  private static final String INPUT = "input";
  private static final String OUTPUT = "output";
  private static final String FAULTS = "faults";
  private static final String ELEMENT = "element";
  private static final String PARTS = "parts";
  private static final String PATH = "path";
  private static final String NAME = "name";
  private static final String NAMESPACE = "namespace";
  private static final String ERROR_REF = "errorRef";
  private static final Set<String> MEMBERS = Set.of(VERSION, ACTION, INPUT,
      OUTPUT, FAULTS);
  private static final Set<String> MESSAGE_MEMBERS = Set.of(ELEMENT, PARTS);
  private static final Set<String> PART_MEMBERS = Set.of(PATH, NAME,
      NAMESPACE);
  private static final Set<String> ELEMENT_MEMBERS = Set.of(NAME, NAMESPACE);
  private static final Set<String> FAULT_MEMBERS = Set.of(ERROR_REF, ELEMENT);

  private SoapBindingJson() {
  }

  static SoapBinding read(JsonNode json, DocumentPath path) {
    JsonNode soap = DeclarationReader.closed(json, path, MEMBERS);
    DocumentPath versionPath = path.member(VERSION);
    JsonNode output = soap.get(OUTPUT);
    return new SoapBinding(
        SoapBinding.Version.fromValue(versionPath.text(soap.get(VERSION)))
            .orElseThrow(versionPath::refusal),
        path.member(ACTION).optionalText(soap.get(ACTION)),
        message(soap.get(INPUT), path.member(INPUT)),
        DocumentPath.isAbsent(output)
            ? null
            : message(output, path.member(OUTPUT)),
        ServiceContractReader.each(soap.get(FAULTS), path.member(FAULTS),
            SoapBindingJson::fault));
  }

  private static SoapBinding.Message message(JsonNode json,
      DocumentPath path) {
    JsonNode message = DeclarationReader.closed(json, path, MESSAGE_MEMBERS);
    return new SoapBinding.Message(
        element(message.get(ELEMENT), path.member(ELEMENT)),
        ServiceContractReader.each(message.get(PARTS), path.member(PARTS),
            SoapBindingJson::part));
  }

  private static SoapBinding.Part part(JsonNode json, DocumentPath path) {
    JsonNode part = DeclarationReader.closed(json, path, PART_MEMBERS);
    return new SoapBinding.Part(path.member(PATH).text(part.get(PATH)),
        elementName(part, path));
  }

  private static SoapBinding.Fault fault(JsonNode json, DocumentPath path) {
    JsonNode fault = DeclarationReader.closed(json, path, FAULT_MEMBERS);
    return new SoapBinding.Fault(
        path.member(ERROR_REF).text(fault.get(ERROR_REF)),
        element(fault.get(ELEMENT), path.member(ELEMENT)));
  }

  private static SoapBinding.ElementName element(JsonNode json,
      DocumentPath path) {
    return elementName(DeclarationReader.closed(json, path, ELEMENT_MEMBERS),
        path);
  }

  private static SoapBinding.ElementName elementName(JsonNode json,
      DocumentPath path) {
    return new SoapBinding.ElementName(path.member(NAME).text(json.get(NAME)),
        path.member(NAMESPACE).optionalText(json.get(NAMESPACE)));
  }

  static ObjectNode write(SoapBinding soap) {
    ObjectNode written = DocumentWriter.JSON.objectNode();
    written.put(VERSION, soap.version().value());
    DocumentWriter.putOrRemove(written, ACTION, soap.action());
    written.set(INPUT, message(soap.input()));
    if (soap.output() != null) {
      written.set(OUTPUT, message(soap.output()));
    }
    ArrayNode faults = written.putArray(FAULTS);
    for (SoapBinding.Fault fault : soap.faults()) {
      faults.addObject().put(ERROR_REF, fault.errorRef()).set(ELEMENT,
          element(fault.element()));
    }
    return written;
  }

  private static ObjectNode message(SoapBinding.Message message) {
    ObjectNode written = DocumentWriter.JSON.objectNode();
    written.set(ELEMENT, element(message.element()));
    ArrayNode parts = written.putArray(PARTS);
    for (SoapBinding.Part part : message.parts()) {
      ObjectNode item = element(part.element());
      item.put(PATH, part.path());
      parts.add(item);
    }
    return written;
  }

  private static ObjectNode element(SoapBinding.ElementName element) {
    ObjectNode written = DocumentWriter.JSON.objectNode();
    written.put(NAME, element.name());
    DocumentWriter.putOrRemove(written, NAMESPACE, element.namespace());
    return written;
  }
}
