package dev.processplatform.task.core.application.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import dev.processplatform.process.graph.domain.model.FileReference;
import dev.processplatform.task.core.domain.model.Decided;
import dev.processplatform.task.core.domain.model.FileLocation;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.TaskDecision;
import dev.processplatform.task.core.domain.model.TaskFile;
import dev.processplatform.task.core.domain.model.TaskForm.FieldType;
import dev.processplatform.task.core.domain.model.TaskForm.FormField;
import dev.processplatform.task.core.domain.port.out.TaskFileContents;
import dev.processplatform.task.core.domain.port.out.TaskFiles;
import io.smallrye.mutiny.Uni;

/** Os arquivos enviados numa tarefa, no momento de decidi-la. */
public final class DecisionFiles {

  private final TaskFiles files;
  private final TaskFileContents contents;

  public DecisionFiles(TaskFiles files, TaskFileContents contents) {
    this.files = Objects.requireNonNull(files, "files");
    this.contents = Objects.requireNonNull(contents, "contents");
  }

  /** Os envios da tarefa; sem campo de arquivo, nenhum é procurado. */
  Uni<List<TaskFile>> sentTo(HumanTask task) {
    if (task.form().fields().stream()
        .flatMap(field -> Stream.concat(Stream.of(field),
            field.fields().stream()))
        .noneMatch(field -> field.type() == FieldType.FILE)) {
      return Uni.createFrom().item(List.of());
    }
    return files.of(task.workspace(), task.id());
  }

  /**
   * A decisão com a referência no lugar do id de cada arquivo enviado para o
   * campo e dentro do prazo; os demais valores ficam como vieram.
   */
  static TaskDecision referencing(HumanTask task, TaskDecision decision,
      List<TaskFile> sent, Instant now) {
    Map<String, Object> values = new LinkedHashMap<>(decision.values());
    for (FormField field : task.form().fields()) {
      if (field.type() == FieldType.FILE) {
        referenceOf(sent, field.id(), values.get(field.id()), now)
            .ifPresent(reference -> values.put(field.id(), reference));
      } else if (field.type() == FieldType.GROUP
          && values.get(field.id()) instanceof List<?> rows) {
        values.put(field.id(), referencingRows(field, rows, sent, now));
      }
    }
    return new TaskDecision(decision.action(), decision.exits(), values,
        decision.note(), decision.exception());
  }

  /**
   * WHY: os usados são mantidos antes da transação, porque S3 e DynamoDB não
   * são transacionais; marcar depois faria uma queda apagar um arquivo que a
   * execução usa (ADR 0053). Os demais só são soltos depois da gravação, e na
   * falha nada é solto: uma decisão concorrente pode estar gravando o mesmo
   * arquivo.
   */
  private static List<Object> referencingRows(FormField group, List<?> rows,
      List<TaskFile> sent, Instant now) {
    List<Object> referenced = new ArrayList<>();
    for (Object row : rows) {
      referenced.add(row instanceof Map<?, ?> cells
          ? referencingCells(group, cells, sent, now)
          : row);
    }
    return referenced;
  }

  private static Map<Object, Object> referencingCells(FormField group,
      Map<?, ?> cells, List<TaskFile> sent, Instant now) {
    Map<Object, Object> referenced = new LinkedHashMap<>(cells);
    for (FormField subfield : group.fields()) {
      if (subfield.type() == FieldType.FILE) {
        referenceOf(sent, subfield.id(), cells.get(subfield.id()), now)
            .ifPresent(
                reference -> referenced.put(subfield.id(), reference));
      }
    }
    return referenced;
  }

  private static Optional<Map<String, Object>> referenceOf(
      List<TaskFile> sent, String fieldId, Object fileId, Instant now) {
    return sent.stream()
        .filter(file -> file.fieldId().equals(fieldId)
            && file.id().equals(fileId) && !file.isExpired(now))
        .findFirst().map(file -> file.reference().toValue());
  }

  Uni<HumanTask> keepingUsed(HumanTask decided, List<TaskFile> sent,
      Supplier<Uni<HumanTask>> write) {
    Set<String> used = referencedIds(decided);
    return keep(locationsOf(sent, file -> used.contains(file.id())))
        .chain(write::get).call(() -> release(
            locationsOf(sent, file -> !used.contains(file.id()))));
  }

  private Uni<Void> keep(List<FileLocation> locations) {
    Uni<Void> kept = Uni.createFrom().voidItem();
    for (FileLocation location : locations) {
      kept = kept.chain(() -> contents.keep(location));
    }
    return kept;
  }

  private Uni<Void> release(List<FileLocation> locations) {
    Uni<Void> released = Uni.createFrom().voidItem();
    for (FileLocation location : locations) {
      released = released.chain(() -> releaseQuietly(location));
    }
    return released;
  }

  private static List<FileLocation> locationsOf(List<TaskFile> sent,
      Predicate<TaskFile> wanted) {
    return sent.stream().filter(wanted).map(TaskFile::location).toList();
  }

  private Uni<Void> releaseQuietly(FileLocation location) {
    return contents.release(location).onFailure().recoverWithNull();
  }

  /** Os arquivos que a decisão gravada da tarefa referencia. */
  static List<FileReference> referenced(HumanTask task) {
    return task.decided().map(Decided::decision).stream()
        .flatMap(decision -> decision.values().values().stream())
        .flatMap(DecisionFiles::withCells)
        .flatMap(value -> FileReference.of(value).stream()).toList();
  }

  private static Stream<Object> withCells(Object value) {
    if (value instanceof List<?> rows) {
      return rows.stream().filter(row -> row instanceof Map<?, ?>)
          .flatMap(row -> ((Map<?, ?>) row).values().stream()
              .map(Object.class::cast));
    }
    return Stream.ofNullable(value);
  }

  private static Set<String> referencedIds(HumanTask task) {
    return referenced(task).stream().map(FileReference::fileId)
        .collect(Collectors.toSet());
  }
}
