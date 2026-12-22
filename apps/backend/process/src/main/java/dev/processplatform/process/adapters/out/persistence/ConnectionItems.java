package dev.processplatform.process.adapters.out.persistence;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.core.domain.model.Connection;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.ConnectionSettings;
import dev.processplatform.process.core.domain.model.ConnectionType;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.RecipientDomains;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * Os itens da conexão, da reserva do nome dela e do índice de uso, e a
 * leitura da conexão de volta para o domínio (ADR 0044).
 *
 * <p>
 * NOTE: {@code inUse} existe só na conexão que alguma versão publicada usa; a
 * publicação o grava na mesma transação do item de uso, e a remoção exige que
 * ele não exista. O segredo nunca entra na tabela: só {@code secretConfigured}.
 */
final class ConnectionItems {

  static final String NAME = "name";
  static final String NAME_KEY = "nameKey";
  static final String DESTINATION = "destination";
  static final String CAPACITY = "capacity";
  static final String IDEMPOTENCY_HEADER = "idempotencyHeader";
  static final String AUTH_HEADER = "authHeader";
  static final String RATE_PER_MINUTE = "ratePerMinute";
  static final String ALLOWED_RECIPIENT_DOMAINS = "allowedRecipientDomains";
  static final String SECRET_CONFIGURED = "secretConfigured";
  static final String UPDATED_AT = "updatedAt";
  static final String REVISION = "revision";
  static final String IN_USE = "inUse";
  static final String GSI1_PK = "gsi1pk";
  static final String GSI1_SK = "gsi1sk";

  private ConnectionItems() {
  }

  static Map<String, AttributeValue> connection(Connection connection) {
    Map<String, AttributeValue> item = new HashMap<>(
        ProcessTable.connectionKey(connection.workspace(), connection.id()));
    item.put("id", Attributes.text(connection.id().value()));
    item.put("workspace", Attributes.text(connection.workspace().value()));
    item.put("type", Attributes.text(connection.type().value()));
    item.put("createdAt", Attributes.instant(connection.createdAt()));
    item.putAll(changeable(connection));
    return item;
  }

  /**
   * Os atributos que a alteração regrava; os cabeçalhos e os domínios
   * ausentes ficam de fora e saem do item com {@link #absent(Connection)}.
   */
  static Map<String, AttributeValue> changeable(Connection connection) {
    ConnectionSettings settings = connection.settings();
    Map<String, AttributeValue> item = new HashMap<>();
    item.put(GSI1_PK, Attributes.text(
        ProcessTable.connectionListing(connection.workspace())));
    item.put(GSI1_SK, Attributes.text(
        ProcessTable.connectionByName(connection.nameKey(), connection.id())));
    item.put(NAME, Attributes.text(settings.name()));
    item.put(NAME_KEY, Attributes.text(connection.nameKey()));
    item.put(DESTINATION, Attributes.text(settings.destination()));
    item.put(CAPACITY, Attributes.number(settings.capacity()));
    if (settings.idempotencyHeader() != null) {
      item.put(IDEMPOTENCY_HEADER,
          Attributes.text(settings.idempotencyHeader()));
    }
    if (settings.authHeader() != null) {
      item.put(AUTH_HEADER, Attributes.text(settings.authHeader()));
    }
    item.put(RATE_PER_MINUTE, Attributes.number(settings.ratePerMinute()));
    if (!settings.allowedRecipientDomains().isEmpty()) {
      item.put(ALLOWED_RECIPIENT_DOMAINS,
          Attributes.texts(settings.allowedRecipientDomains().values()));
    }
    item.put(SECRET_CONFIGURED, Attributes.flag(connection.secretConfigured()));
    item.put(UPDATED_AT, Attributes.instant(connection.updatedAt()));
    item.put(REVISION, Attributes.number(connection.revision()));
    return item;
  }

  /**
   * Os cabeçalhos e os domínios que a conexão não tem, para a alteração tirar
   * do item.
   */
  static List<String> absent(Connection connection) {
    List<String> absent = new ArrayList<>();
    if (connection.settings().idempotencyHeader() == null) {
      absent.add(IDEMPOTENCY_HEADER);
    }
    if (connection.settings().authHeader() == null) {
      absent.add(AUTH_HEADER);
    }
    if (connection.settings().allowedRecipientDomains().isEmpty()) {
      absent.add(ALLOWED_RECIPIENT_DOMAINS);
    }
    return absent;
  }

  static Map<String, AttributeValue> reservation(Connection connection) {
    return Map.of("pk",
        Attributes.text(ProcessTable.connectionName(connection.workspace(),
            connection.nameKey())),
        "sk", Attributes.text(ProcessTable.NAME_SORT_KEY), "connectionId",
        Attributes.text(connection.id().value()));
  }

  /** O item que diz que a versão {@code number} do processo usa a conexão. */
  static Map<String, AttributeValue> usage(WorkspaceId workspace,
      ConnectionId connection, ProcessId process, int number) {
    Map<String, AttributeValue> item = new HashMap<>(ProcessTable.keyOf(
        ProcessTable.connection(workspace, connection),
        ProcessTable.usage(process, number)));
    item.put("processId", Attributes.text(process.value()));
    item.put("version", Attributes.number(number));
    return item;
  }

  static Connection connection(Map<String, AttributeValue> item) {
    ConnectionType type = ConnectionType.of(Attributes.text(item, "type"))
        .orElseThrow(() -> new IllegalStateException(
            "tipo de conexão desconhecido no item gravado"));
    ConnectionSettings settings = new ConnectionSettings(
        Attributes.text(item, NAME), type,
        Attributes.text(item, DESTINATION),
        (int) Attributes.number(item, CAPACITY),
        Attributes.optionalText(item, IDEMPOTENCY_HEADER),
        Attributes.optionalText(item, AUTH_HEADER), ratePerMinuteOf(item),
        RecipientDomains.of(Attributes.texts(item, ALLOWED_RECIPIENT_DOMAINS)));
    return new Connection(new ConnectionId(Attributes.text(item, "id")),
        new WorkspaceId(Attributes.text(item, "workspace")), settings,
        Attributes.flag(item, SECRET_CONFIGURED),
        Attributes.instant(item, "createdAt"),
        Attributes.instant(item, UPDATED_AT),
        Attributes.number(item, REVISION));
  }

  /**
   * WHY: a conexão gravada antes do limite por minuto não tem o atributo; ela
   * vale o padrão, sem migração do item.
   */
  private static int ratePerMinuteOf(Map<String, AttributeValue> item) {
    Long rate = Attributes.optionalNumber(item, RATE_PER_MINUTE);
    if (rate == null) {
      return ConnectionSettings.DEFAULT_RATE_PER_MINUTE;
    }
    return rate.intValue();
  }
}
