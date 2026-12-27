package dev.processplatform.process.adapters.out.contract;

import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.TextNode;

/**
 * O endereço de um pedido do Postman, sem o servidor: o caminho, com cada
 * variável entre chaves, e os nomes da consulta.
 */
record PostmanAddress(String path, Set<String> query) {

  private static final String SLASH = "/";
  private static final String SCHEME_END = "://";
  /** Uma variável do Postman, como <code>{{pedido}}</code>. */
  private static final Pattern VARIABLE = Pattern
      .compile("\\{\\{([^{}]+)\\}\\}");
  /** Uma parte do caminho que é uma variável, como {@code /:pedido}. */
  private static final Pattern PATH_VARIABLE = Pattern
      .compile("(?<=/):([^/{}]+)");

  /** O endereço vem em partes ou num texto só. */
  static PostmanAddress of(JsonNode url) {
    String text = url.isTextual()
        ? url.textValue()
        : url.path("raw").asText("");
    String[] halves = text.split("#", 2)[0].split("\\?", 2);
    JsonNode segments = url.path("path");
    String path = segments.isEmpty() && !segments.isTextual()
        ? afterServer(halves[0])
        : joined(segments);
    String written = halves.length > 1 ? halves[1] : "";
    JsonNode query = url.path("query").isArray()
        ? url.path("query")
        : TextNode.valueOf(written);
    return new PostmanAddress(withBraces(path), PostmanNames.ofForm(query));
  }

  private static String afterServer(String address) {
    int scheme = address.indexOf(SCHEME_END);
    int from = scheme < 0 ? 0 : scheme + SCHEME_END.length();
    int slash = address.indexOf(SLASH, from);
    return slash < 0 ? SLASH : address.substring(slash);
  }

  private static String joined(JsonNode segments) {
    if (segments.isTextual()) {
      String path = segments.textValue();
      return path.startsWith(SLASH) ? path : SLASH + path;
    }
    return StreamSupport.stream(segments.spliterator(), false)
        .map(PostmanAddress::segment)
        .collect(Collectors.joining(SLASH, SLASH, ""));
  }

  private static String segment(JsonNode segment) {
    return segment.isObject()
        ? segment.path("value").asText("")
        : segment.asText("");
  }

  private static String withBraces(String path) {
    String variables = VARIABLE.matcher(path).replaceAll("{$1}");
    return PATH_VARIABLE.matcher(variables).replaceAll("{$1}");
  }

  /** Verdadeiro no nome que só se conhece com a coleção aberta no Postman. */
  static boolean isVariable(String name) {
    return VARIABLE.matcher(name).find();
  }

  /** O texto com um nulo no lugar de cada variável. */
  static String withoutVariables(String text) {
    return VARIABLE.matcher(text).replaceAll("null");
  }
}
