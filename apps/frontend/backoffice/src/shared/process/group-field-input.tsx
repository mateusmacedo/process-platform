import { cilPlus, cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';
import { type Ref, useEffect, useId, useRef, useState } from 'react';

import { useAnnouncement } from '@/shared/hooks/use-announcement';

import type { RowProblem } from './field-reading';
import {
  type FieldInputValue,
  type GroupRow,
  isRowList,
  MAX_GROUP_ROWS,
  MAX_ROW_TEXT,
  type StepField,
} from './fields';
import { readGroup } from './group-rows';
import { ScalarFieldInput } from './scalar-field-input';

const PROBLEM_TEXT: Readonly<Record<RowProblem['kind'], string>> = {
  missing: 'Preencha este campo.',
  invalid: 'Confira o valor.',
  'too-long': `Use até ${MAX_ROW_TEXT} caracteres.`,
};

const NO_ROWS_TEXT = 'Adicione ao menos uma linha preenchida.';

/** As linhas do grupo no valor preenchido; o que não são linhas não tem. */
export function groupRows(
  value: FieldInputValue | undefined,
): readonly GroupRow[] | undefined {
  return isRowList(value) ? value : undefined;
}

interface ScreenRow {
  /** Identidade da linha na tela, que não muda quando outra linha sai. */
  readonly key: string;
  readonly values: GroupRow;
}

/** Onde o foco vai depois de acrescentar ou tirar uma linha: a linha da chave ou o botão de acrescentar. */
type FocusTarget = { readonly row: string } | 'add' | null;

interface UseRowsParams {
  readonly initial?: readonly GroupRow[];
  readonly onChange: (rows: readonly GroupRow[]) => void;
}

function useRows({ initial, onChange }: UseRowsParams) {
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
  const { announcement, announce } = useAnnouncement();
  const focus = useRef<FocusTarget>(null);

  function change(next: readonly ScreenRow[]) {
    setRows(next);
    onChange(next.map((row) => row.values));
  }

  function add() {
    const row = newRow({});
    focus.current = { row: row.key };
    announce(`Linha ${rows.length + 1} adicionada.`);
    change([...rows, row]);
  }

  function remove(position: number) {
    const next = rows.filter((_, index) => index !== position);
    const follower = next[position];
    focus.current = follower ? { row: follower.key } : 'add';
    announce(`Linha ${position + 1} removida.`);
    change(next);
  }

  function edit(edited: ScreenRow) {
    change(rows.map((row) => (row.key === edited.key ? edited : row)));
  }

  return { rows, announcement, focus, add, remove, edit };
}

interface RowFieldsetProps {
  readonly field: StepField;
  readonly row: ScreenRow;
  readonly position: number;
  readonly problems: readonly RowProblem[];
  readonly register: (element: HTMLFieldSetElement | null) => void;
  readonly onEdit: (values: GroupRow) => void;
  readonly onRemove: () => void;
}

function RowFieldset({
  field,
  row,
  position,
  problems,
  register,
  onEdit,
  onRemove,
}: Readonly<RowFieldsetProps>) {
  return (
    <fieldset ref={register} className="border rounded p-2">
      <legend className="float-none w-auto px-1 fs-6 mb-0">
        {field.label}, linha {position + 1}
      </legend>
      <div className="row g-2">
        {(field.fields ?? []).map((sub) => {
          const problem = problems.find(
            (one) => one.row === position && one.fieldId === sub.id,
          );
          return (
            <div key={sub.id} className="col-12 col-md-6">
              <ScalarFieldInput
                field={sub}
                value={row.values[sub.id]}
                error={problem && PROBLEM_TEXT[problem.kind]}
                onChange={(value) =>
                  onEdit({
                    ...row.values,
                    [sub.id]: value as GroupRow[string],
                  })
                }
              />
            </div>
          );
        })}
      </div>
      <CButton
        color="danger"
        variant="ghost"
        size="sm"
        className="mt-2"
        onClick={onRemove}
      >
        <CIcon icon={cilTrash} aria-hidden="true" className="me-1" />
        Remover linha {position + 1}
      </CButton>
    </fieldset>
  );
}

/** Leva o foco ao primeiro controle da linha nova ou seguinte, ou ao botão de acrescentar. */
function useRowFocus(focus: { current: FocusTarget }) {
  const elements = useRef(new Map<string, HTMLFieldSetElement>());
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
    elements.current
      .get(target.row)
      ?.querySelector<HTMLElement>('input, select, textarea')
      ?.focus();
  });

  function register(key: string) {
    return (element: HTMLFieldSetElement | null) => {
      if (element) {
        elements.current.set(key, element);
      } else {
        elements.current.delete(key);
      }
    };
  }

  return { addButton, register };
}

