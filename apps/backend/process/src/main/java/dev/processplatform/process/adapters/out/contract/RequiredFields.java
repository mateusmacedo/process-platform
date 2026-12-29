package dev.processplatform.process.adapters.out.contract;

import static dev.processplatform.process.adapters.out.contract.OperationNotices.quoted;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.ListField;
import dev.processplatform.process.graph.domain.model.ObjectField;
import dev.processplatform.process.graph.domain.model.SchemaOmission;

/**
 * Confere que cada campo obrigatório do serviço coube na estrutura. Sem um
 * deles a chamada nunca daria certo, e a operação não é importada.
 */
final class RequiredFields {

  private final JsonNode document;
  private final List<SchemaOmission> omissions;

  RequiredFields(JsonNode document, List<SchemaOmission> omissions) {
    this.document = document;
    this.omissions = omissions;
  }

  /** {@code field} é {@code null} no que o conversor deixou de fora. */
  void requireCarried(CallFields.Slot slot, ItemField field) {
    if (field == null) {
      throw refusal(slot.field());
    }
    Optional<String> missing = missingIn(slot.schema(), field, slot.field());
    if (missing.isPresent()) {
      throw refusal(missing.get());
    }
  }

  private OperationRefused refusal(String path) {
    String reason = omissions.stream()
        .filter(omission -> omission.path().equals(path)).findFirst()
        .map(omission -> " " + omission.message()).orElse("");
    return new OperationRefused("O campo obrigatório " + quoted(path)
        + " não pode ser levado ao serviço." + reason);
  }

  /**
   * O primeiro campo obrigatório que não coube dentro do campo dado.
   *
   * <p>
   * NOTE: o que é obrigatório dentro de um objeto opcional não conta, porque o
   * objeto inteiro pode faltar.
   */
  private Optional<String> missingIn(JsonNode schema, ItemField field,
      String path) {
    return switch (field) {
      case ActivityField simple -> Optional.empty();
      case ObjectField object -> missingIn(SchemaParts.of(schema, document),
          object.fields(), path + ".");
      case ListField list -> SchemaParts.of(schema, document).items()
          .flatMap(items -> missingIn(SchemaParts.of(items, document),
              fieldsOf(list), path + "[]."));
    };
  }

  private Optional<String> missingIn(SchemaParts parts,
      List<ItemField> carried, String prefix) {
    Map<String, ItemField> found = carried.stream()
        .collect(Collectors.toMap(ItemField::name, Function.identity()));
    Map<String, JsonNode> declared = parts.declaredFields();
    return parts.requiredFields().stream().filter(declared::containsKey)
        .map(name -> found.containsKey(name)
            ? missingIn(declared.get(name), found.get(name), prefix + name)
            : Optional.of(prefix + name))
        .flatMap(Optional::stream).findFirst();
  }

  private static List<ItemField> fieldsOf(ListField list) {
    return switch (list.item()) {
      case ListField.ObjectItem(List<ItemField> fields) -> fields;
      case ListField.SimpleItem simple -> List.of();
    };
  }
}
