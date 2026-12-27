import { activityResultOf } from '../activity-choices';
import { useActivityChoicesContext } from '../activity-choices-context';
import {
  addSubscription,
  freeKeys,
} from '../model/correlation-subscription-edits';
import { offeredSteps } from '../model/data-catalog';
import { CorrelationSection } from './correlation-section';
import { CorrelationSubscriptionCard } from './correlation-subscription-card';
import type { DefinitionsTabProps } from './definitions-types';

/**
 * As assinaturas de correlação: as chaves que o processo calcula pelos dados dele.
 *
 * NOTE: elas leem os dados do processo principal; o que se produz dentro de um subprocesso chega pelas saídas dele.
 */
export function CorrelationSubscriptions(props: Readonly<DefinitionsTabProps>) {
  const { declarations, graph, editor, readOnly } = props;
  const activityResult = activityResultOf(
    useActivityChoicesContext(),
    declarations,
  );
  const steps = offeredSteps({ graph, activityResult, declarations });
  const hasFreeKey = freeKeys(declarations).length > 0;
  const firstStep =
    declarations.correlationKeys.length === 0
      ? 'Crie antes uma chave de correlação.'
      : 'Sem ela, são as mensagens que preenchem a chave.';

  return (
    <CorrelationSection
      title="Assinaturas de correlação"
      help="A assinatura diz de qual dado do processo sai cada propriedade de uma chave. O valor é calculado pelos dados do processo e acompanha a mudança deles; a mensagem nunca o preenche. A mesma mensagem chega a todas as esperas em que a chave casar."
      empty={`Nenhuma assinatura de correlação definida. ${firstStep}`}
      createLabel="Nova assinatura"
      canCreate={!readOnly && hasFreeKey}
      onCreate={() =>
        editor.changeDeclarations({
          update: (current) =>
            addSubscription({
              declarations: current,
              id: editor.createId(),
            }),
        })
      }
    >
      {declarations.correlationSubscriptions.map((subscription) => (
        <CorrelationSubscriptionCard
          key={subscription.id}
          {...props}
          subscription={subscription}
          steps={steps}
        />
      ))}
    </CorrelationSection>
  );
}
