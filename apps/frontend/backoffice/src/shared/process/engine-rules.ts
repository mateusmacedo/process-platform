import { depart, type Flow, keep, record, rest } from './engine-flow';
import { exitName, innerPlanOf } from './engine-kinds';
import type { Place } from './engine-places';
import {
  type ExpressionScope,
  evaluateRule,
  evaluateValue,
  expressionScope,
} from './expression';
import {
  isWithin,
  type PlanExit,
  type PlanMapping,
  type StepKind,
} from './plan';
import type { DataValue, RunData, StepValues } from './run-data';

/** Etapas que podem seguir sozinhas pelas condições das saídas. */
const RULE_KINDS: ReadonlySet<StepKind> = new Set([
  'decision',
  'inclusive-split',
]);

/** Observação do motor na escolha que ele fez pelas condições. */
const BY_RULE_TEXT = 'pela regra';
const NO_EXIT_MET = 'Nenhuma condição foi atendida.';
const LEFT_TO_PERSON = 'A escolha ficou com uma pessoa.';

export interface RuleStop {
  readonly flow: Flow;
  readonly place: Place;
}

interface NoticeParams extends RuleStop {
  /** O que a regra não conseguiu fazer, pronto para o histórico. */
  readonly detail: string;
}

/** Registra no histórico o que uma regra não conseguiu fazer. */
function notice(params: NoticeParams): Flow {
  const { flow, place, detail } = params;
  return record({
    flow,
    event: {
      at: flow.at,
      kind: 'rule',
      stepRef: place.stepRef,
      label: place.step.label,
      detail,
    },
  });
}

function scopeOfPlace(params: RuleStop): ExpressionScope {
  const { flow, place } = params;
  return expressionScope({
    level: place.level,
    scope: place.scope,
    data: flow.data,
  });
}

interface MetExits {
  readonly ok: true;
  readonly exits: readonly PlanExit[];
}

interface RuleProblem {
  readonly ok: false;
  readonly detail: string;
}

/** Saídas com a condição atendida, na ordem do desenho; a saída padrão e a sem condição ficam de fora. */
function metExits(params: RuleStop): MetExits | RuleProblem {
  const { flow, place } = params;
  const { step } = place;
  const { expressions } = flow;
  if (expressions === undefined) {
    return { ok: true, exits: [] };
  }
  const scope = scopeOfPlace(params);
  const exits: PlanExit[] = [];
  for (const exit of step.exits) {
    const { condition } = exit;
    if (exit.id === step.defaultExitId || condition === undefined) {
      continue;
    }
    const result = evaluateRule({ expressions, expression: condition, scope });
    if (!result.ok) {
      return { ok: false, detail: `${exitName(exit)}: ${result.message}` };
    }
    if (result.met) {
      exits.push(exit);
    }
  }
  return { ok: true, exits };
}

/**
 * Resolve a decisão automática pelas condições das saídas. A decisão segue pela primeira saída atendida; a inclusiva,
 * por todas as atendidas; sem nenhuma, pela saída padrão. `undefined` quando a etapa não decide sozinha.
 *
 * WHY: quando nenhuma saída serve, ou uma condição não pode ser calculada, a ficha para e a escolha fica com uma
 * pessoa, com o motivo no histórico. Seguir por um caminho qualquer esconderia o erro; travar pararia o processo.
 */
export function decideByRule(params: RuleStop): Flow | undefined {
  const { flow, place } = params;
  const { step } = place;
  const decides =
    step.automatic === true &&
    RULE_KINDS.has(step.kind) &&
    flow.expressions !== undefined;
  if (!decides) {
    return undefined;
  }
  const met = metExits(params);
  if (!met.ok) {
    const detail = `${met.detail} ${LEFT_TO_PERSON}`;
    return rest({ flow: notice({ flow, place, detail }), place });
  }
  const fallback = step.exits.find((exit) => exit.id === step.defaultExitId);
  let chosen = step.kind === 'decision' ? met.exits.slice(0, 1) : met.exits;
  if (chosen.length === 0 && fallback !== undefined) {
    chosen = [fallback];
  }
  if (chosen.length === 0) {
    const detail = `${NO_EXIT_MET} ${LEFT_TO_PERSON}`;
    return rest({ flow: notice({ flow, place, detail }), place });
  }
  const names = chosen.map(exitName).join(', ');
  const logged = record({
    flow,
    event: {
      at: flow.at,
      kind: 'choice',
      stepRef: place.stepRef,
      label: step.label,
      detail: `${names} (${BY_RULE_TEXT})`,
    },
  });
  let next = keep({
    flow: logged,
    stepRef: place.stepRef,
    stepData: { values: {}, exit: names },
  });
  for (const way of chosen) {
    next = depart({ flow: next, place, way });
  }
  return next;
}

