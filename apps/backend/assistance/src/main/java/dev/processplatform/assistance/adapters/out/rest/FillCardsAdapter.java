package dev.processplatform.assistance.adapters.out.rest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import jakarta.enterprise.context.ApplicationScoped;

import org.eclipse.microprofile.rest.client.inject.RestClient;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.assistance.core.domain.model.FillCard;
import dev.processplatform.assistance.core.domain.model.LabelledValue;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.FillCards;

import io.smallrye.mutiny.Uni;

/**
 * Lê no {@code board} o título, a descrição e os campos do cartão da tarefa.
 */
@ApplicationScoped
public class FillCardsAdapter implements FillCards {

  private final BoardCardClient client;
  private final ExplanationQueries queries;

  FillCardsAdapter(@RestClient BoardCardClient client,
      ExplanationQueries queries) {
    this.client = client;
    this.queries = queries;
  }

  @Override
  public Uni<FillCard> read(WorkspaceId workspace, String cardId) {
    return queries
        .ask("board",
            caller -> client.content(caller, workspace.value(), cardId))
        .map(card -> new FillCard(card.id(), card.title(),
            Optional.ofNullable(card.description()),
            fieldsOf(card.fields())));
  }

  private static List<LabelledValue> fieldsOf(Map<String, JsonNode> fields) {
    List<LabelledValue> values = new ArrayList<>();
    Optional.ofNullable(fields).orElse(Map.of()).entrySet().stream()
        .sorted(Map.Entry.comparingByKey())
        .forEach(field -> FillValues.textOf(field.getValue()).ifPresent(
            text -> values.add(new LabelledValue(field.getKey(), text))));
    return values;
  }
}
