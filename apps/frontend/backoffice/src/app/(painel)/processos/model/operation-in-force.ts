/** A operação de serviço que vale num bloco ou numa definição de mensagem, pela mesma ordem do `process`. */
import { kindOf, usesActivity } from './block-specs';
import type { GraphNode } from './blocks';
import { FIELDS_BY_KIND } from './conversion';
import type { MessageEventDefinition } from './declarations';
import {
  chosenOperation,
  messageOperation,
  type OperationOrigin,
  operationOrigin,
} from './operation-refs';

export type OperationNode = Pick<GraphNode, 'type' | 'data'>;

export interface OperationInForce {
  readonly operationRef: string;
  /** Falso quando ninguém escolheu, e vale a operação embutida. */
  readonly chosen: boolean;
}

/** A operação escolhida no bloco; nenhuma no tipo de bloco que não chama operação. */
function chosenBy(node: OperationNode): string | undefined {
  return FIELDS_BY_KIND[kindOf(node)].includes('operationRef')
    ? chosenOperation(node.data)
    : undefined;
}

export interface OriginParams {
  readonly node: OperationNode;
  readonly origin: OperationOrigin;
}

/** A operação escolhida no bloco vem da origem dada. */
export function hasOperationOf({ node, origin }: OriginParams): boolean {
  const ref = chosenBy(node);
  return ref !== undefined && operationOrigin(ref) === origin;
}

function embeddedOperation(node: OperationNode): string | undefined {
  const kind = kindOf(node);
  const { messageRef, activityType } = node.data;
  const refersMessage = kind === 'send-message' || kind === 'receive-task';
  if (refersMessage && messageRef?.trim()) {
    return messageOperation(messageRef);
  }
  return usesActivity(kind) && activityType?.trim() ? activityType : undefined;
}

/** A escolhida, a da plataforma para a mensagem do bloco ou a da atividade dele; nenhuma sem as três. */
export function operationInForce(
  node: OperationNode,
): OperationInForce | undefined {
  const chosen = chosenBy(node);
  const operationRef = chosen ?? embeddedOperation(node);
  return operationRef === undefined
    ? undefined
    : { operationRef, chosen: chosen !== undefined };
}

/** A escolhida na definição ou a da plataforma para a mensagem dela; nenhuma sem mensagem. */
export function definitionOperation(
  definition: MessageEventDefinition,
): OperationInForce | undefined {
  const chosen = chosenOperation(definition);
  if (chosen !== undefined) {
    return { operationRef: chosen, chosen: true };
  }
  return definition.messageRef?.trim()
    ? { operationRef: messageOperation(definition.messageRef), chosen: false }
    : undefined;
}
