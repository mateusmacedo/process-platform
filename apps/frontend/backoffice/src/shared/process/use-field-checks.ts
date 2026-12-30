import { useEffect, useRef, useState } from 'react';

import type { ApiError, ApiResult } from '@/shared/api/api-result';
import type { FieldCheckVerdict } from '@/shared/api/field-check-contract';
import { usePanelApi } from '@/shared/api/panel-api-context';
import type { TaskApi, TaskFieldCheck } from '@/shared/api/task-api';
import type { TaskField } from '@/shared/api/task-contract';
import { taskErrorMessage } from '@/shared/api/task-errors';
import {
  createIntentKeys,
  type IntentKeys,
} from '@/shared/hooks/use-intent-key';

import { MAX_CHECK_VALUE } from './field-check';
import { validateValues } from './field-validation';
import { type FieldValues, fieldId, fieldKey } from './fields';

const TOO_MANY_STATUS = 429;

/** WHY: o `task` reserva a conferência por 30 s; as esperas somam 15 s antes de a tela desistir. */
export const FIELD_CHECK_RETRY_DELAYS_MS = [1000, 2000, 4000, 8000] as const;

/** NOTE: o `409` de código `conflict` nesta rota é só o da mesma conferência ainda em andamento. */
function isInProgress(result: ApiResult<FieldCheckVerdict>): boolean {
  return !result.ok && result.error.problem?.type === 'conflict';
}

function wait(delayMs: number): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, delayMs));
}

/** O estado que a resposta deixa no campo; a conferência ainda em andamento conta como API indisponível. */
function stateAfter(
  value: string,
  result: ApiResult<FieldCheckVerdict>,
): FieldCheckState {
  if (result.ok) {
    const { result: status, message } = result.value;
    return { value, status, message: message ?? undefined };
  }
  if (isInProgress(result)) {
    return { value, status: 'unavailable' };
  }
  const limited = result.error.status === TOO_MANY_STATUS;
  return {
    value,
    status: limited ? 'limited' : 'failed',
    message: taskErrorMessage(result.error),
  };
}

export type FieldCheckStatus =
  | 'checking'
  | 'accepted'
  | 'refused'
  | 'unavailable'
  | 'limited'
  | 'failed';

export interface FieldCheckState {
  /** O valor a que o veredito se refere. */
  readonly value: string;
  readonly status: FieldCheckStatus;
  /** O texto da recusa ou da falha. */
  readonly message?: string;
}

/** O campo a levar o foco; `signal` muda a cada recusa, para o foco voltar mesmo no mesmo campo. */
export interface CheckFocus {
  readonly fieldId: string;
  readonly signal: number;
}

/** A célula de grupo que está sendo conferida: a linha é a da tela, que não muda quando outra sai. */
export interface CheckCell {
  readonly groupId: string;
  readonly rowKey: string;
}

export interface CheckKeyParams {
  readonly fieldId: string;
  readonly cell?: CheckCell;
}

/** Sob qual nome a conferência de um campo, do topo ou de uma célula, é guardada. */
export function checkKeyOf({ fieldId, cell }: CheckKeyParams): string {
  return cell ? `${cell.groupId}/${cell.rowKey}/${fieldId}` : fieldId;
}

export interface VerifyParams {
  readonly field: TaskField;
  readonly values: FieldValues;
  /** Só na célula de grupo; os `values` são então os dela. */
  readonly cell?: CheckCell;
  /** Confere de novo o mesmo valor, a pedido da pessoa. */
  readonly again?: boolean;
}

export interface DecisionRefusal {
  readonly error: ApiError;
  /** Os campos que aparecem, com o que está preenchido. */
  readonly fields: readonly TaskField[];
  readonly values: FieldValues;
}

export interface FieldChecks {
  /** O estado da conferência do valor que está no campo; `undefined` sem conferência dele. */
  readonly stateOf: (
    field: TaskField,
    values: FieldValues,
    cell?: CheckCell,
  ) => FieldCheckState | undefined;
  readonly verify: (params: VerifyParams) => void;
  /** Leva ao campo a recusa da conferência que a decisão fez. */
  readonly refuse: (refusal: DecisionRefusal) => void;
  readonly focus: CheckFocus | null;
}

/** O valor que vai à conferência; `null` quando o campo não confere, está vazio ou o painel já o recusa. */
export function checkableValue({
  field,
  values,
}: Pick<VerifyParams, 'field' | 'values'>): string | null {
  if (field.check === undefined) {
    return null;
  }
  const read = validateValues({ fields: [field], values, keyOf: fieldId });
  const value = read.ok ? read.data[field.id] : undefined;
  return typeof value === 'string' && value.length <= MAX_CHECK_VALUE
    ? value
    : null;
}

const REFUSALS: Readonly<Record<string, FieldCheckStatus>> = {
  field_check_refused: 'refused',
  field_check_unavailable: 'unavailable',
};

/** A célula de grupo, `grupo/linha/subcampo`, é mostrada pelo próprio grupo. */
function isCellAddress(name: string | undefined): boolean {
  return name?.includes('/') === true;
}

