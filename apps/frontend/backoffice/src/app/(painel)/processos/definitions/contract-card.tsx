'use client';

import { CButton } from '@coreui/react';
import { useId, useState } from 'react';

import {
  connectContract,
  contractConnection,
  contractInterfaces,
  contractUsage,
  reconnectBlocks,
  removeContract,
} from '../model/contract-edits';
import { declarationIssues } from '../model/issues';
import type { ServiceContract } from '../model/service-contracts';
import { IssueList } from '../properties/issue-list';
import { ConnectionField } from './contract-import/connection-field';
import { type DefinitionsTabProps, inUseMessage } from './definitions-types';
import { RemoveAction } from './remove-action';

export interface ContractCardProps extends DefinitionsTabProps {
  readonly contract: ServiceContract;
  /** Abre a reimportação; sem ele, o editor não tem de quem pedir a leitura do arquivo. */
  readonly onRefresh?: (opener: HTMLElement) => void;
}

function sourceText({ source }: ServiceContract): string {
  return source.version === undefined
    ? `Importado de ${source.title ?? source.format}`
    : `Importado de ${source.title} (versão ${source.version})`;
}

function operationCount(
  declarations: ContractCardProps['declarations'],
  contractId: string,
): string {
  const count = contractInterfaces({ declarations, contractId }).flatMap(
    ({ operations }) => operations,
  ).length;
  return count === 1 ? '1 operação' : `${count} operações`;
}

/** O contrato importado: de onde veio, a conexão do serviço, a atualização e a remoção. */
export function ContractCard({
  contract,
  declarations,
  graph,
  issues,
  editor,
  readOnly,
  onRefresh,
}: Readonly<ContractCardProps>) {
  const headingId = useId();
  const [refusal, setRefusal] = useState<string | null>(null);
  const contractId = contract.id;
  const connection = contractConnection({ declarations, contractId });

  function connect(to: string | undefined) {
    editor.changeDeclarations({
      update: (current) =>
        connectContract({
          declarations: current,
          contractId,
          connectionId: to,
        }),
      updateGraph: (current) =>
        reconnectBlocks({
          graph: current,
          declarations,
          contractId,
          from: connection,
          to,
        }),
    });
  }

  function remove() {
    const usage = contractUsage({ graph, declarations, contractId });
    if (usage.length > 0) {
      setRefusal(inUseMessage(usage));
      return;
    }
    editor.changeDeclarations({
      update: (current) =>
        removeContract({ graph, declarations: current, contractId }),
    });
  }

  return (
    <section aria-labelledby={headingId} className="border rounded p-3 mb-2">
      <h4 id={headingId} className="h6">{`Contrato ${contract.name}`}</h4>
      <p className="small text-body-secondary mb-2">
        {`${sourceText(contract)} · ${operationCount(declarations, contractId)}`}
      </p>
      <IssueList
        issues={[
          ...declarationIssues(issues, contractId),
          ...declarationIssues(issues, contract.endPointRef),
        ]}
      />
      <ConnectionField
        value={connection}
        disabled={readOnly}
        onChange={connect}
      />
      {readOnly || onRefresh === undefined ? null : (
        <CButton
          type="button"
          color="secondary"
          variant="outline"
          size="sm"
          className="me-2"
          aria-label={`Atualizar com novo arquivo: ${contract.name}`}
          onClick={(event) => onRefresh(event.currentTarget)}
        >
          Atualizar com novo arquivo
        </CButton>
      )}
      <RemoveAction
        label="Remover"
        accessibleName={`Remover o contrato ${contract.name}`}
        refusal={refusal}
        readOnly={readOnly}
        onRemove={remove}
      />
    </section>
  );
}
