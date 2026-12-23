import { useRef, useState } from 'react';

import { usePanelApi } from '@/shared/api/panel-api-context';
import type { TaskDecision } from '@/shared/api/task-api';
import type {
  DecisionReceipt,
  TaskData,
  TaskField,
} from '@/shared/api/task-contract';
import { taskErrorMessage } from '@/shared/api/task-errors';
import { validateValues } from './field-validation';
import {
  type FieldInputValue,
  type FieldValues,
  fieldId,
  type RefusedValues,
} from './fields';
import { type FormRules, useFormRules } from './use-form-rules';

/** Resolver a etapa (concluir ou escolher o caminho) ou acionar uma exceção dela. */
export type DecisionMode = 'resolve' | 'raise';

export interface FieldChange {
  readonly fieldId: string;
  readonly value: FieldInputValue;
}

export interface ExitChange {
  readonly exitId: string;
  readonly chosen: boolean;
}

export interface TaskDecisionForm {
  readonly mode: DecisionMode;
  readonly values: FieldValues;
  /** Os campos que aparecem com o que está preenchido. */
  readonly fields: readonly TaskField[];
  readonly rules: FormRules<TaskField>;
  readonly exits: readonly string[];
  readonly exception: string;
  readonly note: string;
  /** Por que a decisão não seguiu, em PT-BR; `undefined` sem problema. */
  readonly problem?: string;
  readonly busy: boolean;
  readonly setMode: (mode: DecisionMode) => void;
  readonly setValue: (change: FieldChange) => void;
  /** Marca ou desmarca o caminho; fora da decisão inclusiva, escolher um troca o anterior. */
  readonly setExit: (change: ExitChange) => void;
  readonly setException: (exception: string) => void;
  readonly setNote: (note: string) => void;
  /** Envia a decisão; devolve o recibo ou `null` quando ela não seguiu. */
  readonly submit: () => Promise<DecisionReceipt | null>;
}

export interface UseTaskDecisionParams {
  readonly task: TaskData;
  readonly workspaceId: string;
}

type DecisionBody = Omit<
  TaskDecision,
  'workspaceId' | 'taskId' | 'idempotencyKey'
>;

type Drafted =
  | { readonly ok: true; readonly body: DecisionBody }
  | { readonly ok: false; readonly problem: string };

interface DraftParams {
  readonly task: TaskData;
  /** Os campos que aparecem: o oculto não é conferido nem enviado. */
  readonly fields: readonly TaskField[];
  readonly mode: DecisionMode;
  readonly values: FieldValues;
  readonly exits: readonly string[];
  readonly exception: string;
  readonly note: string;
}

function noteOf(note: string): string | undefined {
  const trimmed = note.trim();
  return trimmed === '' ? undefined : trimmed;
}

function valuesProblem(refused: RefusedValues): string {
  if (refused.missing.length > 0) {
    return `Preencha: ${refused.missing.join(', ')}.`;
  }
  return `Confira o valor de: ${refused.invalid.join(', ')}.`;
}

/** A decisão que o formulário descreve, ou o que falta nela, antes de ir ao serviço. */
function draftDecision(params: DraftParams): Drafted {
  const { task, fields, mode, values, exits, exception } = params;
  const note = noteOf(params.note);
  if (mode === 'raise') {
    return exception === ''
      ? { ok: false, problem: 'Escolha a exceção a acionar.' }
      : { ok: true, body: { action: 'raise', exception, note } };
  }
  const check = validateValues({ fields, values, keyOf: fieldId });
  if (!check.ok) {
    return { ok: false, problem: valuesProblem(check) };
  }
  if (task.resolution === 'complete') {
    return { ok: true, body: { action: 'complete', values: check.data, note } };
  }
  if (exits.length === 0) {
    return {
      ok: false,
      problem: 'Escolha o caminho por onde o processo segue.',
    };
  }
  return {
    ok: true,
    body: { action: 'choose', exits, values: check.data, note },
  };
}

/**
 * O formulário de decisão de uma tarefa: os campos (começando pelos valores iniciais que o processo calculou), o
 * caminho ou a exceção e a observação, com a chave da intenção (a mesma em cada nova tentativa da mesma decisão, e outra
 * quando o formulário muda).
 */
export function useTaskDecision(
  params: UseTaskDecisionParams,
): TaskDecisionForm {
  const { task, workspaceId } = params;
  const { tasks } = usePanelApi();
  const intentKey = useRef<string | null>(null);
  const [mode, setMode] = useState<DecisionMode>('resolve');
  const [values, setValues] = useState<FieldValues>(task.initialValues);
  const [exits, setExits] = useState<readonly string[]>([]);
  const [exception, setException] = useState('');
  const [note, setNote] = useState('');
  const [problem, setProblem] = useState<string | undefined>();
  const [busy, setBusy] = useState(false);
  const many = task.nodeKind === 'inclusive-split';
  const rules = useFormRules(task.fields);
  const fields = rules.visible(values);

  function changed() {
    intentKey.current = null;
    setProblem(undefined);
  }

  function changeMode(next: DecisionMode) {
    changed();
    setMode(next);
  }

  function changeException(next: string) {
    changed();
    setException(next);
  }

  function changeNote(next: string) {
    changed();
    setNote(next);
  }

  function setExit({ exitId, chosen }: ExitChange) {
    changed();
    setExits((current) => {
      const others = current.filter((id) => id !== exitId);
      if (!chosen) {
        return others;
      }
      return many ? [...others, exitId] : [exitId];
    });
  }

  async function submit(): Promise<DecisionReceipt | null> {
    const drafted = draftDecision({
      task,
      fields,
      mode,
      values,
      exits,
      exception,
      note,
    });
    if (!drafted.ok) {
      setProblem(drafted.problem);
      return null;
    }
    intentKey.current ??= crypto.randomUUID();
    setBusy(true);
    setProblem(undefined);
    const result = await tasks.decideTask({
      workspaceId,
      taskId: task.taskId,
      idempotencyKey: intentKey.current,
      ...drafted.body,
    });
    setBusy(false);
    if (!result.ok) {
      setProblem(taskErrorMessage(result.error));
      return null;
    }
    return result.value;
  }

  return {
    mode,
    values,
    fields,
    rules,
    exits,
    exception,
    note,
    problem,
    busy,
    setMode: changeMode,
    setValue: ({ fieldId, value }) => {
      changed();
      setValues((current) => ({ ...current, [fieldId]: value }));
    },
    setExit,
    setException: changeException,
    setNote: changeNote,
    submit,
  };
}
