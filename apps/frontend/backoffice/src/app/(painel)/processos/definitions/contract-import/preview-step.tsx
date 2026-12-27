'use client';

import { CFormInput } from '@coreui/react';
import { useId } from 'react';

import { claimName } from '../../model/contract-edits';
import { EnvelopeBox } from './envelope-box';
import { groupNotices, ProposalPreview } from './proposal-preview';
import { ReadingStatus } from './reading-status';
import type { ContractImport } from './use-contract-import';

export interface PreviewStepProps {
  readonly flow: ContractImport;
  readonly messageName: string;
  readonly onMessageName: (name: string) => void;
  /** Os nomes de mensagem que o processo já usa: o do envelope é o que a mensagem vai ter. */
  readonly takenNames: ReadonlySet<string>;
}

/** A prévia da proposta; nada muda no processo antes de "Usar no processo". */
export function PreviewStep({
  flow,
  messageName,
  onMessageName,
  takenNames,
}: Readonly<PreviewStepProps>) {
  const id = useId();
  const { proposal, listing, file } = flow;
  const { state } = proposal;
  const reading =
    listing.state.status === 'ready' ? listing.state.value : undefined;
  return (
    <>
      <ReadingStatus
        state={state}
        progress="Convertendo as operações…"
        onRetry={flow.retryProposal}
      />
      {state.status === 'ready' && reading && file ? (
        <>
          <p className="small">
            Nada muda no processo até você usar a proposta.
          </p>
          {file.kind === 'json-example' ? (
            <>
              <CFormInput
                id={id}
                label="Nome da mensagem"
                className="mb-2"
                value={messageName}
                onChange={(event) => onMessageName(event.target.value)}
              />
              <EnvelopeBox
                messageName={claimName({
                  name:
                    messageName.trim() ||
                    (state.value.declarations.messages[0]?.name ?? ''),
                  taken: new Set(takenNames),
                })}
                example={file.content}
              />
            </>
          ) : null}
          <ProposalPreview
            proposal={state.value.declarations}
            groups={groupNotices({
              notices: state.value.notices,
              operations: reading.operations,
            })}
          />
        </>
      ) : null}
    </>
  );
}
