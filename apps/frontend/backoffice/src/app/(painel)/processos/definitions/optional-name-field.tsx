import { CFormInput } from '@coreui/react';
import { useId } from 'react';

/** O tamanho que o campo de nome aceita na tela, o mesmo das outras definições. */
const NAME_LIMIT = 120;

export interface OptionalNameFieldProps {
  readonly label: string;
  readonly value: string | undefined;
  readonly readOnly: boolean;
  readonly onChange: (name: string | undefined) => void;
}

/** O nome que pode faltar: apagado, ele sai do documento em vez de ficar vazio. */
export function OptionalNameField({
  label,
  value = '',
  readOnly,
  onChange,
}: Readonly<OptionalNameFieldProps>) {
  const id = useId();
  return (
    <CFormInput
      id={id}
      label={label}
      size="sm"
      className="mb-2"
      maxLength={NAME_LIMIT}
      disabled={readOnly}
      value={value}
      onChange={(event) => onChange(event.target.value || undefined)}
    />
  );
}
