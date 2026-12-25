import { cilPlus } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';
import { type ReactNode, useId } from 'react';

import { EmptyState } from '@/shared/ui/states';

import {
  addCorrelationKey,
  addCorrelationProperty,
} from '../model/correlation-edits';
import { CorrelationKeyCard } from './correlation-key-card';
import { CorrelationPropertyCard } from './correlation-property-card';
import type { DefinitionsTabProps } from './definitions-types';

interface CorrelationSectionProps {
  readonly title: string;
  readonly help: string;
  readonly empty: string;
  readonly createLabel: string;
  readonly readOnly: boolean;
  readonly onCreate: () => void;
  /** Os cartões do que já foi declarado; vazia, a seção mostra o texto de vazio. */
  readonly children: readonly ReactNode[];
}

function CorrelationSection({
  title,
  help,
  empty,
  createLabel,
  readOnly,
  onCreate,
  children,
}: Readonly<CorrelationSectionProps>) {
  const headingId = useId();
  const createButton = readOnly ? null : (
    <CButton color="primary" size="sm" onClick={onCreate}>
      <CIcon icon={cilPlus} aria-hidden="true" className="me-1" />
      {createLabel}
    </CButton>
  );
  return (
    <section aria-labelledby={headingId} className="mb-4">
      <h3 id={headingId} className="h6">
        {title}
      </h3>
      <p className="small text-body-secondary">{help}</p>
      {children.length === 0 ? (
        <EmptyState message={empty}>{createButton}</EmptyState>
      ) : (
        <>
          {children}
          {createButton}
        </>
      )}
    </section>
  );
}

/**
 * A aba da correlação: os dados de negócio que as mensagens levam e as chaves, que dizem a qual execução cada mensagem
 * vai.
 */
export function CorrelationTab(props: Readonly<DefinitionsTabProps>) {
  const { declarations, editor, readOnly } = props;
  return (
    <>
      <CorrelationSection
        title="Propriedades de correlação"
        help="Uma propriedade é um dado de negócio, como o número do pedido. Cada mensagem que o leva tem uma expressão que diz de onde ele sai."
        empty="Nenhuma propriedade de correlação definida."
        createLabel="Nova propriedade"
        readOnly={readOnly}
        onCreate={() =>
          editor.changeDeclarations({
            update: (current) =>
              addCorrelationProperty({
                declarations: current,
                id: editor.createId(),
              }),
          })
        }
      >
        {declarations.correlationProperties.map((property) => (
          <CorrelationPropertyCard
            key={property.id}
            {...props}
            property={property}
          />
        ))}
      </CorrelationSection>
      <CorrelationSection
        title="Chaves de correlação"
        help="A primeira mensagem que a execução envia ou recebe preenche a chave. Daí em diante, só chega a ela a mensagem com os mesmos valores."
        empty="Nenhuma chave de correlação definida. Sem chave, a mensagem casa só pelo nome e só é entregue quando uma única execução a espera."
        createLabel="Nova chave"
        readOnly={readOnly}
        onCreate={() =>
          editor.changeDeclarations({
            update: (current) =>
              addCorrelationKey({
                declarations: current,
                id: editor.createId(),
              }),
          })
        }
      >
        {declarations.correlationKeys.map((correlationKey) => (
          <CorrelationKeyCard
            key={correlationKey.id}
            {...props}
            correlationKey={correlationKey}
          />
        ))}
      </CorrelationSection>
    </>
  );
}
