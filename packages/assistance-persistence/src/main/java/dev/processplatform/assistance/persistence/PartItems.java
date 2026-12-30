package dev.processplatform.assistance.persistence;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import com.fasterxml.jackson.core.type.TypeReference;
import dev.processplatform.assistance.core.domain.model.PartRecord;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/** O item de uma parte, que fica na tabela tanto quanto a sugestão. */
final class PartItems {

  private static final String PART = "part";
  private static final TypeReference<Map<String, Object>> VALUES = new TypeReference<>() {
  };

  private PartItems() {
  }

  static Map<String, AttributeValue> of(Suggestion suggestion,
      SuggestionPart part) {
    Map<String, AttributeValue> item = new HashMap<>();
    item.put(AssistanceTable.PARTITION, AssistanceTable
        .text(AssistanceTable.partitionOf(suggestion.workspace())));
    item.put(AssistanceTable.SORT, AssistanceTable
        .text(AssistanceTable.partSort(suggestion.id(), part.seq())));
    item.put(AssistanceTable.TYPE, AssistanceTable.text("suggestion-part"));
    item.put(PART, AssistanceTable
        .text(JsonText.write(PartRecord.toValues(part))));
    Instant keptUntil = suggestion.expiresAt()
        .plus(AssistanceTable.SUGGESTION_RETENTION);
    item.put(AssistanceTable.TTL,
        AssistanceTable.number(keptUntil.getEpochSecond()));
    return item;
  }

  static SuggestionPart toPart(Map<String, AttributeValue> item) {
    return PartRecord.ofValues(JsonText.read(item.get(PART).s(), VALUES));
  }
}
