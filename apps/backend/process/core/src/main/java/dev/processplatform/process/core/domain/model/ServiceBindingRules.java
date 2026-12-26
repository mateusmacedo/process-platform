package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.ErrorDeclaration;
import dev.processplatform.process.graph.domain.model.HttpBinding;
import dev.processplatform.process.graph.domain.model.HttpBinding.InputField;
import dev.processplatform.process.graph.domain.model.HttpBinding.Place;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.OperationDeclaration;
import dev.processplatform.process.graph.domain.model.ServiceBinding;
import dev.processplatform.process.graph.domain.model.SoapBinding;
import dev.processplatform.process.graph.domain.model.StructurePath;

/**
 * O vínculo diante da operação que o usa: cada campo das mensagens tem um lugar
 * na chamada, cada lugar serve a um campo que existe, e cada falha devolve um
 * erro da operação.
 *
 * <p>
 * NOTE: cada código sai uma vez por operação, com todos os campos dele, porque
 * a chave do problema é o código e o id da operação.
 */
record ServiceBindingRules(OperationDeclaration operation,
    ServiceBinding binding, Declarations declarations) {

  List<ValidationIssue> issues() {
    List<ItemField> input = declarations
        .messageFields(operation.inMessageRef());
    List<ItemField> output = declarations
        .messageFields(operation.outMessageRef());
    ServiceBinding.Transport transport = binding.transport();
    List<ValidationIssue> issues = new ArrayList<>();
    issueOf("binding-field-without-place",
        "tem campos sem lugar na chamada",
        both(unplaced(input, transport.inputPaths()),
            unplaced(output, transport.outputPaths())))
        .ifPresent(issues::add);
    issueOf("binding-unknown-field",
        "dá lugar a campos que as mensagens dela não têm",
        both(unknown(input, transport.inputPaths()),
            unknown(output, transport.outputPaths())))
        .ifPresent(issues::add);
    issueOf("binding-repeated-place",
        "dá mais de um lugar ao mesmo campo ou o mesmo lugar a mais de um campo",
        both(repeated(transport), shared(transport)))
        .ifPresent(issues::add);
    issues.addAll(switch (transport) {
      case HttpBinding http -> httpIssues(http, input);
      case SoapBinding soap -> List.<ValidationIssue>of();
    });
    issueOf("binding-fault-error",
        "liga falhas a erros que ela não declara ou que não têm código",
        foreignErrors()).ifPresent(issues::add);
    issueOf("binding-repeated-fault",
        "liga a mesma falha a mais de um erro", transport.repeatedFaults())
        .ifPresent(issues::add);
    issueOf("binding-structure-misplaced",
        "põe objetos ou listas onde a chamada não os leva",
        misplaced(transport, input, output)).ifPresent(issues::add);
    return issues;
  }

  private List<ValidationIssue> httpIssues(HttpBinding http,
      List<ItemField> input) {
    List<ValidationIssue> issues = new ArrayList<>();
    issueOf("binding-path-mismatch",
        "tem um caminho que não combina com os campos dele",
        mismatchedInPath(http)).ifPresent(issues::add);
    issueOf("binding-optional-path-field",
        "leva no caminho campos que não são obrigatórios",
        optionalInPath(http, input)).ifPresent(issues::add);
    issueOf("binding-reserved-header",
        "escreve cabeçalhos reservados à conexão ou à plataforma",
        namesOf(http.inputIn(Place.HEADER)).stream()
            .filter(HttpBinding::isReservedHeader).toList())
        .ifPresent(issues::add);
    return issues;
  }

  private Optional<ValidationIssue> issueOf(String code, String problem,
      Collection<String> names) {
    if (names.isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(ValidationIssue.ofDeclaration(code, operation.id(),
        "A operação " + ServiceContractRules.quoted(operation.name()) + " "
            + problem + ": " + String.join(", ", names) + "."));
  }

  private static List<String> both(List<String> input, List<String> output) {
    return Stream.concat(input.stream(), output.stream()).distinct().toList();
  }

  /** O objeto com um campo de dentro no vínculo já tem lugar. */
  private static List<String> unplaced(List<ItemField> fields,
      List<List<String>> paths) {
    Set<String> placed = paths.stream().map(List::getFirst)
        .collect(Collectors.toSet());
    return fields.stream().map(ItemField::name)
        .filter(Predicate.not(placed::contains)).toList();
  }

  private static List<String> unknown(List<ItemField> fields,
      List<List<String>> paths) {
    return paths.stream()
        .filter(path -> StructurePath.of(fields, path).field().isEmpty())
        .map(path -> String.join(".", path)).toList();
  }

  private static List<String> repeated(ServiceBinding.Transport transport) {
    return both(repeatedPaths(transport.inputPaths()),
        repeatedPaths(transport.outputPaths()));
  }

  private static List<String> repeatedPaths(List<List<String>> paths) {
    return paths.stream().map(path -> String.join(".", path))
        .collect(Collectors.groupingBy(path -> path, LinkedHashMap::new,
            Collectors.counting()))
        .entrySet().stream().filter(path -> path.getValue() > 1)
        .map(Map.Entry::getKey).toList();
  }

  /** Os campos de entrada que a chamada escreveria no mesmo lugar. */
  private static List<String> shared(ServiceBinding.Transport transport) {
    return switch (transport) {
      case HttpBinding http -> sharedInHttp(http);
      case SoapBinding soap -> List.of();
    };
  }

  /**
   * NOTE: o campo que é o corpo inteiro (nome vazio) disputa o lugar com
   * qualquer outro campo do corpo.
   */
  private static List<String> sharedInHttp(HttpBinding http) {
    boolean wholeBody = namesOf(http.inputIn(Place.BODY)).contains("");
    return Stream.of(Place.values())
        .flatMap(place -> http.inputIn(place).stream()
            .collect(Collectors.groupingBy(
                field -> placeOf(place, field, wholeBody), LinkedHashMap::new,
                Collectors.toList()))
            .values().stream())
        .filter(fields -> fields.size() > 1).flatMap(List::stream)
        .map(InputField::field).toList();
  }

  private static String placeOf(Place place, InputField field,
      boolean wholeBody) {
    return switch (place) {
      case BODY -> wholeBody ? "" : field.name();
      case HEADER -> field.name().toLowerCase(Locale.ROOT);
      case PATH, QUERY -> field.name();
    };
  }

  /** O campo que a mensagem não tem já é outro problema. */
  private static List<String> misplaced(ServiceBinding.Transport transport,
      List<ItemField> input, List<ItemField> output) {
    return switch (transport) {
      case HttpBinding http -> http.input().stream()
          .filter(place -> StructurePath.of(input, List.of(place.field()))
              .field().filter(field -> !http.carries(place.place(), field))
              .isPresent())
          .map(InputField::field).toList();
      case SoapBinding soap -> both(whole(input, soap.inputPaths()),
          whole(output, soap.outputPaths()));
    };
  }

  /**
   * Os caminhos que param num objeto ou numa lista: cada elemento do envelope
   * leva um valor simples, e o objeto entra pelos campos de dentro.
   */
  private static List<String> whole(List<ItemField> fields,
      List<List<String>> paths) {
    return paths.stream()
        .filter(path -> StructurePath.of(fields, path).field()
            .filter(field -> !(field instanceof ActivityField)).isPresent())
        .map(path -> String.join(".", path)).toList();
  }

  private static List<String> namesOf(List<InputField> fields) {
    return fields.stream().map(InputField::name).toList();
  }

  private static List<String> mismatchedInPath(HttpBinding http) {
    Set<String> parameters = http.pathParameters();
    List<String> written = namesOf(http.inputIn(Place.PATH));
    return both(
        parameters.stream().filter(Predicate.not(written::contains)).toList(),
        written.stream().filter(Predicate.not(parameters::contains))
            .toList());
  }

  private static List<String> optionalInPath(HttpBinding http,
      List<ItemField> input) {
    Set<String> optional = input.stream()
        .filter(Predicate.not(ItemField::required)).map(ItemField::name)
        .collect(Collectors.toSet());
    return http.inputIn(Place.PATH).stream().map(InputField::field)
        .filter(optional::contains).toList();
  }

  /**
   * NOTE: o erro que a operação refere e que o processo não declara já é um
   * problema dela ({@link InterfaceRules}).
   */
  private List<String> foreignErrors() {
    return binding.transport().errorRefs().stream()
        .filter(ref -> !operation.errorRefs().contains(ref)
            || declarations.error(ref).filter(ServiceBindingRules::isUncoded)
                .isPresent())
        .distinct().map(this::nameOfError).toList();
  }

  private static boolean isUncoded(ErrorDeclaration error) {
    return Names.isBlank(error.errorCode());
  }

  private String nameOfError(String ref) {
    return declarations.error(ref).map(
        error -> CollaborationIssues.nameOrId(error.name(), error.id()))
        .orElse(ref);
  }
}
