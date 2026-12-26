import { CFormSelect } from '@coreui/react';
import { useId } from 'react';

import {
  AUTOMATED_MOVES_AT_CAPACITY,
  type AutomatedMoveAtCapacity,
  MANUAL_COLUMN_CHANGES,
  type ManualColumnChanges,
} from '@/shared/api/binding-contract';
import type { BindingTriggerKind } from '@/shared/api/binding-trigger-contract';
import { knownOption } from '@/shared/process/stored-values';

import { DEFAULT_CARD_TYPE_NAME } from '../model/card-types';
import {
  ANY_CARD_TYPE,
  type BindingDraft,
  DEFAULT_CARD_TYPE,
} from './binding-draft';
import type { BindingRefusals } from './binding-refusals';
import {
  AT_CAPACITY_TEXT,
  type BoardNames,
  MANUAL_CHANGES_TEXT,
} from './binding-text';
import {
  activeVersions,
  bindableProcesses,
  type PublishedProcess,
} from './published-processes';

interface ChoiceOption {
  readonly value: string;
  readonly label: string;
}

interface ProcessOptionsParams {
  readonly draft: BindingDraft;
  readonly processes: readonly PublishedProcess[];
}

/** Os processos que podem ser vinculados e, se o vínculo em uso aponta para outro, ele também. */
function processOptions(params: ProcessOptionsParams): ChoiceOption[] {
  const { draft, processes } = params;
  const options: ChoiceOption[] = [];
  for (const process of bindableProcesses(processes)) {
    options.push({ value: process.id, label: process.name });
  }
  const listed = options.some((option) => option.value === draft.processId);
  if (!listed && draft.processId !== '') {
    const known = processes.find((process) => process.id === draft.processId);
    const label = known
      ? `${known.name} (sem versão ativa)`
      : 'Processo fora do catálogo';
    options.push({ value: draft.processId, label });
  }
  return options;
}

/** As versões ativas do processo escolhido e, se o vínculo em uso aponta para outra, ela também. */
function versionOptions(params: ProcessOptionsParams): ChoiceOption[] {
  const { draft, processes } = params;
  const process = processes.find((item) => item.id === draft.processId);
  const active = process ? activeVersions(process) : [];
  const options: ChoiceOption[] = [];
  for (const version of active) {
    options.push({
      value: String(version.number),
      label: `Versão ${version.number}`,
    });
  }
  const listed = active.some(
    (version) => version.number === draft.processVersion,
  );
  if (!listed && draft.processVersion > 0) {
    options.push({
      value: String(draft.processVersion),
      label: `Versão ${draft.processVersion} (desativada)`,
    });
  }
  return options;
}

export interface BindingChoiceFieldsProps {
  readonly draft: BindingDraft;
  readonly names: BoardNames;
  /** Colunas que podem iniciar o processo: todas, menos a de conclusão. */
  readonly startLaneIds: readonly string[];
  readonly processes: readonly PublishedProcess[];
  readonly refusals: BindingRefusals;
  readonly onChange: (draft: BindingDraft) => void;
  readonly onProcess: (processId: string) => void;
}

interface CardTypeFieldProps
  extends Pick<
    BindingChoiceFieldsProps,
    'draft' | 'names' | 'refusals' | 'onChange'
  > {
  readonly id: string;
}

function CardTypeField({
  id,
  draft,
  names,
  refusals,
  onChange,
}: Readonly<CardTypeFieldProps>) {
  return (
    <CFormSelect
      id={id}
      size="sm"
      label="Tipo de cartão"
      value={draft.cardType}
      invalid={refusals.cardType !== undefined}
      feedbackInvalid={refusals.cardType}
      onChange={(event) => onChange({ ...draft, cardType: event.target.value })}
    >
      <option value={ANY_CARD_TYPE}>Qualquer tipo</option>
      <option value={DEFAULT_CARD_TYPE}>{DEFAULT_CARD_TYPE_NAME}</option>
      {names.cardTypes.map((type) => (
        <option key={type.id} value={type.id}>
          {type.name}
        </option>
      ))}
    </CFormSelect>
  );
}

const TRIGGER_COLUMN_LABEL: Readonly<Record<BindingTriggerKind, string>> = {
  column: 'Coluna de início',
  event: 'Coluna em que o cartão nasce',
};

