package dev.processplatform.access.adapters.in.rest;

import java.util.List;

import org.eclipse.microprofile.jwt.JsonWebToken;

import dev.processplatform.access.config.AccessConfig;
import dev.processplatform.access.core.AccessError;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.json.JsonString;

/**
 * O serviço que faz a requisição sem pessoa, com o token de máquina que o
 * {@link MachineTokenClaims} já aceitou, e o escopo que o provedor deu a ele.
 */
@ApplicationScoped
public class MachineCaller {

  static final String SCOPE_CLAIM = "scope";
  private static final String SEPARATOR = " ";

  private final JsonWebToken token;
  private final String directoryScope;

  MachineCaller(JsonWebToken token, AccessConfig config) {
    this.token = token;
    this.directoryScope = config.machine().scope();
  }

  void requireDirectoryScope() {
    List<String> granted = List
        .of(textOf(token.getClaim(SCOPE_CLAIM)).split(SEPARATOR));
    if (!granted.contains(directoryScope)) {
      throw AccessError
          .forbidden("O token não tem o escopo de leitura do diretório");
    }
  }

  /**
   * WHY: o {@code scope} não é claim padrão do JWT, e o principal pode
   * devolvê-lo como valor JSON, e não como texto.
   */
  private static String textOf(Object claim) {
    if (claim instanceof JsonString json) {
      return json.getString();
    }
    return claim instanceof String text ? text : "";
  }
}
