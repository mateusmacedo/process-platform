import type { SampleContent } from '@/shared/api/sample-set-contract';

import type { SampleSetContext } from './use-sample-sets';

export interface SampleCreation {
  readonly context: SampleSetContext;
  readonly name: string;
  readonly content: SampleContent;
}

export interface SampleChange {
  readonly context: SampleSetContext;
  readonly content: SampleContent;
}

/** Devolve se o conjunto foi guardado. */
export async function createSample({
  context,
  name,
  content,
}: SampleCreation): Promise<boolean> {
  const { service, keys, run, keep, announce } = context;
  const write = { name, ...content };
  const saved = await run(() =>
    service.create({
      ...write,
      idempotencyKey: keys.current(['create', write]),
    }),
  );
  if (saved === null) {
    return false;
  }
  keep(saved.value);
  announce(`Conjunto "${name}" guardado.`);
  return true;
}

export async function updateSample({
  context,
  content,
}: SampleChange): Promise<void> {
  const { service, selected, keys, run, keep, announce } = context;
  if (selected === undefined) {
    return;
  }
  const { sampleSetId, name, revision } = selected;
  const write = { sampleSetId, name, revision, ...content };
  const saved = await run(() =>
    service.change({
      ...write,
      idempotencyKey: keys.current(['change', write]),
    }),
  );
  if (saved !== null) {
    keep(saved.value);
    announce(`Conjunto "${name}" atualizado.`);
  }
}

export async function removeSample(context: SampleSetContext): Promise<void> {
  const { service, selected, keys, run, drop, announce } = context;
  if (selected === undefined) {
    return;
  }
  const { sampleSetId, name, revision } = selected;
  const target = { sampleSetId, revision };
  const removed = await run(() =>
    service.remove({
      ...target,
      idempotencyKey: keys.current(['remove', target]),
    }),
  );
  if (removed !== null) {
    drop(sampleSetId);
    announce(`Conjunto "${name}" excluído.`);
  }
}
