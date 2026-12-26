import type { GraphNode } from './step-graph';

/** O gatilho de uma borda, como o `run` o devolve em `RunBoundary`. */
export type BoundaryTrigger =
  | 'timer'
  | 'message'
  | 'signal'
  | 'error'
  | 'escalation';

interface EventDefinition {
  readonly type?: unknown;
  readonly errorRef?: unknown;
}

/** WHY: a borda com mais de um gatilho mostra um só, e o `run` o escolhe nesta ordem. */
const TRIGGER_ORDER: readonly BoundaryTrigger[] = [
  'timer',
  'message',
  'signal',
  'escalation',
];

const FIRES_ALONE: readonly BoundaryTrigger[] = ['timer', 'message', 'signal'];

function definitionsOf(boundary: GraphNode): readonly EventDefinition[] {
  const { eventDefinitions } = boundary.data;
  return Array.isArray(eventDefinitions) ? eventDefinitions : [];
}

function waitsFor(boundary: GraphNode, trigger: BoundaryTrigger): boolean {
  return definitionsOf(boundary).some(({ type }) => type === trigger);
}

/** O gatilho da borda; o `run` devolve como `error` a que não tem definição. */
export function triggerOf(boundary: GraphNode): BoundaryTrigger {
  return (
    TRIGGER_ORDER.find((trigger) => waitsFor(boundary, trigger)) ?? 'error'
  );
}

/** Se a pessoa aciona a borda pela tarefa: sem definição, de erro ou de escalação. */
export function raisedByPerson(boundary: GraphNode): boolean {
  return !FIRES_ALONE.some((trigger) => waitsFor(boundary, trigger));
}

/** Se a borda aceita qualquer código de erro: sem definição nenhuma, ou com uma de erro que não aponta um. */
export function catchesAnyError(boundary: GraphNode): boolean {
  const definitions = definitionsOf(boundary);
  return (
    definitions.length === 0 ||
    definitions.some(
      ({ type, errorRef }) => type === 'error' && errorRef === undefined,
    )
  );
}

/** Os ids dos erros que a borda aponta, na ordem do desenho. */
export function errorRefsOf(boundary: GraphNode): readonly unknown[] {
  return definitionsOf(boundary)
    .filter(({ type, errorRef }) => type === 'error' && errorRef !== undefined)
    .map(({ errorRef }) => errorRef);
}
