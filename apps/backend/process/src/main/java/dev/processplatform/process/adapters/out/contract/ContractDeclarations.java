package dev.processplatform.process.adapters.out.contract;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.EndPointDeclaration;
import dev.processplatform.process.graph.domain.model.ErrorDeclaration;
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

  void add(DescribedOperation operation, ProposedCall call) {
    int number = operations.size() + 1;
    String input = addMessage("in-" + number, operation.name() + ": pedido",
        call.input());
    String output = call.output().isEmpty()
        ? null
        : addMessage("out-" + number, operation.name() + ": resposta",
            call.output());
    List<String> errorRefs = call.errors().stream()
        .map(error -> addError(number, operation, error)).toList();
    String binding = "binding-" + number;
    bindings.add(new ServiceBinding(binding, operation.sourceKey(),
        call.transport(errorRefs)));
    operations.add(new OperationDeclaration("operation-" + number,
        operation.name(), input, output, errorRefs, List.of(), Map.of(),
        binding));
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

  private String addError(int number, DescribedOperation operation,
      ProposedCall.DeclaredError error) {
    String id = "error-" + number + "-" + error.key();
    errors.add(new ErrorDeclaration(id,
        errorNames.readable(operation.name() + ": " + error.reason()),
        error.code(), addItem("item-" + id, error.fields()), List.of(),
        Map.of()));
    return id;
  }

  private String addItem(String id, List<ItemField> fields) {
    if (fields.isEmpty()) {
      return null;
    }
    items.add(new ItemDeclaration(id, ItemDeclaration.Kind.INFORMATION, false,
        new ItemDeclaration.Structure(fields), List.of(), Map.of()));
    return id;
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
