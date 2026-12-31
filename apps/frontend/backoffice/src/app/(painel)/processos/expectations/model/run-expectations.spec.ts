import { succeeded } from '@/shared/api/api-result';
import type {
  SimulationBody,
  SimulationResult,
} from '@/shared/api/process-simulation-contract';
import { openStep, resultOf } from '../../simulation-test-kit';
import type { ProcessSimulator } from '../../use-simulation';
import {
  ABOVE,
  BROKEN,
  FROM,
  payloadOf,
  referenceDocument,
  referenceProcess,
} from '../reference-flow.spec.fixture';
import { changedRows, type ExpectationRow } from './expectation';
import { proposeRows } from './propose-rows';
import { runCase, runExpectations } from './run-expectations';

const answering: ProcessSimulator = (body) =>
  Promise.resolve(succeeded(referenceProcess(body)));

const rows = () =>
  proposeRows({ graph: referenceDocument().graph, decisionId: 'alcada' });

async function outcomesOf(condition: string) {
  const outcomes = new Map<string, unknown>();
  await runExpectations({
    simulator: answering,
    document: payloadOf(referenceDocument(condition)),
    decisionRef: 'alcada',
    rows: rows().filter((row) => !row.brokenData),
    onOutcome: (rowId, outcome) => outcomes.set(rowId, outcome),
  });
  return outcomes as Parameters<typeof changedRows>[0]['before'];
}

function run(simulator: ProcessSimulator, row: ExpectationRow) {
  return runCase({
    simulator,
    document: payloadOf(referenceDocument()),
    decisionRef: 'alcada',
    row,
  });
}

function held() {
  const waiting: (() => void)[] = [];
  let running = 0;
  let most = 0;
  const simulator: ProcessSimulator = (body: SimulationBody) => {
    running += 1;
    most = Math.max(most, running);
    return new Promise((resolve) => {
      waiting.push(() => {
        running -= 1;
        resolve(succeeded(referenceProcess(body)));
      });
    });
  };
  return { simulator, waiting, most: () => most };
}

describe('runCase', () => {
  it('lê o ramo pela saída tomada da decisão', async () => {
    expect(await run(answering, rows()[2] as ExpectationRow)).toEqual({
      kind: 'branch',
      branchId: 'alto',
    });
  });

  it('não trata a resposta recusada como ramo', async () => {
    const missing = rows()[4] as ExpectationRow;

    expect(await run(answering, missing)).toEqual({
      kind: 'refused',
      messages: ['Valor é obrigatório.'],
    });
  });

  it('diz que ficou com uma pessoa quando a decisão fica aberta', async () => {
    const outcome = await runCase({
      simulator: answering,
      document: payloadOf(referenceDocument(BROKEN)),
      decisionRef: 'alcada',
      row: rows()[0] as ExpectationRow,
    });

    expect(outcome).toEqual({ kind: 'person' });
  });

  it('para em 20 chamadas quando o percurso não chega à decisão', async () => {
    const endless = vi.fn<ProcessSimulator>((body) =>
      Promise.resolve(
        succeeded<SimulationResult>(
          resultOf({
            applied: body.answers.length,
            open: [
              openStep({ step: 'pedir', token: `t-${body.answers.length}` }),
            ],
          }),
        ),
      ),
    );

    const outcome = await run(endless, rows()[0] as ExpectationRow);

    expect(endless).toHaveBeenCalledTimes(20);
    expect(outcome).toEqual({ kind: 'limit' });
  });
});

describe('runExpectations', () => {
  it('roda no máximo três linhas por vez e entrega cada uma quando chega', async () => {
    const service = held();
    const arrived: string[] = [];
    const five = rows().filter((row) => !row.brokenData);

    const done = runExpectations({
      simulator: service.simulator,
      document: payloadOf(referenceDocument()),
      decisionRef: 'alcada',
      rows: five,
      onOutcome: (rowId) => arrived.push(rowId),
    });
    let arrivedBeforeTheLast = 0;
    while (arrived.length < five.length) {
      await vi.waitFor(() => expect(service.waiting.length).toBeGreaterThan(0));
      service.waiting.shift()?.();
      await new Promise((resolve) => setTimeout(resolve, 0));
      if (arrived.length === 1) {
        arrivedBeforeTheLast = arrived.length;
      }
    }
    await done;

    expect(service.most()).toBe(3);
    expect(arrivedBeforeTheLast).toBe(1);
  });

  it('muda só o caso de R$ 1.000,00 entre "acima de" e "a partir de"', async () => {
    const before = await outcomesOf(ABOVE);
    const after = await outcomesOf(FROM);

    expect(before.size).toBe(5);
    expect(before.get('at-limit')).toEqual({
      kind: 'branch',
      branchId: 'normal',
    });
    expect(after.get('at-limit')).toEqual({ kind: 'branch', branchId: 'alto' });
    expect(changedRows({ before, after })).toEqual(['at-limit']);
  });
});
