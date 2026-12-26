package dev.processplatform.process.graph.domain.model;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * O vínculo de uma operação chamada por HTTP: o método, o caminho e, para cada
 * campo da entrada, da saída e de cada falha, onde ele fica.
 *
 * <p>
 * NOTE: {@code contentType} é o tipo do corpo enviado e falta ({@code null}) na
 * operação sem corpo. O campo cujo {@code name} é vazio ocupa o corpo inteiro,
 * quando a raiz dele não é um objeto.
 */
public record HttpBinding(Method method, String path, String contentType,
    List<InputField> input, List<OutputField> output, List<Fault> faults)
    implements
      ServiceBinding.Transport {

  /** O nome do transporte no documento. */
  public static final String TRANSPORT = "http";

  private static final String ACTIVITY = "http.operation";
  private static final String JSON = "application/json";
  private static final Pattern PATH_PARAMETER = Pattern
      .compile("\\{([^{}]+)\\}");
  private static final String PROXY_PREFIX = "proxy-";
  private static final Set<String> RESERVED_HEADERS = Set.of("authorization",
      "cookie", "host", "content-type", "content-length", "transfer-encoding",
      "connection", "traceparent", "tracestate", "baggage");

  /** Os métodos que uma operação importada pode usar. */
  public enum Method {
    GET,
    HEAD,
    POST,
    PUT,
    PATCH,
    DELETE;

    public static Optional<Method> fromValue(String value) {
      for (Method method : values()) {
        if (method.name().equals(value)) {
          return Optional.of(method);
        }
      }
      return Optional.empty();
    }
  }

  /** Onde um campo da entrada vai na chamada. */
  public enum Place {
    PATH("path"),
    QUERY("query"),
    HEADER("header"),
    BODY("body");

    private final String value;

    Place(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }

    public static Optional<Place> fromValue(String value) {
      for (Place place : values()) {
        if (place.value.equals(value)) {
          return Optional.of(place);
        }
      }
      return Optional.empty();
    }
  }

  /** Um campo da mensagem de entrada, com o lugar e o nome no transporte. */
  public record InputField(String field, Place place, String name) {

    public InputField {
      Objects.requireNonNull(field, "field");
      Objects.requireNonNull(place, "place");
      Objects.requireNonNull(name, "name");
    }
  }

  /** Um campo da mensagem de saída, com o nome no corpo da resposta. */
  public record OutputField(String field, String name) {

    public OutputField {
      Objects.requireNonNull(field, "field");
      Objects.requireNonNull(name, "name");
    }
  }

  /** O estado da resposta que devolve um erro declarado no processo. */
  public record Fault(String errorRef, int status) {

    private static final int FIRST_CLIENT_ERROR = 400;
    private static final int LAST_CLIENT_ERROR = 499;
    private static final Set<Integer> TEMPORARY = Set.of(408, 429);

    public Fault {
      Objects.requireNonNull(errorRef, "errorRef");
      if (!isDeclarable(status)) {
        throw new IllegalArgumentException(
            "o estado não é uma recusa definitiva do serviço: " + status);
      }
    }

    /**
     * WHY: só o 4xx definitivo é uma resposta do negócio. O 408, o 429 e o 5xx
     * dizem respeito ao momento, e no 5xx o efeito pode ter acontecido: como
     * erro declarado, seguiriam por uma borda e o esconderiam.
     */
    public static boolean isDeclarable(int status) {
      return status >= FIRST_CLIENT_ERROR && status <= LAST_CLIENT_ERROR
          && !TEMPORARY.contains(status);
    }
  }

  public HttpBinding {
    Objects.requireNonNull(method, "method");
    Objects.requireNonNull(path, "path");
    input = List.copyOf(input);
    output = List.copyOf(output);
    faults = List.copyOf(faults);
  }

  /**
   * WHY: a autenticação, o corpo, a ligação e o rastro são da conexão e da
   * plataforma; o contrato importado não os sobrescreve.
   */
  public static boolean isReservedHeader(String header) {
    String name = header.toLowerCase(Locale.ROOT);
    return RESERVED_HEADERS.contains(name) || name.startsWith(PROXY_PREFIX);
  }

  /**
   * Se o lugar leva o campo. O corpo em JSON leva qualquer um. A consulta e o
   * formulário levam também a lista de valores simples, com o nome repetido em
   * cada item, a forma padrão do OpenAPI. O caminho e o cabeçalho, só o valor
   * simples.
   */
  public boolean carries(Place place, ItemField field) {
    return field instanceof ActivityField || switch (place) {
      case PATH, HEADER -> false;
      case QUERY -> isSimpleList(field);
      case BODY -> JSON.equals(contentType) || isSimpleList(field);
    };
  }

  private static boolean isSimpleList(ItemField field) {
    return field instanceof ListField list
        && list.item() instanceof ListField.SimpleItem;
  }

  /** Os nomes entre chaves no caminho, na ordem dele. */
  public Set<String> pathParameters() {
    Set<String> names = new LinkedHashSet<>();
    Matcher matcher = PATH_PARAMETER.matcher(path);
    while (matcher.find()) {
      names.add(matcher.group(1));
    }
    return names;
  }

  /** Os campos da entrada que vão no lugar dado. */
  public List<InputField> inputIn(Place place) {
    return input.stream().filter(field -> field.place() == place).toList();
  }

  @Override
  public String value() {
    return TRANSPORT;
  }

  @Override
  public String activityName() {
    return ACTIVITY;
  }

  @Override
  public List<List<String>> inputPaths() {
    return input.stream().map(field -> List.of(field.field())).toList();
  }

  @Override
  public List<List<String>> outputPaths() {
    return output.stream().map(field -> List.of(field.field())).toList();
  }

  /** O objeto e a lista viajam inteiros, no lugar do campo da mensagem. */
  @Override
  public List<List<String>> placesOf(List<ItemField> fields) {
    return fields.stream().map(field -> List.of(field.name())).toList();
  }

  @Override
  public List<String> errorRefs() {
    return faults.stream().map(Fault::errorRef).toList();
  }

  @Override
  public Set<String> repeatedFaults() {
    Set<Integer> seen = new HashSet<>();
    Set<String> repeated = new LinkedHashSet<>();
    for (Fault fault : faults) {
      if (!seen.add(fault.status())) {
        repeated.add(String.valueOf(fault.status()));
      }
    }
    return repeated;
  }
}
