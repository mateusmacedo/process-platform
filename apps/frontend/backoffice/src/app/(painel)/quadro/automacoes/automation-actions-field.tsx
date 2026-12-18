'use client';

import { CFormLabel, CFormSelect } from '@coreui/react';
import { useId } from 'react';

import type { AccessApi } from '@/shared/api/access-api';
import type { Person } from '@/shared/api/access-contract';
import type { AutomationFieldMessages } from '@/shared/api/automation-errors';
import type { BoardDetails } from '@/shared/api/board-contract';
import type { BindingsReading } from '../bindings/use-board-bindings';
import { moveAction } from './automation-action-order';
import { ACTION_LABELS, ActionRow } from './automation-action-row';
import {
  type ActionDraft,
  type ActionType,
  emptyAction,
} from './automation-draft';
import {
  actionMessages,
  FieldMessage,
  fieldMessage,
} from './automation-field-parts';

const ADDABLE_ACTIONS: readonly ActionType[] = [
  'move_card',
  'assign_card',
  'add_label',
  'set_field',
];

interface ActionsFieldProps {
  readonly actions: readonly ActionDraft[];
  readonly board: BoardDetails;
  readonly access: AccessApi;
  readonly fieldNames: readonly string[];
  readonly pickedPeople: Readonly<Record<string, Person>>;
  readonly messages: AutomationFieldMessages;
  readonly onActionsChange: (actions: readonly ActionDraft[]) => void;
  readonly onPickPerson: (actionKey: string, person: Person) => void;
  readonly bindings: BindingsReading;
  readonly canStartProcess: boolean;
}

/** As ações em ordem, cada uma com a sua linha, e o seletor que adiciona uma nova ao fim. */
export function ActionsField(props: Readonly<ActionsFieldProps>) {
  const {
    actions,
    board,
    access,
    fieldNames,
    pickedPeople,
    messages,
    onActionsChange,
    onPickPerson,
    bindings,
    canStartProcess,
  } = props;
  const actionsMessage = fieldMessage(messages, 'actions');
  const replaceAt = (index: number, patch: Partial<ActionDraft>) =>
    onActionsChange(
      actions.map((item, position) =>
        position === index ? { ...item, ...patch } : item,
      ),
    );
  const removeAt = (index: number) =>
    onActionsChange(actions.filter((_, position) => position !== index));
  const moveAt = (index: number, direction: -1 | 1) =>
    onActionsChange(moveAction(actions, index, direction));
  return (
    <div className="mb-3">
      <div className="fw-semibold mb-2">Ações, na ordem em que rodam</div>
      <FieldMessage text={actionsMessage} />
      {actions.map((action, index) => (
        <ActionRow
          access={access}
          action={action}
          board={board}
          bindings={bindings}
          canStartProcess={canStartProcess}
          count={actions.length}
          fieldNames={fieldNames}
          key={action.key}
          messages={actionMessages(messages, index)}
          onChange={(patch) => replaceAt(index, patch)}
          onMove={(direction) => moveAt(index, direction)}
          onPickPerson={(person) => onPickPerson(action.key, person)}
          onRemove={() => removeAt(index)}
          position={index}
          selectedPerson={pickedPeople[action.key] ?? null}
        />
      ))}
      <AddActionField
        canStartProcess={canStartProcess}
        onAdd={(type) => onActionsChange([...actions, emptyAction(type)])}
      />
    </div>
  );
}

function AddActionField({
  canStartProcess,
  onAdd,
}: Readonly<{
  canStartProcess: boolean;
  onAdd: (type: ActionType) => void;
}>) {
  const id = useId();
  return (
    <div className="d-flex align-items-center gap-2">
      <CFormLabel className="mb-0" htmlFor={id}>
        Adicionar ação
      </CFormLabel>
      <CFormSelect
        id={id}
        onChange={(event) => {
          if (event.target.value !== '') {
            onAdd(event.target.value as ActionType);
          }
        }}
        size="sm"
        style={{ width: 'auto' }}
        value=""
      >
        <option value="">Escolha o tipo</option>
        {ADDABLE_ACTIONS.map((type) => (
          <option key={type} value={type}>
            {ACTION_LABELS[type]}
          </option>
        ))}
        <option disabled={!canStartProcess} value="start_process">
          {canStartProcess
            ? ACTION_LABELS.start_process
            : `${ACTION_LABELS.start_process} (exige executions:start)`}
        </option>
      </CFormSelect>
    </div>
  );
}
