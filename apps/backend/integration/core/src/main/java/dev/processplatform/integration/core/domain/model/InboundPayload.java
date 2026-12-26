package dev.processplatform.integration.core.domain.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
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
public record InboundPayload(InboundKind kind, Map<String, String> fields,
    Map<String, Object> values) {

  /** Limite do título, o mesmo do cartão no quadro (board). */
  static final int TITLE_MAX_LENGTH = 80;
  /** Limite da descrição, o mesmo texto longo do cartão no quadro (board). */
  static final int DESCRIPTION_MAX_LENGTH = 1_000;
  static final int RUN_ID_MAX_LENGTH = 128;
  static final int EVENT_NAME_MAX_LENGTH = 500;
  static final int SUMMARY_MAX_LENGTH = 80;
  /** Os níveis de campos que uma estrutura de dados do processo tem. */
  static final int MAX_STRUCTURE_DEPTH = 5;
  private static final String TITLE_FIELD = "title";
  private static final String RUN_ID_FIELD = "runId";
  private static final String EVENT_NAME_FIELD = "eventName";
  private static final String SIGNAL_NAME_FIELD = "signalName";
  private static final String MESSAGE_NAME_FIELD = "messageName";
  private static final String VALUES_FIELD = "values";
  private static final Set<String> PUBLISH_FIELDS = Set.of(SIGNAL_NAME_FIELD);
  private static final Set<String> MESSAGE_FIELDS = Set
      .of(MESSAGE_NAME_FIELD);

  private static final Set<String> CARD_FIELDS = Set.of(TITLE_FIELD,
      "description");
  private static final Set<String> SIGNAL_FIELDS = Set.of(RUN_ID_FIELD,
      EVENT_NAME_FIELD);
  /**
   * WHY: a chave de um objeto da carga é sempre texto, mas o tipo dela não diz
   * isso. A ordem é a do texto, a mesma da ordem natural de um texto, para o
   * resumo de uma carga já recebida não mudar.
   */
  private static final Comparator<Object> BY_NAME = Comparator
      .comparing(Object::toString);

  public InboundPayload {
    fields = Collections.unmodifiableMap(new TreeMap<>(fields));
    values = Collections.unmodifiableMap(new TreeMap<>(values));
  }

  /** A carga só de textos, sem valores de sinal nem de mensagem. */
  public InboundPayload(InboundKind kind, Map<String, String> fields) {
    this(kind, fields, Map.of());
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
    Map<String, Object> values = new LinkedHashMap<>();
    Set<String> allowed = switch (kind) {
      case CREATE_CARD -> CARD_FIELDS;
      case SIGNAL_RUN -> SIGNAL_FIELDS;
      case PUBLISH_SIGNAL -> PUBLISH_FIELDS;
      case PUBLISH_MESSAGE -> MESSAGE_FIELDS;
    };
    for (Map.Entry<String, ?> entry : raw.entrySet()) {
      if (kind.carriesValues() && VALUES_FIELD.equals(entry.getKey())) {
        readValues(entry.getValue(), values, refusals);
      } else if (!allowed.contains(entry.getKey())) {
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
    return new InboundPayload(kind, fields, values);
  }

  /** O tipo do esquema do contrato que a mensagem publica. */
  public String messageType() {
    return switch (kind) {
      case CREATE_CARD -> "card.create-requested.v1";
      case SIGNAL_RUN -> "run.external-signal-requested.v1";
      case PUBLISH_SIGNAL -> "run.signal-publication-requested.v1";
      case PUBLISH_MESSAGE -> "run.message-publication-requested.v1";
    };
  }

  /** O resumo curto que o painel mostra, sem o corpo inteiro. */
  public String summary() {
    String text = fields.get(switch (kind) {
      case CREATE_CARD -> TITLE_FIELD;
      case SIGNAL_RUN -> EVENT_NAME_FIELD;
      case PUBLISH_SIGNAL -> SIGNAL_NAME_FIELD;
      case PUBLISH_MESSAGE -> MESSAGE_NAME_FIELD;
    });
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
    if (!values.isEmpty()) {
      describe(values, parts);
    }
    return RequestFingerprint.of(parts.toArray(String[]::new));
  }

  private static void checkRequired(InboundKind kind,
      Map<String, String> fields,
      List<FieldRefusal> refusals) {
    switch (kind) {
      case CREATE_CARD -> {
        requireText(fields, TITLE_FIELD, TITLE_MAX_LENGTH, refusals);
        checkLength(fields, "description", DESCRIPTION_MAX_LENGTH, refusals);
      }
      case SIGNAL_RUN -> {
        requireText(fields, RUN_ID_FIELD, RUN_ID_MAX_LENGTH, refusals);
        requireText(fields, EVENT_NAME_FIELD, EVENT_NAME_MAX_LENGTH,
            refusals);
      }
      case PUBLISH_SIGNAL -> requireText(fields, SIGNAL_NAME_FIELD,
          EVENT_NAME_MAX_LENGTH, refusals);
      case PUBLISH_MESSAGE -> requireText(fields, MESSAGE_NAME_FIELD,
          EVENT_NAME_MAX_LENGTH, refusals);
    }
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
      case SIGNAL_NAME_FIELD -> "o sinal";
      case MESSAGE_NAME_FIELD -> "a mensagem";
      default -> "o evento";
    };
  }

  /**
   * Os valores do sinal ou da mensagem, nas formas que a execução lê: texto,
   * número, verdadeiro ou falso, nulo, objeto e lista. A estrutura declarada no
   * processo é conferida na execução que recebe.
   */
  private static void readValues(Object raw, Map<String, Object> values,
      List<FieldRefusal> refusals) {
    if (!(raw instanceof Map<?, ?> entries)) {
      refusals.add(new FieldRefusal(VALUES_FIELD,
          "O campo precisa ser um objeto."));
      return;
    }
    entries.forEach((name, value) -> {
      if (isAccepted(value, 1)) {
        values.put(String.valueOf(name), value);
      } else {
        refusals.add(new FieldRefusal(VALUES_FIELD + "." + name,
            "Este formato de valor não é aceito."));
      }
    });
  }

  /** {@code level} é o nível do campo na estrutura, a partir de 1. */
  private static boolean isAccepted(Object value, int level) {
    return switch (value) {
      case null -> true;
      case Map<?, ?> members -> level < MAX_STRUCTURE_DEPTH
          && members.values().stream()
              .allMatch(member -> isAccepted(member, level + 1));
      case List<?> items -> items.stream()
          .allMatch(item -> isItem(item) && isAccepted(item, level));
      default -> isSimple(value);
    };
  }

  /** O item é um valor simples ou um objeto: lista de listas não existe. */
  private static boolean isItem(Object value) {
    return value instanceof Map<?, ?> || isSimple(value);
  }

  private static boolean isSimple(Object value) {
    return value instanceof String || value instanceof Number
        || value instanceof Boolean;
  }

  /**
   * Os valores em partes com o tipo e o tamanho na frente, para duas cargas
   * diferentes nunca darem o mesmo resumo.
   */
  private static void describe(Object value, List<String> parts) {
    switch (value) {
      case null -> {
        parts.add("null");
        parts.add("null");
      }
      case Map<?, ?> map -> {
        parts.add("map:" + map.size());
        sortedByName(map).forEach((name, member) -> {
          parts.add(String.valueOf(name));
          describe(member, parts);
        });
      }
      case List<?> list -> {
        parts.add("list:" + list.size());
        list.forEach(member -> describe(member, parts));
      }
      default -> {
        parts.add(value.getClass().getSimpleName());
        parts.add(String.valueOf(value));
      }
    }
  }

  private static Map<Object, Object> sortedByName(Map<?, ?> map) {
    Map<Object, Object> sorted = new TreeMap<>(BY_NAME);
    sorted.putAll(map);
    return sorted;
  }
}