/**
 * O campo que o serviço apontou na recusa, pelo id, pela chave ou pelo nome; sem apontar e com um só campo conferido,
 * é ele.
 */
function refusedField({ error, fields }: DecisionRefusal): TaskField | null {
  const name = error.problem?.fields?.[0]?.name;
  if (isCellAddress(name)) {
    return null;
  }
  const checked = fields.filter((field) => field.check !== undefined);
  const named = checked.find(
    (field) =>
      field.id === name || fieldKey(field) === name || field.label === name,
  );
  const only = checked.length === 1 ? checked[0] : undefined;
  return named ?? only ?? null;
}

interface SendCheckParams {
  readonly tasks: TaskApi;
  readonly check: TaskFieldCheck;
  /** Falso quando o campo já pede a conferência de outro valor. */
  readonly isCurrent: () => boolean;
}

/** Repete com a mesma chave enquanto a conferência está em andamento e o valor é o mesmo. */
async function sendCheck({ tasks, check, isCurrent }: SendCheckParams) {
  let result = await tasks.checkField(check);
  for (const delayMs of FIELD_CHECK_RETRY_DELAYS_MS) {
    if (!isInProgress(result)) {
      break;
    }
    await wait(delayMs);
    if (!isCurrent()) {
      break;
    }
    result = await tasks.checkField(check);
  }
  return result;
}

/** As chaves de cada campo, para a conferência de um não trocar a do outro. */
function useIntentKeysByField(): (fieldId: string) => IntentKeys {
  const intentKeys = useRef(new Map<string, IntentKeys>());
  return (id) => {
    const keys = intentKeys.current.get(id) ?? createIntentKeys();
    intentKeys.current.set(id, keys);
    return keys;
  };
}

interface CheckTarget {
  /** O nome sob o qual o estado e a chave de intenção são guardados. */
  readonly id: string;
  readonly fieldId: string;
  readonly groupId?: string;
}

export interface UseFieldChecksParams {
  readonly workspaceId: string;
  readonly taskId: string;
}

/**
 * A conferência ao preencher: uma por valor, e a resposta que chega depois de uma conferência mais nova do mesmo campo
 * é descartada. O veredito só informa: quem decide é o serviço, que confere de novo na conclusão.
 */
export function useFieldChecks({
  workspaceId,
  taskId,
}: UseFieldChecksParams): FieldChecks {
  const { tasks } = usePanelApi();
  const latest = useRef(new Map<string, number>());
  const [states, setStates] = useState<
    Readonly<Record<string, FieldCheckState>>
  >({});
  const [focus, setFocus] = useState<CheckFocus | null>(null);
  const keysOf = useIntentKeysByField();

  useEffect(() => {
    const turns = latest.current;
    return () => turns.clear();
  }, []);

  function keep(id: string, state: FieldCheckState) {
    setStates((current) => ({ ...current, [id]: state }));
  }

  function nextTurn(id: string): number {
    const turn = (latest.current.get(id) ?? 0) + 1;
    latest.current.set(id, turn);
    return turn;
  }

  function stateOf(
    field: TaskField,
    values: FieldValues,
    cell?: CheckCell,
  ): FieldCheckState | undefined {
    const value = checkableValue({ field, values });
    const state = states[checkKeyOf({ fieldId: field.id, cell })];
    return state?.value === value ? state : undefined;
  }

  async function ask(target: CheckTarget, value: string) {
    const { id, fieldId: checkedId, groupId } = target;
    const turn = nextTurn(id);
    keep(id, { value, status: 'checking' });
    const intent = {
      workspaceId,
      taskId,
      fieldId: checkedId,
      ...(groupId === undefined ? {} : { groupId }),
      value,
    };
    const result = await sendCheck({
      tasks,
      check: { ...intent, idempotencyKey: keysOf(id).current(intent) },
      isCurrent: () => latest.current.get(id) === turn,
    });
    if (latest.current.get(id) !== turn) {
      return;
    }
    if (result.ok && result.value.result !== 'unavailable') {
      keysOf(id).renew();
    }
    keep(id, stateAfter(value, result));
  }

  function verify({ field, values, again, cell }: VerifyParams) {
    const value = checkableValue({ field, values });
    const id = checkKeyOf({ fieldId: field.id, cell });
    if (value === null || (!again && states[id]?.value === value)) {
      return;
    }
    void ask({ id, fieldId: field.id, groupId: cell?.groupId }, value);
  }

  function refuse(refusal: DecisionRefusal) {
    const status = REFUSALS[refusal.error.problem?.type ?? ''];
    const field = status === undefined ? null : refusedField(refusal);
    if (status === undefined || field === null) {
      return;
    }
    const value = checkableValue({ field, values: refusal.values });
    if (value === null) {
      return;
    }
    nextTurn(field.id);
    const message =
      status === 'refused' ? refusal.error.problem?.title : undefined;
    keep(field.id, { value, status, message });
    setFocus((current) => ({
      fieldId: field.id,
      signal: (current?.signal ?? 0) + 1,
    }));
  }

  return { stateOf, verify, refuse, focus };
}
