import type { ProcessDocumentPayload } from '@/shared/api/process-contract';
import type {
  SimulationAnswer,
  SimulationResult,
} from '@/shared/api/process-simulation-contract';
import type { ProcessSimulator } from '../../use-simulation';
import type { CaseOutcome, ExpectationRow } from './expectation';

export const MAX_CALLS_PER_CASE = 20;
export const CASES_AT_ONCE = 3;

interface Reading {
  readonly result: SimulationResult;
  readonly decisionRef: string;
}

/**
 * `undefined` enquanto há uma etapa para concluir antes de a decisão escolher.
 *
 * NOTE: a condição que falha ao ser avaliada vem em `issues` com a decisão aberta: é uma pessoa que escolhe, e não uma
 * recusa do formulário.
 */
function outcomeOf({ result, decisionRef }: Reading): CaseOutcome | undefined {
  const prefix = `${decisionRef}:`;
  const taken = [...result.takenExits].find((exit) => exit.startsWith(prefix));
  if (taken !== undefined) {
    return { kind: 'branch', branchId: taken.slice(prefix.length) };
  }
  if (result.open.some((step) => step.step === decisionRef)) {
    return { kind: 'person' };
  }
  if (result.issues.length > 0) {
    const messages = result.issues.map((issue) => issue.message);
    return { kind: 'refused', messages };
  }
  const completable = result.open.some(
    (step) => step.resolution === 'complete',
  );
  if (completable) {
    return undefined;
  }
  return result.open.length > 0 ? { kind: 'person' } : { kind: 'limit' };
}

interface Answering {
  readonly result: SimulationResult;
  readonly row: ExpectationRow;
}

function answerFor({ result, row }: Answering): SimulationAnswer[] {
  const next = result.open.find((step) => step.resolution === 'complete');
  if (next === undefined) {
    return [];
  }
  const nodeId = next.step.slice(next.step.lastIndexOf('/') + 1);
  const values = row.values[nodeId] ?? {};
  return [{ type: 'complete', step: next.step, token: next.token, values }];
}

export interface RunCaseParams {
  readonly simulator: ProcessSimulator;
  readonly document: ProcessDocumentPayload;
  /** O endereço da decisão: o id do bloco, precedido dos subprocessos. */
  readonly decisionRef: string;
  readonly row: ExpectationRow;
}

/** Conclui as etapas com os valores da linha até a decisão escolher ou o caso parar. */
export async function runCase({
  simulator,
  document,
  decisionRef,
  row,
}: RunCaseParams): Promise<CaseOutcome> {
  let answers: readonly SimulationAnswer[] = [];
  for (let call = 0; call < MAX_CALLS_PER_CASE; call += 1) {
    const reply = await simulator({ document, input: {}, answers });
    if (!reply.ok) {
      return { kind: 'failure', message: reply.error.message };
    }
    const outcome = outcomeOf({ result: reply.value, decisionRef });
    if (outcome !== undefined) {
      return outcome;
    }
    answers = [...answers, ...answerFor({ result: reply.value, row })];
  }
  return { kind: 'limit' };
}

export interface RunExpectationsParams extends Omit<RunCaseParams, 'row'> {
  readonly rows: readonly ExpectationRow[];
  /** O desenho das linhas com `brokenData`; sem ele, elas não rodam. */
  readonly brokenDocument?: ProcessDocumentPayload;
  readonly onOutcome: (rowId: string, outcome: CaseOutcome) => void;
}

/** Até três casos de cada vez; cada um é entregue quando chega. */
export async function runExpectations({
  simulator,
  document,
  brokenDocument,
  decisionRef,
  rows,
  onOutcome,
}: RunExpectationsParams): Promise<void> {
  const waiting = rows.filter(
    (row) => !row.brokenData || brokenDocument !== undefined,
  );

  async function work(): Promise<void> {
    for (let row = waiting.shift(); row; row = waiting.shift()) {
      const used = row.brokenData ? (brokenDocument ?? document) : document;
      const outcome = await runCase({
        simulator,
        document: used,
        decisionRef,
        row,
      });
      onOutcome(row.id, outcome);
    }
  }

  await Promise.all(Array.from({ length: CASES_AT_ONCE }, work));
}
