package dev.processplatform.board.core.domain.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Um campo do tipo de cartão, no recorte de JSON Schema 2020-12 do ADR 0035:
 * o nome (a chave do valor no cartão), o rótulo da tela ({@code title}), o tipo
 * do campo, as opções da lista, o valor inicial ({@code default}) e se é
 * obrigatório.
 *
 * <p>
 * NOTE: o valor inicial é o que a tela mostra ao preencher o campo; o
 * {@code board} não o grava no cartão sozinho. Quem confere o esquema que
 * chega de fora é {@link CardFields#fromSchema(java.util.Map)}, que lista
 * tudo o que está fora do recorte; o construtor só guarda as invariantes.
 */
public record CardField(String name, String title, CardFieldKind kind,
    List<String> options, Optional<Object> defaultValue, boolean required) {

  public static final int NAME_MAX_LENGTH = 40;
  public static final int TITLE_MAX_LENGTH = 80;
  public static final int TEXT_MAX_LENGTH = 1_000;
  public static final int OPTIONS_MAX = 50;
  public static final int OPTION_MAX_LENGTH = 80;
  static final Pattern NAME_FORMAT = Pattern
      .compile("[A-Za-z][A-Za-z0-9_]{0," + (NAME_MAX_LENGTH - 1) + "}");

  public CardField {
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(title, "title");
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(defaultValue, "defaultValue");
    options = List.copyOf(options);
    defaultValue = defaultValue.map(FieldValue::normalized);
    if (!NAME_FORMAT.matcher(name).matches()) {
      throw new IllegalArgumentException("nome de campo inválido: " + name);
    }
    if (title.isBlank() || title.length() > TITLE_MAX_LENGTH) {
      throw new IllegalArgumentException("rótulo de campo inválido: " + title);
    }
    if ((kind == CardFieldKind.OPTIONS) == options.isEmpty()) {
      throw new IllegalArgumentException(
          "só a lista de opções tem opções: " + name);
    }
    if (defaultValue.isPresent() && !fits(kind, options, defaultValue.get())) {
      throw new IllegalArgumentException(
          "valor inicial fora do tipo do campo: " + name);
    }
  }

  /** Se o valor, já no formato do núcleo, serve a um campo deste tipo. */
  static boolean fits(CardFieldKind kind, List<String> options,
      Object value) {
    return switch (kind) {
      case TEXT -> value instanceof String text && !text.isEmpty()
          && text.length() <= TEXT_MAX_LENGTH;
      case NUMBER -> value instanceof BigDecimal;
      case DATE -> value instanceof String text && FieldValue.isDate(text);
      case BOOLEAN -> value instanceof Boolean;
      case OPTIONS -> value instanceof String text && options.contains(text);
    };
  }
}
