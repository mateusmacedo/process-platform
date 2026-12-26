package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Optional;

/**
 * Onde termina a leitura de um dado por dentro de uma estrutura: o campo
 * encontrado, ou vazio, com o caminho até o primeiro nome que ela não tem.
 */
public record StructurePath(Optional<ItemField> field, String read) {

  private static final String SEPARATOR = ".";

  /**
   * Segue {@code names} a partir dos campos, só por dentro de objetos.
   *
   * <p>
   * NOTE: a lista não tem campos: o item dela se lê por um macro da CEL
   * ({@code itens.map(i, i.sku)}), e o caminho da expressão para na lista.
   */
  public static StructurePath of(List<ItemField> fields, List<String> names) {
    List<ItemField> within = fields;
    Optional<ItemField> found = Optional.empty();
    for (int depth = 0; depth < names.size(); depth++) {
      String name = names.get(depth);
      found = within.stream().filter(field -> field.name().equals(name))
          .findFirst();
      if (found.isEmpty()) {
        return new StructurePath(found, upTo(names, depth));
      }
      within = found.get() instanceof ObjectField object
          ? object.fields()
          : List.of();
    }
    return new StructurePath(found, String.join(SEPARATOR, names));
  }

  private static String upTo(List<String> names, int depth) {
    return String.join(SEPARATOR, names.subList(0, depth + 1));
  }
}
