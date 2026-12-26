/** A mensagem que a tarefa de envio leva, no lugar de uma atividade, e a que a tarefa de recebimento espera. */
import { kindOf } from './block-specs';
import type { BlockData, GraphNode } from './blocks';
import type { Declarations } from './declarations';
import { messageStructure } from './event-types';
import { hasOperationOf } from './operation-in-force';
import { operationAfterMessage } from './operation-refs';
import { structureFieldsOf } from './structure-fields';

type MessageNode = Pick<GraphNode, 'type' | 'data'>;

/** O bloco de envio leva uma mensagem declarada. */
export function sendsMessage(node: MessageNode): boolean {
  return kindOf(node) === 'send-message' && node.data.messageRef !== undefined;
}

/**
 * A própria plataforma publica a mensagem do envio. Com a operação de um serviço, quem a leva é a atividade do bloco, e
 * a atividade, a conexão e a entrada dela voltam a valer.
 */
export function sentByPlatform(node: MessageNode): boolean {
  return (
    sendsMessage(node) &&
    !hasOperationOf({ node, origin: 'declared' }) &&
    !hasOperationOf({ node, origin: 'catalog' })
  );
}

export interface PublishedDataParams {
  readonly data: BlockData;
  readonly messageRef: string;
  readonly declarations: Declarations;
}

/**
 * O que muda no envio quando a plataforma passa a publicar a mensagem: a atividade e a conexão saem, e as expressões
 * ficam só nos campos que a mensagem também tem, os da raiz da estrutura dela.
 */
export function publishedData(
  params: PublishedDataParams,
): Pick<BlockData, 'activityType' | 'connectionId' | 'inputMappings'> {
  const { data, messageRef, declarations } = params;
  const fields = structureFieldsOf(
    messageStructure({ messageRef, declarations }),
  );
  const names = new Set(fields.map((field) => field.name));
  const kept = (data.inputMappings ?? []).filter((mapping) =>
    names.has(mapping.key),
  );
  return {
    activityType: undefined,
    connectionId: undefined,
    inputMappings: kept.length === 0 ? undefined : kept,
  };
}

export interface MessageChangeParams {
  readonly node: MessageNode;
  /** Sem mensagem, o envio volta a executar uma atividade, e o recebimento fica sem a escolha. */
  readonly messageRef: string | undefined;
  readonly declarations: Declarations;
}

/**
 * O que muda na tarefa ao trocar de mensagem. Com uma operação declarada, só a mensagem: a atividade que chama o serviço
 * continua valendo. Sem ela, a plataforma publica a mensagem nova, e a operação do catálogo sai com a atividade.
 */
export function messageChange(params: MessageChangeParams): Partial<BlockData> {
  const { node, messageRef, declarations } = params;
  const { data } = node;
  if (hasOperationOf({ node, origin: 'declared' })) {
    return { messageRef };
  }
  const operationRef = operationAfterMessage({ ...data, messageRef });
  if (messageRef === undefined) {
    const activityInputs =
      data.activityType === undefined ? undefined : data.inputMappings;
    return { messageRef, operationRef, inputMappings: activityInputs };
  }
  const leavesCatalog = hasOperationOf({ node, origin: 'catalog' });
  return {
    messageRef,
    operationRef: leavesCatalog ? undefined : operationRef,
    ...publishedData({ data, messageRef, declarations }),
  };
}

/** Tira uma expressão da mensagem, como a de um campo que saiu da estrutura. */
export function withoutInput(
  data: BlockData,
  mappingId: string,
): Partial<BlockData> {
  const kept = (data.inputMappings ?? []).filter(
    (mapping) => mapping.id !== mappingId,
  );
  return { inputMappings: kept.length === 0 ? undefined : kept };
}
