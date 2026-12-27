package dev.processplatform.process.adapters.out.contract;

import static dev.processplatform.process.adapters.out.contract.OperationNotices.quoted;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;

import dev.processplatform.process.graph.domain.model.HttpBinding;

/** Os parâmetros de uma operação, um só por lugar e nome. */
final class CallParameters {

  private static final Pattern HEADER_NAME = Pattern
      .compile("[!#$%&'*+.^_`|~0-9A-Za-z-]+");

  /** WHY: a chamada sempre pede JSON; o OpenAPI também manda ignorá-lo. */
  private static final String ACCEPT = "Accept";

  private final OperationNotices notices;
  private final Set<String> inPath;
  private final Map<String, ServiceOperation.Parameter> found = new LinkedHashMap<>();

  CallParameters(String path, OperationNotices notices) {
    this.notices = notices;
    this.inPath = CallPath.parametersOf(path);
  }

  /** O repetido substitui o anterior: o da operação vale sobre o do caminho. */
  void add(ServiceOperation.Parameter parameter) {
    String name = parameter.name();
    if (name.isBlank()) {
      throw new OperationRefused("A operação tem um parâmetro sem nome.");
    }
    boolean taken = switch (parameter.place()) {
      case PATH -> isInPath(name);
      case HEADER -> isFreeHeader(name);
      case QUERY, BODY -> true;
    };
    if (taken) {
      found.put(keyOf(parameter.place(), name), parameter);
    }
  }

  private boolean isInPath(String name) {
    if (inPath.contains(name)) {
      return true;
    }
    notices.addTo(name, "path-parameter-dropped",
        "O parâmetro " + quoted(name) + " não está no caminho; ele ficou de"
            + " fora.");
    return false;
  }

  private boolean isFreeHeader(String name) {
    if (HttpBinding.isReservedHeader(name) || ACCEPT.equalsIgnoreCase(name)) {
      notices.addTo(name, "reserved-header-dropped",
          "O cabeçalho " + quoted(name) + " é escrito pela conexão ou pela"
              + " plataforma; ele não vira um campo.");
      return false;
    }
    if (!HEADER_NAME.matcher(name).matches()) {
      throw new OperationRefused(
          "O cabeçalho " + quoted(name) + " não tem um nome aceito em HTTP.");
    }
    return true;
  }

  /** WHY: o nome do cabeçalho não distingue maiúsculas; os demais, sim. */
  private static String keyOf(HttpBinding.Place place, String name) {
    return place.value() + ":" + (place == HttpBinding.Place.HEADER
        ? name.toLowerCase(Locale.ROOT)
        : name);
  }

  /**
   * Os parâmetros, com os do caminho que o arquivo não descreveu.
   *
   * <p>
   * WHY: sem um campo para cada nome entre chaves não há como montar o endereço
   * da chamada.
   */
  List<ServiceOperation.Parameter> all() {
    for (String name : inPath) {
      found.computeIfAbsent(keyOf(HttpBinding.Place.PATH, name),
          key -> ServiceOperation.Parameter.text(HttpBinding.Place.PATH, name,
              true));
    }
    return List.copyOf(found.values());
  }

  /** O esquema de um texto livre. */
  static JsonNode text() {
    return JsonNodeFactory.instance.objectNode().put("type", "string");
  }
}
