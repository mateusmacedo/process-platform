import { cilPlus } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';
import { type Ref, useEffect, useId, useRef } from 'react';

import type { ProblemField } from '@/shared/api/problem';

import type { RowProblem } from './field-reading';
import {
  type FieldInputValue,
  type GroupRow,
  isRowList,
  MAX_GROUP_ROWS,
  MAX_ROW_TEXT,
  type StepField,
} from './fields';
import type { FileSender } from './file-sender';
import { type GroupErrors, readGroupErrors } from './group-errors';
import { GroupRowFields } from './group-row';
import { checkStatesOf, useRowActions } from './group-row-actions';
import {
  CONTROLS,
  type ScreenRow,
  useRowFocus,
  useRows,
} from './group-row-state';
import { readGroup, sentRowPositions, subfieldsIn } from './group-rows';
import type { FieldChecks } from './use-field-checks';

const PROBLEM_TEXT: Readonly<Record<RowProblem['kind'], string>> = {
  missing: 'Preencha este campo.',
  invalid: 'Confira o valor.',
  'too-long': `Use até ${MAX_ROW_TEXT} caracteres.`,
  'hidden-only': 'Preencha ou remova esta linha.',
};

const NO_ROWS_TEXT = 'Adicione ao menos uma linha preenchida.';

/** As linhas do grupo no valor preenchido; o que não são linhas não tem. */
export function groupRows(
  value: FieldInputValue | undefined,
): readonly GroupRow[] | undefined {
  return isRowList(value) ? value : undefined;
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
  /** Envio do arquivo de uma célula; sem ele, nada é enviado (simulação e prévia). */
  readonly sendFile?: FileSender;
  /** Há envio em curso na célula de nome `cell`. */
  readonly onPendingChange?: (pending: boolean, cell: string) => void;
  /** A conferência ao preencher; sem ela, o subcampo conferido só avisa. */
  readonly checks?: FieldChecks;
  readonly checkNotice?: string;
  /** O que o serviço recusou nas linhas, pelo endereço da célula. */
  readonly refused?: readonly ProblemField[];
}

interface RefusalFocusParams {
  readonly errors: GroupErrors;
  readonly rows: readonly ScreenRow[];
  readonly elements: { current: Map<string, HTMLElement> };
}

/** Leva o foco à primeira célula que o serviço recusou. */
function useRefusalFocus({ errors, rows, elements }: RefusalFocusParams) {
  const latest = useRef({ errors, rows });
  latest.current = { errors, rows };
  const signature = errors.list.map((one) => one.name).join(' ');

  useEffect(() => {
    const first = latest.current.errors.list[0];
    if (signature === '' || first === undefined) {
      return;
    }
    const key = latest.current.rows[first.position]?.key ?? '';
    const row = elements.current.get(key);
    const cell =
      first.fieldId === ''
        ? row
        : row?.querySelector(`[data-cell="${CSS.escape(first.fieldId)}"]`);
    cell?.querySelector<HTMLElement>(CONTROLS)?.focus();
  }, [signature, elements]);
}

interface RefusedListProps {
  readonly errors: GroupErrors;
}

function RefusedList({ errors }: Readonly<RefusedListProps>) {
  if (errors.list.length === 0) {
    return null;
  }
  return (
    <ul role="alert" className="small text-danger mb-2">
      {errors.list.map((one) => (
        <li key={one.name}>{one.text}</li>
      ))}
    </ul>
  );
}

interface RowErrors {
  readonly errors: Readonly<Record<string, string>>;
  readonly rowError?: string;
}

interface RowErrorsParams {
  readonly position: number;
  readonly reading: ReturnType<typeof readGroup> | undefined;
  readonly refused: GroupErrors;
}

/** O que a conferência da tela e a do serviço apontam numa linha; a do serviço vale mais. */
function errorsOfRow({
  position,
  reading,
  refused,
}: RowErrorsParams): RowErrors {
  const errors: Record<string, string> = {};
  let rowError: string | undefined;
  for (const problem of reading?.problems ?? []) {
    if (problem.row !== position) {
      continue;
    }
    if (problem.fieldId === '') {
      rowError = PROBLEM_TEXT[problem.kind];
    } else {
      errors[problem.fieldId] = PROBLEM_TEXT[problem.kind];
    }
  }
  return {
    errors: { ...errors, ...refused.cells.get(position) },
    rowError: refused.rows.get(position) ?? rowError,
  };
}

/**
 * As linhas de um grupo, uma por bloco, com o controle de cada subcampo: acrescentar e tirar linhas, até 50. A linha em
 * branco fica enquanto a pessoa preenche e sai no envio, que o formulário confere.
 */
export function GroupFieldInput(props: Readonly<GroupFieldInputProps>) {
  const { field, initial, help, checked, onChange, checks } = props;
  const baseId = useId();
  const store = useRows({ initial, onChange });
  const { rows, announcement, focus, add } = store;
  const { addButton, elements } = useRowFocus(focus);
  const actions = useRowActions({ props, store, elements });
  const value = rows.map((row) => row.values);
  const reading = checked ? readGroup({ field, value }) : undefined;
  const refused = readGroupErrors({
    groupId: field.id,
    groupLabel: field.label,
    subfields: field.fields ?? [],
    sentRows: props.refused?.length
      ? sentRowPositions({ field, rows: value })
      : [],
    refused: props.refused ?? [],
  });
  useRefusalFocus({ errors: refused, rows, elements });
  const withoutRows = field.required && reading?.state === 'empty';
  const helpId = `${baseId}-help`;
  const errorId = `${baseId}-error`;

  const described = [help ? helpId : '', withoutRows ? errorId : ''];
  return (
    <fieldset aria-describedby={described.join(' ').trim() || undefined}>
      <legend className="form-label fs-6 mb-1">{field.label}</legend>
      <RefusedList errors={refused} />
      <div className="d-grid gap-2 mb-2">
        {rows.map((row, position) => {
          const subfields = subfieldsIn(field, row.values);
          const focused = checks?.focus?.fieldId.startsWith(
            `${field.id}/${row.key}/`,
          )
            ? checks.focus
            : undefined;
          return (
            <GroupRowFields
              key={row.key}
              label={field.label}
              rowKey={row.key}
              position={position}
              values={row.values}
              subfields={subfields}
              {...errorsOfRow({ position, reading, refused })}
              checkStates={
                checks &&
                checkStatesOf({ checks, subfields, row, groupId: field.id })
              }
              focusedField={focused?.fieldId.split('/').at(-1)}
              focusSignal={focused?.signal ?? 0}
              checkNotice={props.checkNotice}
              actions={actions}
            />
          );
        })}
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
