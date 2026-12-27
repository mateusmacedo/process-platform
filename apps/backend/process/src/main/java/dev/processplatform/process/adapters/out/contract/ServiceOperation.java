package dev.processplatform.process.adapters.out.contract;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.core.domain.model.ContractNotice;
import dev.processplatform.process.graph.domain.model.HttpBinding;

/**
 * Uma operação HTTP como o arquivo a descreve, igual em qualquer formato, com as
 * estruturas ainda em JSON Schema.
 *
 * <p>
 * NOTE: {@code request}, {@code response} e {@code refusal} podem faltar
 * ({@code null}). Com {@code refusal}, a operação não pode ser importada, e o
 * que vem antes dele não foi lido por inteiro.
 */
record ServiceOperation(String sourceKey, String name,
    HttpBinding.Method method, String path, List<Parameter> parameters,
    Payload request, Payload response, List<Failure> failures,
    List<ContractNotice> notices, String refusal)
    implements
      DescribedOperation {

  /** O tipo de conteúdo do corpo em JSON. */
  static final String JSON = "application/json";
  /** O tipo de conteúdo do corpo em formulário. */
  static final String FORM = "application/x-www-form-urlencoded";

  /**
   * Um valor que vai no caminho, na consulta ou num cabeçalho. Com
   * {@code repeats}, uma lista vai com o nome repetido, um por valor.
   */
  record Parameter(HttpBinding.Place place, String name, boolean required,
      JsonNode schema, boolean repeats) {

    static Parameter text(HttpBinding.Place place, String name,
        boolean required) {
      return new Parameter(place, name, required, CallParameters.text(),
          false);
    }
  }

  /**
   * Um corpo, com o tipo de conteúdo que a chamada envia. {@code joined} são os
   * campos do formulário cuja lista não vai com o nome repetido.
   */
  record Payload(String contentType, boolean required, JsonNode schema,
      Set<String> joined) {

    Payload(String contentType, boolean required, JsonNode schema) {
      this(contentType, required, schema, Set.of());
    }

    boolean isForm() {
      return FORM.equals(contentType);
    }
  }

  /** Uma resposta de falha; {@code schema} falta na que não tem corpo. */
  record Failure(int status, String description, JsonNode schema) {
  }

  ServiceOperation {
    Objects.requireNonNull(sourceKey, "sourceKey");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(method, "method");
    Objects.requireNonNull(path, "path");
    parameters = List.copyOf(parameters);
    failures = List.copyOf(failures);
    notices = List.copyOf(notices);
  }

  static ServiceOperation refused(String sourceKey, String name,
      HttpBinding.Method method, String path, String reason) {
    return new ServiceOperation(sourceKey, name, method, path, List.of(),
        null, null, List.of(), List.of(), reason);
  }

  @Override
  public String transport() {
    return HttpBinding.TRANSPORT;
  }

  @Override
  public String summary() {
    return method + " " + path;
  }

  @Override
  public Optional<String> refusalIn(JsonNode document) {
    return OperationConversion.refusalOf(this, document);
  }

  @Override
  public ProposedCall callIn(JsonNode document) {
    return new HttpCall(this, OperationConversion.convert(this, document));
  }
}
