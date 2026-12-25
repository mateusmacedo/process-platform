package dev.processplatform.process.adapters.out.persistence;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.core.domain.model.Partner;
import dev.processplatform.process.core.domain.model.PartnerExtensions;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.PartnerType;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * Os itens do parceiro e da reserva do nome dele, e a leitura do parceiro de
 * volta para o domínio.
 *
 * <p>
 * WHY: as extensões ficam num atributo só, como texto JSON, e não num mapa do
 * DynamoDB: o mapa perde a ordem dos nomes, não diz se o número era inteiro e
 * para em 32 níveis, e o parceiro devolve as extensões iguais às recebidas.
 */
final class PartnerItems {

  static final String REVISION = "revision";
  private static final String ID = "id";
  private static final String WORKSPACE = "workspace";
  private static final String TYPE = "type";
  private static final String NAME = "name";
  private static final String NAME_KEY = "nameKey";
  private static final String DESCRIPTION = "description";
  private static final String EXTENSIONS = "extensionElements";
  private static final String CREATED_AT = "createdAt";
  private static final String UPDATED_AT = "updatedAt";
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final TypeReference<Map<String, Object>> TREE = new TypeReference<>() {
  };

  private PartnerItems() {
  }

  static Map<String, AttributeValue> partner(Partner partner) {
    Map<String, AttributeValue> item = new HashMap<>(
        ProcessTable.partnerKey(partner.workspace(), partner.id()));
    item.put(ID, Attributes.text(partner.id().value()));
    item.put(WORKSPACE, Attributes.text(partner.workspace().value()));
    item.put(TYPE, Attributes.text(partner.type().value()));
    item.put(CREATED_AT, Attributes.instant(partner.createdAt()));
    item.putAll(changeable(partner));
    return item;
  }

  /**
   * Os atributos que a alteração regrava; a descrição ausente fica de fora e
   * sai do item com {@link #absent(Partner)}.
   */
  static Map<String, AttributeValue> changeable(Partner partner) {
    Map<String, AttributeValue> item = new HashMap<>();
    item.put("gsi1pk",
        Attributes.text(ProcessTable.partnerListing(partner.workspace())));
    item.put("gsi1sk", Attributes.text(ProcessTable
        .partnerByName(partner.type(), partner.nameKey(), partner.id())));
    item.put(NAME, Attributes.text(partner.name()));
    item.put(NAME_KEY, Attributes.text(partner.nameKey()));
    if (partner.description() != null) {
      item.put(DESCRIPTION, Attributes.text(partner.description()));
    }
    item.put(EXTENSIONS,
        Attributes.text(jsonOf(partner.extensions().values())));
    item.put(UPDATED_AT, Attributes.instant(partner.updatedAt()));
    item.put(REVISION, Attributes.number(partner.revision()));
    return item;
  }

  /** O que o parceiro não tem, para a alteração tirar do item. */
  static List<String> absent(Partner partner) {
    return partner.description() == null ? List.of(DESCRIPTION) : List.of();
  }

  static Map<String, AttributeValue> reservation(Partner partner) {
    Map<String, AttributeValue> item = new HashMap<>(reservationKey(partner));
    item.put("partnerId", Attributes.text(partner.id().value()));
    return item;
  }

  static Map<String, AttributeValue> reservationKey(Partner partner) {
    return ProcessTable.keyOf(
        ProcessTable.partnerName(partner.workspace(), partner.type(),
            partner.nameKey()),
        ProcessTable.NAME_SORT_KEY);
  }

  static Partner partner(Map<String, AttributeValue> item) {
    PartnerType type = PartnerType.of(Attributes.text(item, TYPE))
        .orElseThrow(() -> new IllegalStateException(
            "tipo de parceiro desconhecido no item gravado"));
    return new Partner(new PartnerId(Attributes.text(item, ID)),
        new WorkspaceId(Attributes.text(item, WORKSPACE)), type,
        Attributes.text(item, NAME),
        Attributes.optionalText(item, DESCRIPTION),
        extensionsOf(Attributes.text(item, EXTENSIONS)),
        Attributes.instant(item, CREATED_AT),
        Attributes.instant(item, UPDATED_AT),
        Attributes.number(item, REVISION));
  }

  private static String jsonOf(Map<String, Object> extensions) {
    return JSON.valueToTree(extensions).toString();
  }

  private static PartnerExtensions extensionsOf(String json) {
    try {
      return PartnerExtensions.of(JSON.readValue(json, TREE));
    } catch (JsonProcessingException unreadable) {
      throw new IllegalStateException(
          "extensões do parceiro ilegíveis no item gravado", unreadable);
    }
  }
}
