package dev.processplatform.integration.core.domain.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.IntegrationError.FieldRefusal;

/**
 * A carga de uma mensagem de entrada, já conferida pelo tipo da integração.
 * Campo desconhecido, campo que não é texto e campo fora do limite são
 * recusados;
 * a lista de recusas vai inteira para quem chamou.
 *
 * <p>
 * WHY: o workspace, o destino e a integração não vêm da carga: vêm do cadastro
 * e
 * do token. Por isso a carga aceita só o que o remetente controla.
 */
public record InboundPayload(InboundKind kind, Map<String, String> fields) {

  /** Limite do título, o mesmo do cartão no quadro (board). */
  static final int TITLE_MAX_LENGTH = 80;
  /** Limite da descrição, o mesmo texto longo do cartão no quadro (board). */
  static final int DESCRIPTION_MAX_LENGTH = 1_000;
  static final int RUN_ID_MAX_LENGTH = 128;
  static final int EVENT_NAME_MAX_LENGTH = 500;
  static final int SUMMARY_MAX_LENGTH = 80;
  private static final String TITLE_FIELD = "title";
  private static final String RUN_ID_FIELD = "runId";
  private static final String EVENT_NAME_FIELD = "eventName";

  private static final Set<String> CARD_FIELDS = Set.of(TITLE_FIELD,
      "description");
  private static final Set<String> SIGNAL_FIELDS = Set.of(RUN_ID_FIELD,
      EVENT_NAME_FIELD);

  public InboundPayload {
    fields = Collections.unmodifiableMap(new TreeMap<>(fields));
  }

  /**
   * Confere a carga contra o tipo da integração e devolve os campos aceitos.
   *
   * @throws IntegrationError {@code inbound_message_invalid} com a lista de
   *                          campos
   */
  public static InboundPayload parse(InboundKind kind, Map<String, ?> raw) {
    List<FieldRefusal> refusals = new ArrayList<>();
    Map<String, String> fields = new LinkedHashMap<>();
    Set<String> allowed = kind == InboundKind.CREATE_CARD
        ? CARD_FIELDS
        : SIGNAL_FIELDS;
    for (Map.Entry<String, ?> entry : raw.entrySet()) {
      if (!allowed.contains(entry.getKey())) {
        refusals.add(new FieldRefusal(entry.getKey(),
            "Campo desconhecido para esta integração."));
      } else if (!(entry.getValue() instanceof String text)) {
        refusals.add(new FieldRefusal(entry.getKey(),
            "O campo precisa ser um texto."));
      } else {
        fields.put(entry.getKey(), text);
      }
    }
    if (refusals.isEmpty()) {
      checkRequired(kind, fields, refusals);
    }
    if (!refusals.isEmpty()) {
      throw IntegrationError.inboundMessageInvalid(refusals);
    }
    return new InboundPayload(kind, fields);
  }

  /** O tipo do esquema do contrato que a mensagem publica. */
  public String messageType() {
    return kind == InboundKind.CREATE_CARD
        ? "card.create-requested.v1"
        : "run.external-signal-requested.v1";
  }

  /** O resumo curto que o painel mostra, sem o corpo inteiro. */
  public String summary() {
    String text = fields.get(kind == InboundKind.CREATE_CARD
        ? TITLE_FIELD
        : EVENT_NAME_FIELD);
    return text.length() <= SUMMARY_MAX_LENGTH
        ? text
        : text.substring(0, SUMMARY_MAX_LENGTH);
  }

  /** O resumo SHA-256 da carga, para a repetição com a mesma chave. */
  public String fingerprint() {
    List<String> parts = new ArrayList<>();
    parts.add(kind.name());
    fields.forEach((name, value) -> {
      parts.add(name);
      parts.add(value);
    });
    return RequestFingerprint.of(parts.toArray(String[]::new));
  }

  private static void checkRequired(InboundKind kind,
      Map<String, String> fields,
      List<FieldRefusal> refusals) {
    if (kind == InboundKind.CREATE_CARD) {
      requireText(fields, TITLE_FIELD, TITLE_MAX_LENGTH, refusals);
      checkLength(fields, "description", DESCRIPTION_MAX_LENGTH, refusals);
      return;
    }
    requireText(fields, RUN_ID_FIELD, RUN_ID_MAX_LENGTH, refusals);
    requireText(fields, EVENT_NAME_FIELD, EVENT_NAME_MAX_LENGTH, refusals);
  }

  private static void requireText(Map<String, String> fields, String name,
      int maxLength, List<FieldRefusal> refusals) {
    String value = fields.get(name);
    if (value == null || value.isBlank()) {
      refusals.add(new FieldRefusal(name, "Informe " + article(name) + "."));
      return;
    }
    checkLength(fields, name, maxLength, refusals);
  }

  private static void checkLength(Map<String, String> fields, String name,
      int maxLength, List<FieldRefusal> refusals) {
    String value = fields.get(name);
    if (value != null && value.length() > maxLength) {
      refusals.add(new FieldRefusal(name,
          "O campo tem no máximo " + maxLength + " caracteres."));
    }
  }

  private static String article(String name) {
    return switch (name) {
      case TITLE_FIELD -> "o título";
      case RUN_ID_FIELD -> "a execução";
      default -> "o evento";
    };
  }
}
