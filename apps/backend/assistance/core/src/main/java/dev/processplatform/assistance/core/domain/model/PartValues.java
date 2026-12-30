package dev.processplatform.assistance.core.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** As partes já aceitas em valores comuns, para o modelo continuar delas. */
final class PartValues {

  private PartValues() {
  }

  static List<Object> of(List<SuggestionPart> parts) {
    List<Object> written = new ArrayList<>();
    for (SuggestionPart part : parts) {
      written.add(of(part));
    }
    return written;
  }

  private static Map<String, Object> of(SuggestionPart part) {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put(ContractFields.SEQ, part.seq());
    values.put(ContractFields.KIND, part.kind().value());
    if (part.operation() != null) {
      values.put(ContractFields.OPERATION,
          ProposalWriter.write(part.operation()));
    }
    if (part.question() != null) {
      values.put(ContractFields.QUESTION,
          ProposalWriter.write(part.question()));
    }
    if (part.example() != null) {
      values.put(ContractFields.EXAMPLE, ProposalWriter.write(part.example()));
    }
    if (part.explanation() != null) {
      values.put(ContractFields.EXPLANATION,
          ProposalWriter.write(part.explanation()));
    }
    if (!part.understanding().isEmpty()) {
      values.put(ContractFields.UNDERSTANDING, part.understanding());
    }
    if (part.kind() == PartKind.REVISION) {
      values.put(ContractFields.REPLACES, part.replaces());
      values.put(ContractFields.REASON, part.reason());
    }
    return values;
  }
}
