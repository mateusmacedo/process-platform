/** A mensagem que a tarefa de envio leva, no lugar de uma atividade, e a que a tarefa de recebimento espera. */
import { kindOf } from './block-specs';
import type { BlockData, GraphNode } from './blocks';
import { type Declarations, propertiesOf } from './declarations';
import { messageStructure } from './event-types';

/** O bloco de envio leva uma mensagem declarada, e a plataforma a publica no lugar da atividade. */
export function sendsMessage(node: Pick<GraphNode, 'type' | 'data'>): boolean {
  return kindOf(node) === 'send-message' && node.data.messageRef !== undefined;
}

export interface MessageChangeParams {
  readonly data: BlockData;
  /** Sem mensagem, o envio volta a executar uma atividade, e o recebimento fica sem a escolha. */
  readonly messageRef: string | undefined;
  readonly declarations: Declarations;
}

/**
 * O que muda na tarefa ao trocar de mensagem: a atividade e a conexão saem, e as expressões ficam só nos campos que a
 * mensagem nova também tem.
 */
export function messageChange(params: MessageChangeParams): Partial<BlockData> {
  const { data, messageRef, declarations } = params;
  if (messageRef === undefined) {
    const activityInputs =
      data.activityType === undefined ? undefined : data.inputMappings;
    return { messageRef, inputMappings: activityInputs };
  }
  const item = messageStructure({ messageRef, declarations });
  const names = new Set(
    (item === undefined ? [] : propertiesOf(item)).map(
      (property) => property.name,
    ),
  );
  const kept = (data.inputMappings ?? []).filter((mapping) =>
    names.has(mapping.key),
  );
  return {
    messageRef,
    activityType: undefined,
    connectionId: undefined,
    inputMappings: kept.length === 0 ? undefined : kept,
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
