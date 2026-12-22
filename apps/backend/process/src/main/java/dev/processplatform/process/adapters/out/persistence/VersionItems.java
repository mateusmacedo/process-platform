package dev.processplatform.process.adapters.out.persistence;

import java.util.HashMap;
import java.util.Map;

import dev.processplatform.process.core.domain.model.DraftRevisionId;
import dev.processplatform.process.core.domain.model.GraphHash;
import dev.processplatform.process.core.domain.model.PersonId;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessVersion;
import dev.processplatform.process.core.domain.model.VersionState;
import dev.processplatform.process.core.domain.model.VersionSummary;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Semantics;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O item da versão publicada e a marca da revisão publicada.
 *
 * <p>
 * NOTE: o item não guarda o grafo; ele aponta para o objeto imutável da
 * revisão de origem, que é o grafo exato da versão, sem cópia (ADR 0039). O
 * item gravado antes da semântica não tem {@code semantics} e é lido como da
 * primeira (ADR 0043).
 */
final class VersionItems {

  static final String STATE = "state";
  private static final String NUMBER = "number";
  private static final String SOURCE_REVISION_ID = "sourceRevisionId";
  private static final String AUTHOR = "author";
  private static final String PUBLISHED_AT = "publishedAt";
  private static final String SEMANTICS = "semantics";

  private VersionItems() {
  }

  static Map<String, AttributeValue> version(WorkspaceId workspace,
      ProcessId id, ProcessVersion version, DraftRevisionId source) {
    Map<String, AttributeValue> item = new HashMap<>(ProcessTable.keyOf(
        ProcessTable.partition(workspace, id),
        ProcessTable.version(version.number())));
    item.put(NUMBER, Attributes.number(version.number()));
    item.put("hash", Attributes.text(version.hash().value()));
    item.put(SOURCE_REVISION_ID, Attributes.text(source.value()));
    item.put("sourceRevisionNumber",
        Attributes.number(version.sourceRevision()));
    item.put(AUTHOR, Attributes.text(version.author().value()));
    item.put(PUBLISHED_AT, Attributes.instant(version.publishedAt()));
    item.put(STATE, Attributes.text(version.state().value()));
    item.put(SEMANTICS, Attributes.number(version.semantics().number()));
    return item;
  }

  static Map<String, AttributeValue> publishedMark(WorkspaceId workspace,
      ProcessId id, DraftRevisionId source, int number) {
    Map<String, AttributeValue> item = new HashMap<>(ProcessTable.keyOf(
        ProcessTable.partition(workspace, id), ProcessTable.published(source)));
    item.put(NUMBER, Attributes.number(number));
    return item;
  }

  static VersionSummary summary(Map<String, AttributeValue> item) {
    return new VersionSummary((int) Attributes.number(item, NUMBER),
        new GraphHash(Attributes.text(item, "hash")),
        new DraftRevisionId(Attributes.text(item, SOURCE_REVISION_ID)),
        new PersonId(Attributes.text(item, AUTHOR)),
        Attributes.instant(item, PUBLISHED_AT), stateOf(item),
        semanticsOf(item));
  }

  static ProcessVersion version(Map<String, AttributeValue> item,
      Graph graph) {
    return new ProcessVersion((int) Attributes.number(item, NUMBER), graph,
        new GraphHash(Attributes.text(item, "hash")),
        Attributes.number(item, "sourceRevisionNumber"),
        new PersonId(Attributes.text(item, AUTHOR)),
        Attributes.instant(item, PUBLISHED_AT), stateOf(item),
        semanticsOf(item));
  }

  static DraftRevisionId source(Map<String, AttributeValue> item) {
    return new DraftRevisionId(Attributes.text(item, SOURCE_REVISION_ID));
  }

  private static Semantics semanticsOf(Map<String, AttributeValue> item) {
    Long stored = Attributes.optionalNumber(item, SEMANTICS);
    return Semantics.of(stored == null ? null : Math.toIntExact(stored));
  }

  private static VersionState stateOf(Map<String, AttributeValue> item) {
    return VersionState.ACTIVE.value().equals(Attributes.text(item, STATE))
        ? VersionState.ACTIVE
        : VersionState.DEACTIVATED;
  }
}
