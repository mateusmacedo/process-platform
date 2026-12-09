package dev.playground.process.adapters.out.persistence;

import dev.playground.process.core.domain.model.DraftRevisionId;
import dev.playground.process.core.domain.model.Graph;
import dev.playground.process.core.domain.model.GraphHash;
import dev.playground.process.core.domain.model.PersonId;
import dev.playground.process.core.domain.model.ProcessId;
import dev.playground.process.core.domain.model.ProcessVersion;
import dev.playground.process.core.domain.model.VersionState;
import dev.playground.process.core.domain.model.VersionSummary;
import dev.playground.process.core.domain.model.WorkspaceId;
import java.util.HashMap;
import java.util.Map;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O item da versão publicada e a marca da revisão publicada.
 *
 * <p>
 * NOTE: o item não guarda o grafo; ele aponta para o objeto imutável da
 * revisão de origem, que é o grafo exato da versão, sem cópia (ADR 0039).
 */
final class VersionItems {

  static final String STATE = "state";

  private VersionItems() {
  }

  static Map<String, AttributeValue> version(WorkspaceId workspace,
      ProcessId id, ProcessVersion version, DraftRevisionId source) {
    Map<String, AttributeValue> item = new HashMap<>(ProcessTable.keyOf(
        ProcessTable.partition(workspace, id),
        ProcessTable.version(version.number())));
    item.put("number", Attributes.number(version.number()));
    item.put("hash", Attributes.text(version.hash().value()));
    item.put("sourceRevisionId", Attributes.text(source.value()));
    item.put("sourceRevisionNumber",
        Attributes.number(version.sourceRevision()));
    item.put("author", Attributes.text(version.author().value()));
    item.put("publishedAt", Attributes.instant(version.publishedAt()));
    item.put(STATE, Attributes.text(version.state().value()));
    return item;
  }

  static Map<String, AttributeValue> publishedMark(WorkspaceId workspace,
      ProcessId id, DraftRevisionId source, int number) {
    Map<String, AttributeValue> item = new HashMap<>(ProcessTable.keyOf(
        ProcessTable.partition(workspace, id), ProcessTable.published(source)));
    item.put("number", Attributes.number(number));
    return item;
  }

  static VersionSummary summary(Map<String, AttributeValue> item) {
    return new VersionSummary((int) Attributes.number(item, "number"),
        new GraphHash(Attributes.text(item, "hash")),
        new DraftRevisionId(Attributes.text(item, "sourceRevisionId")),
        new PersonId(Attributes.text(item, "author")),
        Attributes.instant(item, "publishedAt"), stateOf(item));
  }

  static ProcessVersion version(Map<String, AttributeValue> item,
      Graph graph) {
    return new ProcessVersion((int) Attributes.number(item, "number"), graph,
        new GraphHash(Attributes.text(item, "hash")),
        Attributes.number(item, "sourceRevisionNumber"),
        new PersonId(Attributes.text(item, "author")),
        Attributes.instant(item, "publishedAt"), stateOf(item));
  }

  static DraftRevisionId source(Map<String, AttributeValue> item) {
    return new DraftRevisionId(Attributes.text(item, "sourceRevisionId"));
  }

  private static VersionState stateOf(Map<String, AttributeValue> item) {
    return VersionState.ACTIVE.value().equals(Attributes.text(item, STATE))
        ? VersionState.ACTIVE
        : VersionState.DEACTIVATED;
  }
}
