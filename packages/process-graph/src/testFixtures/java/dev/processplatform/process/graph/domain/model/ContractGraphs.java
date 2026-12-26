package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.process.graph.domain.port.out.ActivityTypes;

/**
 * O contrato de estoque importado, com uma operação HTTP e uma SOAP, e os
 * blocos que as chamam.
 */
public final class ContractGraphs {

  /** Reserva um produto por HTTP, responde com a reserva e pode recusar. */
  public static final String RESERVE = "op-reservar";
  /** Lê o saldo por SOAP e pode devolver um {@code Fault}. */
  public static final String BALANCE = "op-saldo";
  public static final String STOCK = "if-estoque";
  public static final String CONTRACT = "ct-estoque";
  public static final String END_POINT = "ep-estoque";
  public static final String CONNECTION = "con-estoque";
  public static final String RESERVE_BINDING = "bd-reservar";
  public static final String BALANCE_BINDING = "bd-saldo";
  public static final String OUT_OF_STOCK = "err-sem-saldo";
  public static final String OUT_OF_STOCK_CODE = "reservar_produto_409";
  public static final String UNKNOWN_PRODUCT = "err-produto";
  public static final String UNKNOWN_PRODUCT_CODE = "produto_inexistente";

  /** A atividade guiada por operação que chama por HTTP. */
  public static final ActivityType HTTP_OPERATION = guided("http.operation",
      "Chamar operação HTTP");
  /** A atividade guiada por operação que chama por SOAP. */
  public static final ActivityType SOAP_CALL = guided("soap.call",
      "Chamar operação SOAP");

  private static final String RESERVE_INPUT = "item-reservar";
  private static final String RESERVE_OUTPUT = "item-reserva";
  private static final String BALANCE_INPUT = "item-saldo";
  private static final String BALANCE_OUTPUT = "item-saldo-lido";
  private static final String NAMESPACE = "urn:estoque";

  private ContractGraphs() {
  }

  private static ActivityType guided(String name, String title) {
    return new ActivityType(new ActivityRef(name, 1), title,
        ActivityCategory.REQUEST, "http", List.of(), List.of(),
        List.of("http_client_error"), true);
  }

  /** O catálogo inicial e as duas atividades guiadas por operação. */
  public static ActivityTypes catalog() {
    return ActivityTypes.of(List.of(TestActivities.HTTP_REQUEST,
        TestActivities.EMAIL_SEND, OperationGraphs.ORDER_LOOKUP,
        HTTP_OPERATION, SOAP_CALL));
  }

  /** A interface de estoque, com o contrato e a conexão dela. */
  public static Declarations declarations() {
    return declaring(reserving(), balance());
  }

  /** As mesmas definições, com a reserva vinculada do jeito dado. */
  public static Declarations declaring(HttpBinding reserve) {
    return declaring(reserve, balance());
  }

  /** As mesmas definições, com o saldo vinculado do jeito dado. */
  public static Declarations declaring(SoapBinding balance) {
    return declaring(reserving(), balance);
  }

  private static Declarations declaring(HttpBinding reserve,
      SoapBinding balance) {
    return new Declarations(
        List.of(
            item(RESERVE_INPUT, text("codigo", true), text("deposito", false),
                number("quantidade", true)),
            item(RESERVE_OUTPUT, text("reserva", true), ActivityField.of(
                "validade", "Validade", ActivityField.Type.DATE, false)),
            item(BALANCE_INPUT, text("codigo", true), text("deposito", false)),
            item(BALANCE_OUTPUT, number("saldo", true))),
        List.of(
            error(OUT_OF_STOCK, "Reservar: sem saldo", OUT_OF_STOCK_CODE),
            error(UNKNOWN_PRODUCT, "Produto inexistente",
                UNKNOWN_PRODUCT_CODE)),
        List.of(), List.of(), List.of(),
        List.of(message("msg-reservar", "estoque.reservar", RESERVE_INPUT),
            message("msg-reserva", "estoque.reservado", RESERVE_OUTPUT),
            message("msg-saldo", "estoque.saldo", BALANCE_INPUT),
            message("msg-saldo-lido", "estoque.saldo.lido", BALANCE_OUTPUT)),
        List.of(), List.of(), List.of(),
        List.of(stock(CONTRACT, reserveOperation(RESERVE_BINDING),
            balanceOperation())),
        List.of(), Optional.empty(), List.of(endPoint(CONNECTION)),
        List.of(contract(CONTRACT,
            new ServiceBinding(RESERVE_BINDING,
                "POST /produtos/{codigo}/reservas", reserve),
            new ServiceBinding(BALANCE_BINDING, "SaldoPort.ConsultarSaldo",
                balance))));
  }

