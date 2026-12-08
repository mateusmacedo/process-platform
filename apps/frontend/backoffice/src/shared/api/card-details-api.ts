import type { ApiResult } from './api-result';
import type { CardData, CardFieldChanges } from './board-contract';
import { toCard } from './board-contract-readers';
import {
  type Command,
  call,
  cardPath,
  commandHeaders,
  type OnCard,
  segment,
} from './board-routes';
import type { HttpClient, HttpRequest } from './http-client';

export interface CardTypeChoice extends OnCard, Command {
  /** Tipo do catálogo do quadro; `null` volta o cartão ao tipo padrão, sem valores. */
  readonly typeId: string | null;
  /** Valores dos campos do tipo escolhido. */
  readonly fields?: CardFieldChanges;
}

export interface CardLabelChoice extends OnCard, Command {
  readonly labelId: string;
  /** `true` põe a etiqueta no cartão; `false` a tira. */
  readonly on: boolean;
}

export interface DueChoice extends OnCard, Command {
  /** Data `AAAA-MM-DD`; `null` tira o prazo e a marca de cumprido. */
  readonly date: string | null;
}

export interface DueCompletion extends OnCard, Command {
  readonly done: boolean;
}

export interface AssigneeChoice extends OnCard, Command {
  /** ID interno da pessoa do workspace; `null` tira o responsável. */
  readonly personId: string | null;
}

export interface ChecklistAddition extends OnCard, Command {
  readonly text: string;
}

export interface ChecklistItemCommand extends OnCard, Command {
  readonly itemId: string;
}

export interface ChecklistCheck extends ChecklistItemCommand {
  readonly done: boolean;
}

/** O conteúdo do cartão que muda por comando próprio: tipo, etiquetas, prazo, responsável e checklist. */
export interface CardDetailsApi {
  readonly chooseCardType: (
    choice: CardTypeChoice,
  ) => Promise<ApiResult<CardData>>;
  readonly chooseCardLabel: (
    choice: CardLabelChoice,
  ) => Promise<ApiResult<CardData>>;
  readonly chooseDue: (choice: DueChoice) => Promise<ApiResult<CardData>>;
  readonly completeDue: (
    completion: DueCompletion,
  ) => Promise<ApiResult<CardData>>;
  readonly chooseAssignee: (
    choice: AssigneeChoice,
  ) => Promise<ApiResult<CardData>>;
  readonly addChecklistItem: (
    addition: ChecklistAddition,
  ) => Promise<ApiResult<CardData>>;
  readonly checkChecklistItem: (
    check: ChecklistCheck,
  ) => Promise<ApiResult<CardData>>;
  readonly removeChecklistItem: (
    removal: ChecklistItemCommand,
  ) => Promise<ApiResult<CardData>>;
  /** O item vira cartão filho no fim da coluna do pai; devolve o filho. */
  readonly convertChecklistItem: (
    conversion: ChecklistItemCommand,
  ) => Promise<ApiResult<CardData>>;
}

function checklistItemPath(command: ChecklistItemCommand): string {
  return `${cardPath(command)}/checklist/${segment(command.itemId)}`;
}

function typeRequest(choice: CardTypeChoice): HttpRequest {
  const path = `${cardPath(choice)}/type`;
  if (choice.typeId === null) {
    return { method: 'DELETE', path, ...commandHeaders(choice) };
  }
  return {
    method: 'PUT',
    path,
    body: { typeId: choice.typeId, fields: choice.fields },
    ...commandHeaders(choice),
  };
}

function dueRequest(choice: DueChoice): HttpRequest {
  const path = `${cardPath(choice)}/due`;
  if (choice.date === null) {
    return { method: 'DELETE', path, ...commandHeaders(choice) };
  }
  return {
    method: 'PUT',
    path,
    body: { date: choice.date },
    ...commandHeaders(choice),
  };
}

function assigneeRequest(choice: AssigneeChoice): HttpRequest {
  const path = `${cardPath(choice)}/assignee`;
  if (choice.personId === null) {
    return { method: 'DELETE', path, ...commandHeaders(choice) };
  }
  return {
    method: 'PUT',
    path,
    body: { personId: choice.personId },
    ...commandHeaders(choice),
  };
}

/** O cliente do conteúdo do cartão sobre o cliente da API do painel; cada comando devolve o cartão inteiro. */
export function createCardDetailsApi(client: HttpClient): CardDetailsApi {
  const send = (request: HttpRequest) =>
    call({ client, request, read: toCard });
  return {
    chooseCardType: (choice) => send(typeRequest(choice)),
    chooseCardLabel: (choice) =>
      send({
        method: choice.on ? 'PUT' : 'DELETE',
        path: `${cardPath(choice)}/labels/${segment(choice.labelId)}`,
        ...commandHeaders(choice),
      }),
    chooseDue: (choice) => send(dueRequest(choice)),
    completeDue: (completion) =>
      send({
        method: 'POST',
        path: `${cardPath(completion)}/due/${completion.done ? 'complete' : 'reopen'}`,
        ...commandHeaders(completion),
      }),
    chooseAssignee: (choice) => send(assigneeRequest(choice)),
    addChecklistItem: (addition) =>
      send({
        method: 'POST',
        path: `${cardPath(addition)}/checklist`,
        body: { text: addition.text },
        ...commandHeaders(addition),
      }),
    checkChecklistItem: (check) =>
      send({
        method: 'POST',
        path: `${checklistItemPath(check)}/${check.done ? 'check' : 'uncheck'}`,
        ...commandHeaders(check),
      }),
    removeChecklistItem: (removal) =>
      send({
        method: 'DELETE',
        path: checklistItemPath(removal),
        ...commandHeaders(removal),
      }),
    convertChecklistItem: (conversion) =>
      send({
        method: 'POST',
        path: `${checklistItemPath(conversion)}/convert`,
        ...commandHeaders(conversion),
      }),
  };
}
