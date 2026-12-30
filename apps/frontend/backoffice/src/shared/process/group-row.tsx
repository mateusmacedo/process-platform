import { cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';
import { memo, useId } from 'react';

import type { CellInputValue, GroupRow, StepField } from './fields';
import type { FileSender } from './file-sender';
import { GroupCell } from './group-cell';
import type { FieldCheckState } from './use-field-checks';

export interface CellEdit {
  readonly rowKey: string;
  readonly field: StepField;
  readonly value: CellInputValue;
}

export interface CellTarget {
  readonly rowKey: string;
  readonly field: StepField;
}

export interface CellPending extends CellTarget {
  readonly pending: boolean;
}

/** O que a linha pede ao grupo; as funções são as mesmas do começo ao fim, para a linha não ser redesenhada. */
export interface RowActions {
  readonly edit: (edit: CellEdit) => void;
  readonly remove: (rowKey: string) => void;
  readonly register: (rowKey: string, element: HTMLElement | null) => void;
  readonly setPending: (pending: CellPending) => void;
  readonly leave: (target: CellTarget) => void;
  readonly retry: (target: CellTarget) => void;
  readonly send: FileSender;
}

export interface GroupRowFieldsProps {
  readonly label: string;
  readonly rowKey: string;
  readonly position: number;
  readonly values: GroupRow;
  /** Os subcampos que aparecem nesta linha. */
  readonly subfields: readonly StepField[];
  /** A recusa de cada subcampo. */
  readonly errors: Readonly<Record<string, string>>;
  /** A recusa da linha inteira. */
  readonly rowError?: string;
  /** O estado da conferência de cada subcampo conferido; ausente onde não se confere ao preencher. */
  readonly checkStates?: Readonly<Record<string, FieldCheckState | undefined>>;
  readonly focusedField?: string;
  readonly focusSignal: number;
  readonly checkNotice?: string;
  readonly actions: RowActions;
}

interface RowCellProps {
  readonly row: GroupRowFieldsProps;
  readonly field: StepField;
}

function RowCell({ row, field }: Readonly<RowCellProps>) {
  const { rowKey, actions, checkStates } = row;
  const target = { rowKey, field };
  const check =
    checkStates === undefined
      ? undefined
      : {
          state: checkStates[field.id],
          focusSignal: row.focusedField === field.id ? row.focusSignal : 0,
          onLeave: () => actions.leave(target),
          onRetry: () => actions.retry(target),
        };
  return (
    <div className="col-12 col-md-6" data-cell={field.id}>
      <GroupCell
        field={field}
        accessibleName={`${row.label}, linha ${row.position + 1}, ${field.label}`}
        value={row.values[field.id]}
        error={row.errors[field.id]}
        check={check}
        checkNotice={row.checkNotice}
        send={(attempt) => actions.send(attempt)}
        onChange={(value) => actions.edit({ ...target, value })}
        onPendingChange={(pending) =>
          actions.setPending({ ...target, pending })
        }
      />
    </div>
  );
}

function RowFields(props: Readonly<GroupRowFieldsProps>) {
  const { label, rowKey, position, subfields, rowError, actions } = props;
  const errorId = useId();
  return (
    <fieldset
      ref={(element) => actions.register(rowKey, element)}
      className="border rounded p-2"
      aria-describedby={rowError === undefined ? undefined : errorId}
    >
      <legend className="float-none w-auto px-1 fs-6 mb-0">
        {label}, linha {position + 1}
      </legend>
      {rowError === undefined ? null : (
        <div id={errorId} className="invalid-feedback d-block">
          {rowError}
        </div>
      )}
      <div className="row g-2">
        {subfields.map((field) => (
          <RowCell key={field.id} row={props} field={field} />
        ))}
      </div>
      <CButton
        color="danger"
        variant="ghost"
        size="sm"
        className="mt-2"
        data-remove-row=""
        onClick={() => actions.remove(rowKey)}
      >
        <CIcon icon={cilTrash} aria-hidden="true" className="me-1" />
        Remover linha {position + 1}
      </CButton>
    </fieldset>
  );
}

type Shallow = Readonly<Record<string, unknown>>;

function sameEntries(before?: Shallow, after?: Shallow): boolean {
  if (before === undefined || after === undefined) {
    return before === after;
  }
  const keys = Object.keys(before);
  return (
    keys.length === Object.keys(after).length &&
    keys.every((key) => Object.is(before[key], after[key]))
  );
}

function sameFields(before: readonly StepField[], after: readonly StepField[]) {
  return (
    before.length === after.length &&
    before.every((field, index) => field === after[index])
  );
}

function sameRow(before: GroupRowFieldsProps, after: GroupRowFieldsProps) {
  return (
    before.values === after.values &&
    before.position === after.position &&
    before.label === after.label &&
    before.rowError === after.rowError &&
    before.focusedField === after.focusedField &&
    before.focusSignal === after.focusSignal &&
    before.checkNotice === after.checkNotice &&
    before.actions === after.actions &&
    sameFields(before.subfields, after.subfields) &&
    sameEntries(before.errors, after.errors) &&
    sameEntries(before.checkStates, after.checkStates)
  );
}

// WHY: com 50 linhas e 20 colunas, digitar numa célula não pode redesenhar a tabela inteira.
export const GroupRowFields = memo(RowFields, sameRow);
