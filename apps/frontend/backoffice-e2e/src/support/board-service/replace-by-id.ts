export interface Identified {
  readonly id: string;
}

export interface Replacement<T extends Identified> {
  readonly list: readonly T[];
  readonly next: T;
}

/** A lista nova com `next` no lugar do registro de mesmo `id`; a ordem não muda. */
export function replaceById<T extends Identified>({
  list,
  next,
}: Replacement<T>): T[] {
  const replaced: T[] = [];
  for (const item of list) {
    replaced.push(item.id === next.id ? next : item);
  }
  return replaced;
}
