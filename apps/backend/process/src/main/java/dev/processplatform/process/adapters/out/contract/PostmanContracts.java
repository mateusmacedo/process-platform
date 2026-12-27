package dev.processplatform.process.adapters.out.contract;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.core.domain.model.ContractFile;
import dev.processplatform.process.core.domain.model.ContractIndex;
import dev.processplatform.process.core.domain.model.InvalidContract;
import dev.processplatform.process.graph.domain.model.HttpBinding;
import dev.processplatform.process.graph.domain.model.ServiceContract;

/** Lê uma coleção do Postman, nas versões 2.0 e 2.1. */
final class PostmanContracts {

  /** O nome do formato na origem do contrato. */
  static final String FORMAT = "postman";

  private static final String INFO = "info";
  private static final String ITEMS = "item";
  private static final String AUTH = "auth";
  private static final Pattern ANY_VERSION = Pattern.compile("/collection/v");
  private static final Pattern ACCEPTED = Pattern
      .compile("/collection/v2\\.[01]\\b");

  private final JsonNode collection;
  private final List<PostmanRequest.Written> requests = new ArrayList<>();
  private int otherMethods;

  private PostmanContracts(JsonNode collection) {
    this.collection = collection;
  }

  /** Verdadeiro na coleção do Postman, de qualquer versão. */
  static boolean describes(JsonNode document) {
    return ANY_VERSION.matcher(schemaOf(document)).find();
  }

  private static String schemaOf(JsonNode document) {
    return document.path(INFO).path("schema").asText("");
  }

  static ServiceDescription read(ContractFile file, JsonNode collection) {
    if (!ACCEPTED.matcher(schemaOf(collection)).find()) {
      throw new InvalidContract(InvalidContract.Code.FORMAT_NOT_SUPPORTED,
          "O arquivo usa outra versão da coleção do Postman. Exporte a coleção"
              + " na versão 2.1.");
    }
    return new PostmanContracts(collection).describe(file);
  }

  private ServiceDescription describe(ContractFile file) {
    collect(collection.path(ITEMS), collection.path(AUTH));
    ContractIndex.requireReadableCount(requests.size());
    ConnectionAuth auth = new ConnectionAuth();
    List<ServiceOperation> operations = operations(auth);
    JsonNode info = collection.path(INFO);
    ServiceContract.Source source = ContractNames.source(FORMAT, file,
        info.path("name").asText(""), info.path("version").asText(""));
    return new ServiceDescription(source, collection, operations, 0,
        notices(auth).found());
  }

  /** NOTE: a pasta e o pedido sem autenticação própria usam a de cima. */
  private void collect(JsonNode items, JsonNode inherited) {
    for (JsonNode item : items) {
      if (item.path(ITEMS).isArray()) {
        collect(item.path(ITEMS), ownOr(inherited, item.path(AUTH)));
      } else if (item.hasNonNull("request")) {
        collectRequest(item, inherited);
      }
    }
  }

  private static JsonNode ownOr(JsonNode inherited, JsonNode own) {
    return own.isObject() ? own : inherited;
  }

  /** NOTE: o pedido pode ser só o endereço; nesse caso ele é um GET. */
  private void collectRequest(JsonNode item, JsonNode inherited) {
    JsonNode request = item.path("request");
    PostmanAddress address = PostmanAddress
        .of(request.isTextual() ? request : request.path("url"));
    String method = request.path("method").asText("GET")
        .toUpperCase(Locale.ROOT);
    HttpBinding.Method.fromValue(method).ifPresentOrElse(
        accepted -> requests.add(new PostmanRequest.Written(
            item.path("name").asText(""), accepted, address, request,
            item.path("response"), ownOr(inherited, request.path(AUTH)))),
        () -> otherMethods++);
  }

  /**
   * WHY: a coleção repete o mesmo endereço com corpos diferentes; o nome do
   * pedido diz qual é qual, e a chave não muda quando eles trocam de ordem.
   */
  private List<ServiceOperation> operations(ConnectionAuth auth) {
    Map<String, Long> repeated = requests.stream()
        .collect(Collectors.groupingBy(
            PostmanRequest.Written::key, Collectors.counting()));
    ContractNames keys = new ContractNames();
    ContractNames names = new ContractNames();
    Function<PostmanRequest.Written, String> keyOf = written -> repeated
        .get(written.key()) == 1
            ? written.key()
            : keys.readable(written.key() + " (" + written.name() + ")");
    return requests.stream()
        .map(written -> new PostmanRequest(written, keyOf.apply(written),
            names.readable(
                ContractNames.firstFilled(written.key(), written.name())))
            .read(auth))
        .toList();
  }

  private FileNotices notices(ConnectionAuth auth) {
    FileNotices notices = new FileNotices();
    notices.addAll(auth.notices());
    notices.addServerIgnored();
    notices.add(OperationNotices.VALUE_DROPPED,
        "Da coleção só entraram os nomes dos campos: os valores de exemplo, as"
            + " variáveis, as chaves e os cabeçalhos das respostas ficaram de"
            + " fora.");
    notices.addOtherMethods(otherMethods);
    return notices;
  }
}
