import type { ApiResult } from '@/shared/api/api-result';
import type {
  ContractFile,
  ContractReader,
  ContractReading,
  ContractReadingQuery,
  ReadNotice,
} from '@/shared/api/contract-reading-contract';

import type { Declarations } from '../../model/declarations';
import { readDeclarations } from '../../model/draft-declarations';
import { unexpectedAnswer } from './use-contract-reading';

/** A proposta lida com o leitor do documento; `null` quando algo nela ficaria de fora. */
export function readProposal({
  declarations,
}: Pick<ContractReading, 'declarations'>): Declarations | null {
  const tally = { count: 0 };
  const read = readDeclarations(declarations ?? undefined, tally);
  return read === undefined || tally.count > 0 ? null : read;
}

export interface ProposedContract {
  readonly declarations: Declarations;
  readonly notices: readonly ReadNotice[];
}

export function proposalFrom(
  result: ApiResult<ContractReading>,
): ApiResult<ProposedContract> {
  if (!result.ok) {
    return result;
  }
  const proposal = readProposal(result.value);
  return proposal === null
    ? unexpectedAnswer()
    : {
        ok: true,
        value: { declarations: proposal, notices: result.value.notices },
      };
}

export interface ProposingParams {
  readonly reader: ContractReader;
  readonly query: ContractReadingQuery;
}

export async function askProposal({
  reader,
  query,
}: ProposingParams): Promise<ApiResult<ProposedContract>> {
  return proposalFrom(await reader(query));
}

/** Quantas operações a rota converte de uma vez. */
export const SELECTION_LIMIT = 50;

export interface BatchParams {
  readonly reader: ContractReader;
  readonly file: ContractFile;
  readonly keys: readonly string[];
}

/** As propostas das operações pedidas, em levas do tamanho que a rota aceita. */
export async function askProposals({
  reader,
  file,
  keys,
}: BatchParams): Promise<ApiResult<readonly Declarations[]>> {
  const proposals: Declarations[] = [];
  for (let start = 0; start < keys.length; start += SELECTION_LIMIT) {
    const operations = keys.slice(start, start + SELECTION_LIMIT);
    const result = await askProposal({
      reader,
      query: { ...file, operations },
    });
    if (!result.ok) {
      return result;
    }
    proposals.push(result.value.declarations);
  }
  return { ok: true, value: proposals };
}
