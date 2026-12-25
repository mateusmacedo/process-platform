/** As operações que um bloco ou uma definição de mensagem pode escolher, e como a tela chama cada operação. */
import type { Declarations } from './declarations';
import { EVENT_TYPE_SPECS } from './event-types';
import { findOperation, serviceName } from './interfaces';
import {
  EMBEDDED_INTERFACE_NAME,
  messageOperation,
  operationMessage,
  operationOrigin,
} from './operation-refs';

export interface OfferedOperation {
  readonly id: string;
  readonly name: string;
}

/** As operações de uma interface, na ordem do documento. */
export interface OperationGroup {
  readonly id: string;
  readonly name: string;
  readonly operations: readonly OfferedOperation[];
}

interface MessageNameParams {
  readonly declarations: Declarations;
  readonly messageRef: string;
}

/** O nome da mensagem declarada; `undefined` quando ela não existe. */
function messageName({
  declarations,
  messageRef,
}: MessageNameParams): string | undefined {
  const message = declarations.messages.find(({ id }) => id === messageRef);
  return message && (message.name || EVENT_TYPE_SPECS.message.unnamedOption);
}

export interface OfferedOperationsParams {
  readonly declarations: Declarations;
  /** As operações das atividades que o bloco aceita; quem só troca mensagem não tem nenhuma. */
  readonly catalog?: readonly OfferedOperation[];
  /** A mensagem que o bloco ou a definição refere: a plataforma só oferece a operação dela. */
  readonly messageRef?: string;
}

/** As interfaces do processo, a do catálogo e a da plataforma, cada uma só quando tem operação a oferecer. */
export function offeredOperations(
  params: OfferedOperationsParams,
): readonly OperationGroup[] {
  const { declarations, catalog = [], messageRef = '' } = params;
  const declared = declarations.interfaces.map((owner) => ({
    id: owner.id,
    name: serviceName(owner),
    operations: owner.operations.map((operation) => ({
      id: operation.id,
      name: serviceName(operation),
    })),
  }));
  const message = messageName({ declarations, messageRef });
  const platform =
    message === undefined
      ? []
      : [{ id: messageOperation(messageRef), name: message }];
  const groups: readonly OperationGroup[] = [
    ...declared,
    {
      id: 'catalog',
      name: EMBEDDED_INTERFACE_NAME.catalog,
      operations: catalog,
    },
    {
      id: 'platform',
      name: EMBEDDED_INTERFACE_NAME.platform,
      operations: platform,
    },
  ];
  return groups.filter(({ operations }) => operations.length > 0);
}

export interface OperationLabelParams {
  readonly operationRef: string;
  readonly declarations: Declarations;
  /** O nome da atividade pelo id dela; sem ele, ou fora do catálogo, vale o próprio id. */
  readonly activityName?: (activityType: string) => string | undefined;
}

interface PlaceParams {
  readonly operation: string;
  readonly owner: string;
}

function placed({ operation, owner }: PlaceParams): string {
  return `"${operation}", de "${owner}"`;
}

/** A operação com a interface dela, como `"Reservar itens", de "Estoque"`; `undefined` quando ela não existe. */
export function operationLabel(
  params: OperationLabelParams,
): string | undefined {
  const { operationRef, declarations, activityName } = params;
  const origin = operationOrigin(operationRef);
  if (origin === 'catalog') {
    const operation = activityName?.(operationRef) ?? operationRef;
    return placed({ operation, owner: EMBEDDED_INTERFACE_NAME.catalog });
  }
  if (origin === 'platform') {
    const messageRef = operationMessage(operationRef) ?? '';
    const operation = messageName({ declarations, messageRef });
    return operation === undefined
      ? undefined
      : placed({ operation, owner: EMBEDDED_INTERFACE_NAME.platform });
  }
  const found = findOperation({ declarations, id: operationRef });
  return found === undefined
    ? undefined
    : placed({
        operation: serviceName(found.operation),
        owner: serviceName(found.owner),
      });
}
