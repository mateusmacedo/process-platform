package dev.processplatform.assistance.core.domain.model;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A parte na forma em que é guardada, e a volta dela. O conteúdo segue o
 * contrato da proposta, para haver uma leitura só de cada forma.
 */
public final class PartRecord {

  private static final String CONTENT = "content";
  private static final String EXPLAINED = "explained";
  private static final Explanation NOTHING = new Explanation("", List.of(),
      List.of(), new FieldSuggestion("", ""));

  private PartRecord() {
  }

  public static Map<String, Object> toValues(SuggestionPart part) {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put(ContractFields.SEQ, part.seq());
    values.put(ContractFields.KIND, part.kind().value());
    values.put(ContractFields.UNDERSTANDING, part.understanding());
    values.put(ContractFields.SOURCE_EXCERPT, part.sourceExcerpt());
    values.put(ContractFields.REPLACES, part.replaces());
    values.put(ContractFields.REASON, part.reason());
    values.put(EXPLAINED, part.explanation() != null);
    values.put(CONTENT, contentOf(part).toValues());
    return values;
  }

  @SuppressWarnings("unchecked")
  public static SuggestionPart ofValues(Map<String, Object> values) {
    Proposal content = Proposal
        .ofValues((Map<String, Object>) values.get(CONTENT));
    Explanation explanation = Boolean.TRUE.equals(values.get(EXPLAINED))
        ? content.explanation()
        : null;
    return new SuggestionPart(number(values, ContractFields.SEQ),
        kindOf((String) values.get(ContractFields.KIND)),
        only(content.operations()), only(content.openQuestions()),
        (String) values.get(ContractFields.UNDERSTANDING),
        only(content.examples()), explanation,
        (String) values.get(ContractFields.SOURCE_EXCERPT),
        number(values, ContractFields.REPLACES),
        (String) values.get(ContractFields.REASON));
  }

  private static Proposal contentOf(SuggestionPart part) {
    return new Proposal(listOf(part.operation()), listOf(part.question()),
        listOf(part.example()),
        part.explanation() == null ? NOTHING : part.explanation());
  }

  private static <T> List<T> listOf(T content) {
    return content == null ? List.of() : List.of(content);
  }

  private static <T> T only(List<T> content) {
    return content.isEmpty() ? null : content.get(0);
  }

  private static int number(Map<String, Object> values, String name) {
    return ((Number) values.get(name)).intValue();
  }

  private static PartKind kindOf(String value) {
    for (PartKind kind : PartKind.values()) {
      if (kind.value().equals(value)) {
        return kind;
      }
    }
    throw new IllegalStateException("tipo de parte desconhecido: " + value);
  }
}
