import { ServiceRefusal } from '../service-refusal';
import { triggerOfRequest } from './binding-trigger';
import { addBindingVersion, currentBindings } from './bindings';
import {
  type BoardAnswer,
  type BoardRequest,
  boardOfPath,
  bodyOf,
  type HandlerTable,
  type RequestBody,
} from './handler';
import type {
  AutomatedMoveAtCapacity,
  BindingRecord,
  BindingTriggerRecord,
  BoardRecord,
  JsonObject,
  ManualColumnChanges,
  MilestoneRecord,
} from './records';
import { bindingView } from './views';

const OK = 200;
const NOT_FOUND = 404;
const PRECONDITION_FAILED = 412;
const UNPROCESSABLE = 422;

function bindingAnswer(binding: BindingRecord): BoardAnswer {
  return { status: OK, body: bindingView(binding), revision: binding.version };
}

interface BindingKeyOf {
  readonly board: BoardRecord;
  readonly bindingKey: string;
}

/** A cabeça da chave no quadro: a versão em vigor, em uso ou removida; `undefined` para a chave que nunca existiu. */
function headOf({
  board,
  bindingKey,
}: BindingKeyOf): BindingRecord | undefined {
  let head: BindingRecord | undefined;
  for (const binding of board.bindings) {
    if (binding.bindingKey === bindingKey) {
      head = binding;
    }
  }
  return head;
}

/** A versão que o `If-Match` precisa trazer: a em uso, ou `0` sem vínculo em uso (o novo e o removido). */
function versionInUse(head: BindingRecord | undefined): number {
  return head?.active === true ? head.version : 0;
}

interface VersionCheck {
  readonly request: BoardRequest;
  /** A versão em uso, que o `If-Match` precisa trazer. */
  readonly expected: number;
}

function requireVersion({ request, expected }: VersionCheck): void {
  if (request.ifMatch !== null && request.ifMatch !== expected) {
    throw new ServiceRefusal({
      status: PRECONDITION_FAILED,
      code: 'precondition_failed',
      message: 'O vínculo mudou desde a leitura.',
    });
  }
}

function refuseBinding(message: string): never {
  throw new ServiceRefusal({
    status: UNPROCESSABLE,
    code: 'binding_invalid',
    message,
  });
}

/** NOTE: as ocorrências só vêm na lista, como no `board`; a resposta da ativação não as traz. */
function listBindings(request: BoardRequest): BoardAnswer {
  const board = boardOfPath(request);
  const items = currentBindings(board).map((binding) => ({
    ...bindingView(binding),
    ...(binding.occurrences === undefined
      ? {}
      : { occurrences: binding.occurrences }),
  }));
  return { status: OK, body: { items } };
}

function listOf(value: unknown): readonly unknown[] {
  return Array.isArray(value) ? value : [];
}

function milestonesOf(body: RequestBody): MilestoneRecord[] {
  const milestones: MilestoneRecord[] = [];
  for (const entry of listOf(body.json.milestones)) {
    const fields = (entry ?? {}) as JsonObject;
    milestones.push({
      milestone: String(fields.milestone),
      columnId: String(fields.columnId),
    });
  }
  return milestones;
}

function textsOf(value: unknown): string[] {
  return listOf(value).map(String);
}

/** WHY: o pedido sem a opção da coluna cheia vale `exceed`, como no `board`, que lê assim as versões gravadas antes dela. */
function moveAtCapacityOf(body: RequestBody): AutomatedMoveAtCapacity {
  return body.text('onAutomatedMoveAtCapacity') === 'wait' ? 'wait' : 'exceed';
}

/** O que o pedido de ativação define; a versão, o autor e o momento são do `board`. */
interface BindingTerms {
  readonly trigger: BindingTriggerRecord;
  readonly processId: string;
  readonly processVersion: number;
  readonly milestones: readonly MilestoneRecord[];
  readonly guardedColumnIds: readonly string[];
  readonly manualColumnChangesDuringRun: ManualColumnChanges;
  readonly onAutomatedMoveAtCapacity: AutomatedMoveAtCapacity;
}

