package dev.processplatform.task.core.application.service;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.CommandRequest;
import dev.processplatform.task.core.domain.model.FileContent;
import dev.processplatform.task.core.domain.model.FileLocation;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.TaskFile;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.port.out.Grants;
import dev.processplatform.task.core.domain.port.out.People;
import dev.processplatform.task.core.domain.port.out.TaskFileContents;
import dev.processplatform.task.core.domain.port.out.TaskFiles;
import dev.processplatform.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * Guarda o arquivo que a pessoa envia para um campo da tarefa: quem pode
 * decidi-la agora pode enviar. O id sai da tarefa, do autor e da chave de
 * idempotência; a repetição devolve o mesmo arquivo, e a chave com outro
 * pedido é recusada com {@code idempotency_key_reused}.
 */
public final class SendTaskFile {

  public static final TaskPermission REQUIRED = DecideTask.REQUIRED;

  /** Por quanto tempo o envio vale sem uma decisão. */
  static final Duration KEPT_FOR = Duration.ofDays(7);

  private static final String KEY_REUSED = "A chave de idempotência já foi"
      + " usada em outro pedido.";

  public record Command(TaskTarget target, String fieldId, String name,
      FileContent content, CommandRequest request, Optional<String> groupId) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(content, "content");
      Objects.requireNonNull(request, "request");
      Objects.requireNonNull(groupId, "groupId");
    }

    /** O arquivo de um campo do topo. */
    public Command(TaskTarget target, String fieldId, String name,
        FileContent content, CommandRequest request) {
      this(target, fieldId, name, content, request, Optional.empty());
    }
  }

  private final Grants grants;
  private final Callers callers;
  private final Tasks tasks;
  private final TaskFiles files;
  private final TaskFileContents contents;
  private final Clock clock;

  public SendTaskFile(Grants grants, People people, Tasks tasks,
      TaskFiles files, TaskFileContents contents, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.callers = new Callers(people);
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.files = Objects.requireNonNull(files, "files");
    this.contents = Objects.requireNonNull(contents, "contents");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<TaskFile> execute(Command command) {
    Objects.requireNonNull(command, "command");
    TaskTarget target = command.target();
    return grants.in(target.workspace()).flatMap(granted -> {
      granted.require(REQUIRED);
      return TaskLookup.require(tasks, target.workspace(), target.task())
          .flatMap(task -> callers.actingOn(granted, task).flatMap(caller -> {
            Instant now = clock.instant();
            task.requireDecidableBy(caller, now);
            return keep(accepted(task, command, granted.person(), now),
                command.content());
          }));
    });
  }

  private TaskFile accepted(HumanTask task, Command command, PersonId author,
      Instant now) {
    FileRules rules = task.form()
        .fileRules(command.groupId(), command.fieldId()).orElseThrow(
            () -> TaskError.invalidInput("Este campo não recebe arquivo."));
    String name = requireName(command.name());
    String mediaType = rules.mediaTypeOf(name)
        .orElseThrow(() -> TaskError.fileTypeNotAccepted(
            "Este campo não aceita este tipo de arquivo."));
    int size = command.content().size();
    if (size == 0) {
      throw TaskError.invalidInput("O arquivo está vazio.");
    }
    if (size > rules.maxBytes()) {
      throw TaskError.fileTooLarge("O arquivo passa do limite de "
          + rules.maxBytes() + " bytes deste campo.");
    }
    FileLocation location = new FileLocation(command.target().workspace(),
        command.target().task(), idOf(command, author));
    return new TaskFile(location, command.fieldId(), name, mediaType, size,
        author, command.request().requestHash(), now.plus(KEPT_FOR));
  }

  private static String requireName(String name) {
    if (name == null || name.isBlank()
        || name.length() > TaskFile.NAME_MAX_LENGTH) {
      throw TaskError.invalidInput("O nome do arquivo precisa ter de 1 a "
          + TaskFile.NAME_MAX_LENGTH + " caracteres.");
    }
    if (name.chars().anyMatch(Character::isISOControl)) {
      throw TaskError.invalidInput(
          "O nome do arquivo não pode ter caractere de controle.");
    }
    return name;
  }

  private static String idOf(Command command, PersonId author) {
    String source = String.join("\n", command.target().workspace().value(),
        command.target().task().value(), author.value(),
        command.request().key().value());
    return UUID.nameUUIDFromBytes(source.getBytes(UTF_8)).toString();
  }

  /**
   * WHY: o registro vem antes do conteúdo, e só o pedido dono do registro
   * grava o conteúdo: a mesma chave com outro arquivo não o sobrescreve.
   */
  private Uni<TaskFile> keep(TaskFile sent, FileContent content) {
    return recorded(sent).flatMap(known -> contents
        .store(known.location(), content.bytes()).replaceWith(known));
  }

  private Uni<TaskFile> recorded(TaskFile sent) {
    return find(sent).onItem().ifNull().switchTo(() -> files.add(sent)
        .flatMap(added -> Boolean.TRUE.equals(added)
            ? Uni.createFrom().item(sent)
            : find(sent)))
        .invoke(known -> {
          if (!known.requestHash().equals(sent.requestHash())) {
            throw TaskError.idempotencyKeyReused(KEY_REUSED);
          }
        });
  }

  private Uni<TaskFile> find(TaskFile sent) {
    return files.of(sent.location().workspace(), sent.location().task())
        .map(known -> known.stream()
            .filter(file -> file.id().equals(sent.id())).findFirst()
            .orElse(null));
  }
}
