package dev.processplatform.process.document;

import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.EventDefinition;

/**
 * Lê e grava a definição de evento de tempo, com a mesma leitura estrita do
 * {@link DeclarationReader}. Os três tempos são lidos como estão: quantos vêm e
 * o que cada um diz é conferido na publicação.
 */
final class TimerDefinitionJson {

  private static final String ID = "id";
  private static final String TIME_DATE = "timeDate";
  private static final String TIME_DURATION = "timeDuration";
  private static final String TIME_CYCLE = "timeCycle";
  private static final String TIME_ZONE = "timeZone";
  private static final String DOCUMENTATION = "documentation";
  private static final String EXTENSIONS = "extensionElements";
  private static final Set<String> MEMBERS = Set.of(ID, "type", TIME_DATE,
      TIME_DURATION, TIME_CYCLE, TIME_ZONE, DOCUMENTATION, EXTENSIONS);

  private TimerDefinitionJson() {
  }

  static EventDefinition read(JsonNode json, DocumentPath path) {
    JsonNode definition = DeclarationReader.closed(json, path, MEMBERS);
    return new EventDefinition.TimerDefinition(
        path.member(ID).text(definition.get(ID)),
        path.member(TIME_DATE).optionalText(definition.get(TIME_DATE)),
        path.member(TIME_DURATION)
            .optionalText(definition.get(TIME_DURATION)),
        path.member(TIME_CYCLE).optionalText(definition.get(TIME_CYCLE)),
        DeclarationReader.documentation(definition.get(DOCUMENTATION),
            path.member(DOCUMENTATION)),
        DeclarationReader.extensions(definition.get(EXTENSIONS),
            path.member(EXTENSIONS)),
        path.member(TIME_ZONE).optionalText(definition.get(TIME_ZONE)));
  }

  /**
   * Grava os tempos e o fuso, e tira do documento o que a definição não tem.
   */
  static void write(EventDefinition.TimerDefinition timer,
      ObjectNode written) {
    DocumentWriter.putOrRemove(written, TIME_DATE, timer.timeDate());
    DocumentWriter.putOrRemove(written, TIME_DURATION, timer.timeDuration());
    DocumentWriter.putOrRemove(written, TIME_CYCLE, timer.timeCycle());
    DocumentWriter.putOrRemove(written, TIME_ZONE, timer.timeZone());
  }
}
