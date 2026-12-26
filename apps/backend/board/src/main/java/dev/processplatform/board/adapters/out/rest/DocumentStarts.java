package dev.processplatform.board.adapters.out.rest;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.board.core.domain.model.ProcessStart;

/**
 * Os Inícios do nível de cima do desenho de uma versão publicada, na ordem do
 * documento; os dos subprocessos não iniciam a execução e ficam de fora. O
 * evento do Início é a primeira definição dele: as contidas no nó
 * ({@code data.eventDefinitions}) e depois as declaradas no processo
 * ({@code data.eventDefinitionRefs}).
 *
 * <p>
 * NOTE: o Início sem definição é o sem gatilho, inclusive o do documento
 * antigo, que descreve o gatilho em texto. O de um evento que o vínculo não
 * conhece fica de fora: ninguém o escolhe, e nenhum evento o dispara.
 */
final class DocumentStarts {

  private static final String ID = "id";

  private DocumentStarts() {
  }

  static List<ProcessStart> of(JsonNode document) {
    List<ProcessStart> starts = new ArrayList<>();
    if (document == null) {
      return starts;
    }
    JsonNode declarations = document.path("declarations");
    for (JsonNode node : document.path("graph").path("nodes")) {
      if ("start".equals(node.path("type").asText())) {
        startOf(node, declarations).ifPresent(starts::add);
      }
    }
    return starts;
  }

  private static Optional<ProcessStart> startOf(JsonNode node,
      JsonNode declarations) {
    String id = node.path(ID).asText();
    JsonNode data = node.path("data");
    String name = data.path("label").asText("").strip();
    Optional<JsonNode> definition = definitionOf(data, declarations);
    if (definition.isEmpty()) {
      return Optional.of(ProcessStart.plain(id, name));
    }
    JsonNode event = definition.get();
    return ProcessStart.Kind.of(event.path("type").asText())
        .map(kind -> new ProcessStart(id, name, kind,
            Optional.of(event.path(ID).asText()),
            eventNameOf(kind, event, declarations)));
  }

  private static Optional<JsonNode> definitionOf(JsonNode data,
      JsonNode declarations) {
    JsonNode contained = data.path("eventDefinitions").path(0);
    if (contained.isObject()) {
      return Optional.of(contained);
    }
    for (JsonNode ref : data.path("eventDefinitionRefs")) {
      Optional<JsonNode> declared = byId(
          declarations.path("eventDefinitions"), ref.asText());
      if (declared.isPresent()) {
        return declared;
      }
    }
    return Optional.empty();
  }

  private static Optional<String> eventNameOf(ProcessStart.Kind kind,
      JsonNode event, JsonNode declarations) {
    return switch (kind) {
      case MESSAGE -> nameOf(declarations.path("messages"),
          event.path("messageRef").asText());
      case SIGNAL -> nameOf(declarations.path("signals"),
          event.path("signalRef").asText());
      case TIMER, NONE -> Optional.empty();
    };
  }

  private static Optional<String> nameOf(JsonNode declared, String id) {
    return byId(declared, id)
        .map(found -> found.path("name").asText("").strip())
        .filter(name -> !name.isEmpty());
  }

  private static Optional<JsonNode> byId(JsonNode declared, String id) {
    for (JsonNode each : declared) {
      if (id.equals(each.path(ID).asText())) {
        return Optional.of(each);
      }
    }
    return Optional.empty();
  }
}
