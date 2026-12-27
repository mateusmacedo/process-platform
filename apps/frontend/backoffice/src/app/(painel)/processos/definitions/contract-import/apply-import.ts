import type { ContractReading } from '@/shared/api/contract-reading-contract';
import { importContract } from '../../model/contract-edits';
import { refreshContract } from '../../model/contract-refresh';
import type { Declarations } from '../../model/declarations';
import type { ContractSource } from '../../model/service-contracts';
import type { DefinitionsEditor } from '../definitions-types';
import type { RefreshChoices } from './refresh-step';

interface ApplyingParams {
  readonly editor: DefinitionsEditor;
  readonly proposal: Declarations;
}

export interface NewImportParams extends ApplyingParams {
  readonly connectionId: string | undefined;
  readonly messageName: string | undefined;
}

export function applyImport({
  editor,
  proposal,
  connectionId,
  messageName,
}: NewImportParams) {
  const { createId } = editor;
  editor.changeDeclarations({
    update: (declarations) =>
      importContract({
        declarations,
        proposal,
        createId,
        connectionId,
        messageName,
      }),
  });
}

export function sourceOf({ source }: ContractReading): ContractSource {
  const { format, title, version } = source;
  return { format, title, ...(version !== null && { version }) };
}

export interface RefreshApplyingParams extends ApplyingParams {
  readonly contractId: string;
  readonly listing: ContractReading;
  readonly choices: RefreshChoices;
}

export function applyRefresh({
  editor,
  proposal,
  contractId,
  listing,
  choices,
}: RefreshApplyingParams) {
  const { createId } = editor;
  editor.changeDeclarations({
    update: (declarations) =>
      refreshContract({
        declarations,
        contractId,
        proposal,
        createId,
        source: sourceOf(listing),
        listed: listing.operations.map(({ sourceKey }) => sourceKey),
        ...choices,
      }),
  });
}

export interface ChosenImportParams extends NewImportParams {
  /** O contrato que o arquivo novo atualiza; sem ele, a importação cria um. */
  readonly contractId: string | undefined;
  readonly listing: ContractReading;
  readonly choices: RefreshChoices;
}

/** Aplica o que a pessoa escolheu: um contrato novo ou a atualização do que existe. */
export function applyChosen({
  contractId,
  listing,
  choices,
  ...chosen
}: ChosenImportParams) {
  if (contractId === undefined) {
    applyImport(chosen);
    return;
  }
  const { editor, proposal } = chosen;
  applyRefresh({ editor, proposal, contractId, listing, choices });
}
