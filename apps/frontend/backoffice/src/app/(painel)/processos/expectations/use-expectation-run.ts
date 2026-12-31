import { useState } from 'react';

import type { ProcessDocumentPayload } from '@/shared/api/process-contract';
import { payloadOfText } from '../document-payload';
import type { ProcessDocument } from '../model/document';
import { serializeDocument } from '../model/draft';
import type { ProcessSimulator } from '../use-simulation';
import type { CaseRun, ExpectationMemory } from './expectations-context';
import type {
  CaseOutcome,
  ExpectationRow,
  MeasuredAt,
} from './model/expectation';
import { brokenDataDocument } from './model/propose-rows';
import { runExpectations } from './model/run-expectations';

function payloadOf(document: ProcessDocument): ProcessDocumentPayload {
  return payloadOfText(serializeDocument(document)) ?? {};
}

export interface DecisionUnderTest {
  readonly decisionId: string;
  readonly levelPath: readonly string[];
}

export function decisionRefOf({
  decisionId,
  levelPath,
}: DecisionUnderTest): string {
  return [...levelPath, decisionId].join('/');
}

export interface RunRequest extends DecisionUnderTest, MeasuredAt {
  readonly document: ProcessDocument;
  readonly proposed?: ProcessDocument;
  readonly rows: readonly ExpectationRow[];
  /** Recebe o que cada linha deu no desenho testado, depois da última. */
  readonly onFinished?: (outcomes: ReadonlyMap<string, CaseOutcome>) => void;
}

interface Pass {
  readonly side: keyof CaseRun;
  readonly document: ProcessDocument;
}

export interface ExpectationRunner {
  readonly running: boolean;
  readonly start: (request: RunRequest) => Promise<void>;
}

interface RunnerParams {
  readonly simulator: ProcessSimulator;
  readonly memory: ExpectationMemory;
}

/** Roda os casos no desenho e, com proposta, também nela; cada resposta entra quando chega. */
export function useExpectationRun({
  simulator,
  memory,
}: RunnerParams): ExpectationRunner {
  const [running, setRunning] = useState(false);

  function record(rowId: string, side: keyof CaseRun, outcome: CaseOutcome) {
    memory.updateRun((run) => {
      if (run === null) {
        return run;
      }
      const entry = { ...run.cases[rowId], [side]: outcome };
      return { ...run, cases: { ...run.cases, [rowId]: entry } };
    });
  }

  async function pass(request: RunRequest, { side, document }: Pass) {
    const outcomes = new Map<string, CaseOutcome>();
    const broken = brokenDataDocument({ ...request, document });
    await runExpectations({
      simulator,
      document: payloadOf(document),
      brokenDocument: broken === null ? undefined : payloadOf(broken),
      decisionRef: decisionRefOf(request),
      rows: request.rows,
      onOutcome: (rowId, outcome) => {
        outcomes.set(rowId, outcome);
        record(rowId, side, outcome);
      },
    });
    return outcomes;
  }

  async function start(request: RunRequest): Promise<void> {
    const { editorChange, levelKey, document, proposed } = request;
    setRunning(true);
    memory.updateRun(() => ({
      editorChange,
      levelKey,
      preview: proposed !== undefined,
      decisionRef: decisionRefOf(request),
      cases: {},
    }));
    if (proposed !== undefined) {
      await pass(request, { side: 'before', document });
    }
    const tested = proposed ?? document;
    const outcomes = await pass(request, { side: 'after', document: tested });
    setRunning(false);
    request.onFinished?.(outcomes);
  }

  return { running, start };
}
