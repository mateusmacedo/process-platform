package dev.processplatform.process.adapters.out.contract;

import static dev.processplatform.process.adapters.out.contract.OperationNotices.quoted;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import javax.wsdl.BindingOperation;
import javax.wsdl.Fault;
import javax.wsdl.Input;
import javax.wsdl.Message;
import javax.wsdl.Operation;
import javax.wsdl.Output;
import javax.wsdl.Part;
import javax.xml.namespace.QName;

import dev.processplatform.process.core.domain.model.ContractNotice;

/**
 * Lê uma operação de um {@code binding} em SOAP. A que a chamada não sabe
 * fazer sai com o motivo, e não com exceção, para aparecer na lista.
 */
final class WsdlOperation {

  private static final String RPC = "rpc";
  private static final String ENCODED = "encoded";
  private static final Set<String> OVER_HTTP = Set.of(
      "http://schemas.xmlsoap.org/soap/http",
      "http://www.w3.org/2003/05/soap/bindings/HTTP/");

  private final SoapExtensions.Envelope envelope;
  private final BindingOperation bound;
  private final SoapExtensions.Action action;
  private final XsdSchemas schemas;

  WsdlOperation(SoapExtensions.Envelope envelope, BindingOperation bound,
      XsdSchemas schemas) {
    this.envelope = envelope;
    this.bound = bound;
    this.action = SoapExtensions.actionOf(bound);
    this.schemas = schemas;
  }

  SoapOperation read(String sourceKey, String name) {
    OperationNotices notices = new OperationNotices(sourceKey);
    SoapOperation.Content content;
    try {
      content = content(notices);
    } catch (OperationRefused refused) {
      content = SoapOperation.Content.refused(refused.getMessage());
    }
    return new SoapOperation(sourceKey, name, envelope.version(),
        ContractNames.firstFilled(null, action.uri()), content, schemas);
  }

  private SoapOperation.Content content(OperationNotices notices) {
    requireDocumentOverHttp();
    Operation operation = described();
    QName request = requestOf(operation);
    QName response = responseOf(operation);
    List<String> headers = SoapExtensions
        .headersIn(bound.getBindingInput().getExtensibilityElements());
    if (!headers.isEmpty()) {
      notices.add("soap-header-dropped", "O serviço descreve os cabeçalhos "
          + quoted(headers) + " no envelope, que a chamada não envia.");
    }
    List<SoapOperation.Fault> faults = faultsOf(operation, notices);
    List<ContractNotice> found = notices.found();
    return new SoapOperation.Content(request, response, faults, found, null);
  }

  private void requireDocumentOverHttp() {
    if (!OVER_HTTP.contains(envelope.protocol())) {
      throw new OperationRefused(
          "O serviço recebe o envelope por outro meio, e não por HTTP.");
    }
    if (RPC.equals(ContractNames.firstFilled("", action.style(),
        envelope.style()))) {
      throw new OperationRefused(
          "A operação usa o estilo RPC, e a chamada só faz o estilo documento.");
    }
  }

  private Operation described() {
    Operation operation = bound.getOperation();
    if (operation == null || operation.isUndefined()) {
      throw new OperationRefused("A operação não está descrita no arquivo, e"
          + " outro arquivo não é buscado.");
    }
    return operation;
  }

  private QName requestOf(Operation operation) {
    Input input = operation.getInput();
    if (input == null || bound.getBindingInput() == null) {
      throw new OperationRefused(
          "É o serviço que começa esta operação; ela não recebe um pedido.");
    }
    return elementOf(input.getMessage(),
        bound.getBindingInput().getExtensibilityElements());
  }

  /** Vazio ({@code null}) na operação que não responde. */
  private QName responseOf(Operation operation) {
    Output output = operation.getOutput();
    if (output == null || bound.getBindingOutput() == null) {
      return null;
    }
    return elementOf(output.getMessage(),
        bound.getBindingOutput().getExtensibilityElements());
  }

  private static QName elementOf(Message message, List<?> extensions) {
    SoapExtensions.Body body = SoapExtensions.bodyIn(extensions)
        .orElseThrow(() -> new OperationRefused(
            "O corpo do envelope não é só XML, como na mensagem com anexo."));
    if (ENCODED.equals(body.use())) {
      throw new OperationRefused("A operação usa valores codificados (encoded),"
          + " e a chamada só envia o XML como o esquema o descreve.");
    }
    List<Part> parts = partsOf(message, body.parts());
    if (parts.size() != 1) {
      throw new OperationRefused("O corpo do envelope tem " + parts.size()
          + " partes, e a chamada envia um elemento só.");
    }
    return elementOf(parts.getFirst())
        .orElseThrow(() -> new OperationRefused("A parte "
            + quoted(parts.getFirst().getName())
            + " diz um tipo, e não um elemento, como no estilo RPC."));
  }

  private static List<Part> partsOf(Message message, List<String> names) {
    if (message == null || message.isUndefined()) {
      throw new OperationRefused("A mensagem da operação não está descrita no"
          + " arquivo, e outro arquivo não é buscado.");
    }
    List<Part> parts = new ArrayList<>();
    for (Object part : message.getOrderedParts(names)) {
      parts.add((Part) part);
    }
    return parts;
  }

  private static Optional<QName> elementOf(Part part) {
    return Optional.ofNullable(part.getElementName());
  }

  /**
   * NOTE: a biblioteca não guarda a ordem dos erros; a do nome é a mesma em
   * toda leitura.
   */
  private static List<SoapOperation.Fault> faultsOf(Operation operation,
      OperationNotices notices) {
    List<Fault> declared = new ArrayList<>();
    for (Object fault : operation.getFaults().values()) {
      declared.add((Fault) fault);
    }
    declared.sort(Comparator.comparing(Fault::getName));
    List<SoapOperation.Fault> faults = new ArrayList<>();
    Set<QName> elements = new HashSet<>();
    for (Fault fault : declared) {
      detailOf(fault).filter(elements::add).ifPresentOrElse(
          element -> faults
              .add(new SoapOperation.Fault(fault.getName(), element)),
          () -> notices.addTo(fault.getName(), "fault-dropped",
              "O erro " + quoted(fault.getName()) + " ficou de fora: o detalhe"
                  + " dele não é um elemento só dele."));
    }
    return faults;
  }

  private static Optional<QName> detailOf(Fault fault) {
    Message message = fault.getMessage();
    if (message == null || message.isUndefined()) {
      return Optional.empty();
    }
    List<Part> parts = partsOf(message, null);
    return parts.size() == 1 ? elementOf(parts.getFirst()) : Optional.empty();
  }
}
