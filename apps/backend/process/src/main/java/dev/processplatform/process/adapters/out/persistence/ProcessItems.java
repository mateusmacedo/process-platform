package dev.processplatform.process.adapters.out.persistence;

import java.util.HashMap;
import java.util.Map;

import dev.processplatform.process.core.domain.model.DraftRevision;
import dev.processplatform.process.core.domain.model.DraftRevisionId;
import dev.processplatform.process.core.domain.model.GraphHash;
import dev.processplatform.process.core.domain.model.PersonId;
import dev.processplatform.process.core.domain.model.ProcessDefinition;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.Revision;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * Os itens da definição, da reserva do nome e das revisões do rascunho, e a
 * leitura deles de volta para o domínio.
 *
 * <p>
 * NOTE: a definição guarda também a revisão corrente do rascunho inteira
 * (id, número, autor, instante e resumo do grafo): o ponteiro, para uma
 * leitura só montar o resumo do processo.
 */
final class ProcessItems {

  static final String REVISION = "revision";
  static final String LATEST_VERSION = "latestVersion";
  static final String UPDATED_AT = "updatedAt";
  private static final String RESTORED_FROM = "restoredFrom";
  static final String DRAFT_ID = "draftRevisionId";
  static final String DRAFT_NUMBER = "draftRevisionNumber";
  static final String DRAFT_AUTHOR = "draftAuthor";
  static final String DRAFT_SAVED_AT = "draftSavedAt";
  static final String DRAFT_HASH = "draftHash";

  private ProcessItems() {
  }

  static Map<String, AttributeValue> definition(ProcessSummary summary,
      Revision stored) {
    ProcessDefinition definition = summary.definition();
    Map<String, AttributeValue> item = new HashMap<>(
        ProcessTable.definitionKey(summary.workspace(), summary.id()));
    item.put("id", Attributes.text(summary.id().value()));
    item.put("workspace", Attributes.text(summary.workspace().value()));
    item.putAll(listing(definition));
    item.put("name", Attributes.text(definition.name()));
    item.put("nameKey", Attributes.text(definition.nameKey()));
    if (definition.description() != null) {
      item.put("description", Attributes.text(definition.description()));
    }
    item.put("archived", Attributes.flag(definition.archived()));
    item.put(DRAFT_ID, Attributes.text(summary.draftRevision().id().value()));
    item.put(DRAFT_NUMBER,
        Attributes.number(summary.draftRevision().number()));
    item.put(DRAFT_AUTHOR,
        Attributes.text(summary.draftRevision().author().value()));
    item.put(DRAFT_SAVED_AT,
        Attributes.instant(summary.draftRevision().savedAt()));
    item.put(DRAFT_HASH,
        Attributes.text(summary.draftRevision().graphHash().value()));
    item.put(LATEST_VERSION, Attributes.number(definition.latestVersion()));
    item.put(REVISION, Attributes.number(stored.value()));
    item.put(UPDATED_AT, Attributes.instant(summary.updatedAt()));
    return item;
  }

  /** As chaves do índice por nome, que mudam com o nome e o arquivamento. */
  static Map<String, AttributeValue> listing(ProcessDefinition definition) {
    return Map.of("gsi1pk",
        Attributes.text(ProcessTable.listing(definition.workspace(),
            definition.archived())),
        "gsi1sk", Attributes.text(
            ProcessTable.byName(definition.nameKey(), definition.id())));
  }

  static Map<String, AttributeValue> reservation(
      ProcessDefinition definition) {
    return Map.of("pk",
        Attributes.text(ProcessTable.nameReservation(definition.workspace(),
            definition.nameKey())),
        "sk", Attributes.text(ProcessTable.NAME_SORT_KEY), "processId",
        Attributes.text(definition.id().value()));
  }

  static Map<String, AttributeValue> draftRevision(WorkspaceId workspace,
      ProcessId id, DraftRevision revision) {
    Map<String, AttributeValue> item = new HashMap<>(ProcessTable.keyOf(
        ProcessTable.partition(workspace, id),
        ProcessTable.revision(revision.number())));
    item.put("revisionId", Attributes.text(revision.id().value()));
    item.put("number", Attributes.number(revision.number()));
    item.put("author", Attributes.text(revision.author().value()));
    item.put("savedAt", Attributes.instant(revision.savedAt()));
    item.put("hash", Attributes.text(revision.graphHash().value()));
    if (revision.restoredFrom() != null) {
      item.put(RESTORED_FROM, Attributes.number(revision.restoredFrom()));
    }
    return item;
  }

  static ProcessSummary summary(Map<String, AttributeValue> item) {
    DraftRevision draft = new DraftRevision(
        new DraftRevisionId(Attributes.text(item, DRAFT_ID)),
        Attributes.number(item, DRAFT_NUMBER),
        new PersonId(Attributes.text(item, DRAFT_AUTHOR)),
        Attributes.instant(item, DRAFT_SAVED_AT),
        new GraphHash(Attributes.text(item, DRAFT_HASH)));
    ProcessDefinition definition = new ProcessDefinition(
        new ProcessId(Attributes.text(item, "id")),
        new WorkspaceId(Attributes.text(item, "workspace")),
        Attributes.text(item, "name"),
        Attributes.optionalText(item, "description"),
        Attributes.flag(item, "archived"), draft.number(),
        (int) Attributes.number(item, LATEST_VERSION),
        new Revision(Attributes.number(item, REVISION)));
    return new ProcessSummary(definition, draft,
        Attributes.instant(item, UPDATED_AT));
  }

  static DraftRevision draftRevision(Map<String, AttributeValue> item) {
    return new DraftRevision(
        new DraftRevisionId(Attributes.text(item, "revisionId")),
        Attributes.number(item, "number"),
        new PersonId(Attributes.text(item, "author")),
        Attributes.instant(item, "savedAt"),
        new GraphHash(Attributes.text(item, "hash")),
        Attributes.optionalNumber(item, RESTORED_FROM));
  }
}
