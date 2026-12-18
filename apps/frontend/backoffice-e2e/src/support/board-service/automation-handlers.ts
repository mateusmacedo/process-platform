import { notFound, ServiceRefusal } from '../service-refusal';
import { AUTOMATION_TEMPLATES } from './automations';
import {
  type BoardAnswer,
  type BoardRequest,
  boardOfPath,
  expectRevision,
  type HandlerTable,
  newId,
  refuseInput,
} from './handler';
import type { AutomationRecord, JsonObject } from './records';

const OK = 200;
const CREATED = 201;
const NO_CONTENT = 204;
const UNPROCESSABLE = 422;
const NAME_MAX_LENGTH = 80;
/** Os eventos que o `board` aceita no gatilho, como `AutomationTrigger.KNOWN_EVENTS`. */
const KNOWN_EVENTS: readonly string[] = [
  'card.created.v1',
  'card.moved.v1',
  'card.archived.v1',
  'task.decided.v1',
  'run.closed.v1',
];
const INSTANT_FORMAT = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(\.\d+)?Z$/;

function isInstant(value: unknown): boolean {
  return (
    typeof value === 'string' &&
    INSTANT_FORMAT.test(value) &&
    !Number.isNaN(Date.parse(value))
  );
}

/** O corpo do teste a seco recusado como o `board` recusa: contagem negativa, irmãos concluídos acima do total e instante fora de ISO-8601 em UTC. */
function refuseInvalidSample(sample: JsonObject): void {
  const card: JsonObject = isObject(sample.card) ? sample.card : {};
  const total = card.siblingsTotal;
  const done = card.siblingsDone;
  if (
    (typeof total === 'number' && total < 0) ||
    (typeof done === 'number' && done < 0)
  ) {
    refuseInput('A contagem de irmãos não pode ser negativa.');
  }
  if (typeof total === 'number' && typeof done === 'number' && done > total) {
    refuseInput('Os irmãos concluídos não podem passar do total.');
  }
  if (sample.instant !== undefined && !isInstant(sample.instant)) {
    refuseInput(
      'O instante precisa ser ISO-8601 em UTC, como 2026-12-17T12:00:00Z.',
    );
  }
}
const ACTION_TYPES: readonly string[] = [
  'move_card',
  'assign_card',
  'add_label',
  'set_field',
  'start_process',
];

interface FieldRefusal {
  readonly name: string;
  readonly message: string;
}

function refuseFields(fields: readonly FieldRefusal[]): never {
  throw new ServiceRefusal({
    status: UNPROCESSABLE,
    code: 'automation_invalid',
    message: 'A automação não confere com o quadro.',
    details: { fields },
  });
}

