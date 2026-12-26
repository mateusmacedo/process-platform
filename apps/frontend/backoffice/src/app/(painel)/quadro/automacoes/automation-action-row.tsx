'use client';

import { CButton, CFormInput, CFormLabel, CFormSelect } from '@coreui/react';
import { useId } from 'react';

import type { AccessApi } from '@/shared/api/access-api';
import type { Person } from '@/shared/api/access-contract';
import type { BoardDetails } from '@/shared/api/board-contract';
import { PersonPicker } from '@/shared/ui/person-picker';
import type { BindingsReading } from '../bindings/use-board-bindings';

import {
  type ActionDraft,
  type ActionSubject,
  type ActionType,
  TARGET_KINDS_BY_ACTION,
} from './automation-draft';

export const ACTION_LABELS: Readonly<Record<ActionType, string>> = {
  move_card: 'Mover cartão',
  assign_card: 'Atribuir cartão',
  add_label: 'Etiquetar cartão',
  set_field: 'Alterar campo',
  start_process: 'Iniciar processo',
};

const SUBJECT_LABELS: Readonly<Record<ActionSubject, string>> = {
  EVENT_CARD: 'Cartão do evento',
  PARENT_OF_EVENT_CARD: 'Cartão pai do evento',
};

export interface ActionRowProps {
  readonly position: number;
  readonly count: number;
  readonly action: ActionDraft;
  readonly board: BoardDetails;
  /** A API de acesso do seletor de pessoas. */
  readonly access: AccessApi;
  /** Os nomes dos campos dos tipos de cartão do quadro, para `set_field`. */
  readonly fieldNames: readonly string[];
  /** A pessoa escolhida nesta ação, quando a pessoa a escolheu na tela. */
  readonly selectedPerson: Person | null;
  /** Os motivos que o `board` deu para esta ação, já no texto da tela. */
  readonly messages: readonly string[];
  /** Os vínculos do quadro, para escolher o processo de `start_process`. */
  readonly bindings: BindingsReading;
  /** Sem `executions:start`, a ação `start_process` não pode ser salva. */
  readonly canStartProcess: boolean;
  readonly onChange: (patch: Partial<ActionDraft>) => void;
  readonly onPickPerson: (person: Person) => void;
  readonly onMove: (direction: -1 | 1) => void;
  readonly onRemove: () => void;
}

interface FieldProps {
  readonly action: ActionDraft;
  readonly onChange: (patch: Partial<ActionDraft>) => void;
}

function SubjectField({ action, onChange }: Readonly<FieldProps>) {
  const id = useId();
  return (
    <div>
      <CFormLabel className="small mb-1" htmlFor={id}>
        Cartão
      </CFormLabel>
      <CFormSelect
        id={id}
        onChange={(event) =>
          onChange({ subject: event.target.value as ActionSubject })
        }
        size="sm"
        value={action.subject}
      >
        {(Object.keys(SUBJECT_LABELS) as ActionSubject[]).map((subject) => (
          <option key={subject} value={subject}>
            {SUBJECT_LABELS[subject]}
          </option>
        ))}
      </CFormSelect>
    </div>
  );
}

function TargetKindField({ action, onChange }: Readonly<FieldProps>) {
  const id = useId();
  const kinds = TARGET_KINDS_BY_ACTION[action.type];
  return (
    <div>
      <CFormLabel className="small mb-1" htmlFor={id}>
        Destino
      </CFormLabel>
      <CFormSelect
        id={id}
        onChange={(event) =>
          onChange({ targetKind: event.target.value, targetId: '' })
        }
        size="sm"
        value={action.targetKind}
      >
        {kinds.map((kind) => (
          <option key={kind.kind} value={kind.kind}>
            {kind.label}
          </option>
        ))}
      </CFormSelect>
    </div>
  );
}

interface TargetIdFieldProps extends FieldProps {
  readonly board: BoardDetails;
  readonly access: AccessApi;
  readonly selectedPerson: Person | null;
  readonly onPickPerson: (person: Person) => void;
}

/** O alvo fixo: a coluna ou a etiqueta do quadro, ou a pessoa pelo seletor de pessoas do painel. */
function TargetIdField({
  action,
  board,
  access,
  selectedPerson,
  onChange,
  onPickPerson,
}: Readonly<TargetIdFieldProps>) {
  const id = useId();
  if (action.targetKind !== 'fixed') {
    return null;
  }
  if (action.type === 'assign_card') {
    return (
      <div className="flex-grow-1">
        <CFormLabel className="small mb-1">Pessoa</CFormLabel>
        <PersonPicker
          api={access}
          onSelect={onPickPerson}
          selected={selectedPerson}
        />
      </div>
    );
  }
  const options =
    action.type === 'add_label'
      ? board.labels.map((label) => ({ id: label.id, name: label.name }))
      : board.columns.map((column) => ({ id: column.id, name: column.name }));
  const placeholder =
    action.type === 'add_label' ? 'Escolha uma etiqueta' : 'Escolha uma coluna';
  const label = action.type === 'add_label' ? 'Etiqueta' : 'Coluna';
  return (
    <div>
      <CFormLabel className="small mb-1" htmlFor={id}>
        {label}
      </CFormLabel>
      <CFormSelect
        id={id}
        onChange={(event) => onChange({ targetId: event.target.value })}
        size="sm"
        value={action.targetId}
      >
        <option value="">{placeholder}</option>
        {options.map((option) => (
          <option key={option.id} value={option.id}>
            {option.name}
          </option>
        ))}
      </CFormSelect>
    </div>
  );
}

