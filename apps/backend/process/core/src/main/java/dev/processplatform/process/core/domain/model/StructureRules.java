package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.ListField;
import dev.processplatform.process.graph.domain.model.ObjectField;
import dev.processplatform.process.graph.domain.model.StructureLimits;

/**
 * As regras dos campos de uma estrutura de dados, que valem em qualquer nível;
 * o problema diz o caminho do campo ({@code itens[].preco}).
 */
final class StructureRules {

  private final String itemId;
  private final List<ValidationIssue> issues = new ArrayList<>();
  private int total;

  private StructureRules(String itemId) {
    this.itemId = itemId;
  }

  static List<ValidationIssue> of(ItemDeclaration item) {
    StructureRules rules = new StructureRules(item.id());
    rules.check(item.fields(), "", 1);
    if (rules.total > StructureLimits.MAX_TOTAL_FIELDS) {
      rules.report("item-structure-size", "", "A estrutura \"" + item.id()
          + "\" tem mais de " + StructureLimits.MAX_TOTAL_FIELDS
          + " campos, contados os de dentro.");
    }
    return rules.issues;
  }

  private void check(List<ItemField> fields, String owner, int level) {
    if (fields.size() > StructureLimits.MAX_FIELDS) {
      String subject = owner.isEmpty()
          ? "A estrutura \"" + itemId + "\""
          : fieldAt(owner);
      report("item-property-limit", owner, subject + " tem mais de "
          + StructureLimits.MAX_FIELDS + " campos.");
    }
    for (ItemField field : fields) {
      total++;
      String path = owner.isEmpty()
          ? field.name()
          : owner + "." + field.name();
      checkNameAndTitle(field, path);
      switch (field) {
        case ActivityField simple -> checkOptions(simple.options(), path);
        case ObjectField object -> checkInside(object.fields(), path, level);
        case ListField list -> checkItem(list.item(), path + "[]", level);
      }
    }
  }

  private void checkNameAndTitle(ItemField field, String path) {
    if (!StructureLimits.acceptsName(field.name())) {
      report("item-property-name", path, fieldAt(path)
          + " precisa de um nome de até " + StructureLimits.MAX_NAME
          + " letras, números ou \"_\".");
    }
    if (field.title().length() > StructureLimits.MAX_TITLE) {
      report("item-property-title", path, fieldAt(path)
          + " tem um título com mais de " + StructureLimits.MAX_TITLE
          + " caracteres.");
    }
  }

  private void checkOptions(List<String> options, String path) {
    if (!StructureLimits.acceptsOptions(options)) {
      report("item-property-options", path, fieldAt(path) + " aceita até "
          + StructureLimits.MAX_OPTIONS + " opções de até "
          + StructureLimits.MAX_OPTION + " caracteres.");
    }
  }

  private void checkItem(ListField.Item item, String path, int level) {
    switch (item) {
      case ListField.SimpleItem simple ->
        checkOptions(simple.options(), path);
      case ListField.ObjectItem(var fields) ->
        checkInside(fields, path, level);
    }
  }

  private void checkInside(List<ItemField> fields, String path, int level) {
    if (level < StructureLimits.MAX_DEPTH) {
      check(fields, path, level + 1);
    } else if (!fields.isEmpty()) {
      report("item-structure-depth", path, fieldAt(path) + " passa de "
          + StructureLimits.MAX_DEPTH + " níveis de campos.");
    }
  }

  private String fieldAt(String path) {
    return "O campo \"" + path + "\" da estrutura \"" + itemId + "\"";
  }

  /** {@code path} vazio é a estrutura inteira. */
  private void report(String code, String path, String message) {
    String id = path.isEmpty() ? itemId : itemId + "." + path;
    issues.add(ValidationIssue.ofDeclaration(code, id, message));
  }
}
