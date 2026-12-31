import {
  CAlert,
  CButton,
  CFormSelect,
  CTable,
  CTableBody,
  CTableHead,
  CTableHeaderCell,
  CTableRow,
} from '@coreui/react';
import { useEffect, useEffectEvent, useId, useState } from 'react';

import { DiagnosisNotice } from './diagnosis-notice';
import { ExpectationRowView } from './expectation-row';
import {
  useExpectationMemory,
  useExpectationsScope,
} from './expectations-context';
import type { DataCandidate, DataDiagnosis } from './model/diagnose-data';
import { swapReference } from './model/diagnose-data';
import type { ExpectationRow } from './model/expectation';
import { useDataDiagnosis } from './use-data-diagnosis';
import {
  type ExpectationTableParams,
  useExpectationTable,
} from './use-expectation-table';

const SIMULATION_ONLY = 'Isto é uma simulação. Nada foi gravado nem publicado.';
const STALE = 'Resultado desatualizado: o desenho mudou';
const NO_CASES =
  'Esta decisão não tem condição sobre um dado de formulário: não há casos para propor.';
const COLUMNS = ['Caso', 'Esperado', 'Obtido', 'Situação'];

type Table = ReturnType<typeof useExpectationTable>;

interface SwapParams extends ExpectationTableParams {
  readonly table: Table;
}

/** Troca o dado confirmado num passo do histórico e repete a rodada sobre o desenho novo. */
function useConfirmedSwap({ document, scope, proposal, table }: SwapParams) {
  const diagnosis = useDataDiagnosis({
    validator: proposal ? undefined : scope?.validator,
    document,
    levelPath: table.levelPath,
  });
  const [swappedAt, setSwappedAt] = useState<number | null>(null);
  const editorChange = scope?.editorChange ?? 0;

  const rerun = useEffectEvent(() => table.runRows());
  useEffect(() => {
    if (swappedAt !== null && editorChange !== swappedAt) {
      setSwappedAt(null);
      rerun();
    }
  }, [editorChange, swappedAt]);

  const replace = scope?.replaceDocument;
  const confirm =
    replace && diagnosis
      ? (candidate: DataCandidate) => {
          setSwappedAt(editorChange);
          replace(
            swapReference({
              document,
              diagnosis,
              candidate,
              levelPath: table.levelPath,
            }),
          );
        }
      : undefined;
  return { diagnosis, confirm };
}

interface ToolbarProps {
  readonly table: Table;
}

function Toolbar({ table }: Readonly<ToolbarProps>) {
  const selectId = useId();
  const { rows, run, stale, cannotFail } = table;
  const done = rows.filter(
    (row) => run?.cases[row.id]?.after || (row.brokenData && cannotFail),
  ).length;
  return (
    <div className="d-flex flex-wrap align-items-center gap-2 mb-2">
      {table.decisions.length > 1 ? (
        <>
          <label htmlFor={selectId} className="small">
            Decisão
          </label>
          <CFormSelect
            id={selectId}
            size="sm"
            className="w-auto"
            value={table.decisionId}
            onChange={(event) => table.choose(event.target.value)}
          >
            {table.decisions.map((decision) => (
              <option key={decision.id} value={decision.id}>
                {decision.label}
              </option>
            ))}
          </CFormSelect>
        </>
      ) : null}
      <CButton
        type="button"
        size="sm"
        color="primary"
        disabled={table.running}
        onClick={table.runRows}
      >
        {stale ? 'Simular de novo' : 'Rodar expectativas'}
      </CButton>
      <output className="small" aria-live="polite">
        {run && !stale ? `${done} de ${rows.length}` : ''}
      </output>
    </div>
  );
}

interface RunsProps {
  readonly table: Table;
}

function Runs({ table }: Readonly<RunsProps>) {
  if (table.rows.length === 0) {
    return <p className="small mb-0">{NO_CASES}</p>;
  }
  return (
    <>
      {table.stale ? (
        <CAlert color="warning" className="py-2 small">
          {STALE}
        </CAlert>
      ) : null}
      <Toolbar table={table} />
      <Cases table={table} />
    </>
  );
}

interface ResultParams {
  readonly table: Table;
  readonly row: ExpectationRow;
}

function resultOf({ table, row }: ResultParams) {
  return table.stale ? undefined : table.run?.cases[row.id];
}

interface CasesProps {
  readonly table: Table;
}

function Cases({ table }: Readonly<CasesProps>) {
  const { run, stale, cannotFail } = table;
  return (
    <CTable small responsive align="middle" className="small">
      <CTableHead>
        <CTableRow>
          {COLUMNS.map((column) => (
            <CTableHeaderCell key={column} scope="col">
              {column}
            </CTableHeaderCell>
          ))}
        </CTableRow>
      </CTableHead>
      <CTableBody>
        {table.rows.map((row) => (
          <ExpectationRowView
            key={row.id}
            row={row}
            branches={table.branches}
            expected={table.expectedOf(row.id)}
            result={resultOf({ table, row })}
            notApplicable={Boolean(
              row.brokenData && cannotFail && run && !stale,
            )}
            onExpect={(expected) => table.expect(row.id, expected)}
          />
        ))}
      </CTableBody>
    </CTable>
  );
}

interface NoticeProps {
  readonly diagnosis: DataDiagnosis | null;
  readonly onConfirm?: (candidate: DataCandidate) => void;
}

function Diagnosis({ diagnosis, onConfirm }: Readonly<NoticeProps>) {
  return diagnosis ? (
    <DiagnosisNotice diagnosis={diagnosis} onConfirm={onConfirm} />
  ) : null;
}

export type ExpectationsSectionProps = Pick<
  ExpectationTableParams,
  'document' | 'simulator' | 'proposal'
>;

/** Os casos da decisão, o que a pessoa espera de cada um e o que a simulação deu. */
export function ExpectationsSection(given: ExpectationsSectionProps) {
  const headingId = useId();
  const scope = useExpectationsScope();
  const ownMemory = useExpectationMemory();
  const props = { ...given, scope, memory: scope?.memory ?? ownMemory };
  const table = useExpectationTable(props);
  const { diagnosis, confirm } = useConfirmedSwap({ ...props, table });
  if (table.decisionId === '') {
    return null;
  }
  return (
    <section aria-labelledby={headingId}>
      <h2 id={headingId} className="h6">
        Expectativas
      </h2>
      <p className="small text-body-secondary mb-2">{SIMULATION_ONLY}</p>
      <Diagnosis diagnosis={diagnosis} onConfirm={confirm} />
      <Runs table={table} />
    </section>
  );
}
