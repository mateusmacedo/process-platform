import { type ApiFailure, succeeded } from './api-result';
import type { SampleSetData, SampleSetSummary } from './sample-set-contract';
import type { SampleSetRequests } from './sample-set-requests';

type SampleSetOperation = keyof SampleSetRequests;

type Begin = (
  operation: SampleSetOperation,
  id?: string,
) => ApiFailure | undefined;

type Refusal = (status: number, code: string) => ApiFailure;

const FAKE_AUTHOR = 'pessoa-1';
const FAKE_MOMENT = '2026-12-30T12:00:00Z';
const FAKE_EXPIRY = '2027-03-30T12:00:00Z';

interface StoredSampleSet extends SampleSetData {
  readonly processId: string;
}

function summaryOf(set: StoredSampleSet): SampleSetSummary {
  const { sampleSetId, name, author, updatedAt, expiresAt, revision } = set;
  return { sampleSetId, name, author, updatedAt, expiresAt, revision };
}

/** Os conjuntos de exemplo em memória, com o nome único por processo e a revisão conferida. */
export function fakeSampleSets(
  begin: Begin,
  refusal: Refusal,
): SampleSetRequests {
  const sets = new Map<string, StoredSampleSet>();
  let created = 0;

  const of = (processId: string) =>
    [...sets.values()].filter((set) => set.processId === processId);

  const taken = (processId: string, name: string, self?: string) =>
    of(processId).some((set) => set.name === name && set.sampleSetId !== self);

  return {
    listSampleSets: async ({ processId }) =>
      begin('listSampleSets', processId) ??
      succeeded(of(processId).map(summaryOf)),
    readSampleSet: async ({ sampleSetId }) => {
      const refused = begin('readSampleSet', sampleSetId);
      const set = sets.get(sampleSetId);
      return refused ?? (set ? succeeded(set) : refusal(404, 'not_found'));
    },
    createSampleSet: async ({ processId, name, start, input, answers }) => {
      const refused = begin('createSampleSet', processId);
      if (refused) {
        return refused;
      }
      if (taken(processId, name)) {
        return refusal(409, 'sample_set_name_taken');
      }
      created += 1;
      const set = {
        sampleSetId: `set-${created}`,
        processId,
        name,
        start,
        input,
        answers,
        author: FAKE_AUTHOR,
        updatedAt: FAKE_MOMENT,
        expiresAt: FAKE_EXPIRY,
        revision: 1,
      };
      sets.set(set.sampleSetId, set);
      return succeeded(summaryOf(set));
    },
    changeSampleSet: async (change) => {
      const refused = begin('changeSampleSet', change.sampleSetId);
      const current = sets.get(change.sampleSetId);
      if (refused || current === undefined) {
        return refused ?? refusal(404, 'not_found');
      }
      if (current.revision !== change.revision) {
        return refusal(412, 'precondition_failed');
      }
      const { name, start, input, answers } = change;
      const revision = current.revision + 1;
      const next = { ...current, name, start, input, answers, revision };
      sets.set(next.sampleSetId, next);
      return succeeded(summaryOf(next));
    },
    removeSampleSet: async ({ sampleSetId, revision }) => {
      const refused = begin('removeSampleSet', sampleSetId);
      const current = sets.get(sampleSetId);
      if (refused || current === undefined) {
        return refused ?? refusal(404, 'not_found');
      }
      if (current.revision !== revision) {
        return refusal(412, 'precondition_failed');
      }
      sets.delete(sampleSetId);
      return succeeded(undefined);
    },
  };
}
