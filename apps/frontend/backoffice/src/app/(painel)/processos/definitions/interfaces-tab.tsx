import { CButton } from '@coreui/react';
import { useId } from 'react';

import { CheckField } from '@/shared/ui/check-field';

import { contractInterfaces } from '../model/contract-edits';
import { addInterface, withOfferedInterface } from '../model/interface-edits';
import type { InterfaceDeclaration } from '../model/interfaces';
import { declarationIssues, isOfferedInterfacesIssue } from '../model/issues';
import { IssueList } from '../properties/issue-list';
import { ContractCard } from './contract-card';
import type { OpeningParams } from './contract-import/use-import-dialog';
import { CorrelationSection } from './correlation-section';
import type { DefinitionsTabProps } from './definitions-types';
import { InterfaceCard } from './interface-card';

/** As interfaces que o processo diz oferecer e que não existem, com os problemas da lista; sem nada disso, nada. */
function OfferedProblems({
  declarations,
  issues,
  editor,
  readOnly,
}: Readonly<DefinitionsTabProps>) {
  const headingId = useId();
  const baseId = useId();
  const known = new Set(declarations.interfaces.map(({ id }) => id));
  const missing = [...new Set(declarations.supportedInterfaceRefs)].filter(
    (ref) => !known.has(ref),
  );
  const repeated = issues.filter(isOfferedInterfacesIssue);
  if (missing.length === 0 && repeated.length === 0) {
    return null;
  }
  return (
    <section aria-labelledby={headingId} className="mb-4">
      <h3 id={headingId} className="h6">
        Interfaces oferecidas
      </h3>
      {missing.map((ref) => (
        <div key={ref}>
          <CheckField
            id={`${baseId}-${ref}`}
            label="Interface que não existe"
            disabled={readOnly}
            checked
            onChange={() =>
              editor.changeDeclarations({
                update: (current) =>
                  withOfferedInterface({
                    declarations: current,
                    id: ref,
                    offered: false,
                  }),
              })
            }
          />
          <IssueList issues={declarationIssues(issues, ref)} />
        </div>
      ))}
      <IssueList issues={repeated} />
      {repeated.length > 0 && !readOnly ? (
        <p className="small text-body-secondary">
          Desmarque a interface repetida e marque de novo: ela fica uma vez só.
        </p>
      ) : null}
    </section>
  );
}

/** Cada contrato acima das interfaces que ele descreve; no fim, as interfaces escritas à mão. */
function serviceCards(props: Readonly<InterfacesTabProps>) {
  const { declarations, onImport } = props;
  const card = (declared: InterfaceDeclaration) => (
    <InterfaceCard key={declared.id} {...props} declared={declared} />
  );
  const imported = declarations.serviceContracts.flatMap((contract) => [
    <ContractCard
      key={contract.id}
      {...props}
      contract={contract}
      onRefresh={
        onImport && ((opener) => onImport({ opener, contractId: contract.id }))
      }
    />,
    ...contractInterfaces({ declarations, contractId: contract.id }).map(card),
  ]);
  const contracts = new Set(declarations.serviceContracts.map(({ id }) => id));
  const written = declarations.interfaces.filter(
    ({ implementationRef }) => !contracts.has(implementationRef ?? ''),
  );
  return [...imported, ...written.map(card)];
}

export interface InterfacesTabProps extends DefinitionsTabProps {
  /** Abre a importação de um contrato; sem ele, o editor não tem de quem pedir a leitura do arquivo. */
  readonly onImport?: (opening: OpeningParams) => void;
}

/** A aba dos serviços: as interfaces, com as operações de cada uma, e quais delas o próprio processo oferece. */
export function InterfacesTab(props: Readonly<InterfacesTabProps>) {
  const { editor, readOnly, onImport } = props;
  return (
    <>
      {onImport === undefined || readOnly ? null : (
        <CButton
          type="button"
          color="primary"
          variant="outline"
          size="sm"
          className="mb-3"
          onClick={(event) => onImport({ opener: event.currentTarget })}
        >
          Importar contrato
        </CButton>
      )}
      <CorrelationSection
        title="Interfaces de serviço"
        help="Uma interface descreve um serviço: as operações que ele atende, com a mensagem que cada uma recebe, a que devolve e os erros. No bloco, a pessoa escolhe a operação que ele chama ou de que recebe a mensagem."
        empty="Nenhuma interface de serviço definida."
        createLabel="Nova interface"
        canCreate={!readOnly}
        onCreate={() =>
          editor.changeDeclarations({
            update: (current) =>
              addInterface({ declarations: current, id: editor.createId() }),
          })
        }
      >
        {serviceCards(props)}
      </CorrelationSection>
      <OfferedProblems {...props} />
    </>
  );
}
