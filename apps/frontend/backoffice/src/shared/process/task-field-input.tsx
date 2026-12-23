import type { TaskField } from '@/shared/api/task-contract';

import type { FieldInputValue } from './fields';
import { FileFieldInput } from './file-field-input';
import { type FileSender, sampleFile } from './file-sender';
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
  /** Envio do campo de arquivo; sem ele, nada é enviado (simulação e prévia). */
  readonly sendFile?: FileSender;
  readonly onPendingChange?: (pending: boolean) => void;
  /** Só o campo simples: avisa a saída do controle e aponta o texto que explica a recusa. */
  readonly onBlur?: () => void;
  readonly errorId?: string;
}

/** O controle de um campo da tarefa, conforme o tipo dele: grupo em linhas, lista de valores, arquivo ou campo
 * simples. */
export function TaskFieldInput(props: Readonly<TaskFieldInputProps>) {
  const { field, value, onChange, checked } = props;
  const help = field.required ? REQUIRED_HELP : undefined;
  if (field.type === 'file') {
    return (
      <FileFieldInput
        field={field}
        value={value}
        onChange={onChange}
        send={props.sendFile ?? sampleFile}
        onPendingChange={props.onPendingChange}
      />
    );
  }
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
  return (
    <ScalarFieldInput
      field={field}
      value={value}
      onChange={onChange}
      onBlur={props.onBlur}
      errorId={props.errorId}
    />
  );
}
