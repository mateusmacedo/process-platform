/** Como o que vem do arquivo novo entra nas listas das definições: por id, sem repetir nome. */
import { claimName } from './contract-edits';
import type { BaseElement } from './declarations';

interface Named {
  readonly id: string;
  readonly name?: string;
}

interface FileNamesParams<T> {
  readonly current: readonly T[];
  readonly incoming: readonly T[];
}

interface NumberingParams {
  readonly name: string;
  readonly base: string;
}

function isNumberedFrom({ name, base }: NumberingParams): boolean {
  return (
    name.startsWith(`${base} `) && /^\d+$/.test(name.slice(base.length + 1))
  );
}

/**
 * O nome passa a ser o do arquivo sem repetir o de outro elemento; o que só tinha o número do desempate fica com ele.
 */
export function fileNames<T extends Named>({
  current,
  incoming,
}: FileNamesParams<T>): T[] {
  const arriving = new Set(incoming.map(({ id }) => id));
  const taken = new Set(
    current.filter(({ id }) => !arriving.has(id)).map(({ name }) => name ?? ''),
  );
  return incoming.map((item) => {
    const base = item.name ?? '';
    const before = current.find(({ id }) => id === item.id)?.name;
    const keeps =
      before !== undefined &&
      !taken.has(before) &&
      isNumberedFrom({ name: before, base });
    if (keeps) {
      taken.add(before);
      return { ...item, name: before };
    }
    return { ...item, name: claimName({ name: base, taken }) };
  });
}

interface UpsertParams<T> {
  readonly current: readonly T[];
  readonly incoming: readonly T[];
  readonly merge?: (before: T, after: T) => T;
}

/** A lista com os que chegam no lugar dos de mesmo id e os novos no fim. */
export function upsert<T extends { readonly id: string }>({
  current,
  incoming,
  merge = (_before, after) => after,
}: UpsertParams<T>): readonly T[] {
  const arriving = new Map(incoming.map((item) => [item.id, item]));
  const known = new Set(current.map(({ id }) => id));
  return [
    ...current.map((item) => {
      const next = arriving.get(item.id);
      return next === undefined ? item : merge(item, next);
    }),
    ...incoming.filter(({ id }) => !known.has(id)),
  ];
}

/** O conteúdo é o do arquivo; a documentação e as extensões que ele não traz ficam. */
export interface ReplacingParams<T> {
  readonly before: T;
  readonly after: T;
}

export function keepingNotes<T extends BaseElement>({
  before,
  after,
}: ReplacingParams<T>): T {
  const { documentation, extensionElements } = before;
  return {
    ...(documentation && { documentation }),
    ...(extensionElements && { extensionElements }),
    ...after,
  };
}
