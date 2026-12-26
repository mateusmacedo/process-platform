package dev.processplatform.process.document;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Onde se está no esquema trazido.
 *
 * @param path
 *          o caminho do campo, como {@code itens[].preco}; vazio na raiz
 * @param level
 *          o nível do campo; os da raiz são o primeiro
 * @param followed
 *          as referências seguidas para chegar até aqui
 */
record SchemaPlace(String path, int level, Set<String> followed) {

  static SchemaPlace root(Set<String> followed) {
    return new SchemaPlace("", 0, followed);
  }

  SchemaPlace child(String name) {
    String inside = path.isEmpty() ? name : path + "." + name;
    return new SchemaPlace(inside, level + 1, followed);
  }

  /** O item da lista que está aqui; ele não conta como nível. */
  SchemaPlace item() {
    return new SchemaPlace(path + "[]", level, followed);
  }

  SchemaPlace after(Set<String> references) {
    Set<String> all = new LinkedHashSet<>(followed);
    all.addAll(references);
    return new SchemaPlace(path, level, all);
  }
}
