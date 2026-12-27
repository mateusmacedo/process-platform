package dev.processplatform.process.adapters.out.contract;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Os nomes de uma lista de nomes e valores do Postman, escrita em partes ou num
 * texto só.
 *
 * <p>
 * WHY: a lista costuma guardar segredo no valor; dela só se leem os nomes.
 */
final class PostmanNames {

  private static final String NAME = "key";

  private PostmanNames() {
  }

  /** Cabeçalhos: no texto, um por linha, com o nome antes dos dois pontos. */
  static Set<String> ofHeaders(JsonNode headers) {
    return of(headers, "\\R", ":");
  }

  /** Consulta ou formulário: no texto, {@code nome=valor&nome=valor}. */
  static Set<String> ofForm(JsonNode pairs) {
    return of(pairs, "&", "=");
  }

  private static Set<String> of(JsonNode pairs, String between,
      String afterName) {
    Stream<String> names = pairs.isTextual()
        ? Arrays.stream(pairs.textValue().split(between))
            .map(pair -> pair.split(afterName, 2)[0])
        : StreamSupport.stream(pairs.spliterator(), false)
            .map(pair -> pair.path(NAME).asText(""));
    return names.map(String::strip).filter(name -> !name.isEmpty())
        .collect(Collectors.toCollection(LinkedHashSet::new));
  }
}
