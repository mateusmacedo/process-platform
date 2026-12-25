import type {
  Declarations,
  MessageEventDefinition,
} from '../model/declarations';
import { chooseDefinitionOperation } from '../model/operation-choice';
import { definitionOperation } from '../model/operation-in-force';
import { applyDefinitionStep, type EventBlock } from './event-block';
import { itemIssue } from './expression-input';
import {
  OPERATION_CODES,
  OperationSelect,
  type OperationSelectProps,
} from './operation-select';

const EMPTY_HINT =
  'Sem escolha, vale a operação da plataforma para a mensagem.';

export interface DefinitionOperationProps
  extends Pick<
    OperationSelectProps,
    'label' | 'chosenHint' | 'issue' | 'disabled' | 'onChoose'
  > {
  readonly definition: MessageEventDefinition;
  readonly declarations: Declarations;
}

/** A operação de serviço de que a definição recebe a mensagem, ou a que a lança. */
export function DefinitionOperation({
  definition,
  declarations,
  ...select
}: Readonly<DefinitionOperationProps>) {
  return (
    <OperationSelect
      {...select}
      size="sm"
      declarations={declarations}
      messageRef={definition.messageRef}
      inForce={definitionOperation(definition)}
      emptyHint={EMPTY_HINT}
    />
  );
}

export interface ContainedOperationProps {
  readonly block: EventBlock;
  readonly definition: MessageEventDefinition;
  /** A posição entre as definições do evento, a partir de 1. */
  readonly position: number;
}

/** A operação da definição de mensagem contida no evento. */
export function ContainedOperation({
  block,
  definition,
  position,
}: Readonly<ContainedOperationProps>) {
  const { node, declarations, role, issues } = block;
  return (
    <DefinitionOperation
      label={`Operação do serviço da mensagem ${position}`}
      definition={definition}
      declarations={declarations}
      chosenHint={
        role === 'throw'
          ? 'É a plataforma que publica a mensagem da operação.'
          : undefined
      }
      issue={itemIssue({
        issues,
        codes: OPERATION_CODES,
        nodeId: node.id,
        itemId: definition.id,
      })}
      onChoose={(operationRef) =>
        applyDefinitionStep(
          block,
          chooseDefinitionOperation({
            data: node.data,
            declarations,
            definitionId: definition.id,
            operationRef,
            role,
          }),
        )
      }
    />
  );
}
