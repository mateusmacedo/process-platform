import type { ValidationIssue } from '@/shared/api/process-contract';
import { withLevel } from '../../description/model/materialize';
import { findOffered } from '../../description/model/offered-data';
import type { Graph, GraphNode } from '../../model/blocks';
import { readCondition } from '../../model/condition-builder';
import {
  type OfferedType,
  offeredSteps,
  upstreamIds,
} from '../../model/data-catalog';
import type { ProcessDocument } from '../../model/document';
import { STEPS_ROOT } from '../../model/expression-roots';
import type { ProcessIssue } from '../../model/issues';
import { graphAt } from '../../model/subprocess';

export interface DataCandidate {
  readonly nodeId: string;
  readonly dataKey: string;
  readonly label: string;
}

export interface DataDiagnosis {
  readonly nodeId: string;
  readonly branchId: string;
  /** A mensagem da validação, como veio. */
  readonly message: string;
  /** O trecho da condição que cita o dado inexistente. */
  readonly reference: string;
  readonly candidates: readonly DataCandidate[];
}

function isCompatible(type: OfferedType, value: unknown): boolean {
  if (typeof value === 'number') {
    return type === 'number';
  }
  if (typeof value === 'boolean') {
    return type === 'checkbox';
  }
  return type !== 'number' && type !== 'checkbox';
}

interface Candidates {
  readonly graph: Graph;
  readonly nodeId: string;
  readonly value: unknown;
}

function candidatesFor({ graph, nodeId, value }: Candidates): DataCandidate[] {
  const before = upstreamIds({ graph, nodeId });
  return offeredSteps({ graph })
    .filter((step) => before.has(step.nodeId))
    .flatMap((step) =>
      step.data
        .filter((data) => isCompatible(data.type, value))
        .map((data) => ({
          nodeId: step.nodeId,
          dataKey: data.key,
          label: data.label,
        })),
    );
}

/** O código que o `process` dá à condição de ramo que ele não aceita. */
const REFUSED_CONDITION = 'rule-condition';

interface Locating {
  readonly graph: Graph;
  readonly issue: ValidationIssue;
}

function conditionOf({ graph, issue }: Locating): string {
  const node = graph.nodes.find((item) => item.id === issue.nodeId);
  const branch = node?.data.branches?.find((item) => item.id === issue.itemId);
  return branch?.condition ?? '';
}

function diagnosisOf({ graph, issue }: Locating): DataDiagnosis | null {
  const { nodeId, itemId, code, message } = issue;
  const read = readCondition(conditionOf({ graph, issue }));
  if (code !== REFUSED_CONDITION || !nodeId || !itemId || read === undefined) {
    return null;
  }
  const { stepKey, dataKey, value } = read;
  const step = offeredSteps({ graph }).find((item) => item.key === stepKey);
  const found =
    step && findOffered({ graph, nodeId: step.nodeId, dataKey })?.data;
  if (found) {
    return null;
  }
  return {
    nodeId,
    branchId: itemId,
    message,
    reference: `${STEPS_ROOT}.${stepKey}.${dataKey}`,
    candidates: candidatesFor({ graph, nodeId, value }),
  };
}

export interface DiagnoseDataParams {
  readonly document: ProcessDocument;
  readonly issues: readonly ValidationIssue[];
  readonly levelPath?: readonly string[];
}

/** O primeiro problema de condição que cita um dado que não existe, com os dados que podem tomar o lugar dele. */
export function diagnoseData({
  document,
  issues,
  levelPath = [],
}: DiagnoseDataParams): DataDiagnosis | null {
  const graph = graphAt({ root: document.graph, path: levelPath });
  if (graph === undefined) {
    return null;
  }
  for (const issue of issues) {
    const diagnosis = diagnosisOf({ graph, issue });
    if (diagnosis !== null) {
      return diagnosis;
    }
  }
  return null;
}

export interface SwapReferenceParams {
  readonly document: ProcessDocument;
  readonly diagnosis: DataDiagnosis;
  readonly candidate: DataCandidate;
  readonly levelPath?: readonly string[];
}

/** Troca só a referência na condição do ramo; sem nada a trocar, devolve o mesmo `document`. */
export function swapReference({
  document,
  diagnosis,
  candidate,
  levelPath = [],
}: SwapReferenceParams): ProcessDocument {
  const graph = graphAt({ root: document.graph, path: levelPath });
  const step =
    graph &&
    offeredSteps({ graph }).find((item) => item.nodeId === candidate.nodeId);
  if (graph === undefined || step === undefined) {
    return document;
  }
  const replacement = `${STEPS_ROOT}.${step.key}.${candidate.dataKey}`;
  const rewrite = (node: GraphNode): GraphNode => {
    if (node.id !== diagnosis.nodeId) {
      return node;
    }
    const branches = node.data.branches?.map((branch) =>
      branch.id === diagnosis.branchId
        ? {
            ...branch,
            condition: branch.condition?.replace(
              diagnosis.reference,
              replacement,
            ),
          }
        : branch,
    );
    return { ...node, data: { ...node.data, branches } };
  };
  const after = { ...graph, nodes: graph.nodes.map(rewrite) };
  return withLevel({ document, levelPath, before: graph, after });
}

export interface MissingDataParams {
  readonly document: ProcessDocument;
  readonly issues: readonly ProcessIssue[];
  readonly levelPath: readonly string[];
}

/** Há erros e todos são de dado inexistente em condição, que a simulação ajuda a corrigir. */
export function onlyMissingData({
  document,
  issues,
  levelPath,
}: MissingDataParams): boolean {
  const errors = issues.filter((issue) => issue.severity === 'error');
  return (
    errors.length > 0 &&
    errors.every((issue) => {
      const asked: ValidationIssue = {
        ...issue,
        code: REFUSED_CONDITION,
        itemId: issue.branchId ?? issue.itemId,
      };
      const found = diagnoseData({ document, issues: [asked], levelPath });
      return found !== null;
    })
  );
}
