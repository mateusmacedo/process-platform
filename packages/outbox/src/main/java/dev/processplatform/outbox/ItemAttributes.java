package dev.processplatform.outbox;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * Os valores dos itens que as três tabelas gravam do mesmo jeito: a chave
 * {@code pk} e {@code sk}, o texto, o número, o instante em segundos do TTL e o
 * instante ordenável das chaves de índice.
 */
public final class ItemAttributes {

  public static final String PARTITION_KEY = "pk";
  public static final String SORT_KEY = "sk";

  /**
   * WHY: as chaves dos índices ordenam como texto; com largura fixa, a ordem
   * do texto é a do tempo (o {@code Instant.toString} encurta as frações).
   */
  private static final DateTimeFormatter SORTABLE = DateTimeFormatter
      .ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSSSSS'Z'")
      .withZone(ZoneOffset.UTC);

  private ItemAttributes() {
  }

  public static Map<String, AttributeValue> keyOf(String partition,
      String sort) {
    return Map.of(PARTITION_KEY, text(partition), SORT_KEY, text(sort));
  }

  /** A chave do item lido, sem os outros atributos. */
  public static Map<String, AttributeValue> keyOf(
      Map<String, AttributeValue> item) {
    return Map.of(PARTITION_KEY, item.get(PARTITION_KEY), SORT_KEY,
        item.get(SORT_KEY));
  }

  public static AttributeValue text(String value) {
    return AttributeValue.fromS(value);
  }

  public static AttributeValue number(long value) {
    return AttributeValue.fromN(Long.toString(value));
  }

  public static AttributeValue epochSeconds(Instant instant) {
    return number(instant.getEpochSecond());
  }

  public static String sortable(Instant instant) {
    return SORTABLE.format(instant);
  }

  /**
   * O instante de uma chave de índice, o inverso de {@link #sortable}; falha
   * com {@code DateTimeParseException} quando o texto não está no formato.
   */
  static Instant fromSortable(String text) {
    return ZonedDateTime.parse(text, SORTABLE).toInstant();
  }
}
