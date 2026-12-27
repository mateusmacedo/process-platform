package dev.processplatform.process.adapters.out.contract;

import static dev.processplatform.process.adapters.out.contract.OperationNotices.quoted;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.eclipse.microprofile.openapi.models.Operation;
import org.eclipse.microprofile.openapi.models.PathItem;
import org.eclipse.microprofile.openapi.models.media.MediaType;
import org.eclipse.microprofile.openapi.models.parameters.Parameter;
import org.eclipse.microprofile.openapi.models.parameters.RequestBody;
import org.eclipse.microprofile.openapi.models.responses.APIResponse;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.graph.domain.model.HttpBinding;

/** Uma operação de um documento OpenAPI. */
final class OpenApiOperation {

  /** O endereço de uma operação no documento, com o que está escrito nele. */
  record Written(String path, HttpBinding.Method method, PathItem item,
      Operation operation) {

    String sourceKey() {
      return method + " " + path;
    }
  }

  private final Written written;
  private final String name;
  private final OpenApiParts parts;
  private final OperationNotices notices;

  OpenApiOperation(Written written, String name, OpenApiParts parts) {
    this.written = written;
    this.name = name;
    this.parts = parts;
    this.notices = new OperationNotices(written.sourceKey());
  }

  /** NOTE: a que não pode ser importada volta com o motivo, e não falha. */
  ServiceOperation read(OpenApiSecurity security) {
    try {
      return readWith(security);
    } catch (OperationRefused refused) {
      return ServiceOperation.refused(written.sourceKey(), name,
          written.method(), written.path(), refused.getMessage());
    }
  }

  private ServiceOperation readWith(OpenApiSecurity security) {
    CallPath.requireCallable(written.path());
    List<ServiceOperation.Parameter> parameters = parameters();
    ServiceOperation.Payload request = request();
    OperationAnswers answers = answers();
    answers.tellDropped(notices);
    security.read(written.operation(), notices);
    tellOwnServer();
    return new ServiceOperation(written.sourceKey(), name, written.method(),
        written.path(), parameters, request, answers.success(),
        answers.failures(), notices.found(), null);
  }

  private List<ServiceOperation.Parameter> parameters() {
    CallParameters found = new CallParameters(written.path(), notices);
    orEmpty(written.item().getParameters())
        .forEach(parameter -> add(parts.resolved(parameter), found));
    orEmpty(written.operation().getParameters())
        .forEach(parameter -> add(parts.resolved(parameter), found));
    return found.all();
  }

  private static List<Parameter> orEmpty(List<Parameter> parameters) {
    return parameters == null ? List.of() : parameters;
  }

  private void add(Parameter parameter, CallParameters into) {
    String label = parameter.getName();
    if (label == null || parameter.getIn() == null) {
      throw new OperationRefused(
          "A operação tem um parâmetro sem nome ou sem lugar.");
    }
    boolean required = Boolean.TRUE.equals(parameter.getRequired());
    Optional<HttpBinding.Place> place = HttpBinding.Place
        .fromValue(parameter.getIn().toString());
    if (place.isEmpty()) {
      notices.addTo(label, "cookie-parameter-dropped",
          "O serviço pede o cookie " + quoted(label)
              + ", que a chamada não envia.");
    } else if (parameter.getContent() != null) {
      dropEncoded(label, required);
    } else {
      into.add(new ServiceOperation.Parameter(place.get(), label, required,
          schemaOf(parameter), repeatsName(place.get(), parameter)));
    }
  }

  /** NOTE: no caminho e no cabeçalho, a lista vai sempre num texto só. */
  private static boolean repeatsName(HttpBinding.Place place,
      Parameter parameter) {
    return place == HttpBinding.Place.QUERY
        && !Boolean.FALSE.equals(parameter.getExplode());
  }

  /** WHY: o parâmetro com {@code content} leva um documento dentro do texto. */
  private void dropEncoded(String label, boolean required) {
    String subject = "O parâmetro " + quoted(label)
        + " leva um documento inteiro, e a chamada só leva um valor simples";
    if (required) {
      throw new OperationRefused(subject + "; ele é obrigatório.");
    }
    notices.addTo(label, OperationNotices.PARAMETER_DROPPED,
        subject + "; ele ficou de fora.");
  }