  /** O vínculo da reserva: um campo no caminho, um na consulta e o corpo. */
  public static HttpBinding reserving() {
    return http("/produtos/{codigo}/reservas",
        List.of(in("codigo", HttpBinding.Place.PATH, "codigo"),
            in("deposito", HttpBinding.Place.QUERY, "warehouse-id"),
            in("quantidade", HttpBinding.Place.BODY, "quantity")),
        List.of(out("reserva", "reservationId"), out("validade", "expiresAt")),
        List.of(new HttpBinding.Fault(OUT_OF_STOCK, 409)));
  }

  public static HttpBinding http(String path,
      List<HttpBinding.InputField> input, List<HttpBinding.OutputField> output,
      List<HttpBinding.Fault> faults) {
    return new HttpBinding(HttpBinding.Method.POST, path, "application/json",
        input, output, faults);
  }

  public static HttpBinding.InputField in(String field,
      HttpBinding.Place place, String name) {
    return new HttpBinding.InputField(field, place, name);
  }

  public static HttpBinding.OutputField out(String field, String name) {
    return new HttpBinding.OutputField(field, name);
  }

  /** O vínculo do saldo, com o produto e o depósito no envelope. */
  public static SoapBinding balance() {
    return soap(List.of(part("codigo", "Codigo"), part("deposito", "Deposito")),
        List.of(fault(UNKNOWN_PRODUCT, "ProdutoInexistente")));
  }

  public static SoapBinding soap(List<SoapBinding.Part> input,
      List<SoapBinding.Fault> faults) {
    return new SoapBinding(SoapBinding.Version.V1_1,
        "urn:estoque/ConsultarSaldo",
        new SoapBinding.Message(element("ConsultarSaldo"), input),
        new SoapBinding.Message(element("ConsultarSaldoResponse"),
            List.of(part("saldo", "Saldo"))),
        faults);
  }

  public static SoapBinding.Part part(String path, String name) {
    return new SoapBinding.Part(path, element(name));
  }

  public static SoapBinding.Fault fault(String errorRef, String name) {
    return new SoapBinding.Fault(errorRef, element(name));
  }

  public static SoapBinding.ElementName element(String name) {
    return new SoapBinding.ElementName(name, NAMESPACE);
  }

  public static EndPointDeclaration endPoint(String connectionId) {
    return new EndPointDeclaration(END_POINT, "Estoque", connectionId,
        List.of(), Map.of());
  }

  public static ServiceContract contract(String id,
      ServiceBinding... bindings) {
    return new ServiceContract(id, "API de estoque",
        new ServiceContract.Source("openapi", "Estoque", "2.3.0"), END_POINT,
        List.of(bindings));
  }

  /** A interface de estoque, apontando o contrato dado. */
  public static InterfaceDeclaration stock(String implementationRef,
      OperationDeclaration... operations) {
    return new InterfaceDeclaration(STOCK, "Estoque", List.of(operations),
        List.of(), Map.of(), implementationRef);
  }

  /** A operação de reserva, apontando o vínculo dado. */
  public static OperationDeclaration reserveOperation(
      String implementationRef) {
    return new OperationDeclaration(RESERVE, "Reservar produto",
        "msg-reservar", "msg-reserva", List.of(OUT_OF_STOCK), List.of(),
        Map.of(), implementationRef);
  }

  private static OperationDeclaration balanceOperation() {
    return new OperationDeclaration(BALANCE, "Consultar saldo", "msg-saldo",
        "msg-saldo-lido", List.of(UNKNOWN_PRODUCT), List.of(), Map.of(),
        BALANCE_BINDING);
  }

