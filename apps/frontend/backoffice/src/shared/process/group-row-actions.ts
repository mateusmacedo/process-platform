import { useRef, useState } from 'react';

import type { TaskField } from '@/shared/api/task-contract';

import type { StepField } from './fields';
import { type FileSender, sampleFile } from './file-sender';
import type { RowActions } from './group-row';
import type { ScreenRow, useRows } from './group-row-state';
import {
  type CheckCell,
  checkKeyOf,
  type FieldCheckState,
  type FieldChecks,
} from './use-field-checks';

/** O que as ações das linhas usam das propriedades do grupo. */
export interface RowActionsProps {
  readonly field: StepField;
  readonly sendFile?: FileSender;
  readonly onPendingChange?: (pending: boolean, cell: string) => void;
  readonly checks?: FieldChecks;
}

interface ActionsParams {
  readonly props: RowActionsProps;
  readonly store: ReturnType<typeof useRows>;
  readonly elements: { current: Map<string, HTMLElement> };
}

// WHY: as ações leem o que há de mais novo por uma referência, e o objeto entregue às linhas nunca muda.
export function useRowActions(params: ActionsParams): RowActions {
  const latest = useRef(params);
  latest.current = params;
  const [actions] = useState<RowActions>(() => {
    const cellOf = (rowKey: string): CheckCell => ({
      groupId: latest.current.props.field.id,
      rowKey,
    });
    const verify = (rowKey: string, field: TaskField, again: boolean) => {
      const { props, store } = latest.current;
      const row = store.current.current.find((one) => one.key === rowKey);
      const value = row?.values[field.id];
      const values = value === undefined ? {} : { [field.id]: value };
      props.checks?.verify({ field, values, again, cell: cellOf(rowKey) });
    };
    return {
      edit: ({ rowKey, field, value }) =>
        latest.current.store.edit(rowKey, field.id, value),
      remove: (rowKey) => latest.current.store.remove(rowKey),
      register: (rowKey, element) => {
        const { current } = latest.current.elements;
        if (element) {
          current.set(rowKey, element);
        } else {
          current.delete(rowKey);
        }
      },
      setPending: ({ rowKey, field, pending }) => {
        const cell = checkKeyOf({ fieldId: field.id, cell: cellOf(rowKey) });
        latest.current.props.onPendingChange?.(pending, cell);
      },
      leave: ({ rowKey, field }) => verify(rowKey, field as TaskField, false),
      retry: ({ rowKey, field }) => verify(rowKey, field as TaskField, true),
      send: (attempt) => {
        const { field, sendFile = sampleFile } = latest.current.props;
        return sendFile({ ...attempt, groupId: field.id });
      },
    };
  });
  return actions;
}

interface CheckStatesParams {
  readonly checks: FieldChecks;
  readonly subfields: readonly StepField[];
  readonly row: ScreenRow;
  readonly groupId: string;
}

export function checkStatesOf({
  checks,
  subfields,
  row,
  groupId,
}: CheckStatesParams): Record<string, FieldCheckState | undefined> {
  const states: Record<string, FieldCheckState | undefined> = {};
  for (const field of subfields) {
    const value = row.values[field.id];
    const values = value === undefined ? {} : { [field.id]: value };
    const cell = { groupId, rowKey: row.key };
    states[field.id] = checks.stateOf(field as TaskField, values, cell);
  }
  return states;
}
