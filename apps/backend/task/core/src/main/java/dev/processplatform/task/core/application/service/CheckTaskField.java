package dev.processplatform.task.core.application.service;

import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.idempotency.IdempotencyRefusal;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.idempotency.Replay;
import dev.processplatform.process.graph.domain.model.FieldVerdict;
import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.port.out.FieldCheckReceipts;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.PendingCheck;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.model.WorkspaceGrants;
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

  public record Command(TaskTarget target, String fieldId, String value,
      Optional<String> groupId) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(fieldId, "fieldId");
      Objects.requireNonNull(value, "value");
      Objects.requireNonNull(groupId, "groupId");
    }

    /** A conferência de um campo do topo. */
    public Command(TaskTarget target, String fieldId, String value) {
      this(target, fieldId, value, Optional.empty());
    }
  }

  /** O veredito; a mensagem do desenho só vem na recusa. */
  public record Verdict(FieldVerdict result, Optional<String> message) {

    public Verdict {
      Objects.requireNonNull(result, "result");
      Objects.requireNonNull(message, "message");
    }
  }

  /**
   * A chave do pedido, o resumo dele e os avisos de resposta pelo recibo e de
   * recibo que não pôde ser guardado nem liberado.
   */
  public record Key(IdempotencyKey key, String requestHash,
      Runnable replayed, Consumer<Throwable> unkept) {

    public Key {
      Objects.requireNonNull(key, "key");
      Objects.requireNonNull(requestHash, "requestHash");
      Objects.requireNonNull(replayed, "replayed");
      Objects.requireNonNull(unkept, "unkept");
    }
  }

  private static final String KEY_REUSED = "A chave de idempotência já foi"
      + " usada em outro pedido.";
  private static final String IN_PROGRESS = "Esta conferência já está em"
      + " andamento.";

  private final Grants grants;
  private final Callers callers;
  private final Tasks tasks;
  private final Clock clock;
  private final FieldChecks checks;
  private final FieldCheckReceipts receipts;

  public CheckTaskField(Grants grants, People people, Tasks tasks, Clock clock,
      FieldChecks checks, FieldCheckReceipts receipts) {
    this.receipts = Objects.requireNonNull(receipts, "receipts");
    this.grants = Objects.requireNonNull(grants, "grants");
    this.callers = new Callers(people);
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.checks = Objects.requireNonNull(checks, "checks");
  }

  public Uni<Verdict> execute(Command command, Key key) {
    Objects.requireNonNull(command, "command");
    Objects.requireNonNull(key, "key");
    TaskTarget target = command.target();
    return grants.in(target.workspace()).flatMap(granted -> {
      granted.require(REQUIRED);
      ReceiptScope scope = new ReceiptScope(
          target.workspace().value() + "/" + granted.person().value(),
          key.key());
      return receipt(scope, key).flatMap(found -> found == null
          ? answerable(command, granted)
              .flatMap(task -> reserved(command, task, granted, scope, key))
          : replay(key, found));
    });
  }

  private Uni<HumanTask> answerable(Command command, WorkspaceGrants granted) {
    TaskTarget target = command.target();
    return TaskLookup.require(tasks, target.workspace(), target.task())
        .flatMap(task -> callers.actingOn(granted, task).map(caller -> {
          task.requireAnswerableBy(caller, clock.instant());
          return task;
        }));
  }

  private Uni<Verdict> reserved(Command command, HumanTask task,
      WorkspaceGrants granted, ReceiptScope scope, Key key) {
    PendingCheck field = task.form().typedCheck(command.groupId(),
        command.fieldId(), command.value());
    return receipts.reserve(scope, key.requestHash(), clock.instant())
        .flatMap(mine -> Boolean.TRUE.equals(mine)
            ? call(command, field, granted.person(), scope, key)
            : taken(scope, key));
  }

  // WHY: sem veredito não há o que repetir, e a chave volta a valer para a
  // próxima tentativa. Com a resposta da API na mão, a falha ao guardar ou
  // liberar não a troca por um erro: a reserva vence sozinha.
  private Uni<Verdict> call(Command command, PendingCheck field,
      PersonId person, ReceiptScope scope, Key key) {
    return checks.one(command.target(), person, field, Purpose.TYPING)
        .map(result -> new Verdict(result, result == FieldVerdict.REFUSED
            ? Optional.of(field.check().message())
            : Optional.empty()))
        .onFailure().call(() -> bestEffort(
            receipts.release(scope, key.requestHash()), key))
        .call(verdict -> bestEffort(verdict.result() == FieldVerdict.UNAVAILABLE
            ? receipts.release(scope, key.requestHash())
            : receipts.complete(
                new NewReceipt(scope, key.requestHash(), verdict),
                clock.instant()),
            key));
  }

  private static Uni<Void> bestEffort(Uni<Void> keeping, Key key) {
    return keeping.onFailure().invoke(key.unkept()).onFailure()
        .recoverWithNull();
  }

  private Uni<Verdict> taken(ReceiptScope scope, Key key) {
    return receipt(scope, key).flatMap(found -> found == null
        ? Uni.createFrom().failure(TaskError.conflict(IN_PROGRESS))
        : replay(key, found));
  }

  private Uni<Verdict> replay(Key key, Receipt found) {
    if (found.result() instanceof FieldCheckReceipts.InProgress) {
      return Uni.createFrom().failure(TaskError.conflict(IN_PROGRESS));
    }
    key.replayed().run();
    return Uni.createFrom().item(found.result(Verdict.class));
  }

  private Uni<Receipt> receipt(ReceiptScope scope, Key key) {
    return Replay.find(receipts, scope, key.requestHash())
        .onFailure(IdempotencyRefusal.class)
        .transform(refusal -> TaskError.idempotencyKeyReused(KEY_REUSED));
  }
}
