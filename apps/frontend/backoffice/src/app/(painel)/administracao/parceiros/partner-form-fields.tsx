'use client';

import { CFormLabel, CFormSelect } from '@coreui/react';
import { useId } from 'react';

import {
  PARTNER_NAME_MAX_LENGTH,
  PARTNER_TYPES,
  type PartnerType,
} from '@/shared/api/partner-contract';
import { knownOption } from '@/shared/process/stored-values';
import { TextAreaField, TextField } from '@/shared/ui/text-fields';

import type { PartnerDraft, PartnerProblems } from './partner-draft';
import { PARTNER_TYPE_LABELS } from './partner-type-labels';

interface PartnerTypeFieldProps {
  readonly value: PartnerType;
  readonly locked: boolean;
  readonly onChange: (type: PartnerType) => void;
}

function PartnerTypeField({
  value,
  locked,
  onChange,
}: Readonly<PartnerTypeFieldProps>) {
  const id = useId();
  const helpId = `${id}-help`;
  const choose = (chosen: string) => {
    const type = knownOption({ value: chosen, options: PARTNER_TYPES });
    if (type !== undefined) {
      onChange(type);
    }
  };
  return (
    <div className="mb-3">
      <CFormLabel htmlFor={id}>Tipo</CFormLabel>
      <CFormSelect
        aria-describedby={helpId}
        disabled={locked}
        id={id}
        onChange={(event) => choose(event.target.value)}
        value={value}
      >
        {PARTNER_TYPES.map((type) => (
          <option key={type} value={type}>
            {PARTNER_TYPE_LABELS[type]}
          </option>
        ))}
      </CFormSelect>
      <div className="form-text" id={helpId}>
        {locked
          ? 'O tipo não muda depois que o parceiro é criado.'
          : 'Empresa é uma organização específica; papel é a função que qualquer empresa pode cumprir, como fornecedor.'}
      </div>
    </div>
  );
}

export interface PartnerFormFieldsProps {
  readonly draft: PartnerDraft;
  readonly problems: PartnerProblems;
  /** Edição: o tipo já está definido e não muda. */
  readonly editing: boolean;
  readonly onChange: (change: Partial<PartnerDraft>) => void;
}

export function PartnerFormFields({
  draft,
  problems,
  editing,
  onChange,
}: Readonly<PartnerFormFieldsProps>) {
  return (
    <>
      <PartnerTypeField
        locked={editing}
        onChange={(type) => onChange({ type })}
        value={draft.type}
      />
      <TextField
        label="Nome"
        maxLength={PARTNER_NAME_MAX_LENGTH}
        onChange={(name) => onChange({ name })}
        problem={problems.name}
        value={draft.name}
      />
      <TextAreaField
        help="Opcional. Quem é o parceiro e o que os processos trocam com ele."
        label="Descrição"
        onChange={(description) => onChange({ description })}
        problem={problems.description}
        value={draft.description}
      />
    </>
  );
}
