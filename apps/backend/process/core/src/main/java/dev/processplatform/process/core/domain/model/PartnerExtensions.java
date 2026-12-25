package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import dev.processplatform.process.core.ProcessError;

/**
 * Os valores de extensão do parceiro, como os do {@code BaseElement} do BPMN:
 * um objeto livre, de textos, números, lógicos, listas e objetos, que a
 * plataforma não interpreta e devolve igual.
 *
 * <p>
 * NOTE: a cópia guarda a ordem e o valor nulo, que {@code Map.copyOf}
 * recusaria. O tamanho soma um por nome e por valor, mais o comprimento de
 * cada um como texto.
 *
 * <p>
 * WHY: o parceiro inteiro cabe num item do DynamoDB, que vai até 400 KB; sem o
 * limite, um objeto grande demais viraria erro interno na gravação.
 */
public record PartnerExtensions(Map<String, Object> values) {

  static final int MAX_SIZE = 10_000;

  private static final PartnerExtensions NONE = new PartnerExtensions(
      Map.of());

  public PartnerExtensions {
    Objects.requireNonNull(values, "values");
    if (sizeOf(values) > MAX_SIZE) {
      throw ProcessError.invalidInput("As extensões do parceiro têm no máximo "
          + MAX_SIZE + " caracteres.");
    }
    values = membersOf(values);
  }

  /** Nenhum valor de extensão. */
  public static PartnerExtensions none() {
    return NONE;
  }

  /** As extensões do objeto recebido; o objeto que falta não traz nenhuma. */
  public static PartnerExtensions of(Map<String, Object> values) {
    if (values == null) {
      return NONE;
    }
    return new PartnerExtensions(values);
  }

  private static Map<String, Object> membersOf(Map<?, ?> members) {
    Map<String, Object> copy = new LinkedHashMap<>();
    for (Map.Entry<?, ?> member : members.entrySet()) {
      copy.put((String) member.getKey(), copyOf(member.getValue()));
    }
    return Collections.unmodifiableMap(copy);
  }

  private static List<Object> itemsOf(List<?> items) {
    List<Object> copy = new ArrayList<>();
    for (Object item : items) {
      copy.add(copyOf(item));
    }
    return Collections.unmodifiableList(copy);
  }

  private static Object copyOf(Object value) {
    return switch (value) {
      case Map<?, ?> members -> membersOf(members);
      case List<?> items -> itemsOf(items);
      case null, default -> value;
    };
  }

  private static int sizeOf(Object value) {
    return switch (value) {
      case Map<?, ?> members -> 1 + sizeOfMembers(members);
      case List<?> items -> 1 + sizeOfItems(items);
      case null, default -> 1 + String.valueOf(value).length();
    };
  }

  private static int sizeOfMembers(Map<?, ?> members) {
    int size = 0;
    for (Map.Entry<?, ?> member : members.entrySet()) {
      size += sizeOf(member.getKey()) + sizeOf(member.getValue());
    }
    return size;
  }

  private static int sizeOfItems(List<?> items) {
    int size = 0;
    for (Object item : items) {
      size += sizeOf(item);
    }
    return size;
  }
}
