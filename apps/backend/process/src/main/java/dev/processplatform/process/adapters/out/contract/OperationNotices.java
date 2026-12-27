package dev.processplatform.process.adapters.out.contract;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

import dev.processplatform.process.core.domain.model.ContractNotice;
import dev.processplatform.process.graph.domain.model.SchemaConversion;
import dev.processplatform.process.graph.domain.model.SchemaOmission;

/** Os avisos de uma operação, cada um com ela e o campo no caminho. */
final class OperationNotices {

  static final String STRUCTURE_NOT_CARRIED = "structure-not-carried";
  static final String VALUE_DROPPED = "value-dropped";
  static final String OTHER_CONTENT_TYPE = "other-content-type-dropped";
  static final String PARAMETER_DROPPED = "structured-parameter-dropped";
  static final String SERVER_IGNORED = "server-ignored";

  private final String sourceKey;
  private final List<ContractNotice> found = new ArrayList<>();

  OperationNotices(String sourceKey) {
    this.sourceKey = sourceKey;
  }

  void add(String code, String message) {
    found.add(new ContractNotice(code, sourceKey, message));
  }

  /** NOTE: no exemplo de JSON não há operação, e o caminho é só o campo. */
  void addTo(String field, String code, String message) {
    String path = sourceKey.isEmpty() ? field : sourceKey + ": " + field;
    found.add(new ContractNotice(code, path, message));
  }

  /** Os avisos do conversor, como estão, e as regras do corpo que saíram. */
  void addOmitted(SchemaConversion conversion, CallFields fields) {
    for (SchemaOmission omission : conversion.omissions()) {
      addTo(omission.path(), omission.code(), omission.message());
    }
    if (!fields.otherKeywords().isEmpty()) {
      add("keywords-dropped", "O corpo entrou sem "
          + quoted(fields.otherKeywords()) + ", que a estrutura não guarda.");
    }
  }

  void addRenamed(CallFields.Slot slot) {
    if (slot.isRenamed()) {
      addTo(slot.name(), "field-renamed",
          "O campo " + quoted(slot.name()) + " do arquivo se chama "
              + quoted(slot.field()) + " no processo.");
    }
  }

  List<ContractNotice> found() {
    return List.copyOf(found);
  }

  static String quoted(String name) {
    return "\"" + name + "\"";
  }

  static String quoted(Collection<String> names) {
    return names.stream().map(OperationNotices::quoted)
        .collect(Collectors.joining(", "));
  }
}
