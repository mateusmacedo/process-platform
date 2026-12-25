package dev.processplatform.run.persistence;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.RunCorrelationKey;
import dev.processplatform.process.graph.domain.model.RunKeyCriterion;
import dev.processplatform.process.graph.domain.model.RunKeyOwner;
import dev.processplatform.process.graph.domain.model.RunKeyType;
import dev.processplatform.process.graph.domain.model.RunKeyValue;
import dev.processplatform.run.core.domain.model.AwaitedKey;

/**
 * As chaves de correlação em texto JSON: o valor de cada uma na execução, com o
 * dono dele, e o que uma espera exige delas, na inscrição e na execução.
 *
 * <p>
 * NOTE: a forma gravada é a daqui, e não a dos tipos do interpretador, para o
 * item não mudar quando eles mudarem de nome.
 */
final class CorrelationEntries {

  /** NOTE: sem {@code ref}, o dono é a própria execução. */
  record OwnerEntry(String kind,
      @JsonInclude(JsonInclude.Include.NON_NULL) String ref) {
  }

  /**
   * NOTE: a chave preenchida traz {@code values}, pelo id da propriedade, e a
   * que não pôde ser calculada, os nomes das propriedades em {@code failed}.
   */
  record KeyValueEntry(OwnerEntry owner, String key,
      Map<String, Object> values,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> failed) {
  }

  /** NOTE: {@code owner} falta na chave livre, que ninguém preencheu. */
  record AwaitedKeyEntry(String key, String name, List<PartEntry> parts,
      String binding, Map<String, Object> values,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> failed,
      @JsonInclude(JsonInclude.Include.NON_NULL) OwnerEntry owner) {
  }

  /**
   * NOTE: {@code type} falta na propriedade sem tipo e na de estrutura, que
   * traz os campos em {@code structure}.
   */
  record PartEntry(String property, String name,
      @JsonInclude(JsonInclude.Include.NON_NULL) String type,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<StructureEntry> structure,
      String messagePath) {
  }

  record StructureEntry(String name, String title, String type,
      boolean required,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> options) {
  }

  private CorrelationEntries() {
  }

  static List<KeyValueEntry> entriesOf(List<RunKeyValue> keys) {
    return keys.stream()
        .map(value -> new KeyValueEntry(ownerEntry(value.owner()),
            value.key(), value.values(), value.failed()))
        .toList();
  }

  /** NOTE: sem {@code entries}, o item é anterior às chaves de correlação. */
  static List<RunKeyValue> keyValuesOf(List<KeyValueEntry> entries) {
    return orEmpty(entries).stream()
        .map(entry -> new RunKeyValue(ownerOf(entry.owner()), entry.key(),
            entry.values(), orEmpty(entry.failed())))
        .toList();
  }

  static String keyValues(List<RunKeyValue> keys) {
    return JsonText.write(entriesOf(keys));
  }

  static List<RunKeyValue> keyValues(String json) {
    return keyValuesOf(List.of(JsonText.read(json, KeyValueEntry[].class)));
  }

  static List<AwaitedKeyEntry> awaitedEntriesOf(List<AwaitedKey> keys) {
    return keys.stream().map(CorrelationEntries::awaitedEntry).toList();
  }

  /** NOTE: sem {@code entries}, a espera casa só pelo nome. */
  static List<AwaitedKey> awaitedKeysOf(List<AwaitedKeyEntry> entries) {
    return orEmpty(entries).stream().map(CorrelationEntries::awaitedKey)
        .toList();
  }

  static String awaitedKeys(List<AwaitedKey> keys) {
    return JsonText.write(awaitedEntriesOf(keys));
  }

  static List<AwaitedKey> awaitedKeys(String json) {
    return Stream.of(JsonText.read(json, AwaitedKeyEntry[].class))
        .map(CorrelationEntries::awaitedKey).toList();
  }

  private static AwaitedKeyEntry awaitedEntry(AwaitedKey awaited) {
    RunKeyCriterion criterion = awaited.criterion();
    RunCorrelationKey key = criterion.key();
    return new AwaitedKeyEntry(key.id(), key.name(),
        key.parts().stream().map(CorrelationEntries::partEntry).toList(),
        criterion.binding().name(), criterion.values(), criterion.failed(),
        Optional.ofNullable(awaited.owner())
            .map(CorrelationEntries::ownerEntry).orElse(null));
  }

  private static AwaitedKey awaitedKey(AwaitedKeyEntry entry) {
    RunCorrelationKey key = new RunCorrelationKey(entry.key(), entry.name(),
        entry.parts().stream().map(CorrelationEntries::partOf).toList());
    RunKeyCriterion.Binding binding = RunTable.stored(
        RunKeyCriterion.Binding.values(), RunKeyCriterion.Binding::name,
        entry.binding());
    return new AwaitedKey(
        new RunKeyCriterion(key, binding, entry.values(),
            orEmpty(entry.failed())),
        Optional.ofNullable(entry.owner()).map(CorrelationEntries::ownerOf)
            .orElse(null));
  }

  private static PartEntry partEntry(RunCorrelationKey.Part part) {
    RunKeyType type = part.type();
    return new PartEntry(part.property(), part.name(),
        type.simple() == null ? null : type.simple().name(),
        type.structure().stream()
            .map(field -> new StructureEntry(field.name(), field.title(),
                field.type().name(), field.required(), field.options()))
            .toList(),
        part.messagePath());
  }

  private static RunCorrelationKey.Part partOf(PartEntry entry) {
    ActivityField.Type simple = entry.type() == null
        ? null
        : fieldType(entry.type());
    List<ActivityField> structure = orEmpty(entry.structure()).stream()
        .map(field -> new ActivityField(field.name(), field.title(),
            fieldType(field.type()), field.required(),
            orEmpty(field.options())))
        .toList();
    return new RunCorrelationKey.Part(entry.property(), entry.name(),
        new RunKeyType(simple, structure), entry.messagePath());
  }

  private static ActivityField.Type fieldType(String stored) {
    return RunTable.stored(ActivityField.Type.values(),
        ActivityField.Type::name, stored);
  }

  private static OwnerEntry ownerEntry(RunKeyOwner owner) {
    return new OwnerEntry(owner.kind().name(), owner.ref());
  }

  private static RunKeyOwner ownerOf(OwnerEntry entry) {
    return new RunKeyOwner(RunTable.stored(RunKeyOwner.Kind.values(),
        RunKeyOwner.Kind::name, entry.kind()), entry.ref());
  }

  private static <T> List<T> orEmpty(List<T> stored) {
    return stored == null ? List.of() : stored;
  }
}
