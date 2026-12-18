'use client';

import { CFormLabel, CFormTextarea } from '@coreui/react';
import { useId } from 'react';

import { CelVariablesHelp } from './automation-cel-help';
import {
  FieldMessage,
  type FormPartProps,
  fieldMessage,
} from './automation-field-parts';

/** A condição CEL opcional: vazia, a automação vale sempre. */
export function ConditionField({
  draft,
  messages,
  onChange,
}: Readonly<FormPartProps>) {
  const id = useId();
  const message = fieldMessage(messages, 'condition');
  return (
    <div className="mb-3">
      <CFormLabel htmlFor={id}>Condição (opcional)</CFormLabel>
      <CFormTextarea
        id={id}
        invalid={message !== undefined}
        onChange={(event) => onChange({ condition: event.target.value })}
        rows={2}
        value={draft.condition}
      />
      <div className="form-text">
        Expressão CEL sobre o evento, como <code>entrada.cartao.pai != ""</code>
        . Vazia, a automação vale sempre.
      </div>
      <CelVariablesHelp />
      <FieldMessage text={message} />
    </div>
  );
}
