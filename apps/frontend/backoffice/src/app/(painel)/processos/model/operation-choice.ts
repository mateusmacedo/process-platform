/** O que muda no bloco e na definição de mensagem quando a pessoa escolhe a operação de serviço. */
import { kindOf } from './block-specs';
import type { BlockData } from './blocks';
import type {
  Declarations,
  EventRole,
  MessageEventDefinition,
} from './declarations';
import {
  changedPatch,
  type EventPatch,
  type ReferenceParams,
} from './event-data';
import { findOperation } from './interfaces';
import { publishedData, sendsMessage, sentByPlatform } from './message-tasks';
import type { OperationNode } from './operation-in-force';
import { operationOrigin } from './operation-refs';

interface ExchangedMessageParams {
  readonly operationRef: string;
  /** A mensagem que o bloco ou a definição já refere. */
  readonly current: string | undefined;
  readonly sends: boolean;
  readonly declarations: Declarations;
}

/**
 * A mensagem que passa a valer com a operação declarada: no envio, a de entrada dela; no recebimento, a única que a
 * operação troca ou, quando ela também responde, a que já estava.
 *
 * WHY: quem recebe pode esperar o pedido ou a resposta, e a tela não adivinha qual; a validação aponta a diferença.
 */
function exchangedMessage(params: ExchangedMessageParams): string | undefined {
  const { operationRef, current, sends, declarations } = params;
  const operation = findOperation({
    declarations,
    id: operationRef,
  })?.operation;
  if (operation === undefined || operation.inMessageRef === '') {
    return current;
  }
  const answers = operation.outMessageRef !== undefined;
  return sends || !answers ? operation.inMessageRef : current;
}

function isDeclared(operationRef: string | undefined): operationRef is string {
  return (
    operationRef !== undefined && operationOrigin(operationRef) === 'declared'
  );
}

export interface BlockOperationParams {
  readonly node: OperationNode;
  /** A operação declarada ou a da plataforma; sem ela, volta a valer a embutida. */
  readonly operationRef: string | undefined;
  readonly declarations: Declarations;
}

/**
 * O que muda no bloco com a operação declarada, a da plataforma ou nenhuma. No envio, a declarada traz a mensagem que ela
 * recebe, e a atividade volta a valer; sem ela, a plataforma volta a publicar a mensagem, sem a atividade.
 */
export function operationChange(
  params: BlockOperationParams,
): Partial<BlockData> {
  const { node, operationRef, declarations } = params;
  const { data } = node;
  const kind = kindOf(node);
  if (isDeclared(operationRef) && kind !== 'automated-task') {
    const messageRef = exchangedMessage({
      operationRef,
      current: data.messageRef,
      sends: kind === 'send-message',
      declarations,
    });
    return { operationRef, messageRef };
  }
  const startsPublishing = sendsMessage(node) && !sentByPlatform(node);
  if (!startsPublishing || data.messageRef === undefined) {
    return { operationRef };
  }
  const { messageRef } = data;
  return { operationRef, ...publishedData({ data, messageRef, declarations }) };
}

/**
 * O que muda no bloco com a operação de uma atividade do catálogo, além do que a troca de atividade já muda.
 *
 * WHY: a atividade do catálogo não leva a mensagem declarada, e o `process` recusa as duas juntas.
 */
export function catalogOperationChange(
  activityPatch: Partial<BlockData>,
): Partial<BlockData> {
  return {
    ...activityPatch,
    operationRef: activityPatch.activityType,
    messageRef: undefined,
  };
}

export interface MessageOperationParams {
  readonly definition: MessageEventDefinition;
  readonly operationRef: string | undefined;
  /** O evento que usa a definição lança a mensagem; na reutilizável, ninguém sabe ainda. */
  readonly sends: boolean;
  readonly declarations: Declarations;
}

/** A definição com outra operação e, quando a operação a decide, com a mensagem dela. */
export function withMessageOperation(
  params: MessageOperationParams,
): MessageEventDefinition {
  const { definition, operationRef, sends, declarations } = params;
  const { operationRef: _previous, messageRef: current, ...rest } = definition;
  const messageRef = isDeclared(operationRef)
    ? exchangedMessage({ operationRef, current, sends, declarations })
    : current;
  return {
    ...rest,
    ...(messageRef === undefined ? {} : { messageRef }),
    ...(operationRef === undefined ? {} : { operationRef }),
  };
}

export interface DefinitionOperationParams extends ReferenceParams {
  readonly operationRef: string | undefined;
  readonly role: EventRole;
}

/** O que muda no evento ao escolher a operação de uma definição contida nele. */
export function chooseDefinitionOperation(
  params: DefinitionOperationParams,
): EventPatch {
  const { definitionId, operationRef, role, declarations } = params;
  const sends = role === 'throw';
  return changedPatch({
    ...params,
    change: (carrier) => ({
      eventDefinitions: (carrier.eventDefinitions ?? []).map((definition) =>
        definition.id === definitionId && definition.type === 'message'
          ? withMessageOperation({
              definition,
              operationRef,
              sends,
              declarations,
            })
          : definition,
      ),
    }),
  });
}
