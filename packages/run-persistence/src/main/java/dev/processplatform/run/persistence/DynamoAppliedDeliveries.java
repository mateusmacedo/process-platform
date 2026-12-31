package dev.processplatform.run.persistence;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.AppliedDelivery;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.AppliedDeliveries;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;

/**
 * As entregas aplicadas, um item {@code <TIPO>#<sha256 do id>} na partição
 * {@code WS#<ws>#RUN#<runId>#APPLIED}, fora da partição da execução que a tela
 * lê. Gravar de novo escreve o mesmo item.
 *
 * <p>
 * WHY: sem TTL, porque a execução pode durar mais que qualquer prazo. O id vai
 * resumido na chave porque vem de fora, e a chave de ordenação tem até 1.024
 * bytes: um id longo demais faria a gravação falhar sem fim.
 */
@ApplicationScoped
public class DynamoAppliedDeliveries implements AppliedDeliveries {

  /** Quantas gravações vão ao mesmo tempo. */
  static final int PARALLEL_PUTS = 16;

  private static final String KIND = "kind";
  private static final String DELIVERY_ID = "deliveryId";
  private static final String MISMATCHED_FIELDS = "mismatchedFields";
  private static final String FIELDS = "fields";

  private final DynamoDbAsyncClient dynamo;
  private final String table;

  public DynamoAppliedDeliveries(DynamoDbAsyncClient dynamo,
      TableName tableName) {
    this.dynamo = dynamo;
    this.table = tableName.value();
  }

  @Override
  public Uni<Void> keep(WorkspaceId workspace, RunId run,
      List<AppliedDelivery> deliveries) {
    return Multi.createFrom().iterable(deliveries).onItem()
        .transformToUni(delivery -> put(workspace, run, delivery))
        .merge(PARALLEL_PUTS).collect().asList().replaceWithVoid();
  }

  @Override
  public Uni<Optional<AppliedDelivery>> find(WorkspaceId workspace, RunId run,
      AppliedDelivery.Kind kind, String id) {
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(keyOf(workspace, run, kind, id)).consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            ? Optional.of(deliveryOf(response.item()))
            : Optional.empty());
  }

  private Uni<Boolean> put(WorkspaceId workspace, RunId run,
      AppliedDelivery delivery) {
    PutItemRequest request = PutItemRequest.builder().tableName(table)
        .item(itemOf(workspace, run, delivery)).build();
    return Uni.createFrom().completionStage(() -> dynamo.putItem(request))
        .replaceWith(true);
  }

  private static Map<String, AttributeValue> itemOf(WorkspaceId workspace,
      RunId run, AppliedDelivery delivery) {
    Map<String, AttributeValue> item = new HashMap<>(
        keyOf(workspace, run, delivery.kind(), delivery.id()));
    item.put(KIND, RunTable.text(delivery.kind().name()));
    item.put(DELIVERY_ID, RunTable.text(delivery.id()));
    if (delivery.verdict() != null) {
      item.put(MISMATCHED_FIELDS, RunTable.text(JsonText
          .write(Map.of(FIELDS, delivery.verdict().mismatchedFields()))));
    }
    return item;
  }

  private static AppliedDelivery deliveryOf(Map<String, AttributeValue> item) {
    MessageVerdict.Accepted verdict = item.containsKey(MISMATCHED_FIELDS)
        ? verdictOf(item.get(MISMATCHED_FIELDS).s())
        : null;
    return new AppliedDelivery(
        AppliedDelivery.Kind.valueOf(item.get(KIND).s()),
        item.get(DELIVERY_ID).s(), verdict);
  }

  private static MessageVerdict.Accepted verdictOf(String written) {
    List<?> fields = (List<?>) JsonText.readObject(written).get(FIELDS);
    return new MessageVerdict.Accepted(
        fields.stream().map(String.class::cast).toList());
  }

  private static Map<String, AttributeValue> keyOf(WorkspaceId workspace,
      RunId run, AppliedDelivery.Kind kind, String id) {
    return RunTable.keyOf(RunTable.applied(workspace, run),
        kind.name() + "#" + digestOf(id));
  }

  private static String digestOf(String id) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
          .digest(id.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException impossible) {
      throw new IllegalStateException("SHA-256 ausente", impossible);
    }
  }
}
