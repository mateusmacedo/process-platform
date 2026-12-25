import { useId } from 'react';

import { CheckField } from '@/shared/ui/check-field';

import { addInterface, withOfferedInterface } from '../model/interface-edits';
import { declarationIssues, isOfferedInterfacesIssue } from '../model/issues';
import { IssueList } from '../properties/issue-list';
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

/** A aba dos serviços: as interfaces, com as operações de cada uma, e quais delas o próprio processo oferece. */
export function InterfacesTab(props: Readonly<DefinitionsTabProps>) {
  const { declarations, editor, readOnly } = props;
  return (
    <>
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
        {declarations.interfaces.map((declared) => (
          <InterfaceCard key={declared.id} {...props} declared={declared} />
        ))}
      </CorrelationSection>
      <OfferedProblems {...props} />
    </>
  );
}
