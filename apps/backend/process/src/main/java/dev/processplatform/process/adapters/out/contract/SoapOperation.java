package dev.processplatform.process.adapters.out.contract;

import java.util.List;
import java.util.Optional;

import javax.xml.namespace.QName;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.core.domain.model.ContractNotice;
import dev.processplatform.process.graph.domain.model.SoapBinding;

/**
 * Uma operação SOAP como o WSDL a descreve, com as estruturas ainda em XML
 * Schema. {@code action} falta ({@code null}) na que não a declara.
 */
record SoapOperation(String sourceKey, String name,
    SoapBinding.Version version, String action, Content content,
    XsdSchemas schemas) implements DescribedOperation {

  /** Um erro declarado: o nome dele e o elemento do detalhe. */
  record Fault(String name, QName element) {
  }

  /**
   * Os elementos do envelope. {@code response} falta ({@code null}) na que
   * não responde. Com {@code refusal}, o resto não foi lido.
   */
  record Content(QName request, QName response, List<Fault> faults,
      List<ContractNotice> notices, String refusal) {

    static Content refused(String reason) {
      return new Content(null, null, List.of(), List.of(), reason);
    }
  }

  @Override
  public String transport() {
    return SoapBinding.TRANSPORT;
  }

  @Override
  public String summary() {
    return "SOAP " + version.value() + " " + (action == null ? name : action);
  }

  @Override
  public Optional<String> refusalIn(JsonNode document) {
    try {
      callIn(document);
      return Optional.empty();
    } catch (OperationRefused refused) {
      return Optional.of(refused.getMessage());
    }
  }

  @Override
  public ProposedCall callIn(JsonNode document) {
    if (content.refusal() != null) {
      throw new OperationRefused(content.refusal());
    }
    return new SoapConversion(this).convert();
  }
}
