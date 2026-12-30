package dev.processplatform.process.adapters.out.persistence;

import java.util.HashMap;
import java.util.Map;
import dev.processplatform.process.core.domain.model.PersonId;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.SampleSet;
import dev.processplatform.process.core.domain.model.SampleSetId;
import dev.processplatform.process.core.domain.model.StoredSampleSet;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * Os itens do conjunto de exemplo e da reserva do nome dele, na partição do
 * processo, com a expiração que o TTL do DynamoDB lê.
 */
final class SampleSetItems {

  static final String ID = "sampleSetId";
  static final String REVISION = "revision";
  private static final String CONTENT = "content";

  private SampleSetItems() {
  }

  /** NOTE: a imagem sem os valores é a do recibo. */
  static Map<String, AttributeValue> summary(SampleSet set) {
    Map<String, AttributeValue> item = new HashMap<>(
        key(set.workspace(), set.process(), set.id()));
    item.put(ID, Attributes.text(set.id().value()));
    item.put("workspace", Attributes.text(set.workspace().value()));
    item.put("process", Attributes.text(set.process().value()));
    item.put("name", Attributes.text(set.name()));
    item.put("author", Attributes.text(set.author().value()));
    item.put("updatedAt", Attributes.instant(set.updatedAt()));
    item.put(REVISION, Attributes.number(set.revision()));
    item.put(ReceiptItems.EXPIRES_AT, expiryOf(set));
    return item;
  }

  static Map<String, AttributeValue> stored(StoredSampleSet stored) {
    Map<String, AttributeValue> item = summary(stored.set());
    item.put(CONTENT, Attributes.text(stored.content()));
    return item;
  }

  static Map<String, AttributeValue> reservation(SampleSet set) {
    Map<String, AttributeValue> item = new HashMap<>(
        nameKey(set.workspace(), set.process(), set.nameKey()));
    item.put(ID, Attributes.text(set.id().value()));
    item.put(ReceiptItems.EXPIRES_AT, expiryOf(set));
    return item;
  }

  static Map<String, AttributeValue> key(WorkspaceId workspace,
      ProcessId process, SampleSetId id) {
    return ProcessTable.keyOf(ProcessTable.partition(workspace, process),
        ProcessTable.sampleSet(id));
  }

  static Map<String, AttributeValue> nameKey(WorkspaceId workspace,
      ProcessId process, String nameKey) {
    return ProcessTable.keyOf(ProcessTable.partition(workspace, process),
        ProcessTable.sampleSetName(nameKey));
  }

  static SampleSet toSet(Map<String, AttributeValue> item) {
    return new SampleSet(new SampleSetId(Attributes.text(item, ID)),
        new WorkspaceId(Attributes.text(item, "workspace")),
        new ProcessId(Attributes.text(item, "process")),
        Attributes.text(item, "name"),
        new PersonId(Attributes.text(item, "author")),
        Attributes.instant(item, "updatedAt"),
        Attributes.number(item, REVISION));
  }

  static StoredSampleSet toStored(Map<String, AttributeValue> item) {
    return new StoredSampleSet(toSet(item), Attributes.text(item, CONTENT));
  }

  private static AttributeValue expiryOf(SampleSet set) {
    return Attributes.number(set.expiresAt().getEpochSecond());
  }
}
