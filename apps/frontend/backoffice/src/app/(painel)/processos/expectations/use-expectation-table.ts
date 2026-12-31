import { useEffect, useState } from 'react';

import { useAbandonReport } from '@/shared/hooks/use-abandon-report';
import { blockName, kindOf } from '../model/block-specs';
import type { Graph, GraphNode } from '../model/blocks';
import type { ProcessDocument } from '../model/document';
import { graphAt } from '../model/subprocess';
import type { ProcessSimulator } from '../use-simulation';
import type {
  ExpectationMemory,
  ExpectationsScope,
  ProposalUnderTest,
} from './expectations-context';
import {
  type CaseOutcome,
  type ExpectationRow,
  type ExpectedResult,
  isStale,
} from './model/expectation';
import { boundaryOf } from './model/measure';
import { brokenDataDocument, proposeRows } from './model/propose-rows';
import { firstCondition } from './model/rule-condition';
import { decisionRefOf, useExpectationRun } from './use-expectation-run';

const NO_LEVEL: readonly string[] = [];

export interface ExpectationTableParams {
  readonly document: ProcessDocument;
  readonly simulator: ProcessSimulator;
  readonly memory: ExpectationMemory;
  readonly scope: ExpectationsScope | null;
  readonly proposal?: ProposalUnderTest;
}

function decisionsOf(graph: Graph | undefined): GraphNode[] {
  return (graph?.nodes ?? []).filter(
    (node) =>
      kindOf(node) === 'decision' && (node.data.branches?.length ?? 0) > 0,
  );
}

interface DecisionParams {
  readonly decisions: readonly GraphNode[];
  readonly proposal?: ProposalUnderTest;
}

function useDecision({ decisions, proposal }: DecisionParams) {
  const [chosen, setChosen] = useState<string | undefined>(
    proposal?.decisionId,
  );
  const conditioned = decisions.find((node) => firstCondition(node));
  const decision =
    decisions.find((node) => node.id === chosen) ?? conditioned ?? decisions[0];
  return { decision, choose: setChosen };
}

interface Keyed {
  readonly decisionRef: string;
  readonly rows: readonly ExpectationRow[];
  readonly memory: ExpectationMemory;
}

function expectedOfRows({
  decisionRef,
  rows,
  memory,
}: Keyed): ReadonlyMap<string, ExpectedResult> {
  const expected = new Map<string, ExpectedResult>();
  for (const row of rows) {
    const result = memory.expected[`${decisionRef}/${row.id}`];
    if (result !== undefined) {
      expected.set(row.id, result);
    }
  }
  return expected;
}

interface VerificationParams {
  readonly preview: boolean;
  readonly expected: ReadonlyMap<string, ExpectedResult>;
  readonly memory: ExpectationMemory;
}

/** Avisa o que a rodada disse do limite; a comparação antes de aplicar não mede. */
function useVerificationReport({
  preview,
  expected,
  memory,
}: VerificationParams) {
  const tracking = useAbandonReport({
    action: 'verify_rule',
    value: preview ? {} : Object.fromEntries(expected),
  });
  return (outcomes: ReadonlyMap<string, CaseOutcome>) => {
    const boundary = preview ? null : boundaryOf({ outcomes, expected });
    if (boundary !== null) {
      memory.measure(boundary);
    }
    if (boundary === 'matched') {
      tracking.succeeded();
    }
  };
}

/** As linhas da decisão, o que a pessoa espera de cada uma e a rodada que vale para o desenho de agora. */
export function useExpectationTable({
  document,
  simulator,
  memory,
  scope,
  proposal,
}: ExpectationTableParams) {
  const levelPath = scope?.levelPath ?? NO_LEVEL;
  const tested = proposal?.document ?? document;
  const graph = graphAt({ root: tested.graph, path: levelPath });
  const decisions = decisionsOf(graph);
  const { decision, choose } = useDecision({ decisions, proposal });
  const rows =
    graph === undefined || decision === undefined
      ? []
      : proposeRows({
          graph,
          decisionId: decision.id,
          examples: proposal?.examples,
        });
  const decisionId = decision?.id ?? '';
  const decisionRef = decisionRefOf({ decisionId, levelPath });
  const expected = expectedOfRows({ decisionRef, rows, memory });
  const current = {
    editorChange: scope?.editorChange ?? 0,
    levelKey: levelPath.join('/'),
  };
  const preview = proposal !== undefined;
  const run =
    memory.run?.preview === preview && memory.run.decisionRef === decisionRef
      ? memory.run
      : null;
  const stale = run !== null && isStale({ measured: run, current });
  const { running, start } = useExpectationRun({ simulator, memory });
  const onFinished = useVerificationReport({ preview, expected, memory });
  useEffect(() => {
    if (!preview) {
      memory.begin('manual');
    }
  }, [preview, memory.begin]);

  function runRows() {
    void start({
      ...current,
      document,
      proposed: proposal?.document,
      decisionId,
      levelPath,
      rows,
      onFinished,
    });
  }

  const cannotFail =
    brokenDataDocument({ document: tested, decisionId, levelPath }) === null;

  return {
    levelPath,
    decisions: decisions.map((node) => ({
      id: node.id,
      label: blockName(node),
    })),
    decisionId,
    choose,
    branches: (decision?.data.branches ?? []).map(({ id, label }) => ({
      id,
      label,
    })),
    rows,
    expectedOf: (rowId: string) => expected.get(rowId) ?? null,
    expect: (rowId: string, result: ExpectedResult | null) =>
      memory.expect(`${decisionRef}/${rowId}`, result),
    run,
    stale,
    running,
    cannotFail,
    runRows,
  };
}
