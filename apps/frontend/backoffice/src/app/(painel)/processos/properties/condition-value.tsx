import { CFormInput, CFormSelect } from '@coreui/react';

import type { OfferedType } from '../model/data-catalog';

export interface ConditionValueControlProps {
  readonly label: string;
  /** Id do texto que explica o controle. */
  readonly describedBy?: string;
  readonly type: OfferedType;
  readonly options: readonly string[];
  readonly text: string;
  readonly onChange: (text: string) => void;
}

/** O controle do valor comparado, conforme o tipo do dado. */
export function ConditionValueControl({
  label,
  describedBy,
  type,
  options,
  text,
  onChange,
}: Readonly<ConditionValueControlProps>) {
  if (type === 'checkbox') {
    return (
      <CFormSelect
        size="sm"
        aria-label={label}
        aria-describedby={describedBy}
        value={text === 'false' ? 'false' : 'true'}
        onChange={(event) => onChange(event.target.value)}
      >
        <option value="true">marcado</option>
        <option value="false">desmarcado</option>
      </CFormSelect>
    );
  }
  if (type === 'choice' && options.length > 0) {
    return (
      <CFormSelect
        size="sm"
        aria-label={label}
        aria-describedby={describedBy}
        value={text}
        onChange={(event) => onChange(event.target.value)}
      >
        <option value="">Escolha o valor</option>
        {options.map((option) => (
          <option key={option} value={option}>
            {option}
          </option>
        ))}
      </CFormSelect>
    );
  }
  let inputType = 'text';
  if (type === 'number') {
    inputType = 'number';
  } else if (type === 'date') {
    inputType = 'date';
  }
  return (
    <CFormInput
      size="sm"
      type={inputType}
      aria-label={label}
      aria-describedby={describedBy}
      placeholder="Valor"
      value={text}
      onChange={(event) => onChange(event.target.value)}
    />
  );
}
