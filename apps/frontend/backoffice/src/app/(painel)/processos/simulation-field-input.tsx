import { CFormInput, CFormSelect, CFormTextarea } from '@coreui/react';
import { NOT_CHECKED_HERE } from '@/shared/process/field-check';
import type { FieldInputValue, StepField } from '@/shared/process/fields';
import { FileFieldInput } from '@/shared/process/file-field-input';
import { sampleFile } from '@/shared/process/file-sender';
import { GroupFieldInput, groupRows } from '@/shared/process/group-field-input';
import { ListFieldInput, listLines } from '@/shared/process/list-field-input';
import { CheckField } from '@/shared/ui/check-field';

export interface FieldInputProps {
  readonly field: StepField;
  readonly id: string;
  readonly value: FieldInputValue | undefined;
  readonly onChange: (value: FieldInputValue) => void;
  /** Mostra o que falta ou está errado em cada linha de um grupo. */
  readonly checked?: boolean;
}

/** O campo da etapa no tipo dele, para a simulação preencher como a pessoa preencheria no card. */
export function FieldInput({
  field,
  id,
  value,
  onChange,
  checked,
}: Readonly<FieldInputProps>) {
  const label = field.required ? `${field.label} (obrigatório)` : field.label;
  const text = typeof value === 'string' ? value : '';
  switch (field.type) {
    case 'checkbox':
      return (
        <CheckField
          id={id}
          label={label}
          checked={value === true}
          onChange={(checked) => onChange(checked)}
        />
      );
    case 'long-text':
      return (
        <CFormTextarea
          id={id}
          label={label}
          rows={2}
          value={text}
          onChange={(event) => onChange(event.target.value)}
        />
      );
    case 'group':
      return (
        <GroupFieldInput
          field={{ ...field, label }}
          initial={groupRows(value)}
          checked={checked}
          onChange={onChange}
          checkNotice={NOT_CHECKED_HERE}
        />
      );
    case 'file':
      return (
        <FileFieldInput
          field={{ ...field, label }}
          value={value}
          onChange={onChange}
          send={sampleFile}
        />
      );
    case 'list':
      return (
        <ListFieldInput
          label={label}
          itemType={field.itemType ?? 'text'}
          initial={listLines(value)}
          onChange={onChange}
        />
      );
    case 'choice':
      return (
        <CFormSelect
          id={id}
          label={label}
          value={text}
          onChange={(event) => onChange(event.target.value)}
        >
          <option value="">Escolha</option>
          {(field.options ?? []).map((option) => (
            <option key={option} value={option}>
              {option}
            </option>
          ))}
        </CFormSelect>
      );
    default:
      return (
        <CFormInput
          id={id}
          label={label}
          type={field.type === 'text' ? 'text' : field.type}
          text={field.check ? NOT_CHECKED_HERE : undefined}
          value={text}
          onChange={(event) => onChange(event.target.value)}
        />
      );
  }
}
