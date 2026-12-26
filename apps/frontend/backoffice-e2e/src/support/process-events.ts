/** Apoio dos specs de escalações e sinais: o rascunho semeado e a simulação de uma etapa aberta. */
import { initialProcess } from './process-documents';
import type {
  SimulationBody,
  SimulationRequest,
} from './process-service/records';

export const EVENT_STEP = { step: 'task-1', name: 'Primeira etapa' };
/** O token com que a simulação abre a etapa. */
export const TOKEN = 'token-task-1';
const NO_TIMES = { dueIn: null, deadline: null, duration: null, until: null };

/** O processo da base com as declarações e os blocos dados, sem versão publicada. */
export function processWithEvents(
  declarations: Readonly<Record<string, unknown>>,
  blocks: readonly Readonly<Record<string, unknown>>[] = [],
) {
  const seed = initialProcess();
  const graph = seed.draft.graph as {
    readonly nodes: readonly unknown[];
    readonly edges: readonly unknown[];
  };
  const draft = {
    ...seed.draft,
    declarations: {
      typeLanguage: 'https://json-schema.org/draft/2020-12/schema',
      itemDefinitions: [],
      errors: [],
      eventDefinitions: [],
      ...declarations,
    },
    graph: { ...graph, nodes: [...graph.nodes, ...blocks] },
  };
  return { ...seed, draft, versions: [] };
}

interface DraftGraph {
  readonly nodes: readonly Readonly<Record<string, unknown>>[];
  readonly edges: readonly unknown[];
}

interface SeedWithDraft {
  readonly draft: Readonly<Record<string, unknown>>;
}

interface StepKindChange<Seed extends SeedWithDraft> {
  readonly seed: Seed;
  /** O tipo do bloco no documento, como `automated-task` ou `subprocess`. */
  readonly kind: string;
}

/**
 * A "Primeira etapa" da base com outro tipo de bloco. A Etapa sem papel não aceita evento de borda; a tarefa
 * automatizada e o subprocesso aceitam.
 */
export function withStepKind<Seed extends SeedWithDraft>({
  seed,
  kind,
}: StepKindChange<Seed>): Seed {
  const graph = seed.draft.graph as DraftGraph;
  const nodes = graph.nodes.map((node) =>
    node.id === EVENT_STEP.step ? { ...node, type: kind } : node,
  );
  return { ...seed, draft: { ...seed.draft, graph: { ...graph, nodes } } };
}

interface OpenStepSimulation {
  readonly kind: string;
  /** O que a trilha traz depois de abrir a etapa. */
  readonly opened?: readonly Readonly<Record<string, unknown>>[];
  /** O que a trilha ganha com a resposta da pessoa. */
  readonly answered: readonly Readonly<Record<string, unknown>>[];
  /** Os relógios das bordas de tempo da etapa aberta. */
  readonly boundaryTimers?: readonly Readonly<Record<string, unknown>>[];
}

/** A etapa aberta e, dada a primeira resposta, o fim da simulação com o que ela causou. */
export function openStepSimulation({
  kind,
  opened = [],
  answered,
  boundaryTimers = [],
}: OpenStepSimulation) {
  const trail = [
    { type: 'process-started' },
    {
      ...EVENT_STEP,
      type: 'step-opened',
      token: TOKEN,
      kind,
      waiting: 'activity',
    },
    ...opened,
  ];
  const running: SimulationBody = {
    status: 'running',
    finished: false,
    outcome: null,
    applied: 0,
    trail,
    open: [
      {
        ...EVENT_STEP,
        token: TOKEN,
        kind,
        within: [],
        state: 'pending',
        waiting: 'activity',
        resolution: null,
        choices: [],
        multiple: false,
        exceptions: [],
        boundaryTimers,
        fields: [],
        initialValues: {},
        role: null,
        times: NO_TIMES,
      },
    ],
    states: { [EVENT_STEP.step]: 'active' },
    takenExits: [],
    data: {},
    issues: [],
    correlations: [],
  };
  const done: SimulationBody = {
    ...running,
    status: 'completed',
    finished: true,
    outcome: { kind: 'completed', label: 'Concluído' },
    applied: 1,
    trail: [...trail, ...answered],
    open: [],
    states: { [EVENT_STEP.step]: 'done' },
  };
  return ({ answers }: SimulationRequest): SimulationBody =>
    Array.isArray(answers) && answers.length > 0 ? done : running;
}
