import type { BindingRecord, BoardRecord } from './records';
import type { BoardWorld } from './world';

/** A versão em vigor de cada vínculo do quadro (a cabeça de cada chave), inclusive a removida. */
export function bindingHeads(board: BoardRecord): BindingRecord[] {
  const heads = new Map<string, BindingRecord>();
  for (const binding of board.bindings) {
    heads.set(binding.bindingKey, binding);
  }
  return [...heads.values()];
}

/** Os vínculos em uso do quadro: os que iniciam execução e protegem colunas. */
export function currentBindings(board: BoardRecord): BindingRecord[] {
  return bindingHeads(board).filter((binding) => binding.active);
}

export interface BindingVersionKey {
  readonly board: BoardRecord;
  readonly bindingKey: string;
  readonly version: number;
}

/** A versão do vínculo fixada numa reserva; `undefined` sem ela. */
export function bindingVersion(
  params: BindingVersionKey,
): BindingRecord | undefined {
  const { board, bindingKey, version } = params;
  return board.bindings.find(
    (binding) =>
      binding.bindingKey === bindingKey && binding.version === version,
  );
}

export interface NewBindingVersion {
  readonly world: BoardWorld;
  readonly board: BoardRecord;
  readonly binding: BindingRecord;
}

/** Grava a versão nova de um vínculo, como a ativação e a remoção fazem. */
export function addBindingVersion({
  world,
  board,
  binding,
}: NewBindingVersion): BoardRecord {
  return world.saveBoard({ ...board, bindings: [...board.bindings, binding] });
}
