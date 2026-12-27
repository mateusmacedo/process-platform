package dev.processplatform.process.adapters.out.contract;

import java.util.Map;
import java.util.Objects;

import org.eclipse.microprofile.openapi.OASFactory;
import org.eclipse.microprofile.openapi.models.Components;
import org.eclipse.microprofile.openapi.models.PathItem;
import org.eclipse.microprofile.openapi.models.Reference;
import org.eclipse.microprofile.openapi.models.media.Content;
import org.eclipse.microprofile.openapi.models.media.MediaType;
import org.eclipse.microprofile.openapi.models.media.Schema;
import org.eclipse.microprofile.openapi.models.parameters.Parameter;
import org.eclipse.microprofile.openapi.models.parameters.RequestBody;
import org.eclipse.microprofile.openapi.models.responses.APIResponse;

import com.fasterxml.jackson.core.JsonPointer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;

/**
 * As partes do documento que uma operação aponta: os componentes dele e os
 * esquemas, sempre dentro do próprio arquivo.
 */
final class OpenApiParts {

  /** WHY: duas partes que apontam uma para a outra não têm fim. */
  private static final int MAX_HOPS = 10;

  private final Components components;
  private final JsonNode document;

  OpenApiParts(Components components, JsonNode document) {
    this.components = Objects.requireNonNullElseGet(components,
        OASFactory::createComponents);
    this.document = document;
  }

  Parameter resolved(Parameter parameter) {
    return resolved(parameter, OpenApiOutline.PARAMETERS,
        components.getParameters());
  }

  RequestBody resolved(RequestBody body) {
    return resolved(body, OpenApiOutline.REQUEST_BODIES,
        components.getRequestBodies());
  }

  APIResponse resolved(APIResponse response) {
    return resolved(response, OpenApiOutline.RESPONSES,
        components.getResponses());
  }

  PathItem resolved(PathItem item) {
    return resolved(item, OpenApiOutline.PATH_ITEMS, components.getPathItems());
  }

  private static <T extends Reference<T>> T resolved(T part, String kind,
      Map<String, T> declared) {
    T found = part;
    for (int hop = 0; hop < MAX_HOPS; hop++) {
      if (found.getRef() == null) {
        return found;
      }
      found = target(found.getRef(), kind, declared);
    }
    throw notInFile();
  }

  private static <T> T target(String reference, String kind,
      Map<String, T> declared) {
    if (!reference.startsWith("#")) {
      throw new OperationRefused(
          "A operação depende de outro arquivo, que não é buscado.");
    }
    String place = "#/" + OpenApiOutline.COMPONENTS + "/" + kind + "/";
    T target = declared != null && reference.startsWith(place)
        ? declared.get(nameIn(reference))
        : null;
    if (target == null) {
      throw notInFile();
    }
    return target;
  }

  private static String nameIn(String reference) {
    return JsonPointer.compile(SchemaParts.pointerOf(reference)).last()
        .getMatchingProperty();
  }

  private static OperationRefused notInFile() {
    return new OperationRefused(
        "A operação aponta para uma parte que não foi achada no arquivo.");
  }

  /**
   * O esquema como está no arquivo, pela posição que o resumo do documento
   * guardou; vazio onde o arquivo não traz um.
   */
  JsonNode schemaAt(Schema position) {
    return position == null
        ? JsonNodeFactory.instance.objectNode()
        : document.at(position.getRef().substring(1));
  }

  static Map<String, MediaType> typesIn(Content content) {
    return content == null || content.getMediaTypes() == null
        ? Map.of()
        : content.getMediaTypes();
  }
}