interface AddRowButtonProps {
  readonly buttonRef: Ref<HTMLButtonElement>;
  readonly full: boolean;
  readonly onAdd: () => void;
}

function AddRowButton({ buttonRef, full, onAdd }: Readonly<AddRowButtonProps>) {
  const fullId = useId();
  return (
    <>
      <CButton
        ref={buttonRef}
        color="secondary"
        variant="outline"
        size="sm"
        disabled={full}
        aria-describedby={full ? fullId : undefined}
        onClick={onAdd}
      >
        <CIcon icon={cilPlus} aria-hidden="true" className="me-1" />
        Adicionar linha
      </CButton>
      {full ? (
        <p id={fullId} className="form-text mb-0">
          O grupo chegou a {MAX_GROUP_ROWS} linhas, o máximo.
        </p>
      ) : null}
    </>
  );
}

export interface GroupFieldInputProps {
  readonly field: StepField;
  /** As linhas com que o grupo começa; sem elas, uma linha em branco. */
  readonly initial?: readonly GroupRow[];
  /** Texto de ajuda abaixo do grupo, como "Obrigatório.". */
  readonly help?: string;
  /** Mostra o que falta ou está errado em cada linha. */
  readonly checked?: boolean;
  readonly onChange: (rows: readonly GroupRow[]) => void;
}

/**
 * As linhas de um grupo, uma por bloco, com o controle de cada subcampo: acrescentar e tirar linhas, até 50. A linha em
 * branco fica enquanto a pessoa preenche e sai no envio, que o formulário confere.
 */
export function GroupFieldInput({
  field,
  initial,
  help,
  checked,
  onChange,
}: Readonly<GroupFieldInputProps>) {
  const baseId = useId();
  const { rows, announcement, focus, add, remove, edit } = useRows({
    initial,
    onChange,
  });
  const { addButton, register } = useRowFocus(focus);
  const reading = checked
    ? readGroup({ field, value: rows.map((row) => row.values) })
    : undefined;
  const withoutRows = field.required && reading?.state === 'empty';
  const helpId = `${baseId}-help`;
  const errorId = `${baseId}-error`;

  const described = [help ? helpId : '', withoutRows ? errorId : ''];
  return (
    <fieldset aria-describedby={described.join(' ').trim() || undefined}>
      <legend className="form-label fs-6 mb-1">{field.label}</legend>
      <div className="d-grid gap-2 mb-2">
        {rows.map((row, position) => (
          <RowFieldset
            key={row.key}
            field={field}
            row={row}
            position={position}
            problems={reading?.problems ?? []}
            register={register(row.key)}
            onEdit={(values) => edit({ key: row.key, values })}
            onRemove={() => remove(position)}
          />
        ))}
      </div>
      <AddRowButton
        buttonRef={addButton}
        full={rows.length >= MAX_GROUP_ROWS}
        onAdd={add}
      />
      {withoutRows ? (
        <div id={errorId} className="invalid-feedback d-block">
          {NO_ROWS_TEXT}
        </div>
      ) : null}
      {help ? (
        <div id={helpId} className="form-text">
          {help}
        </div>
      ) : null}
      <div aria-live="polite" className="visually-hidden">
        <span key={announcement.turn}>{announcement.text}</span>
      </div>
    </fieldset>
  );
}