interface MappedValues {
  readonly values: StepValues;
  /** Dados que não puderam ser calculados, com o motivo de cada um. */
  readonly problems: readonly string[];
}

interface MapParams {
  readonly flow: Flow;
  readonly mappings: readonly PlanMapping[];
  readonly scope: ExpressionScope;
}

function mapValues(params: MapParams): MappedValues {
  const { flow, mappings, scope } = params;
  const { expressions } = flow;
  const values: Record<string, DataValue> = {};
  const problems: string[] = [];
  if (expressions === undefined) {
    return { values, problems };
  }
  for (const mapping of mappings) {
    const { key, expression } = mapping;
    const result = evaluateValue({ expressions, expression, scope });
    if (result.ok) {
      values[key] = result.value;
    } else {
      problems.push(`${key}: ${result.message}`);
    }
  }
  return { values, problems };
}

interface WithoutInnerParams {
  readonly data: RunData;
  readonly scope: string;
}

/** Dados sem o que as etapas de dentro do subprocesso deixaram numa passagem anterior. */
function withoutInner(params: WithoutInnerParams): RunData {
  const { data, scope } = params;
  const kept: Record<string, RunData[string]> = {};
  for (const [stepRef, stepData] of Object.entries(data)) {
    if (!isWithin({ stepRef, scope })) {
      kept[stepRef] = stepData;
    }
  }
  return kept;
}

/**
 * Prepara os dados do subprocesso que vai começar: calcula as entradas com os dados do nível de fora e apaga o que
 * uma passagem anterior deixou dentro dele, para a nova passagem não ler dado velho.
 */
export function enterWithInputs(params: RuleStop): Flow {
  const { flow, place } = params;
  const mapped = mapValues({
    flow,
    mappings: place.step.dataInputs ?? [],
    scope: scopeOfPlace(params),
  });
  const cleared: Flow = {
    ...flow,
    data: withoutInner({ data: flow.data, scope: place.stepRef }),
  };
  const hasInputs = Object.keys(mapped.values).length > 0;
  const prepared = keep({
    flow: cleared,
    stepRef: place.stepRef,
    stepData: { values: {}, inputs: hasInputs ? mapped.values : undefined },
  });
  if (mapped.problems.length === 0) {
    return prepared;
  }
  const detail = `Entradas não calculadas. ${mapped.problems.join(' ')}`;
  return notice({ flow: prepared, place, detail });
}

/** Calcula as saídas do subprocesso que terminou, com os dados de dentro dele, e as deixa para o nível de fora. */
export function leaveWithOutputs(params: RuleStop): Flow {
  const { flow, place } = params;
  const inner = innerPlanOf(place.step);
  const mappings = place.step.dataOutputs ?? [];
  if (inner === undefined || mappings.length === 0) {
    return flow;
  }
  const scope = expressionScope({
    level: inner,
    scope: place.stepRef,
    data: flow.data,
  });
  const mapped = mapValues({ flow, mappings, scope });
  const left = keep({
    flow,
    stepRef: place.stepRef,
    stepData: {
      values: mapped.values,
      inputs: flow.data[place.stepRef]?.inputs,
    },
  });
  if (mapped.problems.length === 0) {
    return left;
  }
  const detail = `Saídas não calculadas. ${mapped.problems.join(' ')}`;
  return notice({ flow: left, place, detail });
}
