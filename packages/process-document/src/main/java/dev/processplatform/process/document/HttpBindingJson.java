package dev.processplatform.process.document;

import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.HttpBinding;

/**
 * Lê e grava o vínculo HTTP de uma operação, com a mesma leitura estrita do
 * {@link DeclarationReader}: só nome e lugar, e nenhum membro de valor.
 */
final class HttpBindingJson {

  private static final String METHOD = "method";
  private static final String PATH = "path";
  private static final String CONTENT_TYPE = "contentType";
  private static final String INPUT = "input";
  private static final String OUTPUT = "output";
  private static final String FAULTS = "faults";
  private static final String FIELD = "field";
  private static final String PLACE = "in";
  private static final String NAME = "name";
  private static final String ERROR_REF = "errorRef";
  private static final String STATUS = "status";
  private static final Set<String> MEMBERS = Set.of(METHOD, PATH,
      CONTENT_TYPE, INPUT, OUTPUT, FAULTS);
  private static final Set<String> INPUT_MEMBERS = Set.of(FIELD, PLACE, NAME);
  private static final Set<String> OUTPUT_MEMBERS = Set.of(FIELD, NAME);
  private static final Set<String> FAULT_MEMBERS = Set.of(ERROR_REF, STATUS);

  private HttpBindingJson() {
  }

  static HttpBinding read(JsonNode json, DocumentPath path) {
    JsonNode http = DeclarationReader.closed(json, path, MEMBERS);
    DocumentPath methodPath = path.member(METHOD);
    return new HttpBinding(
        HttpBinding.Method.fromValue(methodPath.text(http.get(METHOD)))
            .orElseThrow(methodPath::refusal),
        path.member(PATH).text(http.get(PATH)),
        path.member(CONTENT_TYPE).optionalText(http.get(CONTENT_TYPE)),
        ServiceContractReader.each(http.get(INPUT), path.member(INPUT),
            HttpBindingJson::inputField),
        ServiceContractReader.each(http.get(OUTPUT), path.member(OUTPUT),
            HttpBindingJson::outputField),
        ServiceContractReader.each(http.get(FAULTS), path.member(FAULTS),
            HttpBindingJson::fault));
  }

  private static HttpBinding.InputField inputField(JsonNode json,
      DocumentPath path) {
    JsonNode field = DeclarationReader.closed(json, path, INPUT_MEMBERS);
    DocumentPath placePath = path.member(PLACE);
    return new HttpBinding.InputField(
        path.member(FIELD).text(field.get(FIELD)),
        HttpBinding.Place.fromValue(placePath.text(field.get(PLACE)))
            .orElseThrow(placePath::refusal),
        path.member(NAME).text(field.get(NAME)));
  }

  private static HttpBinding.OutputField outputField(JsonNode json,
      DocumentPath path) {
    JsonNode field = DeclarationReader.closed(json, path, OUTPUT_MEMBERS);
    return new HttpBinding.OutputField(
        path.member(FIELD).text(field.get(FIELD)),
        path.member(NAME).text(field.get(NAME)));
  }

  private static HttpBinding.Fault fault(JsonNode json, DocumentPath path) {
    JsonNode fault = DeclarationReader.closed(json, path, FAULT_MEMBERS);
    DocumentPath statusPath = path.member(STATUS);
    int status = statusPath.integer(fault.get(STATUS));
    if (!HttpBinding.Fault.isDeclarable(status)) {
      throw statusPath.refusal();
    }
    return new HttpBinding.Fault(
        path.member(ERROR_REF).text(fault.get(ERROR_REF)), status);
  }

  static ObjectNode write(HttpBinding http) {
    ObjectNode written = DocumentWriter.JSON.objectNode();
    written.put(METHOD, http.method().name());
    written.put(PATH, http.path());
    DocumentWriter.putOrRemove(written, CONTENT_TYPE, http.contentType());
    ArrayNode input = written.putArray(INPUT);
    for (HttpBinding.InputField field : http.input()) {
      input.addObject().put(FIELD, field.field())
          .put(PLACE, field.place().value()).put(NAME, field.name());
    }
    ArrayNode output = written.putArray(OUTPUT);
    for (HttpBinding.OutputField field : http.output()) {
      output.addObject().put(FIELD, field.field()).put(NAME, field.name());
    }
    ArrayNode faults = written.putArray(FAULTS);
    for (HttpBinding.Fault fault : http.faults()) {
      faults.addObject().put(ERROR_REF, fault.errorRef()).put(STATUS,
          fault.status());
    }
    return written;
  }
}
