import type { TaskField } from '@/shared/api/task-contract';

import type { FieldInputValue } from './fields';
import { GroupFieldInput, groupRows } from './group-field-input';
import { ListFieldInput, listLines } from './list-field-input';
import { REQUIRED_HELP, ScalarFieldInput } from './scalar-field-input';

export interface TaskFieldInputProps {
  readonly field: TaskField;
  /** O que a pessoa preencheu; `undefined` enquanto não mexeu no campo. */
  readonly value: FieldInputValue | undefined;
  readonly onChange: (value: FieldInputValue) => void;
  /** A decisão já foi recusada: o grupo mostra o que falta em cada linha. */
  readonly checked?: boolean;
}

/** O controle de um campo da tarefa, conforme o tipo dele: grupo em linhas, lista de valores ou campo simples. */
export function TaskFieldInput(props: Readonly<TaskFieldInputProps>) {
  const { field, value, onChange, checked } = props;
  const help = field.required ? REQUIRED_HELP : undefined;
  if (field.type === 'group') {
    return (
      <GroupFieldInput
        field={field}
        initial={groupRows(value)}
        help={help}
        checked={checked}
        onChange={onChange}
      />
    );
  }
  if (field.type === 'list') {
    return (
      <ListFieldInput
        label={field.label}
        itemType={field.itemType ?? 'text'}
        initial={listLines(value)}
        help={help}
        onChange={onChange}
      />
    );
  }
  return <ScalarFieldInput field={field} value={value} onChange={onChange} />;
}
