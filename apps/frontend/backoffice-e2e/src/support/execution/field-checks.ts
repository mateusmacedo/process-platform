import { ServiceRefusal } from '../service-refusal';
import type {
  FieldCheckRecord,
  FieldRecord,
  JsonObject,
  SubfieldRecord,
  TaskRecord,
} from './records';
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
  /** O grupo do subcampo conferido. */
  readonly groupId?: string;
  readonly value: string;
}

export interface FieldCheckVerdict {
  readonly result: CheckResult;
  readonly message: string | null;
}

/** Lê o corpo do pedido; o contrato já conferiu o formato. */
export function fieldCheckAskedOf(body: unknown): FieldCheckAsked {
  const fields = (body ?? {}) as JsonObject;
  const groupId =
    typeof fields.groupId === 'string' ? { groupId: fields.groupId } : {};
  return {
    fieldId: String(fields.fieldId),
    value: String(fields.value),
    ...groupId,
  };
}

interface FieldAddress {
  readonly fields: readonly FieldRecord[];
  readonly fieldId: string;
  readonly groupId?: string;
}

/** O campo do topo ou, com o grupo, o subcampo dele. */
export function fieldOf({
  fields,
  fieldId,
  groupId,
}: FieldAddress): FieldRecord | SubfieldRecord | undefined {
  const owners =
    groupId === undefined
      ? fields
      : fields.find(({ id }) => id === groupId)?.fields;
  return owners?.find(({ id }) => id === fieldId);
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
  const check = fieldOf({ fields: task.fields, ...asked })?.check;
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

/** Um valor a conferir e o endereço dele: o id do campo ou `grupo/linha/subcampo`. */
export interface CheckedValue {
  readonly address: string;
  readonly value: string;
  readonly check: FieldCheckRecord;
}

interface FormValues {
  readonly fields: readonly FieldRecord[];
  readonly values: JsonObject;
}

/** Os valores preenchidos que têm conferência, no topo e em cada linha dos grupos. */
export function checkedValuesOf({
  fields,
  values,
}: FormValues): readonly CheckedValue[] {
  const checked: CheckedValue[] = [];
  const keep = (address: string, check?: FieldCheckRecord, value?: unknown) => {
    if (check !== undefined && typeof value === 'string' && value !== '') {
      checked.push({ address, value, check });
    }
  };
  for (const field of fields) {
    const rows = values[field.id];
    if (field.fields === undefined || !Array.isArray(rows)) {
      keep(field.id, field.check, rows);
      continue;
    }
    for (const [index, row] of (rows as readonly JsonObject[]).entries()) {
      for (const inner of field.fields) {
        const address = `${field.id}/${index + 1}/${inner.id}`;
        keep(address, inner.check, row[inner.id]);
      }
    }
  }
  return checked;
}

interface RefusedValue {
  readonly status: number;
  readonly code: string;
  readonly message: string;
  readonly address: string;
}

export function refuseValue({
  status,
  code,
  message,
  address,
}: RefusedValue): never {
  throw new ServiceRefusal({
    status,
    code,
    message,
    details: { fields: [{ name: address, message }] },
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
 * para bloquear. Devolve os endereços dos valores concluídos sem conferência.
 */
export function checkDecidedFields({
  world,
  task,
  values,
}: DecidedFields): readonly string[] {
  const unchecked: string[] = [];
  for (const { address, value, check } of checkedValuesOf({
    fields: task.fields,
    values,
  })) {
    const { message, whenUnavailable } = check;
    const result = world.fieldApi.check({ value, purpose: 'deciding' });
    if (result === 'refused') {
      refuseValue({
        status: UNPROCESSABLE,
        code: 'field_check_refused',
        message,
        address,
      });
    }
    if (result === 'unavailable' && whenUnavailable === 'block') {
      refuseValue({
        status: CONFLICT,
        code: 'field_check_unavailable',
        message: 'A API que confere este campo não respondeu.',
        address,
      });
    }
    if (result === 'unavailable') {
      unchecked.push(address);
    }
  }
  return unchecked;
}
