/** As operações de serviço que valem no bloco selecionado de uma versão, como o painel do diagrama as mostra. */

import type { OperationInUse } from '@/shared/api/process-contract';
import { stepRefOf } from '@/shared/process/step-marks';
import type { BlockData } from '../model/blocks';
import type { Declarations } from '../model/declarations';
import { operationLabel } from '../model/offered-operations';
import { boundOperation } from '../model/operation-activity';
import { transportLine } from '../model/service-contracts';
import type { ProcessPath } from '../model/subprocess';
import { levelScope } from './run-marks';

export interface StepOperation {
  readonly key: string;
  /** A operação e a interface dela, como `"Reservar itens", de "Estoque"`. */
  readonly label: string;
  /** A mensagem da definição de evento que tem a operação; ausente na operação do próprio bloco. */
  readonly message?: string;
  readonly chosen: boolean;
  /** O método e o caminho ou a ação do SOAP, na operação de um contrato importado. */
  readonly transport?: string;
}

export interface SelectedStep {
  readonly nodeId: string;
  readonly data: BlockData;
}

export interface StepOperationsParams {
  readonly operations: readonly OperationInUse[];
  readonly declarations: Declarations;
  /** O nível aberto no diagrama. */
  readonly path: ProcessPath;
  /** O bloco selecionado; sem ele, nenhuma operação. */
  readonly step: SelectedStep | undefined;
}

interface DefinitionMessageParams {
  readonly definitionId: string;
  readonly declarations: Declarations;
  readonly data: BlockData;
}

/** A mensagem da definição, contida no bloco ou reutilizável; o id dela quando a definição não a diz. */
function definitionMessage(params: DefinitionMessageParams): string {
  const { definitionId, declarations, data } = params;
  const definition = [
    ...(data.eventDefinitions ?? []),
    ...declarations.eventDefinitions,
  ].find(({ id }) => id === definitionId);
  const messageRef =
    definition?.type === 'message' ? definition.messageRef : undefined;
  const message = declarations.messages.find(({ id }) => id === messageRef);
  return message?.name || definitionId;
}

function transportOfOperation(params: {
  readonly declarations: Declarations;
  readonly operationRef: string;
}): string | undefined {
  const bound = boundOperation(params);
  return bound && transportLine(bound.binding);
}

/**
 * As operações do bloco selecionado, na ordem do serviço.
 *
 * NOTE: a operação cujo nome o desenho não diz aparece pela referência, porque a versão publicada não muda mais.
 */
export function stepOperations(
  params: StepOperationsParams,
): readonly StepOperation[] {
  const { operations, declarations, path, step } = params;
  if (step === undefined) {
    return [];
  }
  const { nodeId, data } = step;
  const selected = stepRefOf({ scope: levelScope(path), id: nodeId });
  return operations
    .filter(
      (used) =>
        stepRefOf({ scope: levelScope(used.path), id: used.nodeId }) ===
        selected,
    )
    .map(({ operationRef, definitionId, chosen }) => ({
      key: `${definitionId ?? ''}:${operationRef}`,
      label: operationLabel({ operationRef, declarations }) ?? operationRef,
      message:
        definitionId === null
          ? undefined
          : definitionMessage({ definitionId, declarations, data }),
      chosen,
      transport: transportOfOperation({ declarations, operationRef }),
    }));
}