function isObject(value: unknown): value is JsonObject {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

/** O corpo que a definição de uma automação traz, já conferido com as regras que a tela pode mostrar. */
interface Definition {
  readonly name: string;
  readonly enabled: boolean;
  readonly trigger: JsonObject;
  readonly condition?: string;
  readonly actions: readonly JsonObject[];
}

function triggerFields(body: JsonObject): {
  readonly trigger: JsonObject;
  readonly fields: FieldRefusal[];
} {
  const trigger = isObject(body.trigger) ? body.trigger : {};
  const event = `${String(trigger.type)}.v${String(trigger.version)}`;
  if (trigger.kind !== 'event' || !KNOWN_EVENTS.includes(event)) {
    return {
      trigger,
      fields: [{ name: 'trigger', message: `Gatilho desconhecido: ${event}.` }],
    };
  }
  return {
    trigger: { kind: 'event', type: trigger.type, version: trigger.version },
    fields: [],
  };
}

function actionFields(actions: readonly unknown[]): FieldRefusal[] {
  const fields: FieldRefusal[] = [];
  actions.forEach((action, index) => {
    const type = isObject(action) ? action.type : undefined;
    if (typeof type !== 'string' || !ACTION_TYPES.includes(type)) {
      fields.push({
        name: `actions[${index}].type`,
        message: 'Tipo de ação desconhecido.',
      });
    }
  });
  return fields;
}

function nameFields(name: string): FieldRefusal[] {
  if (name === '') {
    return [{ name: 'name', message: 'O nome da automação é obrigatório.' }];
  }
  if (name.length > NAME_MAX_LENGTH) {
    return [
      {
        name: 'name',
        message: `O nome tem no máximo ${NAME_MAX_LENGTH} caracteres.`,
      },
    ];
  }
  return [];
}

/** Confere a definição do corpo e devolve a forma que o `board` grava; recusa com `422 automation_invalid`. */
function definitionOf(body: unknown): Definition {
  const json: JsonObject = isObject(body) ? body : {};
  const name = typeof json.name === 'string' ? json.name.trim() : '';
  const actions = Array.isArray(json.actions) ? json.actions : [];
  const trigger = triggerFields(json);
  const fields: FieldRefusal[] = [...nameFields(name), ...trigger.fields];
  if (actions.length === 0) {
    fields.push({ name: 'actions', message: 'Escolha pelo menos uma ação.' });
  }
  fields.push(...actionFields(actions));
  if (fields.length > 0) {
    refuseFields(fields);
  }
  const condition =
    typeof json.condition === 'string' ? json.condition : undefined;
  return {
    name,
    enabled: json.enabled !== false,
    trigger: trigger.trigger,
    ...(condition === undefined ? {} : { condition }),
    actions: actions as readonly JsonObject[],
  };
}

/** O nome da automação não pode repetir o de outra do mesmo quadro, sem diferença de maiúsculas. */
function refuseDuplicateName({
  request,
  boardId,
  name,
  selfId,
}: {
  readonly request: BoardRequest;
  readonly boardId: string;
  readonly name: string;
  readonly selfId?: string;
}): void {
  const key = name.toLowerCase();
  const taken = request.world
    .automationsOf(boardId)
    .some(
      (automation) =>
        automation.id !== selfId && automation.name.toLowerCase() === key,
    );
  if (taken) {
    refuseFields([
      {
        name: 'name',
        message: 'Já existe uma automação com esse nome neste quadro.',
      },
    ]);
  }
}

/** A automação como a API a devolve: a definição gravada e os campos de autoria e revisão, sem as chaves vazias. */
function viewOf(automation: AutomationRecord): JsonObject {
  const { condition, ...rest } = automation;
  return condition === undefined ? { ...rest } : { ...rest, condition };
}

function automationAnswer(
  automation: AutomationRecord,
  status: number,
): BoardAnswer {
  return { status, body: viewOf(automation), revision: automation.revision };
}

function automationOfPath(request: BoardRequest): AutomationRecord {
  const board = boardOfPath(request);
  const found = request.world
    .automationsOf(board.id)
    .find((automation) => automation.id === request.params.automationId);
  if (found === undefined) {
    throw notFound('Automação não encontrada.');
  }
  return found;
}

function listAutomations(request: BoardRequest): BoardAnswer {
  const board = boardOfPath(request);
  const items = request.world.automationsOf(board.id).map(viewOf);
  return { status: OK, body: { items } };
}

/** Recusa a gravação (criação ou edição) com o motivo que o teste deixou pronto; vale uma vez. */
function refuseRejectedSave(request: BoardRequest): void {
  const rejected = request.world.takeAutomationRejection();
  if (rejected !== null) {
    refuseFields(rejected);
  }
}

function createAutomation(request: BoardRequest): BoardAnswer {
  const { world } = request;
  const board = boardOfPath(request);
  const definition = definitionOf(request.body);
  refuseRejectedSave(request);
  refuseDuplicateName({ request, boardId: board.id, name: definition.name });
  const at = new Date().toISOString();
  const automation: AutomationRecord = {
    ...definition,
    id: newId('aut'),
    boardId: board.id,
    revision: 1,
    createdAt: at,
    createdBy: world.actor,
    updatedAt: at,
    updatedBy: world.actor,
  };
  world.saveAutomation(automation);
  return automationAnswer(automation, CREATED);
}

function readAutomation(request: BoardRequest): BoardAnswer {
  return automationAnswer(automationOfPath(request), OK);
}

function changeAutomation(request: BoardRequest): BoardAnswer {
  const { world } = request;
  const current = automationOfPath(request);
  expectRevision({ request, current: current.revision });
  const definition = definitionOf(request.body);
  refuseRejectedSave(request);
  refuseDuplicateName({
    request,
    boardId: current.boardId,
    name: definition.name,
    selfId: current.id,
  });
  const changed: AutomationRecord = {
    id: current.id,
    boardId: current.boardId,
    createdAt: current.createdAt,
    createdBy: current.createdBy,
    ...definition,
    revision: current.revision + 1,
    updatedAt: new Date().toISOString(),
    updatedBy: world.actor,
  };
  world.saveAutomation(changed);
  return automationAnswer(changed, OK);
}

function removeAutomation(request: BoardRequest): BoardAnswer {
  const current = automationOfPath(request);
  expectRevision({ request, current: current.revision });
  request.world.removeAutomation(current.id);
  return { status: NO_CONTENT };
}

/**
 * O teste a seco: a automação roda quando está ligada e o evento de exemplo é o gatilho dela. A condição não é
 * avaliada aqui (o CEL fica no `process`/`board` de verdade); o simulado diz que o gatilho bate e lista as ações.
 */
function testAutomation(request: BoardRequest): BoardAnswer {
  const automation = automationOfPath(request);
  const sample = isObject(request.body) ? request.body : {};
  refuseInvalidSample(sample);
  const trigger = automation.trigger;
  if (!automation.enabled) {
    return {
      status: OK,
      body: {
        wouldRun: false,
        reason: 'A automação está desligada.',
        plan: [],
      },
    };
  }
  if (trigger.type !== sample.type || trigger.version !== sample.version) {
    return {
      status: OK,
      body: {
        wouldRun: false,
        reason: 'O evento não é o gatilho da automação.',
        plan: [],
      },
    };
  }
  const plan = automation.actions.map((action, index) => ({
    index,
    kind: action.type,
  }));
  return { status: OK, body: { wouldRun: true, plan } };
}

function listTemplates(): BoardAnswer {
  return { status: OK, body: { items: AUTOMATION_TEMPLATES } };
}

/** Quantas execuções cabem numa página do histórico. */
const EXECUTION_PAGE_SIZE = 5;

/** O cursor é a posição da primeira execução da página; sem ele, a página começa no mais recente. */
function executionCursor(cursor: string | null): number {
  if (cursor === null) {
    return 0;
  }
  if (!/^\d+$/.test(cursor)) {
    refuseInput('Cursor inválido.');
  }
  return Number(cursor);
}

/** Uma página do histórico de execuções, do mais recente ao mais antigo, com o cursor da página seguinte. */
function listExecutions(request: BoardRequest): BoardAnswer {
  const automation = automationOfPath(request);
  const start = executionCursor(request.query.get('cursor'));
  const history = request.world.automationExecutionsOf(automation.id);
  const end = start + EXECUTION_PAGE_SIZE;
  return {
    status: OK,
    body: {
      items: history.slice(start, end),
      nextCursor: end < history.length ? String(end) : null,
    },
  };
}

/** Os handlers das automações do quadro e dos modelos, nas operações do contrato do `board`. */
export const AUTOMATION_HANDLERS: HandlerTable = {
  'get /automation-templates': listTemplates,
  'get /boards/{boardId}/automations': listAutomations,
  'post /boards/{boardId}/automations': createAutomation,
  'get /boards/{boardId}/automations/{automationId}': readAutomation,
  'patch /boards/{boardId}/automations/{automationId}': changeAutomation,
  'delete /boards/{boardId}/automations/{automationId}': removeAutomation,
  'post /boards/{boardId}/automations/{automationId}/test-runs': testAutomation,
  'get /boards/{boardId}/automations/{automationId}/executions': listExecutions,
};
