package dev.processplatform.assistance.persistence;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.assistance.core.domain.model.RecordedResolution;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionResolution;
import dev.processplatform.assistance.core.domain.model.ValidationTally;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;

/** O desfecho no item da sugestão: a escrita e a leitura dele. */
final class ResolutionWrites {

  private static final String RESOLUTION = "resolution";
  private static final String RESOLVED_AT = "resolvedAt";
  private static final String ERRORS = "validationErrors";
  private static final String WARNINGS = "validationWarnings";

  private ResolutionWrites() {
  }

  /**
   * WHY: a condição numa escrita só impede que dois desfechos simultâneos
   * passem juntos, e que o UpdateItem crie o item de uma sugestão que sumiu.
   */
  static UpdateItemRequest first(TableName table, WorkspaceId workspace,
      SuggestionId id, RecordedResolution resolution) {
    Map<String, AttributeValue> written = new HashMap<>();
    written.put(RESOLUTION,
        AssistanceTable.text(resolution.resolution().value()));
    written.put(RESOLVED_AT, AssistanceTable.instant(resolution.resolvedAt()));
    ValidationTally validation = resolution.validation();
    if (validation != null) {
      written.put(ERRORS, AssistanceTable.number(validation.errors()));
      written.put(WARNINGS, AssistanceTable.number(validation.warnings()));
    }
    Map<String, String> names = new HashMap<>();
    Map<String, AttributeValue> values = new HashMap<>();
    List<String> assignments = new ArrayList<>();
    written.forEach((name, value) -> {
      names.put("#" + name, name);
      values.put(":" + name, value);
      assignments.add("#" + name + " = :" + name);
    });
    return UpdateItemRequest.builder().tableName(table.value())
        .key(AssistanceTable.suggestionKey(workspace, id))
        .updateExpression("SET " + String.join(", ", assignments))
        .conditionExpression("attribute_exists(pk) AND attribute_not_exists(#"
            + RESOLUTION + ")")
        .expressionAttributeNames(names).expressionAttributeValues(values)
        .build();
  }

  /** O desfecho gravado no item, ou nulo quando ainda não há um. */
  static RecordedResolution read(Map<String, AttributeValue> item) {
    AttributeValue resolution = item.get(RESOLUTION);
    if (resolution == null) {
      return null;
    }
    return new RecordedResolution(
        SuggestionResolution.of(resolution.s()).orElseThrow(), tallyOf(item),
        AssistanceTable.toInstant(item.get(RESOLVED_AT)));
  }

  private static ValidationTally tallyOf(Map<String, AttributeValue> item) {
    if (!item.containsKey(ERRORS)) {
      return null;
    }
    return new ValidationTally(Integer.parseInt(item.get(ERRORS).n()),
        Integer.parseInt(item.get(WARNINGS).n()));
  }
}
