import { cilCheckCircle, cilWarning } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import {
  CFormSelect,
  CTableDataCell,
  CTableHeaderCell,
  CTableRow,
} from '@coreui/react';
import { useId } from 'react';

import type { CaseRun } from './expectations-context';
import {
  type CaseOutcome,
  changedRows,
  type ExpectedResult,
  type ExpectationRow as Row,
  verdictOf,
} from './model/expectation';

export interface BranchName {
  readonly id: string;
  readonly label: string;
}

const PERSON = 'Fica com uma pessoa';
const REFUSED = 'Recusado no formulário';
const NOT_APPLICABLE = 'não se aplica a este desenho';

function selectValueOf(expected: ExpectedResult | null): string {
  if (expected === null) {
    return '';
  }
  return expected.kind === 'branch'
    ? `branch:${expected.branchId}`
    : expected.kind;
}

function expectedOf(value: string): ExpectedResult | null {
  if (value === 'person' || value === 'refused') {
    return { kind: value };
  }
  return value === ''
    ? null
    : { kind: 'branch', branchId: value.slice('branch:'.length) };
}

interface Naming {
  readonly outcome: CaseOutcome;
  readonly branches: readonly BranchName[];
}

function outcomeText({ outcome, branches }: Naming): string {
  switch (outcome.kind) {
    case 'branch':
      return (
        branches.find((branch) => branch.id === outcome.branchId)?.label ??
        outcome.branchId
      );
    case 'person':
      return PERSON;
    case 'refused':
      return `${REFUSED}: ${outcome.messages.join(' ')}`;
    case 'limit':
      return 'A simulação não chegou à decisão';
    case 'failure':
      return outcome.message;
  }
}

interface SituationProps {
  readonly expected: ExpectedResult | null;
  readonly outcome: CaseOutcome;
}

function Situation({ expected, outcome }: Readonly<SituationProps>) {
  const verdict = verdictOf({ expected, outcome });
  if (verdict === 'no-expectation') {
    return <span className="text-body-secondary">sem expectativa</span>;
  }
  const right = verdict === 'as-expected';
  return (
    <span className={right ? 'text-success' : 'text-danger fw-semibold'}>
      <CIcon
        icon={right ? cilCheckCircle : cilWarning}
        className="me-1"
        aria-hidden="true"
      />
      {right ? 'como esperado' : 'divergência'}
    </span>
  );
}

interface ObtainedProps {
  readonly rowId: string;
  readonly result: CaseRun;
  readonly branches: readonly BranchName[];
}

function Obtained({ rowId, result, branches }: Readonly<ObtainedProps>) {
  const { before, after } = result;
  if (after === undefined) {
    return '—';
  }
  const changed =
    before !== undefined &&
    changedRows({
      before: new Map([[rowId, before]]),
      after: new Map([[rowId, after]]),
    }).length > 0;
  if (!changed) {
    return outcomeText({ outcome: after, branches });
  }
  const from = outcomeText({ outcome: before, branches });
  const to = outcomeText({ outcome: after, branches });
  return <strong>{`muda o percurso: de ${from} para ${to}`}</strong>;
}

export interface ExpectationRowViewProps {
  readonly row: Row;
  readonly branches: readonly BranchName[];
  readonly expected: ExpectedResult | null;
  /** Sem ele, não há resultado a mostrar: não rodou ou está desatualizado. */
  readonly result?: CaseRun;
  readonly notApplicable: boolean;
  readonly onExpect: (expected: ExpectedResult | null) => void;
}

export function ExpectationRowView({
  row,
  branches,
  expected,
  result,
  notApplicable,
  onExpect,
}: Readonly<ExpectationRowViewProps>) {
  const nameId = useId();
  const after = result?.after;
  return (
    <CTableRow aria-labelledby={nameId}>
      <CTableHeaderCell scope="row" id={nameId} className="fw-normal">
        {row.name}
      </CTableHeaderCell>
      <CTableDataCell>
        <CFormSelect
          size="sm"
          aria-label={`Esperado: ${row.name}`}
          value={selectValueOf(expected)}
          onChange={(event) => onExpect(expectedOf(event.target.value))}
        >
          <option value="">Escolha…</option>
          {branches.map((branch) => (
            <option key={branch.id} value={`branch:${branch.id}`}>
              {branch.label}
            </option>
          ))}
          <option value="person">{PERSON}</option>
          <option value="refused">{REFUSED}</option>
        </CFormSelect>
      </CTableDataCell>
      <CTableDataCell>
        {result ? (
          <Obtained rowId={row.id} result={result} branches={branches} />
        ) : (
          '—'
        )}
      </CTableDataCell>
      <CTableDataCell>
        {notApplicable ? NOT_APPLICABLE : null}
        {after ? <Situation expected={expected} outcome={after} /> : null}
      </CTableDataCell>
    </CTableRow>
  );
}