  /** NOTE: o parâmetro sem esquema aceita qualquer texto. */
  private JsonNode schemaOf(Parameter parameter) {
    return parameter.getSchema() == null
        ? CallParameters.text()
        : parts.schemaAt(parameter.getSchema());
  }

  private ServiceOperation.Payload request() {
    if (written.operation().getRequestBody() == null) {
      return null;
    }
    RequestBody body = parts.resolved(written.operation().getRequestBody());
    Map<String, MediaType> types = OpenApiParts.typesIn(body.getContent());
    if (types.isEmpty()) {
      return null;
    }
    String chosen = MediaTypes.sent(types.keySet())
        .orElseThrow(() -> new OperationRefused("O corpo do pedido usa "
            + quoted(types.keySet()) + ". A chamada só envia JSON ou"
            + " formulário simples."));
    tellOtherTypes(types.keySet(), chosen);
    MediaType content = types.get(chosen);
    return new ServiceOperation.Payload(MediaTypes.headerFor(chosen),
        Boolean.TRUE.equals(body.getRequired()),
        parts.schemaAt(content.getSchema()), joinedIn(content));
  }

  /** Os campos do formulário cuja lista vai num valor só. */
  private static Set<String> joinedIn(MediaType content) {
    return content.getEncoding() == null
        ? Set.of()
        : content.getEncoding().entrySet().stream()
            .filter(
                field -> Boolean.FALSE.equals(field.getValue().getExplode()))
            .map(Map.Entry::getKey).collect(Collectors.toUnmodifiableSet());
  }

  private void tellOtherTypes(Set<String> declared, String chosen) {
    List<String> others = declared.stream()
        .filter(type -> !type.equals(chosen)).toList();
    if (!others.isEmpty()) {
      notices.add(OperationNotices.OTHER_CONTENT_TYPE,
          "O corpo do pedido vai como " + quoted(chosen) + ". Não entrou: "
              + quoted(others) + ".");
    }
  }

  private OperationAnswers answers() {
    OperationAnswers found = new OperationAnswers();
    if (written.operation().getResponses() != null) {
      written.operation().getResponses().getAPIResponses()
          .forEach((status, response) -> found.add(status,
              answer(status, response)));
    }
    return found;
  }

  /**
   * NOTE: o estado da falha já diz qual é o erro. A que não está no arquivo só
   * fica sem a descrição e sem os campos; a de sucesso faz falta e recusa a
   * operação.
   */
  private OperationAnswers.Answer answer(String status, APIResponse declared) {
    try {
      return answer(parts.resolved(declared));
    } catch (OperationRefused elsewhere) {
      if (OperationAnswers.isSuccess(status)) {
        throw elsewhere;
      }
      return OperationAnswers.Answer.UNKNOWN;
    }
  }

  private OperationAnswers.Answer answer(APIResponse response) {
    Map<String, MediaType> types = answersWithBody()
        ? OpenApiParts.typesIn(response.getContent())
        : Map.of();
    Set<String> headers = response.getHeaders() == null
        ? Set.of()
        : response.getHeaders().keySet();
    JsonNode body = MediaTypes.answered(types.keySet())
        .map(type -> parts.schemaAt(types.get(type).getSchema())).orElse(null);
    return new OperationAnswers.Answer(response.getDescription(),
        types.keySet(), body, headers);
  }

  /** WHY: em HTTP, a resposta a um HEAD nunca traz corpo. */
  private boolean answersWithBody() {
    return written.method() != HttpBinding.Method.HEAD;
  }

  private void tellOwnServer() {
    if (written.operation().getServers() != null
        || written.item().getServers() != null) {
      notices.add(OperationNotices.SERVER_IGNORED,
          "O arquivo dá um endereço próprio a esta operação, e ele não é"
              + " usado: a chamada vai para o destino da conexão.");
    }
  }
}
