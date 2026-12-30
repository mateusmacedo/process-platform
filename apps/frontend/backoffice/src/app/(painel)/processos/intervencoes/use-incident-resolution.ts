import { useRef, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import { usePanelApi } from '@/shared/api/panel-api-context';
import type { ProblemField } from '@/shared/api/problem';
import type { IncidentResolution } from '@/shared/api/run-api';
import { incidentErrorMessage } from '@/shared/api/run-errors';
import type {
  IncidentData,
  IncidentResolutionKind,
  ResolutionReceipt,
} from '@/shared/api/run-incident-contract';
import {
  ANYONE,
  type TaskAssignee,
  type TaskField,
} from '@/shared/api/task-contract';
import { useAbandonReport } from '@/shared/hooks/use-abandon-report';
import { chosenAssignee } from '@/shared/process/assignee-fields';
import {
  refusedValuesText,
  validateValues,
} from '@/shared/process/field-validation';
import { type FieldValues, fieldId } from '@/shared/process/fields';
import { type FormRules, useFormRules } from '@/shared/process/use-form-rules';
import type { FieldChange } from '@/shared/process/use-task-decision';

import {
  isJustified,
  MAX_JUSTIFICATION,
  MIN_JUSTIFICATION,
  NO_OVERRIDE,
  type Override,
} from './override-block';

export interface IncidentResolutionForm {
  /** A resolução escolhida; `null` quando o serviço não permite nenhuma. */
  readonly kind: IncidentResolutionKind | null;
  /** O caminho do `skip` e do `confirm`; vazio enquanto não foi escolhido. */
  readonly exit: string;
  readonly values: FieldValues;
  /** Os campos que aparecem com o que está preenchido. */
  readonly fields: readonly TaskField[];
  readonly rules: FormRules<TaskField>;
  readonly assignee: TaskAssignee;
  readonly note: string;
  /** Por que a resolução não seguiu, em PT-BR; `undefined` sem problema. */
  readonly problem?: string;
  readonly busy: boolean;
  /** A resolução já foi recusada pela conferência. */
  readonly checked: boolean;
  /** A resolução escolhida repete a atividade de um efeito incerto e só segue com a confirmação da pessoa. */
  readonly needsRepeatAck: boolean;
  readonly repeatAcknowledged: boolean;
  readonly setRepeatAcknowledged: (acknowledged: boolean) => void;
  /** Os campos que a conferência barrou na confirmação; vazio enquanto não barrou ou depois de um valor mudar. */
  readonly refused: readonly ProblemField[];
  readonly override: Override;
  readonly setOverride: (override: Override) => void;
  readonly setKind: (kind: IncidentResolutionKind) => void;
  readonly setExit: (exit: string) => void;
  readonly setValue: (change: FieldChange) => void;
  readonly setAssignee: (assignee: TaskAssignee) => void;
  readonly setNote: (note: string) => void;
  /** Envia a resolução; devolve o recibo ou `null` quando ela não seguiu. */
  readonly submit: () => Promise<ResolutionReceipt | null>;
}

export interface UseIncidentResolutionParams {
  readonly incident: IncidentData;
  readonly workspaceId: string;
}

type ResolutionBody = Omit<
  IncidentResolution,
  'workspaceId' | 'runId' | 'incidentId' | 'idempotencyKey'
>;

type Drafted =
  | { readonly ok: true; readonly body: ResolutionBody }
  | { readonly ok: false; readonly problem: string };

interface DraftParams {
  readonly incident: IncidentData;
  /** Os campos que aparecem: o oculto não é conferido nem enviado. */
  readonly fields: readonly TaskField[];
  readonly kind: IncidentResolutionKind;
  readonly exit: string;
  readonly values: FieldValues;
  readonly assignee: TaskAssignee;
  readonly note: string;
  /** A exceção confirmada; sem ela, a confirmação é conferida. */
  readonly override: Override;
}

/**
 * WHY: só o `skip` e o `confirm` levam a observação à etapa; o `retry` e o
 * `reassign` reabrem a etapa sem ela (`Incidents.eventOf` no `run-worker`).
 */
const KINDS_THAT_KEEP_THE_NOTE: ReadonlySet<IncidentResolutionKind> = new Set([
  'skip',
  'confirm',
]);

/** Se a resolução guarda a observação na etapa. */
export function keepsTheNote(kind: IncidentResolutionKind | null): boolean {
  return kind !== null && KINDS_THAT_KEEP_THE_NOTE.has(kind);
}

function noteOf(note: string): string | undefined {
  const trimmed = note.trim();
  return trimmed === '' ? undefined : trimmed;
}

const EXIT_PROBLEM = 'Escolha o caminho por onde o processo segue.';
const REPEAT_PROBLEM =
  'Marque que você entende que o efeito pode acontecer duas vezes.';

const JUSTIFICATION_PROBLEM = `Escreva a justificativa, de ${MIN_JUSTIFICATION} a ${MAX_JUSTIFICATION} caracteres.`;

/** Repetir a atividade de um efeito incerto pode fazer o efeito acontecer duas vezes. */
function repeatsUncertainEffect(
  incident: IncidentData,
  kind: IncidentResolutionKind | null,
): boolean {
  return kind === 'retry' && incident.cause === 'uncertain-effect';
}

/** A saída que a etapa que escolhe pede no `skip` e no `confirm`; a que conclui não leva saída. */
function exitProblem(params: DraftParams): string | null {
  const { incident, exit } = params;
  return incident.choices.length > 0 && exit === '' ? EXIT_PROBLEM : null;
}

/** A instância pulada da etapa que se repete termina sem resposta, e por isso não leva saída. */
function skipDraft(params: DraftParams): Drafted {
  if (params.incident.repetition !== undefined) {
    return { ok: true, body: { kind: 'skip', note: noteOf(params.note) } };
  }
  const problem = exitProblem(params);
  if (problem !== null) {
    return { ok: false, problem };
  }
  const { exit } = params;
  return {
    ok: true,
    body: {
      kind: 'skip',
      exit: exit === '' ? undefined : exit,
      note: noteOf(params.note),
    },
  };
}

function confirmDraft(params: DraftParams): Drafted {
  const check = validateValues({
    fields: params.fields.filter((field) => field.type !== 'file'),
    values: params.values,
    keyOf: fieldId,
  });
  if (!check.ok) {
    return { ok: false, problem: refusedValuesText(check) };
  }
  const problem = exitProblem(params);
  if (problem !== null) {
    return { ok: false, problem };
  }
  const { exit, override } = params;
  if (override.confirmed && !isJustified(override.justification)) {
    return { ok: false, problem: JUSTIFICATION_PROBLEM };
  }
  return {
    ok: true,
    body: {
      kind: 'confirm',
      exit: exit === '' ? undefined : exit,
      values: check.data,
      note: noteOf(params.note),
      ...(override.confirmed
        ? { override: { justification: override.justification.trim() } }
        : {}),
    },
  };
}

function reassignDraft(params: DraftParams): Drafted {
  const assignee = chosenAssignee(params.assignee);
  if (assignee === null) {
    return { ok: false, problem: 'Escolha o papel ou a pessoa.' };
  }
  return {
    ok: true,
    body: { kind: 'reassign', assignee },
  };
}

/** A resolução que o formulário descreve, ou o que falta nela, antes de ir ao serviço. */
function draftResolution(params: DraftParams): Drafted {
  const { kind } = params;
  if (kind === 'skip') {
    return skipDraft(params);
  }
  if (kind === 'confirm') {
    return confirmDraft(params);
  }
  if (kind === 'reassign') {
    return reassignDraft(params);
  }
  return { ok: true, body: { kind } };
}

/**
 * O formulário de resolver um incidente: a resolução (entre as que o serviço permite), o caminho, os campos, o novo
 * responsável e a observação, com a chave da intenção (a mesma em cada nova tentativa do mesmo pedido, e outra quando o
 * formulário muda).
 */
export function useIncidentResolution(
  params: UseIncidentResolutionParams,
): IncidentResolutionForm {
  const { incident, workspaceId } = params;
  const { runs: api } = usePanelApi();
  const intentKey = useRef<string | null>(null);
  const [kind, setKind] = useState<IncidentResolutionKind | null>(
    incident.allowedResolutions[0] ?? null,
  );
  const [exit, setExit] = useState('');
  const [values, setValues] = useState<FieldValues>(incident.initialValues);
  const [assignee, setAssignee] = useState<TaskAssignee>(ANYONE);
  const [note, setNote] = useState('');
  const [problem, setProblem] = useState<string | undefined>();
  const [busy, setBusy] = useState(false);
  const [checked, setChecked] = useState(false);
  const [repeatAcknowledged, setRepeatAcknowledged] = useState(false);
  const [refused, setRefused] = useState<readonly ProblemField[]>([]);
  const [override, setOverride] = useState<Override>(NO_OVERRIDE);
  useFormGuard({ value: [kind, exit, values, assignee, note] });
  const tracking = useAbandonReport({
    action: 'resolve_incident',
    value: [kind, exit, values, assignee, note],
  });
  const needsRepeatAck = repeatsUncertainEffect(incident, kind);
  const rules = useFormRules(incident.fields);
  const fields = rules.visible(values);

  function renewIntent() {
    intentKey.current = null;
    setProblem(undefined);
  }

  function changed<T>(set: (value: T) => void): (value: T) => void {
    return (value) => {
      renewIntent();
      set(value);
    };
  }

  function dropRefusal() {
    setRefused([]);
    setOverride(NO_OVERRIDE);
  }

  function chooseKind(chosen: IncidentResolutionKind) {
    setRepeatAcknowledged(false);
    setKind(chosen);
  }

  async function submit(): Promise<ResolutionReceipt | null> {
    if (kind === null) {
      setProblem('O serviço não permite resolver esta intervenção agora.');
      return null;
    }
    if (needsRepeatAck && !repeatAcknowledged) {
      setProblem(REPEAT_PROBLEM);
      return null;
    }
    const drafted = draftResolution({
      incident,
      fields,
      kind,
      exit,
      values,
      assignee,
      note,
      override,
    });
    if (!drafted.ok) {
      setProblem(drafted.problem);
      setChecked(true);
      return null;
    }
    intentKey.current ??= crypto.randomUUID();
    setBusy(true);
    setProblem(undefined);
    const result = await api.resolveIncident({
      workspaceId,
      runId: incident.runId,
      incidentId: incident.incidentId,
      idempotencyKey: intentKey.current,
      ...drafted.body,
    });
    setBusy(false);
    if (!result.ok) {
      setProblem(incidentErrorMessage(result.error));
      if (result.error.problem?.type === 'field_check_refused') {
        setRefused(result.error.problem.fields ?? []);
        setChecked(true);
      }
      tracking.failed();
      return null;
    }
    tracking.succeeded();
    return result.value;
  }

  return {
    kind,
    exit,
    values,
    fields,
    rules,
    assignee,
    note,
    problem,
    busy,
    checked,
    needsRepeatAck,
    repeatAcknowledged,
    setRepeatAcknowledged: changed(setRepeatAcknowledged),
    refused,
    override,
    setOverride: (next) => {
      renewIntent();
      setOverride(next);
    },
    setKind: changed((chosen) => {
      dropRefusal();
      chooseKind(chosen);
    }),
    setExit: changed(setExit),
    setValue: changed(({ fieldId, value }: FieldChange) => {
      dropRefusal();
      setValues((current) => ({ ...current, [fieldId]: value }));
    }),
    setAssignee: changed(setAssignee),
    setNote: changed(setNote),
    submit,
  };
}
