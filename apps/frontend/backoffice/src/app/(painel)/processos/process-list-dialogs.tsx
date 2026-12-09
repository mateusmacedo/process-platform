import {
  CButton,
  CListGroup,
  CListGroupItem,
  CModal,
  CModalBody,
  CModalFooter,
  CModalHeader,
  CModalTitle,
} from '@coreui/react';
import { type ReactNode, useId, useState } from 'react';

import type {
  ProcessSummary,
  VersionSummary,
} from '@/shared/api/process-contract';

import type { VersionsReading } from './use-process-versions';

interface ListModalProps {
  readonly title: string;
  readonly onClose: () => void;
  readonly children: ReactNode;
}

function ListModal({ title, onClose, children }: Readonly<ListModalProps>) {
  const titleId = useId();
  return (
    <CModal visible aria-labelledby={titleId} onClose={onClose}>
      <CModalHeader>
        <CModalTitle id={titleId}>{title}</CModalTitle>
      </CModalHeader>
      <CModalBody>{children}</CModalBody>
      <CModalFooter>
        <CButton color="secondary" type="button" onClick={onClose}>
          Fechar
        </CButton>
      </CModalFooter>
    </CModal>
  );
}

export interface ArchivedProcessesDialogProps {
  readonly archived: readonly ProcessSummary[];
  /** A pessoa pode restaurar; sem isso, a janela só mostra a lista. */
  readonly canRestore: boolean;
  readonly onRestore: (processId: string) => void;
  readonly onClose: () => void;
}

/** Processos arquivados, cada um com "Restaurar", que o devolve ao seletor. */
export function ArchivedProcessesDialog({
  archived,
  canRestore,
  onRestore,
  onClose,
}: Readonly<ArchivedProcessesDialogProps>) {
  return (
    <ListModal title="Processos arquivados" onClose={onClose}>
      {archived.length === 0 ? (
        <p className="mb-0 text-body-secondary">Nenhum processo arquivado.</p>
      ) : (
        <CListGroup>
          {archived.map((definition) => (
            <CListGroupItem
              key={definition.id}
              className="d-flex align-items-center gap-2"
            >
              <span className="me-auto">{definition.name}</span>
              {canRestore ? (
                <CButton
                  color="primary"
                  variant="outline"
                  size="sm"
                  type="button"
                  aria-label={`Restaurar ${definition.name}`}
                  onClick={() => onRestore(definition.id)}
                >
                  Restaurar
                </CButton>
              ) : null}
            </CListGroupItem>
          ))}
        </CListGroup>
      )}
    </ListModal>
  );
}

/** Data e hora da publicação, no formato do Brasil. */
export function publishedAtText(iso: string): string {
  return new Date(iso).toLocaleString('pt-BR', {
    dateStyle: 'short',
    timeStyle: 'short',
  });
}

export interface ProcessVersionsDialogProps {
  readonly processName: string;
  readonly reading: VersionsReading;
  /** A pessoa tem `processes:update`; sem ela, a versão não pode ser aberta como rascunho. */
  readonly canOpenAsDraft: boolean;
  /** A pessoa tem `processes:publish`; sem ela, a versão não pode ser desativada. */
  readonly canDeactivate: boolean;
  /** A comparação das revisões, logo abaixo da lista. */
  readonly compare: ReactNode;
  readonly onOpenVersion: (version: VersionSummary) => void;
  /** Desativa a versão; devolve o motivo da recusa em PT-BR, ou `null` quando foi feito. */
  readonly onDeactivate: (version: number) => Promise<string | null>;
  readonly onRetry: () => void;
  readonly onClose: () => void;
}

interface VersionRowProps {
  readonly version: VersionSummary;
  readonly canOpenAsDraft: boolean;
  readonly canDeactivate: boolean;
  readonly onOpenVersion: (version: VersionSummary) => void;
  readonly onDeactivate: (version: number) => void;
}

interface DeactivateButtonsProps {
  readonly number: number;
  readonly onDeactivate: () => void;
}

