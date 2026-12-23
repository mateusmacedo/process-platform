import { useRef, useState } from 'react';

import type { ApiError } from '@/shared/api/api-result';
import { usePanelApi } from '@/shared/api/panel-api-context';
import type { TaskField } from '@/shared/api/task-contract';
import { taskErrorMessage } from '@/shared/api/task-errors';

import { MAX_CHECK_VALUE } from './field-check';
import { validateValues } from './field-validation';
import { type FieldValues, fieldId, fieldKey } from './fields';

const TOO_MANY_STATUS = 429;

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

export interface VerifyParams {
  readonly field: TaskField;
  readonly values: FieldValues;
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
}: Omit<VerifyParams, 'again'>): string | null {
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

/**
 * O campo que o serviço apontou na recusa, pelo id, pela chave ou pelo nome; sem apontar e com um só campo conferido,
 * é ele.
 */
function refusedField({ error, fields }: DecisionRefusal): TaskField | null {
  const name = error.problem?.fields?.[0]?.name;
  const checked = fields.filter((field) => field.check !== undefined);
  const named = checked.find(
    (field) =>
      field.id === name || fieldKey(field) === name || field.label === name,
  );
  const only = checked.length === 1 ? checked[0] : undefined;
  return named ?? only ?? null;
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
  ): FieldCheckState | undefined {
    const value = checkableValue({ field, values });
    const state = states[field.id];
    return state !== undefined && state.value === value ? state : undefined;
  }

  async function ask(id: string, value: string) {
    const turn = nextTurn(id);
    keep(id, { value, status: 'checking' });
    const result = await tasks.checkField({
      workspaceId,
      taskId,
      fieldId: id,
      value,
    });
    if (latest.current.get(id) !== turn) {
      return;
    }
    if (result.ok) {
      const { result: status, message } = result.value;
      keep(id, { value, status, message: message ?? undefined });
      return;
    }
    const limited = result.error.status === TOO_MANY_STATUS;
    keep(id, {
      value,
      status: limited ? 'limited' : 'failed',
      message: taskErrorMessage(result.error),
    });
  }

  function verify({ field, values, again }: VerifyParams) {
    const value = checkableValue({ field, values });
    if (value === null || (!again && states[field.id]?.value === value)) {
      return;
    }
    void ask(field.id, value);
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
