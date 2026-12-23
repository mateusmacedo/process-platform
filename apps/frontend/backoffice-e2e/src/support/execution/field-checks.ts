import { ServiceRefusal } from '../service-refusal';
import type { FieldRecord, JsonObject, TaskRecord } from './records';
import { requireAccepting, type TaskCaller } from './task-rules';
import type { ExecutionWorld } from './world';

const BAD_REQUEST = 400;
const CONFLICT = 409;
const UNPROCESSABLE = 422;
const TOO_MANY_REQUESTS = 429;

export type CheckResult = 'accepted' | 'refused' | 'unavailable';

export type CheckPurpose = 'typing' | 'deciding';

/** Uma chamada à API externa: o valor e se foi ao preencher ou ao concluir. */
export interface FieldCheckCall {
  readonly value: string;
  readonly purpose: CheckPurpose;
}

type FieldApiMode = 'up' | 'down' | 'limited';

/**
 * A API que o workspace ligou a um campo, vista pelo `task`: aceita tudo, menos os valores recusados. O teste a derruba
 * (`goDown`), estoura o limite de conferências (`limit`) e a traz de volta (`comeBack`).
 */
export class FieldApi {
  private readonly refused = new Set<string>();
  private readonly received: FieldCheckCall[] = [];
  private mode: FieldApiMode = 'up';

  get calls(): readonly FieldCheckCall[] {
    return this.received;
  }

  refuse(value: string): void {
    this.refused.add(value);
  }

  goDown(): void {
    this.mode = 'down';
  }

  limit(): void {
    this.mode = 'limited';
  }

  comeBack(): void {
    this.mode = 'up';
  }

  check(call: FieldCheckCall): CheckResult {
    if (this.mode === 'limited') {
      throw new ServiceRefusal({
        status: TOO_MANY_REQUESTS,
        code: 'too_many_checks',
        message: 'Muitas conferências em um minuto.',
      });
    }
    this.received.push(call);
    if (this.mode === 'down') {
      return 'unavailable';
    }
    return this.refused.has(call.value) ? 'refused' : 'accepted';
  }
}

export interface FieldCheckAsked {
  readonly fieldId: string;
  readonly value: string;
}

export interface FieldCheckVerdict {
  readonly result: CheckResult;
  readonly message: string | null;
}

/** Lê o corpo do pedido; o contrato já conferiu o formato. */
export function fieldCheckAskedOf(body: unknown): FieldCheckAsked {
  const fields = (body ?? {}) as JsonObject;
  return { fieldId: String(fields.fieldId), value: String(fields.value) };
}

export interface CheckFieldParams {
  readonly world: ExecutionWorld;
  readonly taskId: string;
  readonly asked: FieldCheckAsked;
  readonly by: TaskCaller;
}

/** A conferência ao preencher: só informa, e a mensagem do desenho só vem na recusa. */
export function checkField({
  world,
  taskId,
  asked,
  by,
}: CheckFieldParams): FieldCheckVerdict {
  const task = world.task(taskId);
  requireAccepting(task, by);
  const check = task.fields.find(({ id }) => id === asked.fieldId)?.check;
  if (check === undefined || asked.value.trim() === '') {
    throw new ServiceRefusal({
      status: BAD_REQUEST,
      code: 'invalid_input',
      message: 'Este campo não tem um valor a conferir.',
    });
  }
  const result = world.fieldApi.check({
    value: asked.value,
    purpose: 'typing',
  });
  return { result, message: result === 'refused' ? check.message : null };
}

interface RefusedField {
  readonly status: number;
  readonly code: string;
  readonly message: string;
  readonly field: FieldRecord;
}

function refuseField({ status, code, message, field }: RefusedField): never {
  throw new ServiceRefusal({
    status,
    code,
    message,
    details: { fields: [{ name: field.id, message }] },
  });
}

export interface DecidedFields {
  readonly world: ExecutionWorld;
  readonly task: TaskRecord;
  /** Os valores já sem os campos ocultos. */
  readonly values: JsonObject;
}

/**
 * A conferência da conclusão, que decide: a recusa impede a decisão, e a API fora do ar só a impede no campo que pede
 * para bloquear. Devolve os ids dos campos concluídos sem conferência.
 */
export function checkDecidedFields({
  world,
  task,
  values,
}: DecidedFields): readonly string[] {
  const unchecked: string[] = [];
  for (const field of task.fields) {
    const value = values[field.id];
    if (field.check === undefined || typeof value !== 'string') {
      continue;
    }
    const { message, whenUnavailable } = field.check;
    const result = world.fieldApi.check({ value, purpose: 'deciding' });
    if (result === 'refused') {
      refuseField({
        status: UNPROCESSABLE,
        code: 'field_check_refused',
        message,
        field,
      });
    }
    if (result === 'unavailable' && whenUnavailable === 'block') {
      refuseField({
        status: CONFLICT,
        code: 'field_check_unavailable',
        message: 'A API que confere este campo não respondeu.',
        field,
      });
    }
    if (result === 'unavailable') {
      unchecked.push(field.id);
    }
  }
  return unchecked;
}
