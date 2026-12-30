import { CFormInput, CFormSelect, CFormTextarea } from '@coreui/react';
import { useId } from 'react';

import { CheckField } from '@/shared/ui/check-field';

import type { FieldInputValue, StepField } from './fields';

export const REQUIRED_HELP = 'Obrigatório.';

export interface ScalarFieldInputProps {
  readonly field: Pick<StepField, 'label' | 'type' | 'options' | 'required'>;
  /** O que a pessoa preencheu; `undefined` enquanto não mexeu no campo. */
  readonly value: FieldInputValue | undefined;
  readonly onChange: (value: FieldInputValue) => void;
  /** Por que o valor foi recusado, mostrado abaixo do controle. */
  readonly error?: string;
  /** Id de um texto de fora que explica a recusa do valor, quando ela não é mostrada aqui. */
  readonly errorId?: string;
  readonly onBlur?: () => void;
  /** O nome lido pelo leitor de tela, quando o rótulo visível não basta, como na célula de um grupo. */
  readonly accessibleName?: string;
}

interface ControlProps extends ScalarFieldInputProps {
  readonly id: string;
}

function CheckboxControl({
  id,
  errorId,
  field,
  value,
  onChange,
  accessibleName,
}: Readonly<ControlProps>) {
  const helpId = useId();
  const described = errorId ?? (field.required ? helpId : undefined);
  return (
    <>
      <CheckField
        id={id}
        label={field.label}
        accessibleName={accessibleName}
        required={field.required}
        invalid={errorId === undefined ? undefined : true}
        describedBy={described}
        checked={value === true}
        onChange={onChange}
      />
      {field.required ? (
        <div id={helpId} className="form-text">
          {REQUIRED_HELP}
        </div>
      ) : null}
    </>
  );
}

// WHY: o CoreUI dá ao texto de ajuda o id do `aria-describedby`; com erro, ele é o da mensagem, e a ajuda sai.
function Control(props: Readonly<ControlProps>) {
  const { id, errorId, field, value, onChange } = props;
  const text = typeof value === 'string' ? value : '';
  const common = {
    id,
    label: field.label,
    text: field.required && errorId === undefined ? REQUIRED_HELP : undefined,
    invalid: errorId !== undefined,
    'aria-required': field.required,
    'aria-invalid': errorId === undefined ? undefined : true,
    'aria-describedby': errorId,
    onBlur: props.onBlur,
    'aria-label': props.accessibleName,
  };
  if (field.type === 'checkbox') {
    return <CheckboxControl {...props} />;
  }
  if (field.type === 'choice') {
    return (
      <CFormSelect
        {...common}
        value={text}
        onChange={(event) => onChange(event.target.value)}
      >
        <option value="">Selecione</option>
        {(field.options ?? []).map((option) => (
          <option key={option} value={option}>
            {option}
          </option>
        ))}
      </CFormSelect>
    );
  }
  if (field.type === 'long-text') {
    return (
      <CFormTextarea
        {...common}
        rows={2}
        value={text}
        onChange={(event) => onChange(event.target.value)}
      />
    );
  }
  return (
    <CFormInput
      {...common}
      type={field.type}
      value={text}
      onChange={(event) => onChange(event.target.value)}
    />
  );
}

/**
 * O controle de um campo simples, conforme o tipo dele: caixa, lista de opções, texto longo, número, data ou texto.
 *
 * NOTE: os tipos `text`, `number` e `date` do campo têm o mesmo nome do tipo do controle.
 */
export function ScalarFieldInput(props: Readonly<ScalarFieldInputProps>) {
  const id = useId();
  const ownErrorId = props.error === undefined ? undefined : `${id}-error`;
  return (
    <div>
      <Control {...props} id={id} errorId={ownErrorId ?? props.errorId} />
      {ownErrorId === undefined ? null : (
        <div id={ownErrorId} className="invalid-feedback d-block">
          {props.error}
        </div>
      )}
    </div>
  );
}
