'use client';

import { useState } from 'react';

import type {
  ContractFile,
  ContractKind,
} from '@/shared/api/contract-reading-contract';

import { readContractFile } from './contract-file';
import {
  type ImportReadingsParams,
  useImportReadings,
} from './use-import-readings';

export type ContractImportParams = ImportReadingsParams;

/** O arquivo escolhido e as leituras que ele pede. */
export function useContractImport(params: ContractImportParams) {
  const [kind, setKind] = useState<ContractKind>('contract');
  const [file, setFile] = useState<ContractFile | null>(null);
  const readings = useImportReadings(params);

  async function chooseFile(chosen: File) {
    const read = await readContractFile(chosen);
    if (!read.ok) {
      readings.listing.refuse(read.message);
      return;
    }
    const next = { fileName: chosen.name, content: read.content, kind };
    setFile(next);
    await readings.load(next);
  }

  return {
    kind,
    setKind,
    file,
    listing: readings.listing,
    comparison: readings.comparison,
    proposal: readings.proposal,
    chooseFile,
    restart: readings.restart,
    retryProposal: readings.retryProposal,
    async propose(operations: readonly string[]) {
      if (file) {
        await readings.propose({ file, operations });
      }
    },
    retryListing() {
      if (file) {
        void readings.load(file);
      }
    },
    retryComparison() {
      if (file) {
        readings.retryComparison(file);
      }
    },
  };
}

export type ContractImport = ReturnType<typeof useContractImport>;
