package dev.processplatform.process.adapters.out.contract;

import java.util.List;
import java.util.function.BiFunction;

import com.fasterxml.jackson.core.JsonPointer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * O resumo do documento que a biblioteca de OpenAPI lê: só os membros que a
 * importação usa, com cada esquema trocado pela posição dele no documento.
 *
 * <p>
 * WHY: a biblioteca reescreve o esquema do OpenAPI 3.0 ao ler e registra no log
 * o que não entende. Com a posição, o conversor recebe o esquema como está no
 * arquivo; sem os exemplos, os valores padrão e os endereços, nenhum segredo do
 * arquivo chega a ela.
 */
final class OpenApiOutline {

  static final String PATHS = "paths";
  static final String COMPONENTS = "components";
  static final String PARAMETERS = "parameters";
  static final String REQUEST_BODIES = "requestBodies";
  static final String RESPONSES = "responses";
  static final String PATH_ITEMS = "pathItems";
  private static final String SECURITY_SCHEMES = "securitySchemes";
  private static final String SECURITY = "security";
  private static final String SERVERS = "servers";
  private static final String REQUEST_BODY = "requestBody";
  private static final String CONTENT = "content";
  private static final String SCHEMA = "schema";
  private static final String HEADERS = "headers";
  private static final String ENCODING = "encoding";
  private static final String EXPLODE = "explode";
  private static final String FORM_STYLE = "form";

  private static final List<String> METHODS = List.of("get", "put", "post",
      "delete", "options", "head", "patch", "trace");

  /** Como resumir uma parte, com a posição dela no documento. */
  private interface Part extends BiFunction<JsonNode, JsonPointer, JsonNode> {
  }

  private OpenApiOutline() {
  }

  static ObjectNode of(JsonNode document) {
    JsonPointer root = JsonPointer.empty();
    ObjectNode outline = texts(document, "openapi");
    outline.set("info", texts(document.path("info"), "title", "version"));
    outline.set(PATHS, named(document.path(PATHS), root.appendProperty(PATHS),
        OpenApiOutline::pathItem));
    outline.set(COMPONENTS, components(document.path(COMPONENTS),
        root.appendProperty(COMPONENTS)));
    putSecurity(document, outline);
    putServers(document, outline);
    return outline;
  }

  private static ObjectNode components(JsonNode declared, JsonPointer at) {
    ObjectNode outline = JsonNodeFactory.instance.objectNode();
    putNamed(declared, at, outline, PARAMETERS, OpenApiOutline::parameter);
    putNamed(declared, at, outline, REQUEST_BODIES, OpenApiOutline::body);
    putNamed(declared, at, outline, RESPONSES, OpenApiOutline::response);
    putNamed(declared, at, outline, PATH_ITEMS, OpenApiOutline::pathItem);
    putNamed(declared, at, outline, SECURITY_SCHEMES,
        (scheme, place) -> texts(scheme, SchemaParts.REF, "type", "name", "in",
            "scheme"));
    return outline;
  }

  private static ObjectNode pathItem(JsonNode item, JsonPointer at) {
    ObjectNode outline = texts(item, SchemaParts.REF);
    putListed(item, at, outline);
    putServers(item, outline);
    for (String method : METHODS) {
      if (item.path(method).isObject()) {
        outline.set(method,
            operation(item.path(method), at.appendProperty(method)));
      }
    }
    return outline;
  }

  private static ObjectNode operation(JsonNode operation, JsonPointer at) {
    ObjectNode outline = texts(operation, "summary", "operationId");
    putListed(operation, at, outline);
    if (operation.path(REQUEST_BODY).isObject()) {
      outline.set(REQUEST_BODY, body(operation.path(REQUEST_BODY),
          at.appendProperty(REQUEST_BODY)));
    }
    putNamed(operation, at, outline, RESPONSES, OpenApiOutline::response);
    putSecurity(operation, outline);
    putServers(operation, outline);
    return outline;
  }

  private static ObjectNode parameter(JsonNode parameter, JsonPointer at) {
    ObjectNode outline = texts(parameter, SchemaParts.REF, "name", "in");
    putRequired(parameter, outline);
    putRepetition(parameter, outline);
    putSchema(parameter, at, outline);
    putContent(parameter, at, outline);
    return outline;
  }

  private static ObjectNode body(JsonNode body, JsonPointer at) {
    ObjectNode outline = texts(body, SchemaParts.REF);
    putRequired(body, outline);
    putContent(body, at, outline);
    return outline;
  }

