import { useEffect, useId, useRef, useState } from 'react';

import { useAnnouncement } from '@/shared/hooks/use-announcement';

import type { GroupRow } from './fields';

export interface ScreenRow {
  /** Identidade da linha na tela, que não muda quando outra linha sai. */
  readonly key: string;
  readonly values: GroupRow;
}

/** Onde o foco vai depois de acrescentar ou tirar uma linha: a linha nova, o botão de remover da anterior ou o de acrescentar. */
type FocusTarget =
  | { readonly row: string }
  | { readonly removeOf: string }
  | 'add'
  | null;

interface UseRowsParams {
  readonly initial?: readonly GroupRow[];
  readonly onChange: (rows: readonly GroupRow[]) => void;
}

// WHY: o envio de um arquivo responde depois e altera as linhas de agora, e não as de quando começou.
function useLatest<T>(value: T) {
  const latest = useRef(value);
  latest.current = value;
  return latest;
}

export function useRows({ initial, onChange }: UseRowsParams) {
  const baseId = useId();
  const created = useRef(0);
  const newRow = (values: GroupRow): ScreenRow => {
    created.current += 1;
    return { key: `${baseId}-${created.current}`, values };
  };
  const [rows, setRows] = useState<readonly ScreenRow[]>(() => {
    const start = initial && initial.length > 0 ? initial : [{}];
    return start.map(newRow);
  });
  const current = useLatest(rows);
  const { announcement, announce } = useAnnouncement();
  const focus = useRef<FocusTarget>(null);

  function change(next: readonly ScreenRow[]) {
    current.current = next;
    setRows(next);
    onChange(next.map((row) => row.values));
  }

  function add() {
    const row = newRow({});
    focus.current = { row: row.key };
    announce(`Linha ${current.current.length + 1} adicionada.`);
    change([...current.current, row]);
  }

  function remove(rowKey: string) {
    const position = current.current.findIndex((row) => row.key === rowKey);
    const next = current.current.filter((row) => row.key !== rowKey);
    const previous = next[position - 1];
    focus.current = previous ? { removeOf: previous.key } : 'add';
    announce(`Linha ${position + 1} removida.`);
    change(next);
  }

  function edit(rowKey: string, fieldId: string, value: GroupRow[string]) {
    change(
      current.current.map((row) =>
        row.key === rowKey
          ? { key: row.key, values: { ...row.values, [fieldId]: value } }
          : row,
      ),
    );
  }

  return { rows, current, announcement, focus, add, remove, edit };
}

export const CONTROLS = 'input, select, textarea';

/** Leva o foco ao primeiro controle da linha nova, ao botão de remover da anterior ou ao de acrescentar. */
export function useRowFocus(focus: { current: FocusTarget }) {
  const elements = useRef(new Map<string, HTMLElement>());
  const addButton = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    const target = focus.current;
    if (target === null) {
      return;
    }
    focus.current = null;
    if (target === 'add') {
      addButton.current?.focus();
      return;
    }
    const [rowKey, selector] =
      'row' in target
        ? [target.row, CONTROLS]
        : [target.removeOf, '[data-remove-row]'];
    elements.current.get(rowKey)?.querySelector<HTMLElement>(selector)?.focus();
  });

  return { addButton, elements };
}
