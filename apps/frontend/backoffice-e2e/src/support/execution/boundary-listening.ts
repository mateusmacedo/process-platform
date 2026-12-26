import { isAdHoc } from './ad-hoc-activations';
import { type BoundaryTrigger, triggerOf } from './boundary-triggers';
import type {
  ActivationRecord,
  BoundaryClockRecord,
  ExceptionRecord,
  JsonObject,
} from './records';
import { boundariesOf, exceptionOf } from './step-forms';
import { type GraphNode, nodeAt } from './step-graph';
import { documentOf, type RunAt } from './task-opening';

const STEP_REF_SEPARATOR = '/';

export interface BoundaryAt extends RunAt {
  /** O endereço da atividade em que a borda está presa. */
  readonly step: string;
}

/** Uma borda ativa: a de tempo, com o relógio que corre. */
export interface ArmedBoundary {
  readonly step: string;
  readonly node: GraphNode;
  readonly exception: ExceptionRecord;
  readonly trigger: BoundaryTrigger;
  readonly clock?: BoundaryClockRecord;
}

/** As bordas ativas da atividade, na ordem do desenho; a de tempo só com o relógio dela correndo, como no `run`. */
export function armedOn({
  world,
  run,
  step,
}: BoundaryAt): readonly ArmedBoundary[] {
  const at = nodeAt({ document: documentOf({ world, run }), step });
  const armed: ArmedBoundary[] = [];
  for (const node of boundariesOf(at)) {
    const trigger = triggerOf(node);
    const clock = run.boundaryClocks?.find(
      (candidate) => candidate.step === step && candidate.boundary === node.id,
    );
    if (trigger !== 'timer' || clock !== undefined) {
      armed.push({ step, node, exception: exceptionOf(node), trigger, clock });
    }
  }
  return armed;
}

/** O endereço da etapa e o de cada bloco que a contém, de dentro para fora. */
export function levelsOf(step: string): readonly string[] {
  const ids = step.split(STEP_REF_SEPARATOR);
  return ids.map((_, depth) =>
    ids.slice(0, ids.length - depth).join(STEP_REF_SEPARATOR),
  );
}

/** Se a etapa é a atividade ou está dentro dela. */
export function isWithin(step: string, activity: string): boolean {
  return levelsOf(step).includes(activity);
}

/** Uma borda ativa no formato do `RunBoundary` do `run`. */
function boundaryView(armed: ArmedBoundary): JsonObject {
  const { step, exception, trigger, clock } = armed;
  return {
    step,
    ...exception,
    trigger,
    dueAt: clock?.dueAt ?? null,
    occurrence: clock?.occurrence ?? null,
    occurrences: clock?.occurrences ?? null,
  };
}

interface ActivationAt extends RunAt {
  readonly activation: ActivationRecord;
}

/** WHY: o caminho que parou num erro sem captura já deixou a atividade, e as bordas dela não escutam mais. */
function hasLeft({ world, run, activation }: ActivationAt): boolean {
  const { incidentId } = activation;
  return (
    incidentId !== undefined &&
    world.incident({ runId: run.runId, incidentId }).cause === 'unhandled-error'
  );
}

/**
 * As bordas da etapa em curso; no "para cada", só o item aberto há mais tempo as traz. A atividade avulsa não está no
 * desenho e não tem borda.
 */
export function activationBoundaries(at: ActivationAt): readonly JsonObject[] {
  const { world, run, activation } = at;
  const { step } = activation;
  const listener = run.activations.find(
    (candidate) =>
      candidate.step === step && candidate.compensationOf === undefined,
  );
  if (isAdHoc(activation) || listener !== activation || hasLeft(at)) {
    return [];
  }
  return armedOn({ world, run, step }).map(boundaryView);
}

/** As bordas dos blocos que contêm as etapas em curso, sem repetir o bloco. */
export function blockBoundaries({ world, run }: RunAt): readonly JsonObject[] {
  const blocks = new Set<string>();
  for (const { step, compensationOf } of run.activations) {
    const [, ...containing] =
      compensationOf === undefined ? levelsOf(step) : [];
    for (const block of containing) {
      blocks.add(block);
    }
  }
  const views: JsonObject[] = [];
  for (const step of blocks) {
    views.push(...armedOn({ world, run, step }).map(boundaryView));
  }
  return views;
}
