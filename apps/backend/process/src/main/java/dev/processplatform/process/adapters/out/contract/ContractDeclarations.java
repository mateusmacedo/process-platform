package dev.processplatform.process.adapters.out.contract;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.EndPointDeclaration;
import dev.processplatform.process.graph.domain.model.ErrorDeclaration;
import dev.processplatform.process.graph.domain.model.HttpBinding;
import dev.processplatform.process.graph.domain.model.InterfaceDeclaration;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.MessageDeclaration;
import dev.processplatform.process.graph.domain.model.OperationDeclaration;
import dev.processplatform.process.graph.domain.model.ServiceBinding;
import dev.processplatform.process.graph.domain.model.ServiceContract;

/**
 * As definições do processo para um contrato: a interface com as operações
 * escolhidas, as mensagens, as estruturas, os erros e os vínculos.
 *
 * <p>
 * NOTE: os ids só ligam uma definição à outra dentro da proposta. Quem a põe no
 * processo troca cada um por um id do documento.
 */
final class ContractDeclarations {

  private static final String CONTRACT = "contract";
  private static final String END_POINT = "endpoint";
  private static final String INTERFACE = "interface";

  private final ContractNames messageNames = new ContractNames();
  private final ContractNames errorNames = new ContractNames();
  private final List<ItemDeclaration> items = new ArrayList<>();
  private final List<MessageDeclaration> messages = new ArrayList<>();
  private final List<ErrorDeclaration> errors = new ArrayList<>();
  private final List<OperationDeclaration> operations = new ArrayList<>();
  private final List<ServiceBinding> bindings = new ArrayList<>();

  void add(ServiceOperation operation,
      OperationConversion.Converted converted) {
    int number = operations.size() + 1;
    String input = addMessage("in-" + number, operation.name() + ": pedido",
        converted.input());
    String output = converted.output().isEmpty()
        ? null
        : addMessage("out-" + number, operation.name() + ": resposta",
            converted.output());
    List<HttpBinding.Fault> faults = converted.failures().stream()
        .map(failure -> addError(number, operation, failure)).toList();
    String binding = "binding-" + number;
    bindings.add(new ServiceBinding(binding, operation.sourceKey(),
        new HttpBinding(operation.method(), operation.path(),
            contentTypeOf(operation, converted), converted.places(),
            converted.answers(), faults)));
    operations.add(new OperationDeclaration("operation-" + number,
        operation.name(), input, output,
        faults.stream().map(HttpBinding.Fault::errorRef).toList(), List.of(),
        Map.of(), binding));
  }

  /** A mensagem solta, sem operação: a do exemplo de JSON. */
  void addMessage(String name, List<ItemField> fields) {
    addMessage(Integer.toString(messages.size() + 1), name, fields);
  }

  /** NOTE: a mensagem sem campo nenhum fica sem estrutura. */
  private String addMessage(String key, String name, List<ItemField> fields) {
    String id = "message-" + key;
    messages.add(new MessageDeclaration(id, messageNames.readable(name),
        addItem("item-" + key, fields), List.of(), Map.of()));
    return id;
  }

  private HttpBinding.Fault addError(int number, ServiceOperation operation,
      OperationConversion.ConvertedFailure failure) {
    String key = "error-" + number + "-" + failure.status();
    String status = Integer.toString(failure.status());
    String reason = ContractNames.firstFilled(status, failure.description());
    errors.add(new ErrorDeclaration(key,
        errorNames.readable(operation.name() + ": " + reason),
        ContractNames.errorCode(operation.name(), failure.status()),
        addItem("item-" + key, failure.fields()), List.of(), Map.of()));
    return new HttpBinding.Fault(key, failure.status());
  }

  private String addItem(String id, List<ItemField> fields) {
    if (fields.isEmpty()) {
      return null;
    }
    items.add(new ItemDeclaration(id, ItemDeclaration.Kind.INFORMATION, false,
        new ItemDeclaration.Structure(fields), List.of(), Map.of()));
    return id;
  }

  private static String contentTypeOf(ServiceOperation operation,
      OperationConversion.Converted converted) {
    boolean hasBody = converted.places().stream()
        .anyMatch(place -> place.place() == HttpBinding.Place.BODY);
    return hasBody ? operation.request().contentType() : null;
  }

  /** As definições do contrato, com o ponto de acesso ainda sem conexão. */
  Declarations ofContract(ServiceContract.Source source) {
    ServiceContract contract = new ServiceContract(CONTRACT, source.title(),
        source, END_POINT, bindings);
    InterfaceDeclaration declared = new InterfaceDeclaration(INTERFACE,
        source.title(), operations, List.of(), Map.of(), CONTRACT);
    EndPointDeclaration endPoint = new EndPointDeclaration(END_POINT,
        source.title(), null, List.of(), Map.of());
    return declarations(List.of(declared), List.of(endPoint),
        List.of(contract));
  }

  /** Só as mensagens e as estruturas, sem serviço nenhum por trás. */
  Declarations ofMessages() {
    return declarations(List.of(), List.of(), List.of());
  }

  private Declarations declarations(List<InterfaceDeclaration> interfaces,
      List<EndPointDeclaration> endPoints, List<ServiceContract> contracts) {
    return new Declarations(items, errors, List.of(), List.of(), List.of(),
        messages, List.of(), List.of(), List.of(), interfaces, List.of(),
        Optional.empty(), endPoints, contracts);
  }
}