interface TermsRead {
  readonly request: BoardRequest;
  readonly board: BoardRecord;
}

/** Os termos do pedido, com as colunas conferidas no quadro, como a ativação do `board` confere. */
function termsOf({ request, board }: TermsRead): BindingTerms {
  const body = bodyOf(request);
  const columnId = body.requiredText('triggerColumnId');
  const columnIds = new Set(board.columns.map((column) => column.id));
  if (!columnIds.has(columnId)) {
    refuseBinding('A coluna de início não existe no quadro.');
  }
  const manual: ManualColumnChanges =
    body.text('manualColumnChangesDuringRun') === 'blocked'
      ? 'blocked'
      : 'allowed';
  return {
    trigger: triggerOfRequest({
      world: request.world,
      body,
      bindingKey: request.params.bindingKey,
    }),
    processId: body.requiredText('processId'),
    processVersion: Number(body.json.processVersion),
    milestones: milestonesOf(body),
    guardedColumnIds: textsOf(body.json.guardedColumnIds),
    manualColumnChangesDuringRun: manual,
    onAutomatedMoveAtCapacity: moveAtCapacityOf(body),
  };
}

function termsOfBinding(binding: BindingRecord): BindingTerms {
  return {
    trigger: binding.trigger,
    processId: binding.processId,
    processVersion: binding.processVersion,
    milestones: binding.milestones,
    guardedColumnIds: binding.guardedColumnIds,
    manualColumnChangesDuringRun: binding.manualColumnChangesDuringRun,
    onAutomatedMoveAtCapacity: binding.onAutomatedMoveAtCapacity,
  };
}

function sameTerms(head: BindingRecord, terms: BindingTerms): boolean {
  const current = JSON.stringify(termsOfBinding(head));
  return head.active && current === JSON.stringify(terms);
}

/** Ativa o vínculo: a versão seguinte da chave, ou a mesma quando os termos não mudaram. */
function activateBinding(request: BoardRequest): BoardAnswer {
  const { world } = request;
  const board = boardOfPath(request);
  const { bindingKey } = request.params;
  const head = headOf({ board, bindingKey });
  requireVersion({ request, expected: versionInUse(head) });
  const terms = termsOf({ request, board });
  if (head !== undefined && sameTerms(head, terms)) {
    return bindingAnswer(head);
  }
  const binding: BindingRecord = {
    bindingKey,
    version: (head?.version ?? 0) + 1,
    ...terms,
    activatedBy: world.actor,
    activatedAt: new Date().toISOString(),
    active: true,
  };
  addBindingVersion({ world, board, binding });
  return bindingAnswer(binding);
}

/** Remove o vínculo: grava a versão seguinte, inativa, com os mesmos termos; o já removido responde igual. */
function removeBinding(request: BoardRequest): BoardAnswer {
  const { world } = request;
  const board = boardOfPath(request);
  const head = headOf({ board, bindingKey: request.params.bindingKey });
  if (head === undefined) {
    throw new ServiceRefusal({
      status: NOT_FOUND,
      code: 'not_found',
      message: 'Vínculo não encontrado.',
    });
  }
  requireVersion({ request, expected: versionInUse(head) });
  if (!head.active) {
    return bindingAnswer(head);
  }
  const removed: BindingRecord = {
    ...head,
    version: head.version + 1,
    activatedBy: world.actor,
    activatedAt: new Date().toISOString(),
    active: false,
  };
  addBindingVersion({ world, board, binding: removed });
  return bindingAnswer(removed);
}

/** Os handlers dos vínculos do quadro com os processos: ler os em uso, ativar e remover. */
export const BINDING_HANDLERS: HandlerTable = {
  'get /boards/{boardId}/bindings': listBindings,
  'put /boards/{boardId}/bindings/{bindingKey}': activateBinding,
  'delete /boards/{boardId}/bindings/{bindingKey}': removeBinding,
};
