import type { ProcessStart } from '@/shared/process/process-starts';

export interface ChosenStartParams {
  /** O endereço do Início escolhido no vínculo. */
  readonly startNodeId: string;
  /** Os Inícios da versão vinculada. */
  readonly starts: readonly ProcessStart[];
}

/** O Início por onde o vínculo começa, pelo nome no desenho; vazio quando a versão não o tem. */
export function chosenStartText(params: ChosenStartParams): string {
  const chosen = params.starts.find(
    ({ nodeId }) => nodeId === params.startNodeId,
  );
  return chosen === undefined ? '' : `Começa pelo Início "${chosen.name}".`;
}
