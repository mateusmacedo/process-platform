package dev.processplatform.access.core.domain.model;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

import dev.processplatform.access.core.AccessError;

/**
 * Os atributos de um membro no diretório do workspace: a chave e o valor que
 * filtram quem responde por um trabalho, como a região ou a filial.
 *
 * <p>
 * NOTE: a chave tem o formato das chaves de dado dos processos, porque é por
 * ela que um parâmetro do processo acha o atributo. O valor de um atributo não
 * vai para a mensagem de erro nem para o log; a chave vai.
 */
public record MemberAttributes(Map<String, String> values) {

  public static final int MAX_ATTRIBUTES = 20;
  public static final int MAX_VALUE_LENGTH = 200;

  private static final int MAX_KEY_LENGTH = 40;
  private static final Pattern KEY = Pattern
      .compile("[a-z][a-z0-9_]{0," + (MAX_KEY_LENGTH - 1) + "}");
  private static final MemberAttributes NONE = new MemberAttributes(Map.of());

  public MemberAttributes {
    Objects.requireNonNull(values, "values");
    if (values.size() > MAX_ATTRIBUTES) {
      throw AccessError.invalidInput(
          "O membro passa de " + MAX_ATTRIBUTES + " atributos");
    }
    Map<String, String> accepted = new TreeMap<>();
    for (Map.Entry<String, String> attribute : values.entrySet()) {
      String key = requireKey(attribute.getKey());
      accepted.put(key, requireValue(key, attribute.getValue()));
    }
    values = Collections.unmodifiableMap(accepted);
  }

  public static MemberAttributes none() {
    return NONE;
  }

  /** As chaves que entraram, saíram ou mudaram de valor desde a leitura. */
  public Set<String> changedSince(MemberAttributes previous) {
    Set<String> keys = new TreeSet<>(values.keySet());
    keys.addAll(previous.values.keySet());
    keys.removeIf(key -> Objects.equals(values.get(key),
        previous.values.get(key)));
    return Collections.unmodifiableSet(keys);
  }

  private static String requireKey(String key) {
    if (key == null || !KEY.matcher(key).matches()) {
      throw AccessError.invalidInput("A chave do atributo começa com letra "
          + "minúscula e só tem letras minúsculas sem acento, números e _, até "
          + MAX_KEY_LENGTH + " caracteres");
    }
    return key;
  }

  private static String requireValue(String key, String value) {
    String text = value == null ? "" : value.strip();
    if (text.isEmpty()) {
      throw AccessError.invalidInput("O atributo " + key + " está sem valor");
    }
    if (text.length() > MAX_VALUE_LENGTH) {
      throw AccessError.invalidInput("O valor do atributo " + key
          + " passa de " + MAX_VALUE_LENGTH + " caracteres");
    }
    return text;
  }
}
