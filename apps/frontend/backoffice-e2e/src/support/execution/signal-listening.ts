import type {
  ActivationRecord,
  JsonObject,
  ListeningRecord,
  RunRecord,
} from './records';
import { exceptionsOf } from './step-forms';
import { type GraphNode, type NodeAt, nodeAt, textOf } from './step-graph';

function recordsOf(value: unknown): readonly JsonObject[] {
  return Array.isArray(value) ? value : [];
}

interface DeclaredSignal {
  readonly document: JsonObject;
  readonly ref: unknown;
}

/** O nome do sinal declarado no desenho; a definição sem sinal escolhido escuta qualquer um, que o `run` diz com `null`. */
function signalNameOf({ document, ref }: DeclaredSignal): string | null {
  if (ref === undefined) {
    return null;
  }
  const declarations = (document.declarations ?? {}) as JsonObject;
  for (const signal of recordsOf(declarations.signals)) {
    if (signal.id === ref) {
      return textOf(signal.name);
    }
  }
  throw new Error(
    `O desenho do e2e cita o sinal ${String(ref)}, que não declara.`,
  );
}

interface CatchingNode {
  readonly document: JsonObject;
  readonly node: GraphNode;
}

/** Os sinais das definições do bloco, sem repetir. */
function caughtSignals({
  document,
  node,
}: CatchingNode): readonly (string | null)[] {
  const caught = new Set<string | null>();
  for (const definition of recordsOf(node.data.eventDefinitions)) {
    if (definition.type === 'signal') {
      caught.add(signalNameOf({ document, ref: definition.signalRef }));
    }
  }
  return [...caught];
}

interface BoundaryListening extends NodeAt {
  readonly document: JsonObject;
  readonly step: string;
}

function boundaryListening({
  document,
  step,
  graph,
  node,
}: BoundaryListening): readonly ListeningRecord[] {
  const listening: ListeningRecord[] = [];
  for (const exception of exceptionsOf({ graph, node })) {
    const boundary = graph.nodes.find(({ id }) => id === exception.id);
    const signals =
      boundary === undefined ? [] : caughtSignals({ document, node: boundary });
    for (const signalName of signals) {
      listening.push({ step, signalName, exception });
    }
  }
  return listening;
}

export interface StopListening {
  /** O desenho da versão publicada em que a execução corre. */
  readonly document: JsonObject;
  readonly activations: readonly ActivationRecord[];
}

/**
 * Os sinais que as etapas abertas na parada escutam, lidos do bloco de cada uma: a espera por evento, pelas definições
 * dela, e as bordas presas à etapa, na ordem do desenho.
 */
export function listeningOf({
  document,
  activations,
}: StopListening): readonly ListeningRecord[] {
  const listening: ListeningRecord[] = [];
  const steps = new Set(activations.map((activation) => activation.step));
  for (const step of steps) {
    const at = nodeAt({ document, step });
    if (at.node.type === 'wait-event') {
      for (const signalName of caughtSignals({ document, node: at.node })) {
        listening.push({ step, signalName, exception: null });
      }
    }
    listening.push(...boundaryListening({ document, step, ...at }));
  }
  return listening;
}

/**
 * O `signalSubscriptions` do `run`: cada escuta da parada pela ativação que ainda está em curso na etapa dela; no "para
 * cada", a do item aberto há mais tempo.
 */
export function signalSubscriptionsOf(run: RunRecord): readonly JsonObject[] {
  const subscriptions: JsonObject[] = [];
  for (const { step, signalName, exception } of run.listening ?? []) {
    const activation = run.activations.find(
      (candidate) =>
        candidate.step === step && candidate.compensationOf === undefined,
    );
    if (activation !== undefined) {
      subscriptions.push({
        activationId: activation.activationId,
        step,
        stepName: activation.stepName,
        signalName,
        exception: exception === null ? null : { ...exception },
      });
    }
  }
  return subscriptions;
}
