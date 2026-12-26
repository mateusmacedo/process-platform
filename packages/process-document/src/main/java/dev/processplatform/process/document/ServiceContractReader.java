package dev.processplatform.process.document;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.graph.domain.model.EndPointDeclaration;
import dev.processplatform.process.graph.domain.model.HttpBinding;
import dev.processplatform.process.graph.domain.model.ServiceBinding;
import dev.processplatform.process.graph.domain.model.ServiceContract;
import dev.processplatform.process.graph.domain.model.SoapBinding;

/**
 * Lê os contratos de serviço importados e os pontos de acesso deles, com a
 * mesma leitura estrita do {@link DeclarationReader}.
 *
 * <p>
 * WHY: a leitura fechada é também a proteção do segredo: o vínculo só tem nome
 * e lugar, e um membro que levasse o valor do arquivo importado é recusado.
 */
final class ServiceContractReader {

  static final String END_POINTS = "endPoints";
  static final String CONTRACTS = "serviceContracts";
  static final String ID = "id";
  static final String NAME = "name";
  static final String CONNECTION_ID = "connectionId";
  static final String SOURCE = "source";
  static final String FORMAT = "format";
  static final String TITLE = "title";
  static final String VERSION = "version";
  static final String END_POINT_REF = "endPointRef";
  static final String BINDINGS = "bindings";
  static final String SOURCE_KEY = "sourceKey";
  static final String TRANSPORT = "transport";
  private static final String DOCUMENTATION = "documentation";
  private static final String EXTENSIONS = "extensionElements";
  private static final Set<String> END_POINT_MEMBERS = Set.of(ID, NAME,
      CONNECTION_ID, DOCUMENTATION, EXTENSIONS);
  private static final Set<String> CONTRACT_MEMBERS = Set.of(ID, NAME, SOURCE,
      END_POINT_REF, BINDINGS);
  private static final Set<String> SOURCE_MEMBERS = Set.of(FORMAT, TITLE,
      VERSION);

  private ServiceContractReader() {
  }

  /** Os pontos de acesso, ou nenhum quando o documento não traz o membro. */
  static List<EndPointDeclaration> endPoints(JsonNode json,
      DocumentPath path) {
    return each(json, path, ServiceContractReader::endPoint);
  }

  /** Os contratos, ou nenhum quando o documento não traz o membro. */
  static List<ServiceContract> contracts(JsonNode json, DocumentPath path) {
    return each(json, path, ServiceContractReader::contract);
  }

  /** Cada item da lista, com o caminho dele; ausente vale vazia. */
  static <T> List<T> each(JsonNode json, DocumentPath path,
      BiFunction<JsonNode, DocumentPath, T> reading) {
    List<T> read = new ArrayList<>();
    if (DocumentPath.isAbsent(json)) {
      return read;
    }
    JsonNode items = path.array(json);
    for (int index = 0; index < items.size(); index++) {
      read.add(reading.apply(items.get(index), path.item(index)));
    }
    return read;
  }

  private static EndPointDeclaration endPoint(JsonNode json,
      DocumentPath path) {
    JsonNode endPoint = DeclarationReader.closed(json, path,
        END_POINT_MEMBERS);
    return new EndPointDeclaration(path.member(ID).text(endPoint.get(ID)),
        path.member(NAME).optionalText(endPoint.get(NAME)),
        path.member(CONNECTION_ID).optionalText(endPoint.get(CONNECTION_ID)),
        DeclarationReader.documentation(endPoint.get(DOCUMENTATION),
            path.member(DOCUMENTATION)),
        DeclarationReader.extensions(endPoint.get(EXTENSIONS),
            path.member(EXTENSIONS)));
  }

  private static ServiceContract contract(JsonNode json, DocumentPath path) {
    JsonNode contract = DeclarationReader.closed(json, path,
        CONTRACT_MEMBERS);
    return new ServiceContract(path.member(ID).text(contract.get(ID)),
        path.member(NAME).text(contract.get(NAME)),
        source(contract.get(SOURCE), path.member(SOURCE)),
        path.member(END_POINT_REF).text(contract.get(END_POINT_REF)),
        each(contract.get(BINDINGS), path.member(BINDINGS),
            ServiceContractReader::binding));
  }

  private static ServiceContract.Source source(JsonNode json,
      DocumentPath path) {
    JsonNode source = DeclarationReader.closed(json, path, SOURCE_MEMBERS);
    return new ServiceContract.Source(
        path.member(FORMAT).text(source.get(FORMAT)),
        path.member(TITLE).optionalText(source.get(TITLE)),
        path.member(VERSION).optionalText(source.get(VERSION)));
  }

  /** O vínculo, com o bloco do transporte que ele diz ter, e só esse. */
  private static ServiceBinding binding(JsonNode json, DocumentPath path) {
    JsonNode written = path.object(json);
    DocumentPath transportPath = path.member(TRANSPORT);
    String name = transportPath.text(written.get(TRANSPORT));
    ServiceBinding.Transport transport = switch (name) {
      case HttpBinding.TRANSPORT ->
        HttpBindingJson.read(written.get(name), path.member(name));
      case SoapBinding.TRANSPORT ->
        SoapBindingJson.read(written.get(name), path.member(name));
      default -> throw transportPath.refusal();
    };
    JsonNode binding = DeclarationReader.closed(json, path,
        Set.of(ID, SOURCE_KEY, TRANSPORT, name));
    return new ServiceBinding(path.member(ID).text(binding.get(ID)),
        path.member(SOURCE_KEY).text(binding.get(SOURCE_KEY)), transport);
  }
}
