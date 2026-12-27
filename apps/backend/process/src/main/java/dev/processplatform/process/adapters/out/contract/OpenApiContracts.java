package dev.processplatform.process.adapters.out.contract;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.eclipse.microprofile.openapi.models.OpenAPI;
import org.eclipse.microprofile.openapi.models.Operation;
import org.eclipse.microprofile.openapi.models.PathItem;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.core.domain.model.ContractFile;
import dev.processplatform.process.core.domain.model.ContractIndex;
import dev.processplatform.process.core.domain.model.InvalidContract;
import dev.processplatform.process.graph.domain.model.HttpBinding;
import dev.processplatform.process.graph.domain.model.ServiceContract;

/** Lê um documento OpenAPI 3.0 ou 3.1. */
final class OpenApiContracts {

  /** O nome do formato na origem do contrato. */
  static final String FORMAT = "openapi";
  /** O membro que diz a versão do OpenAPI. */
  static final String VERSION = "openapi";

  private static final Pattern ACCEPTED = Pattern.compile("3\\.[01](\\..*)?");
  private static final String WITH_NULLABLE = "3.0";

  private final JsonNode document;
  private final OpenAPI model;
  private final OpenApiParts parts;
  private final List<OpenApiOperation.Written> operations = new ArrayList<>();
  private int otherMethods;
  private int unreadablePaths;

  private OpenApiContracts(JsonNode document) {
    this.document = document;
    this.model = OpenApiModel.read(OpenApiOutline.of(document));
    this.parts = new OpenApiParts(model.getComponents(), document);
  }

  /** Lê a árvore do arquivo, que passa a ser desta leitura. */
  static ServiceDescription read(ContractFile file, JsonNode document) {
    String version = document.path(VERSION).asText();
    if (!ACCEPTED.matcher(version).matches()) {
      throw new InvalidContract(InvalidContract.Code.FORMAT_NOT_SUPPORTED,
          "O arquivo usa outra versão do OpenAPI. Exporte o contrato em OpenAPI"
              + " 3.0 ou 3.1.");
    }
    if (version.startsWith(WITH_NULLABLE)) {
      OptionalNulls.applyTo(document);
    }
    return new OpenApiContracts(document).describe(file);
  }

  private ServiceDescription describe(ContractFile file) {
    collectAll();
    ContractIndex.requireReadableCount(operations.size());
    ContractNames names = new ContractNames();
    OpenApiSecurity security = new OpenApiSecurity(model.getComponents(),
        model.getSecurity());
    List<ServiceOperation> described = operations.stream()
        .map(written -> new OpenApiOperation(written,
            names.readable(nameOf(written)), parts).read(security))
        .toList();
    return new ServiceDescription(sourceOf(file), document, described,
        ExternalReferences.countIn(document), notices(security).found());
  }

  private void collectAll() {
    if (model.getPaths() != null && model.getPaths().getPathItems() != null) {
      model.getPaths().getPathItems().forEach(this::collectPath);
    }
  }

  /** NOTE: sem o arquivo de fora, não há como saber as operações do caminho. */
  private void collectPath(String path, PathItem written) {
    try {
      PathItem item = parts.resolved(written);
      item.getOperations().forEach((method, operation) -> collect(path, item,
          method, operation));
    } catch (OperationRefused elsewhere) {
      unreadablePaths++;
    }
  }

  private void collect(String path, PathItem item, PathItem.HttpMethod method,
      Operation operation) {
    HttpBinding.Method.fromValue(method.name()).ifPresentOrElse(
        accepted -> operations
            .add(new OpenApiOperation.Written(path, accepted, item, operation)),
        () -> otherMethods++);
  }

  private static String nameOf(OpenApiOperation.Written written) {
    return ContractNames.firstFilled(written.sourceKey(),
        written.operation().getSummary(), written.operation().getOperationId());
  }

  private ServiceContract.Source sourceOf(ContractFile file) {
    return model.getInfo() == null
        ? ContractNames.source(FORMAT, file, null, null)
        : ContractNames.source(FORMAT, file, model.getInfo().getTitle(),
            model.getInfo().getVersion());
  }

  private FileNotices notices(OpenApiSecurity security) {
    FileNotices notices = new FileNotices();
    notices.addAll(security.notices());
    if (model.getServers() != null) {
      notices.addServerIgnored();
    }
    notices.addOtherMethods(otherMethods);
    if (unreadablePaths > 0) {
      notices.add("path-dropped",
          "Caminhos que ficaram de fora por apontar para outro arquivo ou para"
              + " uma parte que não foi achada: " + unreadablePaths + ".");
    }
    return notices;
  }
}