  /** As mesmas definições, com a interface dada no lugar da de estoque. */
  public static Declarations withInterface(Declarations declared,
      InterfaceDeclaration replacement) {
    return rebuilt(declared, declared.itemDefinitions(), declared.errors(),
        List.of(replacement), declared.endPoints(),
        declared.serviceContracts());
  }

  /** As mesmas definições, com os erros dados no lugar dos delas. */
  public static Declarations withErrors(Declarations declared,
      ErrorDeclaration... errors) {
    return rebuilt(declared, declared.itemDefinitions(), List.of(errors),
        declared.interfaces(), declared.endPoints(),
        declared.serviceContracts());
  }

  /** As mesmas definições, com os pontos de acesso e os contratos dados. */
  public static Declarations withContracts(Declarations declared,
      List<EndPointDeclaration> endPoints, List<ServiceContract> contracts) {
    return rebuilt(declared, declared.itemDefinitions(), declared.errors(),
        declared.interfaces(), endPoints, contracts);
  }

  /** As mesmas definições, com os campos dados na entrada da reserva. */
  public static Declarations withReserveInput(Declarations declared,
      ItemField... fields) {
    return withFields(declared, RESERVE_INPUT, fields);
  }

  /** As mesmas definições, com os campos dados na saída da reserva. */
  public static Declarations withReserveOutput(Declarations declared,
      ItemField... fields) {
    return withFields(declared, RESERVE_OUTPUT, fields);
  }

  /** As mesmas definições, com os campos dados na entrada do saldo. */
  public static Declarations withBalanceInput(Declarations declared,
      ItemField... fields) {
    return withFields(declared, BALANCE_INPUT, fields);
  }

  private static Declarations withFields(Declarations declared, String itemId,
      ItemField... fields) {
    List<ItemDeclaration> items = new ArrayList<>();
    for (ItemDeclaration item : declared.itemDefinitions()) {
      items.add(item.id().equals(itemId) ? item(itemId, fields) : item);
    }
    return rebuilt(declared, items, declared.errors(), declared.interfaces(),
        declared.endPoints(), declared.serviceContracts());
  }

  private static Declarations rebuilt(Declarations declared,
      List<ItemDeclaration> items, List<ErrorDeclaration> errors,
      List<InterfaceDeclaration> interfaces,
      List<EndPointDeclaration> endPoints, List<ServiceContract> contracts) {
    return new Declarations(items, errors, declared.eventDefinitions(),
        declared.escalations(), declared.signals(), declared.messages(),
        declared.correlationProperties(), declared.correlationKeys(),
        declared.correlationSubscriptions(), interfaces,
        declared.supportedInterfaceRefs(), declared.collaboration(), endPoints,
        contracts);
  }

  public static ErrorDeclaration error(String id, String name, String code) {
    return new ErrorDeclaration(id, name, code, null, List.of(), Map.of());
  }

  public static ActivityField text(String name, boolean required) {
    return ActivityField.of(name, name, ActivityField.Type.TEXT, required);
  }

  public static ActivityField number(String name, boolean required) {
    return ActivityField.of(name, name, ActivityField.Type.NUMBER, required);
  }

  private static ItemDeclaration item(String id, ItemField... fields) {
    return new ItemDeclaration(id, ItemDeclaration.Kind.INFORMATION, false,
        new ItemDeclaration.Structure(List.of(fields)), List.of(), Map.of());
  }

  private static MessageDeclaration message(String id, String name,
      String itemRef) {
    return new MessageDeclaration(id, name, itemRef, List.of(), Map.of());
  }

  /** O bloco que reserva por HTTP, com um par de campo e expressão. */
  public static Node reserving(String id, String... inputs) {
    return calling(id, NodeKind.AUTOMATED_TASK, HTTP_OPERATION, RESERVE,
        inputs);
  }

  /** O bloco com a atividade guiada e a operação dadas. */
  public static Node calling(String id, NodeKind kind, ActivityType activity,
      String operationRef, String... inputs) {
    return TestActivities.block(id, kind, activity, CONNECTION, inputs)
        .with(NodeField.OPERATION_REF, operationRef);
  }
}
