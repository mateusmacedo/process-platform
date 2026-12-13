import { CFormInput, CFormSelect, CFormTextarea } from '@coreui/react';
import { useId } from 'react';

import type { TaskField } from '@/shared/api/task-contract';
import { CheckField } from '@/shared/ui/check-field';

import type { FieldInputValue } from './fields';
import { ListFieldInput, listLines } from './list-field-input';

const REQUIRED_HELP = 'Obrigatório.';

export interface TaskFieldInputProps {
  readonly field: TaskField;
  /** O que a pessoa preencheu; `undefined` enquanto não mexeu no campo. */
  readonly value: FieldInputValue | undefined;
  readonly onChange: (value: FieldInputValue) => void;
}

interface CheckboxFieldProps extends TaskFieldInputProps {
  readonly id: string;
}

function CheckboxField({
  id,
  field,
  value,
  onChange,
}: Readonly<CheckboxFieldProps>) {
  const helpId = useId();
  return (
    <div>
      <CheckField
        id={id}
        label={field.label}
        required={field.required}
        describedBy={field.required ? helpId : undefined}
        checked={value === true}
        onChange={onChange}
      />
      {field.required ? (
        <div id={helpId} className="form-text">
          {REQUIRED_HELP}
        </div>
      ) : null}
    </div>
  );
}

/**
 * O controle de um campo da tarefa, conforme o tipo dele: caixa, lista de opções, lista de valores, texto longo,
 * número, data ou texto.
 *
 * NOTE: os tipos `text`, `number` e `date` do campo têm o mesmo nome do tipo do controle.
 */
export function TaskFieldInput(props: Readonly<TaskFieldInputProps>) {
  const { field, value, onChange } = props;
  const id = useId();
  const text = typeof value === 'string' ? value : '';
  const common = {
    id,
    label: field.label,
    text: field.required ? REQUIRED_HELP : undefined,
    'aria-required': field.required,
  };

  if (field.type === 'checkbox') {
    return <CheckboxField {...props} id={id} />;
  }
  if (field.type === 'list') {
    return (
      <ListFieldInput
        label={field.label}
        itemType={field.itemType ?? 'text'}
        initial={listLines(value)}
        help={field.required ? REQUIRED_HELP : undefined}
        onChange={onChange}
      />
    );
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
