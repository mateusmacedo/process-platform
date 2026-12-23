package dev.processplatform.task.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import dev.processplatform.task.core.domain.model.FieldVerdict;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.PendingCheck;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.port.out.FieldChecker.Purpose;
import dev.processplatform.task.core.domain.port.out.Grants;
import dev.processplatform.task.core.domain.port.out.People;
import dev.processplatform.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * Confere um valor enquanto a pessoa preenche, sem gravar nada: pede a mesma
 * permissão e as mesmas recusas de decidir. O veredito daqui não vale para a
 * decisão, que confere de novo (ADR 0054).
 */
public final class CheckTaskField {

  public static final TaskPermission REQUIRED = DecideTask.REQUIRED;

  public record Command(TaskTarget target, String fieldId, String value) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(fieldId, "fieldId");
      Objects.requireNonNull(value, "value");
    }
  }

  /** O veredito; a mensagem do desenho só vem na recusa. */
  public record Verdict(FieldVerdict result, Optional<String> message) {

    public Verdict {
      Objects.requireNonNull(result, "result");
      Objects.requireNonNull(message, "message");
    }
  }

  private final Grants grants;
  private final Callers callers;
  private final Tasks tasks;
  private final Clock clock;
  private final FieldChecks checks;

  public CheckTaskField(Grants grants, People people, Tasks tasks, Clock clock,
      FieldChecks checks) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.callers = new Callers(people);
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.checks = Objects.requireNonNull(checks, "checks");
  }

  public Uni<Verdict> execute(Command command) {
    Objects.requireNonNull(command, "command");
    TaskTarget target = command.target();
    return grants.in(target.workspace()).flatMap(granted -> {
      granted.require(REQUIRED);
      return TaskLookup.require(tasks, target.workspace(), target.task())
          .flatMap(task -> callers.actingOn(granted, task).flatMap(caller -> {
            task.requireAnswerableBy(caller, clock.instant());
            return check(command, task, granted.person());
          }));
    });
  }

  private Uni<Verdict> check(Command command, HumanTask task, PersonId person) {
    PendingCheck field = task.form().typedCheck(command.fieldId(),
        command.value());
    return checks.one(command.target(), person, field, Purpose.TYPING)
        .map(result -> new Verdict(result, result == FieldVerdict.REFUSED
            ? Optional.of(field.check().message())
            : Optional.empty()));
  }
}
