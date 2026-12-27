package dev.processplatform.process.adapters.out.contract;

import static dev.processplatform.process.adapters.out.contract.OperationNotices.quoted;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.core.domain.model.InvalidContract;
import dev.processplatform.process.graph.domain.model.HttpBinding;

/**
 * Um pedido de uma coleção do Postman. A coleção traz exemplos, e não
 * esquemas: as estruturas saem deles, com tudo opcional menos o do caminho.
 */
final class PostmanRequest {

  /**
   * O pedido como está na coleção: {@code request} é o pedido, {@code examples}
   * são as respostas guardadas e {@code auth} é a autenticação dele ou a da
   * pasta.
   */
  record Written(String name, HttpBinding.Method method,
      PostmanAddress address, JsonNode request, JsonNode examples,
      JsonNode auth) {

    String key() {
      return method + " " + address.path();
    }
  }

  private final Written written;
  private final String sourceKey;
  private final String name;
  private final OperationNotices notices;

  PostmanRequest(Written written, String sourceKey, String name) {
    this.written = written;
    this.sourceKey = sourceKey;
    this.name = name;
    this.notices = new OperationNotices(sourceKey);
  }

  /** NOTE: o que não pode ser importado volta com o motivo, e não falha. */
  ServiceOperation read(ConnectionAuth auth) {
    try {
      return readWith(auth);
    } catch (OperationRefused refused) {
      return ServiceOperation.refused(sourceKey, name, written.method(),
          written.address().path(), refused.getMessage());
    }
  }

  private ServiceOperation readWith(ConnectionAuth auth) {
    String path = written.address().path();
    CallPath.requireCallable(path);
    CallParameters parameters = new CallParameters(path, notices);
    addOptional(HttpBinding.Place.QUERY, written.address().query(),
        parameters);
    addOptional(HttpBinding.Place.HEADER,
        PostmanNames.ofHeaders(written.request().path("header")), parameters);
    ServiceOperation.Payload body = body(written.request().path("body"));
    OperationAnswers answers = answers();
    answers.tellDropped(notices);
    new PostmanAuth(written.auth()).read(auth, notices);
    return new ServiceOperation(sourceKey, name, written.method(), path,
        parameters.all(), body, answers.success(), answers.failures(),
        notices.found(), null);
  }

  private void addOptional(HttpBinding.Place place, Set<String> names,
      CallParameters into) {
    for (String known : knownNames(names)) {
      into.add(ServiceOperation.Parameter.text(place, known, false));
    }
  }

  private List<String> knownNames(Set<String> names) {
    names.stream().filter(PostmanAddress::isVariable)
        .forEach(variable -> notices.addTo(variable, "variable-name-dropped",
            "O nome " + quoted(variable) + " é uma variável do Postman; ele"
                + " ficou de fora."));
    return names.stream()
        .filter(candidate -> !PostmanAddress.isVariable(candidate)).toList();
  }

  private ServiceOperation.Payload body(JsonNode body) {
    String mode = body.path("mode").asText("");
    if (body.path("disabled").asBoolean()) {
      return null;
    }
    return switch (mode) {
      case "", "none" -> null;
      case "raw" -> raw(body.path("raw").asText(""));
      case "urlencoded" -> form(body.path("urlencoded"));
      default -> throw new OperationRefused("O corpo do pedido é do tipo "
          + quoted(mode) + ". A chamada só envia JSON ou formulário simples.");
    };
  }

  private static ServiceOperation.Payload raw(String text) {
    if (text.isBlank()) {
      return null;
    }
    JsonNode example = json(text).orElseThrow(() -> new OperationRefused(
        "O corpo do pedido não é um JSON. A chamada só envia JSON ou formulário"
            + " simples."));
    return new ServiceOperation.Payload(ServiceOperation.JSON, false,
        JsonExampleSchema.optional(example));
  }

  /** WHY: a variável fora de aspas não é JSON, e é comum num corpo. */
  private static Optional<JsonNode> json(String text) {
    return parsed(text)
        .or(() -> parsed(PostmanAddress.withoutVariables(text)));
  }

  /** NOTE: um texto ou um número solto não tem campos para levar. */
  private static Optional<JsonNode> parsed(String text) {
    try {
      return Optional.of(ContractText.parseJson(text))
          .filter(JsonNode::isContainerNode);
    } catch (InvalidContract notJson) {
      return Optional.empty();
    }
  }

  private ServiceOperation.Payload form(JsonNode pairs) {
    List<String> names = knownNames(PostmanNames.ofForm(pairs));
    if (names.isEmpty()) {
      return null;
    }
    ObjectNode schema = JsonNodeFactory.instance.objectNode();
    ObjectNode properties = schema.putObject(SchemaParts.PROPERTIES);
    names.forEach(field -> properties.set(field, CallParameters.text()));
    return new ServiceOperation.Payload(ServiceOperation.FORM, false, schema);
  }

  private OperationAnswers answers() {
    OperationAnswers found = new OperationAnswers();
    for (JsonNode example : written.examples()) {
      int status = example.path("code").asInt();
      if (status > 0) {
        found.add(Integer.toString(status), answer(example));
      }
    }
    return found;
  }

  /**
   * WHY: o cabeçalho de um exemplo é o que veio naquele dia, como a data e o
   * servidor; ele não é parte do contrato.
   */
  private OperationAnswers.Answer answer(JsonNode example) {
    String text = example.path("body").asText("");
    JsonNode body = json(text).map(JsonExampleSchema::optional).orElse(null);
    Set<String> types = text.isBlank() ? Set.of() : Set.of("texto");
    return new OperationAnswers.Answer(example.path("name").asText(""), types,
        body, Set.of());
  }
}
