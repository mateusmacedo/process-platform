'use client';

import { CFormInput, CFormLabel, CFormSelect } from '@coreui/react';
import { useId } from 'react';

import type { BoardDetails } from '@/shared/api/board-contract';
import {
  type AutomationDraft,
  INTERVAL_UNITS,
  type IntervalUnit,
  TRIGGER_EVENTS,
} from './automation-draft';
import {
  FieldMessage,
  type FormPartProps,
  fieldMessage,
} from './automation-field-parts';

/** O valor do seletor de gatilho que escolhe a agenda, em vez de um evento. */
const SCHEDULE_OPTION = 'schedule';

export interface TriggerFieldProps extends FormPartProps {
  readonly board: BoardDetails;
}

function triggerChoicePatch(choice: string): Partial<AutomationDraft> {
  if (choice === SCHEDULE_OPTION) {
    return { triggerKind: 'schedule' };
  }
  return { triggerKind: 'event', eventType: choice };
}

/** O gatilho: um evento do quadro ou a agenda, que abre o intervalo e a coluna de origem. */
export function TriggerField({
  board,
  draft,
  messages,
  onChange,
}: Readonly<TriggerFieldProps>) {
  const id = useId();
  const message =
    fieldMessage(messages, 'trigger') ?? fieldMessage(messages, 'trigger.kind');
  const selected =
    draft.triggerKind === 'schedule' ? SCHEDULE_OPTION : draft.eventType;
  return (
    <div className="mb-3">
      <CFormLabel htmlFor={id}>Quando</CFormLabel>
      <CFormSelect
        id={id}
        invalid={message !== undefined}
        onChange={(event) => onChange(triggerChoicePatch(event.target.value))}
        value={selected}
      >
        {TRIGGER_EVENTS.map((event) => (
          <option key={event.type} value={event.type}>
            {event.label}
          </option>
        ))}
        <option value={SCHEDULE_OPTION}>A cada intervalo (agenda)</option>
      </CFormSelect>
      {draft.triggerKind === 'schedule' ? (
        <ScheduleFields board={board} draft={draft} onChange={onChange} />
      ) : null}
      <FieldMessage text={message} />
    </div>
  );
}

interface ScheduleFieldsProps {
  readonly board: BoardDetails;
  readonly draft: AutomationDraft;
  readonly onChange: (patch: Partial<AutomationDraft>) => void;
}

/** O intervalo (valor e unidade) e a coluna cujos cartões a agenda atinge a cada disparo. */
function ScheduleFields({
  board,
  draft,
  onChange,
}: Readonly<ScheduleFieldsProps>) {
  const valueId = useId();
  const unitId = useId();
  const columnId = useId();
  return (
    <div className="d-flex flex-wrap gap-3 mt-2">
      <div>
        <CFormLabel htmlFor={valueId}>Intervalo</CFormLabel>
        <CFormInput
          id={valueId}
          min={1}
          onChange={(event) => onChange({ intervalValue: event.target.value })}
          type="number"
          value={draft.intervalValue}
        />
      </div>
      <div>
        <CFormLabel htmlFor={unitId}>Unidade</CFormLabel>
        <CFormSelect
          id={unitId}
          onChange={(event) =>
            onChange({ intervalUnit: event.target.value as IntervalUnit })
          }
          value={draft.intervalUnit}
        >
          {INTERVAL_UNITS.map((unit) => (
            <option key={unit.unit} value={unit.unit}>
              {unit.label}
            </option>
          ))}
        </CFormSelect>
      </div>
      <div className="flex-grow-1">
        <CFormLabel htmlFor={columnId}>Coluna de origem</CFormLabel>
        <CFormSelect
          id={columnId}
          onChange={(event) => onChange({ sourceColumnId: event.target.value })}
          value={draft.sourceColumnId}
        >
          <option value="">Escolha uma coluna</option>
          {board.columns.map((column) => (
            <option key={column.id} value={column.id}>
              {column.name}
            </option>
          ))}
        </CFormSelect>
      </div>
    </div>
  );
}
