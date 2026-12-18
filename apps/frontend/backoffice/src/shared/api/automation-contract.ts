import { isRecord } from '@/shared/process/stored-values';

/**
 * A definição de uma automação como o serviço `board` a recebe e devolve. No gatilho `schedule`, `intervalSeconds` é o
 * intervalo (de 60 a 2678400 segundos) e `sourceColumnId` é a coluna cujos cartões recebem as ações a cada disparo.
 */
export interface AutomationTriggerData {
  readonly kind: string;
  readonly type: string | null;
  readonly version: number | null;
  readonly intervalSeconds: number | null;
  readonly sourceColumnId: string | null;
}

/** A referência de uma ação: a coluna, a pessoa ou a etiqueta que ela usa (`fixed`, `done`, `parent_assignee` etc.). */
export interface AutomationRefData {
  readonly kind: string;
  readonly id: string | null;
}

/** Uma ação da automação, na ordem em que roda. Os campos que cada `type` não usa ficam vazios. */
export interface AutomationActionData {
  readonly type: string;
  readonly subject: string | null;
  readonly field: string | null;
  readonly value: string | null;
  readonly target: AutomationRefData | null;
}

/** A definição que o painel envia: a mesma forma do `AutomationBody` do serviço. */
export interface AutomationDefinitionData {
  readonly name: string;
  readonly enabled: boolean;
  readonly trigger: AutomationTriggerData;
  readonly condition: string | null;
  readonly actions: readonly AutomationActionData[];
}

export interface AutomationData extends AutomationDefinitionData {
  readonly id: string;
  readonly boardId: string;
  readonly createdAt: string | null;
  readonly createdBy: string | null;
  readonly updatedAt: string | null;
  readonly updatedBy: string | null;
}

export interface AutomationTemplateData {
  readonly key: string;
  readonly name: string;
  readonly description: string;
  readonly definition: AutomationDefinitionData;
}

/** Um passo do plano do teste a seco: a posição da ação e o tipo dela. */
export interface PlannedActionData {
  readonly index: number;
  readonly kind: string;
}

/** O resultado do teste a seco: se a automação rodaria, o motivo e o plano. Nada é gravado. */
export interface AutomationRunResultData {
  readonly wouldRun: boolean;
  readonly reason: string | null;
  readonly plan: readonly PlannedActionData[];
}

/** O cartão de exemplo do teste a seco, como o serviço o espera. */
export interface SampleCardData {
  readonly id: string;
  readonly column: string;
  readonly assignee: string;
  readonly parent: string;
  readonly due: string;
  readonly labels: readonly string[];
  readonly fields: Readonly<Record<string, string>>;
  /** Campos opcionais: o painel só os envia quando a pessoa os preencheu. */
  readonly title?: string;
  readonly siblingsTotal?: number;
  readonly siblingsDone?: number;
}

export interface AutomationTestData {
  readonly type: string;
  readonly version: number;
  readonly card: SampleCardData;
  /** ISO-8601 em UTC, como `2026-12-17T12:00:00Z`; só existe na agenda. */
  readonly instant?: string;
  /** A causa do fechamento do processo, como `completed`; só existe no `run.closed`. */
  readonly cause?: string;
}

function textOrNull(value: unknown): string | null {
  return typeof value === 'string' ? value : null;
}

function numberOrNull(value: unknown): number | null {
  return typeof value === 'number' && Number.isFinite(value) ? value : null;
}

function readRef(value: unknown): AutomationRefData | null {
  if (!isRecord(value) || typeof value.kind !== 'string') {
    return null;
  }
  return { kind: value.kind, id: textOrNull(value.id) };
}

function readTrigger(value: unknown): AutomationTriggerData | null {
  if (!isRecord(value) || typeof value.kind !== 'string') {
    return null;
  }
  return {
    kind: value.kind,
    type: textOrNull(value.type),
    version: numberOrNull(value.version),
    intervalSeconds: numberOrNull(value.intervalSeconds),
    sourceColumnId: textOrNull(value.sourceColumnId),
  };
}