interface SetFieldProps extends FieldProps {
  readonly fieldNames: readonly string[];
}

/**
 * O campo e o valor de `set_field`. O campo é escolhido entre os campos dos tipos de cartão do quadro; um campo
 * gravado que o quadro já não tem continua na lista, para a pessoa vê-lo e trocá-lo.
 */
function SetFieldFields({
  action,
  fieldNames,
  onChange,
}: Readonly<SetFieldProps>) {
  const fieldId = useId();
  const valueId = useId();
  if (action.type !== 'set_field') {
    return null;
  }
  const names =
    fieldNames.includes(action.field) || action.field === ''
      ? fieldNames
      : [...fieldNames, action.field];
  return (
    <>
      <div>
        <CFormLabel className="small mb-1" htmlFor={fieldId}>
          Campo
        </CFormLabel>
        <CFormSelect
          id={fieldId}
          onChange={(event) => onChange({ field: event.target.value })}
          size="sm"
          value={action.field}
        >
          <option value="">Escolha um campo</option>
          {names.map((name) => (
            <option key={name} value={name}>
              {name}
            </option>
          ))}
        </CFormSelect>
      </div>
      <div>
        <CFormLabel className="small mb-1" htmlFor={valueId}>
          Valor
        </CFormLabel>
        <CFormInput
          id={valueId}
          onChange={(event) => onChange({ value: event.target.value })}
          size="sm"
          value={action.value}
        />
      </div>
    </>
  );
}

interface StartProcessFieldsProps extends FieldProps {
  readonly bindings: BindingsReading;
  readonly canStartProcess: boolean;
}

/**
 * O vínculo cujo processo a ação inicia no cartão do evento; sem permissão, a explicação fica na tela.
 *
 * WHY: o `board` recusa a ação com um vínculo por evento, e ele só aparece quando a regra gravada já o cita.
 */
function StartProcessFields({
  action,
  bindings,
  canStartProcess,
  onChange,
}: Readonly<StartProcessFieldsProps>) {
  const id = useId();
  if (bindings.kind === 'loading') {
    return (
      <span className="small text-body-secondary">Carregando vínculos…</span>
    );
  }
  if (bindings.kind === 'failed') {
    return <span className="small text-danger">{bindings.message}</span>;
  }
  const startable = bindings.bindings.filter(
    ({ trigger, bindingKey }) =>
      trigger.kind !== 'event' || bindingKey === action.value,
  );
  return (
    <div>
      <CFormLabel className="small mb-1" htmlFor={id}>
        Vínculo do processo
      </CFormLabel>
      <CFormSelect
        disabled={!canStartProcess}
        id={id}
        onChange={(event) => onChange({ value: event.target.value })}
        size="sm"
        value={action.value}
      >
        <option value="">Escolha o vínculo</option>
        {startable.map((binding) => (
          <option key={binding.bindingKey} value={binding.bindingKey}>
            {binding.bindingKey} (processo {binding.processId} v
            {binding.processVersion})
          </option>
        ))}
      </CFormSelect>
      {!canStartProcess && (
        <div className="small text-body-secondary">
          Sem a permissão executions:start, a ação não pode ser salva.
        </div>
      )}
    </div>
  );
}

/**
 * Uma ação da lista, com o tipo na frente, o cartão, o alvo e os campos do tipo, e o que o `board` recusou nela.
 */
export function ActionRow(props: Readonly<ActionRowProps>) {
  const {
    position,
    count,
    action,
    board,
    access,
    fieldNames,
    selectedPerson,
    messages,
    onChange,
    onPickPerson,
    onMove,
    onRemove,
  } = props;
  const usesSubject = action.type !== 'start_process';
  const usesTarget = TARGET_KINDS_BY_ACTION[action.type].length > 0;
  return (
    <div className="border rounded p-2 mb-2">
      <div className="d-flex flex-wrap align-items-end gap-2">
        <strong className="me-2">
          {position + 1}. {ACTION_LABELS[action.type]}
        </strong>
        {usesSubject && <SubjectField action={action} onChange={onChange} />}
        {usesTarget && <TargetKindField action={action} onChange={onChange} />}
        {usesTarget && (
          <TargetIdField
            access={access}
            action={action}
            board={board}
            onChange={onChange}
            onPickPerson={onPickPerson}
            selectedPerson={selectedPerson}
          />
        )}
        <SetFieldFields
          action={action}
          fieldNames={fieldNames}
          onChange={onChange}
        />
        {action.type === 'start_process' && (
          <StartProcessFields
            action={action}
            bindings={props.bindings}
            canStartProcess={props.canStartProcess}
            onChange={onChange}
          />
        )}
        <div className="d-flex gap-1 ms-auto">
          <CButton
            aria-label="Mover ação para cima"
            color="secondary"
            disabled={position === 0}
            onClick={() => onMove(-1)}
            size="sm"
            type="button"
            variant="ghost"
          >
            Subir
          </CButton>
          <CButton
            aria-label="Mover ação para baixo"
            color="secondary"
            disabled={position === count - 1}
            onClick={() => onMove(1)}
            size="sm"
            type="button"
            variant="ghost"
          >
            Descer
          </CButton>
          <CButton
            color="danger"
            onClick={onRemove}
            size="sm"
            type="button"
            variant="ghost"
          >
            Remover
          </CButton>
        </div>
      </div>
      {messages.map((message) => (
        <div className="text-danger small mt-1" key={message}>
          {message}
        </div>
      ))}
    </div>
  );
}
