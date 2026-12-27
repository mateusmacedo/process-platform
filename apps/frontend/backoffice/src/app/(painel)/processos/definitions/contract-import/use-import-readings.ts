'use client';

import type {
  ContractFile,
  ContractReader,
  ContractReading,
} from '@/shared/api/contract-reading-contract';

import { importedOperations } from '../../model/contract-compare';
import {
  type Declarations,
  EMPTY_DECLARATIONS,
} from '../../model/declarations';
import {
  askProposal,
  askProposals,
  type ProposedContract,
  proposalFrom,
} from './contract-proposal';
import { useContractReading } from './use-contract-reading';

export interface ComparedFile {
  readonly listing: ContractReading;
  readonly proposals: readonly Declarations[];
}

export interface ImportReadingsParams {
  readonly reader: ContractReader;
  readonly declarations: Declarations;
  /** O contrato que o arquivo novo atualiza; sem ele, a importação cria um. */
  readonly contractId?: string;
  /** Chamada quando a comparação da reimportação chega, para marcar o que mudou. */
  readonly onCompared: (read: ComparedFile) => void;
}

export interface Proposing {
  readonly file: ContractFile;
  readonly operations: readonly string[];
}

/** As leituras de uma importação: a lista do arquivo, a comparação da reimportação e a proposta. */
export function useImportReadings(params: ImportReadingsParams) {
  const { reader, declarations, contractId, onCompared } = params;
  const listing = useContractReading();
  const comparison = useContractReading<readonly Declarations[]>();
  const proposal = useContractReading<ProposedContract>();

  async function compare(sent: ContractFile, listed: ContractReading) {
    const current = importedOperations({
      declarations,
      contractId: contractId ?? '',
    });
    const keys = listed.operations
      .filter(
        ({ sourceKey, refusal }) => refusal === null && current.has(sourceKey),
      )
      .map(({ sourceKey }) => sourceKey);
    const proposals = await comparison.run({
      send: () => askProposals({ reader, file: sent, keys }),
    });
    if (proposals) {
      onCompared({ listing: listed, proposals });
    }
  }

  async function load(sent: ContractFile) {
    comparison.reset();
    proposal.reset();
    const listed = await listing.run({ send: () => reader(sent) });
    if (listed === null) {
      return;
    }
    if (sent.kind === 'json-example') {
      await proposal.run({
        send: async () => proposalFrom({ ok: true, value: listed }),
      });
    } else if (contractId !== undefined) {
      await compare(sent, listed);
    }
  }

  async function propose({ file, operations }: Proposing) {
    await proposal.run({
      send: async () =>
        operations.length === 0
          ? {
              ok: true,
              value: { declarations: EMPTY_DECLARATIONS, notices: [] },
            }
          : askProposal({ reader, query: { ...file, operations } }),
    });
  }

  return {
    listing,
    comparison,
    proposal,
    load,
    propose,
    restart() {
      listing.reset();
      comparison.reset();
      proposal.reset();
    },
    retryComparison(sent: ContractFile) {
      if (listing.state.status === 'ready') {
        void compare(sent, listing.state.value);
      }
    },
    retryProposal() {
      const task = proposal.last();
      if (task) {
        void proposal.run(task);
      }
    },
  };
}
