package dev.processplatform.process.adapters.out.contract;

import java.util.ArrayList;
import java.util.List;

import javax.wsdl.Binding;
import javax.wsdl.BindingOperation;
import javax.wsdl.Definition;
import javax.wsdl.WSDLException;
import javax.wsdl.factory.WSDLFactory;
import javax.wsdl.xml.WSDLReader;
import javax.xml.namespace.QName;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;

import dev.processplatform.process.core.domain.model.ContractFile;
import dev.processplatform.process.core.domain.model.ContractIndex;
import dev.processplatform.process.core.domain.model.InvalidContract;
import dev.processplatform.process.graph.domain.model.ServiceContract;
import org.w3c.dom.Document;

/**
 * Lê um WSDL 1.1: cada operação de cada {@code binding} em SOAP vira uma
 * operação do contrato.
 */
final class WsdlContracts {

  /** O nome do formato na origem do contrato. */
  static final String FORMAT = "wsdl";

  static final String NAMESPACE = "http://schemas.xmlsoap.org/wsdl/";

  private static final String VERBOSE = "javax.wsdl.verbose";
  private static final String IMPORTS = "javax.wsdl.importDocuments";
  private static final String PARSE_SCHEMAS = "com.ibm.wsdl.parseXMLSchemas";

  /** Uma operação de um {@code binding}, antes de ser lida. */
  private record Found(Binding binding, SoapExtensions.Envelope envelope,
      BindingOperation operation) {

    /** WHY: o {@code binding} não repete no arquivo; a porta pode repetir. */
    String key() {
      return binding.getQName().getLocalPart() + "." + operation.getName();
    }
  }

  private final WsdlOutline outline;
  private final Definition definition;
  private final XsdSchemas schemas;
  private final List<Found> found = new ArrayList<>();
  private int otherProtocols;

  private WsdlContracts(WsdlOutline outline, Definition definition,
      XsdSchemas schemas) {
    this.outline = outline;
    this.definition = definition;
    this.schemas = schemas;
  }

  static ServiceDescription read(ContractFile file, Document document) {
    return opened(document).describe(file);
  }

  /**
   * WHY: a falha das bibliotecas cita nomes e valores do arquivo e não tem um
   * tipo só; ela não segue como causa.
   */
  private static WsdlContracts opened(Document document) {
    try {
      return new WsdlContracts(new WsdlOutline(document),
          definitionOf(document), XsdSchemas.of(document));
    } catch (WSDLException | RuntimeException unreadable) {
      throw failureOf(unreadable);
    }
  }

  /** WHY: a falta de uma classe da biblioteca é defeito do serviço. */
  private static RuntimeException failureOf(Exception failure) {
    if (failure instanceof WSDLException wsdl
        && WSDLException.CONFIGURATION_ERROR.equals(wsdl.getFaultCode())) {
      return new IllegalStateException(
          "A biblioteca de WSDL não achou uma classe dela");
    }
    return new InvalidContract(InvalidContract.Code.NOT_READABLE,
        "O arquivo é um WSDL 1.1 com erro: confira se ele abre na"
            + " ferramenta que o gerou e exporte de novo.");
  }

  /**
   * WHY: nada é buscado. O {@code import} não é aberto, e os esquemas ficam
   * com {@link XsdSchemas}, porque a biblioteca abriria os que eles citam.
   */
  private static Definition definitionOf(Document document)
      throws WSDLException {
    WSDLReader reader = WSDLFactory.newInstance().newWSDLReader();
    reader.setFeature(VERBOSE, false);
    reader.setFeature(IMPORTS, false);
    reader.setFeature(PARSE_SCHEMAS, false);
    return reader.readWSDL(null, document);
  }

  private ServiceDescription describe(ContractFile file) {
    outline.bindings().forEach(this::collect);
    ContractIndex.requireReadableCount(found.size());
    ServiceContract.Source source = ContractNames.source(FORMAT, file,
        outline.title(), null);
    return new ServiceDescription(source,
        JsonNodeFactory.instance.objectNode(), operations(),
        outline.externalReferences(), notices().found());
  }

  private void collect(String name) {
    Binding binding = definition
        .getBinding(new QName(definition.getTargetNamespace(), name));
    List<BindingOperation> operations = SoapExtensions
        .operationsOf(binding);
    SoapExtensions.envelopeOf(binding).ifPresentOrElse(
        envelope -> operations.forEach(operation -> found
            .add(new Found(binding, envelope, operation))),
        () -> otherProtocols += operations.size());
  }

  private List<SoapOperation> operations() {
    ContractNames keys = new ContractNames();
    ContractNames names = new ContractNames();
    return found.stream()
        .map(each -> new WsdlOperation(each.envelope(), each.operation(),
            schemas).read(keys.readable(each.key()),
                names.readable(each.operation().getName())))
        .toList();
  }

  private FileNotices notices() {
    FileNotices notices = new FileNotices();
    if (outline.hasAddress()) {
      notices.addServerIgnored();
    }
    if (outline.hasPolicy()) {
      notices.add("policy-not-applied",
          "O arquivo pede uma política do serviço (WS-Policy), como assinatura"
              + " ou credencial no envelope, que a chamada não aplica.");
    }
    if (otherProtocols > 0) {
      notices.add("binding-not-soap",
          "Operações que ficaram de fora por não serem SOAP: " + otherProtocols
              + ".");
    }
    return notices;
  }
}
