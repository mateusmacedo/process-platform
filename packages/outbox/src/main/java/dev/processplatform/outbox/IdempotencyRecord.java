package dev.processplatform.outbox;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * NOTE: os atributos do recibo da chave de idempotência (ADR 0032), os mesmos
 * nas três tabelas: o hash do pedido, o desfecho, a imagem do item que o
 * comando gravou (ausente quando ele apagou o recurso) e a expiração, que o
 * TTL lê. A chave do recibo e a leitura da imagem no agregado ficam com cada
 * lib de persistência.
 */
public final class IdempotencyRecord {

  /**
   * WHY: o TTL do DynamoDB apaga o item expirado com atraso; até lá, o recibo
   * vencido não vale e pode ser regravado.
   */
  public static final String ABSENT_OR_EXPIRED = TransactionActions.ABSENT
      + " OR #expiresAt <= :now";
  public static final String EXPIRES_AT = "expiresAt";
  private static final String REQUEST_HASH = "requestHash";
  private static final String OUTCOME = "outcome";
  private static final String RESULT = "result";

  private IdempotencyRecord() {
  }

  public static Map<String, AttributeValue> item(
      Map<String, AttributeValue> key, String requestHash, String outcome,
      Map<String, AttributeValue> image, Instant expiresAt) {
    Map<String, AttributeValue> item = new HashMap<>(key);
    item.put(REQUEST_HASH, ItemAttributes.text(requestHash));
    item.put(OUTCOME, ItemAttributes.text(outcome));
    if (image != null) {
      item.put(RESULT, AttributeValue.fromM(image));
    }
    item.put(EXPIRES_AT, ItemAttributes.epochSeconds(expiresAt));
    return item;
  }

  public static Map<String, String> conditionNames() {
    return Map.of("#expiresAt", EXPIRES_AT);
  }

  public static Map<String, AttributeValue> conditionValues(Instant now) {
    return Map.of(":now", ItemAttributes.epochSeconds(now));
  }

  public static boolean expired(Map<String, AttributeValue> item,
      Instant now) {
    return Long.parseLong(item.get(EXPIRES_AT).n()) <= now.getEpochSecond();
  }

  public static String requestHash(Map<String, AttributeValue> item) {
    return item.get(REQUEST_HASH).s();
  }

  public static String outcome(Map<String, AttributeValue> item) {
    return item.get(OUTCOME).s();
  }

  /** A imagem gravada, ou {@code null} quando o comando apagou o recurso. */
  public static Map<String, AttributeValue> result(
      Map<String, AttributeValue> item) {
    AttributeValue result = item.get(RESULT);
    return result == null ? null : result.m();
  }

  /**
   * A imagem gravada pelo comando que nunca apaga o recurso.
   *
   * <p>
   * WHY: o recibo sem ela está corrompido, e a repetição falha dizendo isso, em
   * vez de responder sem o recurso.
   */
  public static Map<String, AttributeValue> keptResult(
      Map<String, AttributeValue> item) {
    Map<String, AttributeValue> image = result(item);
    if (image == null) {
      throw new IllegalStateException(
          "O recibo de idempotência não tem a imagem do recurso.");
    }
    return image;
  }
}
