'use client';

import { useFormGuard } from '@/core/session/use-form-guard';
import type { ContractReader } from '@/shared/api/contract-reading-contract';
import {
  type ContractComparison,
  compareContract,
} from '../../model/contract-compare';
import type { Declarations } from '../../model/declarations';
import type { DefinitionsEditor } from '../definitions-types';
import { applyChosen } from './apply-import';
import { type ContractImport, useContractImport } from './use-contract-import';
import type { ReadingState } from './use-contract-reading';
import { useImportChoices } from './use-import-choices';
import type { ComparedFile } from './use-import-readings';

export type ImportStep = 'file' | 'operations' | 'refresh' | 'preview';

export interface ImportStepsParams {
  readonly reader: ContractReader;
  readonly declarations: Declarations;
  readonly editor: DefinitionsEditor;
  /** O contrato que o arquivo novo atualiza; sem ele, a importação cria um. */
  readonly contractId?: string;
  readonly onClose: () => void;
}

interface OpenStepParams {
  readonly flow: ContractImport;
  readonly refreshing: boolean;
}

function openStep({ flow, refreshing }: OpenStepParams): ImportStep {
  const { listing, proposal, file } = flow;
  if (proposal.state.status !== 'idle') {
    return 'preview';
  }
  if (listing.state.status !== 'ready' || file?.kind !== 'contract') {
    return 'file';
  }
  return refreshing ? 'refresh' : 'operations';
}

function readValue<T>({ state }: { readonly state: ReadingState<T> }) {
  return state.status === 'ready' ? state.value : undefined;
}

interface ComparingParams {
  readonly declarations: Declarations;
  readonly contractId: string | undefined;
  readonly read: ComparedFile;
}

function comparisonOf({
  declarations,
  contractId = '',
  read,
}: ComparingParams): ContractComparison {
  const { listing, proposals } = read;
  return compareContract({
    declarations,
    contractId,
    proposals,
    listed: listing.operations,
  });
}

/** Qual passo da importação está aberto, o que ele mostra e a aplicação no processo. */
export function useImportSteps(params: ImportStepsParams) {
  const { reader, declarations, editor, contractId, onClose } = params;
  const chosen = useImportChoices();
  const refreshing = contractId !== undefined;
  const flow = useContractImport({
    reader,
    declarations,
    contractId,
    onCompared: (read) =>
      chosen.markChanged(comparisonOf({ declarations, contractId, read })),
  });
  useFormGuard({ value: flow.file !== null, pristine: false });
  const listed = readValue(flow.listing);
  const compared = readValue(flow.comparison);
  const proposed = readValue(flow.proposal)?.declarations;
  const step = openStep({ flow, refreshing });

  function back() {
    if (step === 'preview' && flow.file?.kind === 'contract') {
      flow.proposal.reset();
      return;
    }
    chosen.setSelected(new Set());
    flow.restart();
  }

  function use() {
    if (proposed === undefined || listed === undefined) {
      return;
    }
    const { connectionId, messageName, choices } = chosen;
    applyChosen({
      editor,
      proposal: proposed,
      contractId,
      listing: listed,
      choices,
      connectionId,
      messageName: flow.file?.kind === 'json-example' ? messageName : undefined,
    });
    onClose();
  }

  return {
    ...chosen,
    flow,
    step,
    refreshing,
    listed,
    proposed,
    comparisonView:
      listed && compared
        ? comparisonOf({
            declarations,
            contractId,
            read: { listing: listed, proposals: compared },
          })
        : undefined,
    messageNames: new Set(declarations.messages.map(({ name }) => name)),
    repeatedTitle: declarations.serviceContracts.some(
      ({ source }) => source.title === listed?.source.title,
    ),
    back,
    use,
  };
}

export type ImportSteps = ReturnType<typeof useImportSteps>;
