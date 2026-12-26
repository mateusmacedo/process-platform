package dev.processplatform.process.document;

import java.util.List;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.EndPointDeclaration;
import dev.processplatform.process.graph.domain.model.HttpBinding;
import dev.processplatform.process.graph.domain.model.ServiceBinding;
import dev.processplatform.process.graph.domain.model.ServiceContract;
import dev.processplatform.process.graph.domain.model.SoapBinding;

/**
 * Escreve os contratos de serviço importados e os pontos de acesso deles, no
 * formato que o {@link ServiceContractReader} lê, do zero, porque a leitura
 * estrita não deixa membro nenhum fora do modelo.
 */
final class ServiceContractWriter {

  private ServiceContractWriter() {
  }

  /**
   * WHY: sem contrato importado, os membros não são criados, para o documento
   * que não os trazia voltar igual.
   */
  static void write(ObjectNode written, Declarations declarations) {
    List<EndPointDeclaration> endPoints = declarations.endPoints();
    if (!endPoints.isEmpty()
        || written.has(ServiceContractReader.END_POINTS)) {
      ArrayNode items = written.putArray(ServiceContractReader.END_POINTS);
      endPoints.forEach(endPoint -> items.add(endPoint(endPoint)));
    }
    List<ServiceContract> contracts = declarations.serviceContracts();
    if (!contracts.isEmpty() || written.has(ServiceContractReader.CONTRACTS)) {
      ArrayNode items = written.putArray(ServiceContractReader.CONTRACTS);
      contracts.forEach(contract -> items.add(contract(contract)));
    }
  }

  private static ObjectNode endPoint(EndPointDeclaration endPoint) {
    ObjectNode written = DocumentWriter.JSON.objectNode();
    written.put(ServiceContractReader.ID, endPoint.id());
    DocumentWriter.putOrRemove(written, ServiceContractReader.NAME,
        endPoint.name());
    DocumentWriter.putOrRemove(written, ServiceContractReader.CONNECTION_ID,
        endPoint.connectionId());
    DeclarationWriter.baseElement(written, endPoint);
    return written;
  }

  private static ObjectNode contract(ServiceContract contract) {
    ObjectNode written = DocumentWriter.JSON.objectNode();
    written.put(ServiceContractReader.ID, contract.id());
    written.put(ServiceContractReader.NAME, contract.name());
    written.set(ServiceContractReader.SOURCE, source(contract.source()));
    written.put(ServiceContractReader.END_POINT_REF, contract.endPointRef());
    ArrayNode bindings = written.putArray(ServiceContractReader.BINDINGS);
    for (ServiceBinding binding : contract.bindings()) {
      bindings.add(binding(binding));
    }
    return written;
  }

  private static ObjectNode source(ServiceContract.Source source) {
    ObjectNode written = DocumentWriter.JSON.objectNode();
    written.put(ServiceContractReader.FORMAT, source.format());
    DocumentWriter.putOrRemove(written, ServiceContractReader.TITLE,
        source.title());
    DocumentWriter.putOrRemove(written, ServiceContractReader.VERSION,
        source.version());
    return written;
  }

  private static ObjectNode binding(ServiceBinding binding) {
    String transport = binding.transport().value();
    ObjectNode written = DocumentWriter.JSON.objectNode();
    written.put(ServiceContractReader.ID, binding.id());
    written.put(ServiceContractReader.SOURCE_KEY, binding.sourceKey());
    written.put(ServiceContractReader.TRANSPORT, transport);
    written.set(transport, transport(binding.transport()));
    return written;
  }

  private static ObjectNode transport(ServiceBinding.Transport transport) {
    return switch (transport) {
      case HttpBinding http -> HttpBindingJson.write(http);
      case SoapBinding soap -> SoapBindingJson.write(soap);
    };
  }
}
