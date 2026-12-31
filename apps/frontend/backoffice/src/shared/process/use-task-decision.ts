import { useRef, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import { usePanelApi } from '@/shared/api/panel-api-context';
import type { ProblemField } from '@/shared/api/problem';
import type { TaskDecision } from '@/shared/api/task-api';
import type {
  DecisionReceipt,
  TaskData,
  TaskField,
  TaskValue,
} from '@/shared/api/task-contract';
import { taskErrorMessage } from '@/shared/api/task-errors';
import { useAbandonReport } from '@/shared/hooks/use-abandon-report';
import { refusedValuesText, validateValues } from './field-validation';
import {
  type DataValues,
  type FieldInputValue,
  type FieldValues,
  fieldId,
} from './fields';
import { isFileReference } from './file-reference';
import type { FileSender } from './file-sender';
import { taskFileSender } from './task-file-sender';
import {
  checkableValue,
  type FieldChecks,
  useFieldChecks,
} from './use-field-checks';
import { type FormRules, useFormRules } from './use-form-rules';

/** Resolver a etapa (concluir ou escolher o caminho) ou acionar uma exceção dela. */
export type DecisionMode = 'resolve' | 'raise';

export interface FieldChange {
  readonly fieldId: string;
  readonly value: FieldInputValue;
}

export interface PendingChange {
  readonly fieldId: string;
  readonly pending: boolean;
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
  /** A decisão já foi recusada pela conferência dos campos. */
  readonly checked: boolean;
  /** Há arquivo em envio: concluir espera. */
  readonly sending: boolean;
  readonly sendFile: FileSender;
  /** O que o serviço recusou na decisão, pelo campo ou pela célula. */
  readonly refused: readonly ProblemField[];
  /** A conferência por API dos campos que a pedem. */
  readonly checks: FieldChecks;
  /** A decisão em envio tem valor a conferir na API. */
  readonly checking: boolean;
  readonly setPending: (change: PendingChange) => void;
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
  /** A releitura antes do envio; devolve por que a decisão não pode seguir. */
  readonly recheck: () => Promise<string | undefined>;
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

// NOTE: do arquivo vai só o id; o `task` troca pela referência que ele mesmo monta (ADR 0053).
function sentValues(data: DataValues): Record<string, TaskValue> {
  const sent: Record<string, TaskValue> = {};
  for (const [id, value] of Object.entries(data)) {
    if (isRows(value as TaskValue)) {
      const rows = value as readonly Record<string, TaskValue>[];
      sent[id] = rows.map((row) =>
        Object.fromEntries(
          Object.entries(row).map(([key, cell]) => [key, sentCell(cell)]),
        ),
      ) as TaskValue;
    } else {
      sent[id] = sentCell(value as TaskValue);
    }
  }
  return sent;
}

function sentCell(value: TaskValue): TaskValue {
  return isFileReference(value) ? value.fileId : value;
}

function isRows(value: TaskValue): boolean {
  return Array.isArray(value) && value.some((row) => typeof row === 'object');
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
    return { ok: false, problem: refusedValuesText(check) };
  }
  if (task.resolution === 'complete') {
    return {
      ok: true,
      body: { action: 'complete', values: sentValues(check.data), note },
    };
  }
  if (exits.length === 0) {
    return {
      ok: false,
      problem: 'Escolha o caminho por onde o processo segue.',
    };
  }
  return {
    ok: true,
    body: { action: 'choose', exits, values: sentValues(check.data), note },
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
  const { task, workspaceId, recheck } = params;
  const { tasks } = usePanelApi();
  const intentKey = useRef<string | null>(null);
  const [mode, setMode] = useState<DecisionMode>('resolve');
  const [values, setValues] = useState<FieldValues>(task.initialValues);
  const [exits, setExits] = useState<readonly string[]>([]);
  const [exception, setException] = useState('');
  const [note, setNote] = useState('');
  const [problem, setProblem] = useState<string | undefined>();
  const [busy, setBusy] = useState(false);
  const [checked, setChecked] = useState(false);
  const [refused, setRefused] = useState<readonly ProblemField[]>([]);
  const [uploading, setUploading] = useState<readonly string[]>([]);
  useFormGuard({ value: [mode, values, exits, exception, note] });
  const tracking = useAbandonReport({
    action: 'decide_task',
    value: [mode, values, exits, exception, note],
  });
  const many = task.nodeKind === 'inclusive-split';
  const rules = useFormRules(task.fields);
  const fields = rules.visible(values);
  const checks = useFieldChecks({ workspaceId, taskId: task.taskId });

  function changed() {
    intentKey.current = null;
    setProblem(undefined);
    setRefused([]);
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

  function setPending({ fieldId: id, pending }: PendingChange) {
    setUploading((current) => {
      const others = current.filter((other) => other !== id);
      return pending ? [...others, id] : others;
    });
  }

  async function submit(): Promise<DecisionReceipt | null> {
    if (mode === 'resolve' && uploading.length > 0) {
      return null;
    }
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
      setChecked(true);
      return null;
    }
    setBusy(true);
    setProblem(undefined);
    const barred = await recheck();
    if (barred !== undefined) {
      setBusy(false);
      setProblem(barred);
      return null;
    }
    intentKey.current ??= crypto.randomUUID();
    const result = await tasks.decideTask({
      workspaceId,
      taskId: task.taskId,
      idempotencyKey: intentKey.current,
      ...drafted.body,
    });
    setBusy(false);
    if (!result.ok) {
      setProblem(taskErrorMessage(result.error));
      tracking.failed();
      setRefused(result.error.problem?.fields ?? []);
      checks.refuse({ error: result.error, fields, values });
      return null;
    }
    tracking.succeeded();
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
    checked,
    sending: uploading.length > 0,
    sendFile: taskFileSender({ tasks, workspaceId, taskId: task.taskId }),
    refused,
    checks,
    checking:
      busy &&
      mode === 'resolve' &&
      fields.some(
        (field) =>
          checkableValue({ field, values }) !== null ||
          (field.fields?.some((sub) => sub.check !== undefined) ?? false),
      ),
    setPending,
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