function readAction(value: unknown): AutomationActionData | null {
  if (!isRecord(value) || typeof value.type !== 'string') {
    return null;
  }
  const target = value.target === undefined ? null : readRef(value.target);
  if (value.target !== undefined && value.target !== null && target === null) {
    return null;
  }
  return {
    type: value.type,
    subject: textOrNull(value.subject),
    field: textOrNull(value.field),
    value: textOrNull(value.value),
    target,
  };
}

function readActions(value: unknown): AutomationActionData[] | null {
  if (!Array.isArray(value)) {
    return null;
  }
  const actions: AutomationActionData[] = [];
  for (const item of value) {
    const action = readAction(item);
    if (action === null) {
      return null;
    }
    actions.push(action);
  }
  return actions;
}

function readDefinitionFields(
  value: Record<string, unknown>,
): AutomationDefinitionData | null {
  const trigger = readTrigger(value.trigger);
  const actions = readActions(value.actions);
  if (
    typeof value.name !== 'string' ||
    typeof value.enabled !== 'boolean' ||
    trigger === null ||
    actions === null
  ) {
    return null;
  }
  return {
    name: value.name,
    enabled: value.enabled,
    trigger,
    condition: textOrNull(value.condition),
    actions,
  };
}

/** Lê uma automação do corpo de resposta; `null` quando o corpo não traz a forma do contrato. */
export function toAutomation(body: unknown): AutomationData | null {
  if (!isRecord(body) || typeof body.id !== 'string') {
    return null;
  }
  if (typeof body.boardId !== 'string') {
    return null;
  }
  const definition = readDefinitionFields(body);
  if (definition === null) {
    return null;
  }
  return {
    ...definition,
    id: body.id,
    boardId: body.boardId,
    createdAt: textOrNull(body.createdAt),
    createdBy: textOrNull(body.createdBy),
    updatedAt: textOrNull(body.updatedAt),
    updatedBy: textOrNull(body.updatedBy),
  };
}

/** Lê a lista de automações do quadro; `null` quando o corpo não é `{ items: [...] }`. */
export function toAutomations(body: unknown): AutomationData[] | null {
  if (!isRecord(body) || !Array.isArray(body.items)) {
    return null;
  }
  const items: AutomationData[] = [];
  for (const item of body.items) {
    const automation = toAutomation(item);
    if (automation === null) {
      return null;
    }
    items.push(automation);
  }
  return items;
}

/** Lê os modelos de automação; `null` quando o corpo não é `{ items: [...] }` com a forma do contrato. */
export function toTemplates(body: unknown): AutomationTemplateData[] | null {
  if (!isRecord(body) || !Array.isArray(body.items)) {
    return null;
  }
  const templates: AutomationTemplateData[] = [];
  for (const item of body.items) {
    if (!isRecord(item) || typeof item.key !== 'string') {
      return null;
    }
    const definition = isRecord(item.definition)
      ? readDefinitionFields(item.definition)
      : null;
    if (
      typeof item.name !== 'string' ||
      typeof item.description !== 'string' ||
      definition === null
    ) {
      return null;
    }
    templates.push({
      key: item.key,
      name: item.name,
      description: item.description,
      definition,
    });
  }
  return templates;
}

/** Lê o resultado do teste a seco; `null` quando o corpo não traz a forma do contrato. */
export function toRunResult(body: unknown): AutomationRunResultData | null {
  if (!isRecord(body) || typeof body.wouldRun !== 'boolean') {
    return null;
  }
  if (!Array.isArray(body.plan)) {
    return null;
  }
  const plan: PlannedActionData[] = [];
  for (const step of body.plan) {
    if (
      !isRecord(step) ||
      typeof step.index !== 'number' ||
      typeof step.kind !== 'string'
    ) {
      return null;
    }
    plan.push({ index: step.index, kind: step.kind });
  }
  return {
    wouldRun: body.wouldRun,
    reason: textOrNull(body.reason),
    plan,
  };
}