/** "Desativar" pede uma confirmação na própria linha: a versão sai de novos inícios e não volta. */
function DeactivateButtons({
  number,
  onDeactivate,
}: Readonly<DeactivateButtonsProps>) {
  const [confirming, setConfirming] = useState(false);
  if (!confirming) {
    return (
      <CButton
        color="warning"
        variant="outline"
        size="sm"
        type="button"
        aria-label={`Desativar a versão ${number}`}
        onClick={() => setConfirming(true)}
      >
        Desativar
      </CButton>
    );
  }
  return (
    <>
      <span className="small">Tirar de novos inícios?</span>
      <CButton
        color="danger"
        size="sm"
        type="button"
        aria-label={`Confirmar a desativação da versão ${number}`}
        onClick={() => {
          setConfirming(false);
          onDeactivate();
        }}
      >
        Confirmar
      </CButton>
      <CButton
        color="secondary"
        variant="ghost"
        size="sm"
        type="button"
        onClick={() => setConfirming(false)}
      >
        Cancelar
      </CButton>
    </>
  );
}

function VersionRow({
  version,
  canOpenAsDraft,
  canDeactivate,
  onOpenVersion,
  onDeactivate,
}: Readonly<VersionRowProps>) {
  return (
    <CListGroupItem className="d-flex flex-wrap align-items-center gap-2">
      <span className="me-auto">
        <strong>{`Versão ${version.number}`}</strong>{' '}
        <span className="small text-body-secondary">
          {`publicada em ${publishedAtText(version.at)}`}
        </span>
        {version.active ? null : (
          <span className="badge text-bg-secondary ms-2">Desativada</span>
        )}
      </span>
      {canOpenAsDraft ? (
        <CButton
          color="secondary"
          variant="outline"
          size="sm"
          type="button"
          aria-label={`Abrir a versão ${version.number} como rascunho`}
          onClick={() => onOpenVersion(version)}
        >
          Abrir como rascunho
        </CButton>
      ) : null}
      {canDeactivate && version.active ? (
        <DeactivateButtons
          number={version.number}
          onDeactivate={() => onDeactivate(version.number)}
        />
      ) : null}
    </CListGroupItem>
  );
}

/** Versões publicadas do processo, da mais nova para a mais antiga, com "Abrir como rascunho", "Desativar" e a comparação. */
export function ProcessVersionsDialog({
  processName,
  reading,
  canOpenAsDraft,
  canDeactivate,
  compare,
  onOpenVersion,
  onDeactivate,
  onRetry,
  onClose,
}: Readonly<ProcessVersionsDialogProps>) {
  const [refusal, setRefusal] = useState<string | null>(null);

  async function deactivate(version: number) {
    setRefusal(await onDeactivate(version));
  }

  return (
    <ListModal title={`Versões de ${processName}`} onClose={onClose}>
      {reading.kind === 'loading' ? (
        <output className="d-block small text-body-secondary">
          Carregando as versões…
        </output>
      ) : null}
      {reading.kind === 'failed' ? (
        <div role="alert" className="small">
          <p className="mb-2">{reading.message}</p>
          <CButton
            color="primary"
            variant="outline"
            size="sm"
            type="button"
            onClick={onRetry}
          >
            Tentar de novo
          </CButton>
        </div>
      ) : null}
      {refusal === null ? null : (
        <p role="alert" className="small text-danger">
          {refusal}
        </p>
      )}
      {reading.kind === 'ready' ? (
        <>
          <CListGroup>
            {[...reading.versions]
              .sort((a, b) => b.number - a.number)
              .map((version) => (
                <VersionRow
                  key={version.number}
                  version={version}
                  canOpenAsDraft={canOpenAsDraft}
                  canDeactivate={canDeactivate}
                  onOpenVersion={onOpenVersion}
                  onDeactivate={(number) => {
                    void deactivate(number);
                  }}
                />
              ))}
          </CListGroup>
          {compare}
        </>
      ) : null}
    </ListModal>
  );
}
