package dev.processplatform.process.document;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.Repetition;

/**
 * A repetição da tarefa humana e da aprovação no documento do painel:
 * {@code {"mode","maxConcurrency","source":{"kind","expression"},
 * "completionCondition"}}.
 */
final class RepetitionDocument {

  private static final String MODE = "mode";
  private static final String MAX_CONCURRENCY = "maxConcurrency";
  private static final String SOURCE = "source";
  private static final String KIND = "kind";
  private static final String EXPRESSION = "expression";
  private static final String COMPLETION_CONDITION = "completionCondition";

  private RepetitionDocument() {
  }

  static Repetition read(JsonNode json, DocumentPath path) {
    JsonNode repetition = path.object(json);
    DocumentPath sourcePath = path.member(SOURCE);
    JsonNode source = sourcePath.object(repetition.get(SOURCE));
    return new Repetition(path.member(MODE).text(repetition.get(MODE)),
        path.member(MAX_CONCURRENCY)
            .optionalNumber(repetition.get(MAX_CONCURRENCY)),
        new Repetition.Source(sourcePath.member(KIND).text(source.get(KIND)),
            sourcePath.member(EXPRESSION)
                .optionalText(source.get(EXPRESSION))),
        path.member(COMPLETION_CONDITION)
            .optionalText(repetition.get(COMPLETION_CONDITION)));
  }

  /** {@code source} é o valor gravado antes, ou {@code null}. */
  static ObjectNode write(Repetition repetition, JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    written.put(MODE, repetition.mode());
    DocumentValueWriter.putNumberOrRemove(written, MAX_CONCURRENCY,
        repetition.maxConcurrency());
    ObjectNode origin = DocumentWriter.copyOf(written.get(SOURCE));
    origin.put(KIND, repetition.source().kind());
    DocumentWriter.putOrRemove(origin, EXPRESSION,
        repetition.source().expression());
    written.set(SOURCE, origin);
    DocumentWriter.putOrRemove(written, COMPLETION_CONDITION,
        repetition.completionCondition());
    return written;
  }
}
