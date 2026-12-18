'use client';

import { CFormInput, CFormLabel } from '@coreui/react';
import { useId } from 'react';

import type { AccessApi } from '@/shared/api/access-api';
import type { Person } from '@/shared/api/access-contract';
import type { AutomationTemplateData } from '@/shared/api/automation-contract';
import type { AutomationFieldMessages } from '@/shared/api/automation-errors';
import type { BoardDetails } from '@/shared/api/board-contract';
import { CheckField } from '@/shared/ui/check-field';
import type { BindingsReading } from '../bindings/use-board-bindings';
import { ActionsField } from './automation-actions-field';
import { ConditionField } from './automation-condition-field';
import type { ActionDraft, AutomationDraft } from './automation-draft';
import {
  FieldMessage,
  type FormPartProps,
  fieldMessage,
} from './automation-field-parts';
import { TemplateField } from './automation-template-field';
import { TriggerField } from './automation-trigger-field';

export interface AutomationEditorFieldsProps {
  readonly draft: AutomationDraft;
  readonly board: BoardDetails;
  readonly access: AccessApi;
  readonly fieldNames: readonly string[];
  /** A pessoa escolhida em cada ação de atribuição, pela chave da ação. */
  readonly pickedPeople: Readonly<Record<string, Person>>;
  readonly templates: readonly AutomationTemplateData[];
  readonly messages: AutomationFieldMessages;
  /** Os vínculos do quadro, para a ação `start_process`. */
  readonly bindings: BindingsReading;
  /** Quem salva a ação `start_process` precisa de `executions:start`. */
  readonly canStartProcess: boolean;
  readonly onChange: (patch: Partial<AutomationDraft>) => void;
  readonly onTemplate: (template: AutomationTemplateData) => void;
  readonly onActionsChange: (actions: readonly ActionDraft[]) => void;
  readonly onPickPerson: (actionKey: string, person: Person) => void;
}

function NameField({ draft, messages, onChange }: Readonly<FormPartProps>) {
  const id = useId();
  const message = fieldMessage(messages, 'name');
  return (
    <div className="mb-3">
      <CFormLabel htmlFor={id}>Nome</CFormLabel>
      <CFormInput
        id={id}
        invalid={message !== undefined}
        onChange={(event) => onChange({ name: event.target.value })}
        value={draft.name}
      />
      <FieldMessage text={message} />
    </div>
  );
}

function EnabledField({
  draft,
  onChange,
}: Readonly<Pick<FormPartProps, 'draft' | 'onChange'>>) {
  const id = useId();
  return (
    <div className="mb-3">
      <CheckField
        checked={draft.enabled}
        id={id}
        label="Ligada"
        onChange={(checked) => onChange({ enabled: checked })}
      />
    </div>
  );
}

/** Os campos do editor de uma automação: o nome, a ligada, o gatilho, a condição CEL e as ações em ordem. */
export function AutomationEditorFields(
  props: Readonly<AutomationEditorFieldsProps>,
) {
  const {
    draft,
    board,
    access,
    fieldNames,
    pickedPeople,
    templates,
    messages,
    onChange,
    onTemplate,
    onActionsChange,
    onPickPerson,
    bindings,
    canStartProcess,
  } = props;
  return (
    <>
      <TemplateField onTemplate={onTemplate} templates={templates} />
      <NameField draft={draft} messages={messages} onChange={onChange} />
      <EnabledField draft={draft} onChange={onChange} />
      <TriggerField
        board={board}
        draft={draft}
        messages={messages}
        onChange={onChange}
      />
      <ConditionField draft={draft} messages={messages} onChange={onChange} />
      <ActionsField
        access={access}
        actions={draft.actions}
        bindings={bindings}
        board={board}
        canStartProcess={canStartProcess}
        fieldNames={fieldNames}
        messages={messages}
        onActionsChange={onActionsChange}
        onPickPerson={onPickPerson}
        pickedPeople={pickedPeople}
      />
    </>
  );
}