  private static ObjectNode response(JsonNode response, JsonPointer at) {
    ObjectNode outline = texts(response, SchemaParts.REF, "description");
    putContent(response, at, outline);
    putNamed(response, at, outline, HEADERS, (header,
        place) -> JsonNodeFactory.instance.objectNode());
    return outline;
  }

  private static ObjectNode mediaType(JsonNode mediaType, JsonPointer at) {
    ObjectNode outline = JsonNodeFactory.instance.objectNode();
    putSchema(mediaType, at, outline);
    putNamed(mediaType, at, outline, ENCODING, (encoding, place) -> {
      ObjectNode listed = JsonNodeFactory.instance.objectNode();
      putRepetition(encoding, listed);
      return listed;
    });
    return outline;
  }

  /**
   * WHY: a chamada só leva uma lista com o nome repetido, que é o padrão do
   * OpenAPI ({@code style: form} com {@code explode: true}). O resumo marca o
   * que foge disso, porque a biblioteca não reconhece todos os outros estilos e
   * os troca pelo padrão sem avisar.
   */
  private static void putRepetition(JsonNode node, ObjectNode outline) {
    boolean repeats = FORM_STYLE.equals(node.path("style").asText(FORM_STYLE))
        && node.path(EXPLODE).asBoolean(true) && !node.has("contentType");
    if (!repeats) {
      outline.put(EXPLODE, false);
    }
  }

  private static void putContent(JsonNode node, JsonPointer at,
      ObjectNode outline) {
    putNamed(node, at, outline, CONTENT, OpenApiOutline::mediaType);
  }

  private static void putSchema(JsonNode node, JsonPointer at,
      ObjectNode outline) {
    if (node.has(SCHEMA)) {
      outline.putObject(SCHEMA).put(SchemaParts.REF,
          "#" + at.appendProperty(SCHEMA));
    }
  }

  private static void putListed(JsonNode node, JsonPointer at,
      ObjectNode outline) {
    JsonNode parameters = node.path(PARAMETERS);
    if (!parameters.isArray()) {
      return;
    }
    JsonPointer place = at.appendProperty(PARAMETERS);
    ArrayNode listed = outline.putArray(PARAMETERS);
    for (int index = 0; index < parameters.size(); index++) {
      listed
          .add(parameter(parameters.path(index), place.appendIndex(index)));
    }
  }

  /**
   * WHY: o endereço do servidor pode trazer usuário e senha; a biblioteca só
   * fica sabendo que há um.
   */
  private static void putServers(JsonNode node, ObjectNode outline) {
    if (!node.path(SERVERS).isEmpty()) {
      outline.putArray(SERVERS).addObject().put("url", "/");
    }
  }

  /** NOTE: a lista vazia fica: ela diz que a operação não pede nada. */
  private static void putSecurity(JsonNode node, ObjectNode outline) {
    if (!node.path(SECURITY).isArray()) {
      return;
    }
    ArrayNode alternatives = outline.putArray(SECURITY);
    for (JsonNode alternative : node.path(SECURITY)) {
      ObjectNode schemes = alternatives.addObject();
      alternative.fieldNames().forEachRemaining(schemes::putArray);
    }
  }

  private static void putNamed(JsonNode node, JsonPointer at,
      ObjectNode outline, String member, Part part) {
    if (node.path(member).isObject()) {
      outline.set(member,
          named(node.path(member), at.appendProperty(member), part));
    }
  }

  /** Resume cada parte de um mapa de nomes. */
  private static ObjectNode named(JsonNode parts, JsonPointer at, Part part) {
    ObjectNode outline = JsonNodeFactory.instance.objectNode();
    parts.properties().forEach(entry -> {
      if (entry.getValue().isObject()) {
        outline.set(entry.getKey(), part.apply(entry.getValue(),
            at.appendProperty(entry.getKey())));
      }
    });
    return outline;
  }

  private static void putRequired(JsonNode node, ObjectNode outline) {
    if (node.path(SchemaParts.REQUIRED).asBoolean()) {
      outline.put(SchemaParts.REQUIRED, true);
    }
  }

  /**
   * WHY: em YAML, {@code version: 1.0} é um número; a biblioteca espera um
   * texto.
   */
  private static ObjectNode texts(JsonNode node, String... members) {
    ObjectNode copy = JsonNodeFactory.instance.objectNode();
    for (String member : members) {
      JsonNode value = node.path(member);
      if (value.isValueNode() && !value.isNull()) {
        copy.put(member, value.asText());
      }
    }
    return copy;
  }
}
