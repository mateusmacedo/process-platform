import { useId } from 'react';

import type { TaskField } from '@/shared/api/task-contract';

import { CheckedFieldInput } from './checked-field-input';
import type { CellInputValue, FieldInputValue, StepField } from './fields';
import { FileFieldInput } from './file-field-input';
import type { FileSender } from './file-sender';
import { ListFieldInput, listLines } from './list-field-input';
import { REQUIRED_HELP, ScalarFieldInput } from './scalar-field-input';
import type { FieldCheckState } from './use-field-checks';

export interface GroupCellProps {
  readonly field: StepField;
  readonly value: CellInputValue | undefined;
  /** Por que o valor foi recusado. */
  readonly error?: string;
  /** Envio do arquivo da célula. */
  readonly send: FileSender;
  /** A conferência ao preencher; ausente onde o valor não é conferido. */
  readonly check?: CellCheck;
  /** O texto que avisa, no campo conferido, o que acontece onde ele não é conferido ao preencher. */
  readonly checkNotice?: string;
  readonly onChange: (value: CellInputValue) => void;
  readonly onPendingChange: (pending: boolean) => void;
  /** "Grupo, linha N, campo": o que o leitor de tela diz do controle. */
  readonly accessibleName: string;
}

export interface CellCheck {
  readonly state: FieldCheckState | undefined;
  /** Muda quando o foco deve ir para o campo; 0 sem pedido. */
  readonly focusSignal: number;
  readonly onLeave: () => void;
  readonly onRetry: () => void;
}

// NOTE: a célula nunca recebe as linhas de outro grupo, porque o grupo tem um nível só.
function asCell(value: FieldInputValue): CellInputValue {
  return value as CellInputValue;
}

function TextCell(props: Readonly<GroupCellProps>) {
  const { field, value, error, check, checkNotice } = props;
  const change = (next: FieldInputValue) => props.onChange(asCell(next));
  if (field.check !== undefined && check !== undefined) {
    return (
      <CheckedFieldInput
        field={field as TaskField}
        value={value}
        state={check.state}
        focusSignal={check.focusSignal}
        error={error}
        accessibleName={props.accessibleName}
        onChange={change}
        onLeave={check.onLeave}
        onRetry={check.onRetry}
      />
    );
  }
  return (
    <>
      <ScalarFieldInput
        field={field}
        value={value}
        error={error}
        accessibleName={props.accessibleName}
        onChange={change}
      />
      {field.check !== undefined && checkNotice !== undefined ? (
        <p className="small text-body-secondary mb-0">{checkNotice}</p>
      ) : null}
    </>
  );
}

/** A lista e o arquivo de uma linha: o controle deles não tem lugar para a recusa, que vem abaixo. */
function CompositeCell(props: Readonly<GroupCellProps>) {
  const { field, value, error } = props;
  const errorId = useId();
  const change = (next: FieldInputValue) => props.onChange(asCell(next));
  return (
    <fieldset aria-describedby={error === undefined ? undefined : errorId}>
      {field.type === 'file' ? (
        <FileFieldInput
          field={field}
          value={value}
          accessibleName={props.accessibleName}
          send={props.send}
          onChange={change}
          onPendingChange={props.onPendingChange}
        />
      ) : (
        <ListFieldInput
          label={field.label}
          accessibleName={props.accessibleName}
          itemType={field.itemType ?? 'text'}
          initial={listLines(value)}
          help={field.required ? REQUIRED_HELP : undefined}
          onChange={change}
        />
      )}
      {error === undefined ? null : (
        <div id={errorId} className="invalid-feedback d-block">
          {error}
        </div>
      )}
    </fieldset>
  );
}

/** O controle de uma célula, o mesmo que o campo do topo teria. */
export function GroupCell(props: Readonly<GroupCellProps>) {
  const { type } = props.field;
  return type === 'file' || type === 'list' ? (
    <CompositeCell {...props} />
  ) : (
    <TextCell {...props} />
  );
}