export interface BindingTriggerFieldsProps extends BindingChoiceFieldsProps {
  readonly trigger: BindingTriggerKind;
}

/** A coluna e, quando uma pessoa põe o cartão nela, o tipo que vale; o que nasce de um evento é do tipo padrão. */
export function BindingTriggerFields({
  trigger,
  draft,
  names,
  startLaneIds,
  refusals,
  onChange,
}: Readonly<BindingTriggerFieldsProps>) {
  const id = useId();
  const startLanes = names.lanes.filter((lane) =>
    startLaneIds.includes(lane.id),
  );
  return (
    <>
      {trigger === 'column' ? (
        <CardTypeField
          id={`${id}-type`}
          draft={draft}
          names={names}
          refusals={refusals}
          onChange={onChange}
        />
      ) : null}
      <CFormSelect
        id={`${id}-trigger`}
        size="sm"
        label={TRIGGER_COLUMN_LABEL[trigger]}
        value={draft.triggerColumnId}
        invalid={refusals.trigger !== undefined}
        feedbackInvalid={refusals.trigger}
        onChange={(event) =>
          onChange({ ...draft, triggerColumnId: event.target.value })
        }
      >
        {startLanes.map((lane) => (
          <option key={lane.id} value={lane.id}>
            {lane.title}
          </option>
        ))}
      </CFormSelect>
    </>
  );
}

function manualChangesOf(value: string): ManualColumnChanges {
  return knownOption({ value, options: MANUAL_COLUMN_CHANGES }) ?? 'allowed';
}

function atCapacityOf(value: string): AutomatedMoveAtCapacity {
  return knownOption({ value, options: AUTOMATED_MOVES_AT_CAPACITY }) ?? 'wait';
}

/** O processo, a versão publicada e se a pessoa pode mudar o cartão de coluna enquanto o processo corre. */
export function BindingProcessFields({
  draft,
  processes,
  refusals,
  onChange,
  onProcess,
}: Readonly<BindingChoiceFieldsProps>) {
  const id = useId();
  return (
    <>
      <CFormSelect
        id={`${id}-process`}
        size="sm"
        label="Processo"
        value={draft.processId}
        onChange={(event) => onProcess(event.target.value)}
      >
        {processOptions({ draft, processes }).map((option) => (
          <option key={option.value} value={option.value}>
            {option.label}
          </option>
        ))}
      </CFormSelect>
      <CFormSelect
        id={`${id}-version`}
        size="sm"
        label="Versão publicada"
        value={String(draft.processVersion)}
        invalid={refusals.processVersion !== undefined}
        feedbackInvalid={refusals.processVersion}
        onChange={(event) =>
          onChange({ ...draft, processVersion: Number(event.target.value) })
        }
      >
        {versionOptions({ draft, processes }).map((option) => (
          <option key={option.value} value={option.value}>
            {option.label}
          </option>
        ))}
      </CFormSelect>
      <CFormSelect
        id={`${id}-manual`}
        size="sm"
        label="Mudar o cartão de coluna à mão durante o processo"
        value={draft.manualChanges}
        onChange={(event) =>
          onChange({
            ...draft,
            manualChanges: manualChangesOf(event.target.value),
          })
        }
      >
        {MANUAL_COLUMN_CHANGES.map((value) => (
          <option key={value} value={value}>
            {MANUAL_CHANGES_TEXT[value]}
          </option>
        ))}
      </CFormSelect>
    </>
  );
}

/**
 * O que o marco faz quando a coluna de destino está cheia pelo limite rígido: esperar uma vaga, com o processo parado
 * no marco até ela abrir, ou passar do limite.
 */
export function BindingCapacityFields({
  draft,
  refusals,
  onChange,
}: Readonly<BindingChoiceFieldsProps>) {
  const id = useId();
  return (
    <CFormSelect
      id={`${id}-capacity`}
      size="sm"
      label="Quando a coluna do marco estiver cheia"
      value={draft.atCapacity}
      invalid={refusals.atCapacity !== undefined}
      feedbackInvalid={refusals.atCapacity}
      onChange={(event) =>
        onChange({ ...draft, atCapacity: atCapacityOf(event.target.value) })
      }
    >
      {AUTOMATED_MOVES_AT_CAPACITY.map((value) => (
        <option key={value} value={value}>
          {AT_CAPACITY_TEXT[value]}
        </option>
      ))}
    </CFormSelect>
  );
}
