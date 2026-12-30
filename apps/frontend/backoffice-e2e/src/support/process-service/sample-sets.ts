import { notFound } from '../service-refusal';
import type { JsonObject } from './records';

export interface StoredSampleSet {
  readonly processId: string;
  readonly sampleSetId: string;
  readonly revision: number;
  readonly name: string;
  readonly content: JsonObject;
}

export interface SampleSetSeed {
  readonly processId: string;
  readonly name: string;
  readonly answers: readonly JsonObject[];
}

/** Os conjuntos de exemplo do workspace, em memória, um estado por teste. */
export class SampleSetStore {
  private readonly sets: StoredSampleSet[] = [];
  private created = 0;

  seed({ processId, name, answers }: SampleSetSeed): StoredSampleSet {
    return this.add({ processId, name, content: { answers } });
  }

  add(
    fields: Pick<StoredSampleSet, 'processId' | 'name' | 'content'>,
  ): StoredSampleSet {
    this.created += 1;
    const sampleSetId = `sample-${this.created}`;
    const set = { ...fields, sampleSetId, revision: 1 };
    this.sets.push(set);
    return set;
  }

  list(processId: string): readonly StoredSampleSet[] {
    return this.sets.filter((set) => set.processId === processId);
  }

  get(processId: string, sampleSetId: string): StoredSampleSet {
    const found = this.list(processId).find(
      (set) => set.sampleSetId === sampleSetId,
    );
    if (found === undefined) {
      throw notFound(`O conjunto ${sampleSetId} não existe.`);
    }
    return found;
  }

  /** Grava o conjunto numa revisão nova, na mesma posição da lista. */
  replace(
    current: StoredSampleSet,
    fields: Pick<StoredSampleSet, 'name' | 'content'>,
  ): StoredSampleSet {
    const set = { ...current, ...fields, revision: current.revision + 1 };
    this.sets.splice(this.sets.indexOf(current), 1, set);
    return set;
  }

  remove(current: StoredSampleSet): void {
    this.sets.splice(this.sets.indexOf(current), 1);
  }
}
