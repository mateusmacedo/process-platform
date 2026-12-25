import {
  addCorrelationKey,
  addCorrelationProperty,
} from '../model/correlation-edits';
import { CorrelationKeyCard } from './correlation-key-card';
import { CorrelationPropertyCard } from './correlation-property-card';
import { CorrelationSection } from './correlation-section';
import { CorrelationSubscriptions } from './correlation-subscriptions';
import type { DefinitionsTabProps } from './definitions-types';

/**
 * A aba da correlação: os dados de negócio que as mensagens levam, as chaves, que dizem a qual execução cada mensagem
 * vai, e as assinaturas, que calculam uma chave pelos dados do processo.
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
        canCreate={!readOnly}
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
        help="A primeira mensagem que a execução envia ou recebe preenche a chave. Daí em diante, só chega a ela a mensagem com os mesmos valores. A chave com assinatura é diferente: os dados do processo a calculam, e nenhuma mensagem a preenche."
        empty="Nenhuma chave de correlação definida. Sem chave, a mensagem casa só pelo nome e só é entregue quando uma única execução a espera."
        createLabel="Nova chave"
        canCreate={!readOnly}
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
      <CorrelationSubscriptions {...props} />
    </>
  );
}
