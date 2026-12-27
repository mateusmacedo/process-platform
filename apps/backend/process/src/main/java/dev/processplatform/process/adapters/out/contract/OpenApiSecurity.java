package dev.processplatform.process.adapters.out.contract;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.eclipse.microprofile.openapi.models.Components;
import org.eclipse.microprofile.openapi.models.Operation;
import org.eclipse.microprofile.openapi.models.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.models.security.SecurityScheme;

import dev.processplatform.process.core.domain.model.ContractNotice;

/** Os esquemas de segurança de um documento OpenAPI. */
final class OpenApiSecurity {

  private final Map<String, SecurityScheme> schemes;
  private final List<SecurityRequirement> ofDocument;
  private final ConnectionAuth auth = new ConnectionAuth();

  OpenApiSecurity(Components components, List<SecurityRequirement> ofDocument) {
    this.schemes = components == null || components.getSecuritySchemes() == null
        ? Map.of()
        : components.getSecuritySchemes();
    this.ofDocument = ofDocument == null ? List.of() : ofDocument;
  }

  /**
   * Lê o que a operação pede. As alternativas do arquivo valem uma pela outra:
   * basta uma que a conexão cubra, ou uma que não peça nada.
   */
  void read(Operation operation, OperationNotices notices) {
    List<Set<String>> alternatives = alternativesOf(operation);
    if (alternatives.isEmpty() || alternatives.contains(Set.<String>of())) {
      return;
    }
    for (Set<String> names : alternatives) {
      if (isCovered(names)) {
        return;
      }
    }
    ConnectionAuth.tellNotCovered(alternatives.getFirst(), notices);
  }

  /** NOTE: a lista da operação, mesmo vazia, vale sobre a do documento. */
  private List<Set<String>> alternativesOf(Operation operation) {
    List<SecurityRequirement> declared = operation.getSecurity() == null
        ? ofDocument
        : operation.getSecurity();
    return declared.stream().map(OpenApiSecurity::namesIn).toList();
  }

  private static Set<String> namesIn(SecurityRequirement alternative) {
    return alternative.getSchemes() == null
        ? Set.of()
        : alternative.getSchemes().keySet();
  }

  /** WHY: a conexão guarda um cabeçalho só; dois esquemas juntos não cabem. */
  private boolean isCovered(Set<String> names) {
    if (names.size() != 1) {
      return false;
    }
    SecurityScheme scheme = schemes.get(names.iterator().next());
    if (scheme == null || scheme.getType() == null) {
      return false;
    }
    return switch (scheme.getType()) {
      case APIKEY -> isKeyInHeader(scheme);
      case HTTP -> isFixedHeader(scheme.getScheme());
      case OAUTH2, OPENIDCONNECT, MUTUALTLS -> false;
    };
  }

  private boolean isKeyInHeader(SecurityScheme scheme) {
    if (scheme.getIn() != SecurityScheme.In.HEADER
        || scheme.getName() == null) {
      return false;
    }
    auth.askForKey(scheme.getName());
    return true;
  }

  private boolean isFixedHeader(String scheme) {
    if ("bearer".equalsIgnoreCase(scheme)) {
      auth.askForToken();
      return true;
    }
    if ("basic".equalsIgnoreCase(scheme)) {
      auth.askForPassword();
      return true;
    }
    return false;
  }

  /** O que a pessoa configura na conexão, uma vez por contrato. */
  List<ContractNotice> notices() {
    return auth.notices();
  }
}
