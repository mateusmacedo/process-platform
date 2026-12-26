import type { ApiResult } from './api-result';
import {
  type AutomatedMoveAtCapacity,
  type BindingData,
  type ManualColumnChanges,
  type MilestoneColumn,
  toBinding,
  toBindings,
} from './binding-contract';
import type {
  BindingTriggerKind,
  CardTypeMatch,
} from './binding-trigger-contract';
import {
  boardPath,
  type Command,
  call,
  commandHeaders,
  type OnBoard,
  segment,
} from './board-routes';
import type { HttpClient } from './http-client';

/**
 * A ativação de um vínculo: a versão nova inteira, com a chave da intenção e, em `revision`, a versão em uso lida
 * (`0` para um vínculo novo), que vai no `If-Match`.
 */
export interface BindingActivation extends OnBoard, Command {
  readonly bindingKey: string;
  readonly trigger: BindingTriggerKind;
  readonly triggerColumnId: string;
  /** Só por coluna, e só quando a versão tem mais de um Início sem gatilho. */
  readonly startNodeId?: string;
  /** Só por coluna: o cartão que nasce de um evento é do tipo padrão. */
  readonly cardTypeMatch?: CardTypeMatch;
  /** Só com `cardTypeMatch` igual a `catalog`. */
  readonly cardTypeId?: string;
  readonly processId: string;
  readonly processVersion: number;
  readonly milestones: readonly MilestoneColumn[];
  readonly guardedColumnIds: readonly string[];
  readonly manualColumnChangesDuringRun: ManualColumnChanges;
  readonly onAutomatedMoveAtCapacity: AutomatedMoveAtCapacity;
}

/**
 * A remoção de um vínculo, com a chave da intenção e, em `revision`, a versão em uso lida, que vai no `If-Match`.
 */
export interface BindingRemoval extends OnBoard, Command {
  readonly bindingKey: string;
}

/** Os vínculos entre o quadro e as versões publicadas dos processos, no serviço `board`, pelo BFF. */
export interface BindingApi {
  readonly listBindings: (
    on: OnBoard,
  ) => Promise<ApiResult<readonly BindingData[]>>;
  /** Grava uma versão nova do vínculo; com o mesmo conteúdo da versão em uso, devolve ela sem gravar. */
  readonly activateBinding: (
    activation: BindingActivation,
  ) => Promise<ApiResult<BindingData>>;
  /**
   * Remove o vínculo gravando a versão seguinte, inativa, que volta na resposta; os cartões que já seguem o processo
   * continuam na versão em que começaram.
   */
  readonly removeBinding: (
    removal: BindingRemoval,
  ) => Promise<ApiResult<BindingData>>;
}

function bindingsPath(on: OnBoard): string {
  return `${boardPath(on)}/bindings`;
}

function activationBody(activation: BindingActivation): object {
  const { startNodeId, cardTypeMatch, cardTypeId } = activation;
  return {
    trigger: activation.trigger,
    triggerColumnId: activation.triggerColumnId,
    ...(startNodeId !== undefined && { startNodeId }),
    ...(cardTypeMatch !== undefined && { cardTypeMatch }),
    ...(cardTypeId !== undefined && { cardTypeId }),
    processId: activation.processId,
    processVersion: activation.processVersion,
    milestones: activation.milestones,
    guardedColumnIds: activation.guardedColumnIds,
    manualColumnChangesDuringRun: activation.manualColumnChangesDuringRun,
    onAutomatedMoveAtCapacity: activation.onAutomatedMoveAtCapacity,
  };
}

/** O cliente dos vínculos sobre o cliente da API do painel, que já aponta para `/panel-api`. */
export function createBindingApi(client: HttpClient): BindingApi {
  return {
    listBindings: (on) =>
      call({
        client,
        request: { method: 'GET', path: bindingsPath(on) },
        read: toBindings,
      }),
    activateBinding: (activation) =>
      call({
        client,
        request: {
          method: 'PUT',
          path: `${bindingsPath(activation)}/${segment(activation.bindingKey)}`,
          body: activationBody(activation),
          ...commandHeaders(activation),
        },
        read: toBinding,
      }),
    removeBinding: (removal) =>
      call({
        client,
        request: {
          method: 'DELETE',
          path: `${bindingsPath(removal)}/${segment(removal.bindingKey)}`,
          ...commandHeaders(removal),
        },
        read: toBinding,
      }),
  };
}
