import {
  type ActivityChoices,
  activityId,
  activityLabel,
  offeredActivities,
} from '../activity-choices';
import { useActivityChoicesContext } from '../activity-choices-context';
import { activityNameOf, activitySwitch } from '../activity-switch';
import { useDeclarations } from '../declarations-context';
import { kindOf, usesActivity } from '../model/block-specs';
import type { BlockKind } from '../model/blocks';
import { FIELD_LABEL } from '../model/conversion';
import type { ProcessIssue } from '../model/issues';
import type { OfferedOperation } from '../model/offered-operations';
import { boundOperation, guidedChange } from '../model/operation-activity';
import {
  catalogOperationChange,
  operationChange,
} from '../model/operation-choice';
import { hasOperationOf, operationInForce } from '../model/operation-in-force';
import { operationOrigin } from '../model/operation-refs';
import { transportLine } from '../model/service-contracts';
import type { ProcessNode } from '../process-graph';
import { blockIssue } from './expression-input';
import { OPERATION_CODES, OperationSelect } from './operation-select';
import type { PanelCommands } from './panel-commands';

const EMPTY_HINT: Partial<Record<BlockKind, string>> = {
  'automated-task': 'Sem escolha, vale a operação da atividade do bloco.',
  'send-message':
    'Sem escolha, vale a operação da mensagem ou a da atividade do bloco.',
};
const MESSAGE_EMPTY_HINT =
  'Sem escolha, vale a operação da plataforma para a mensagem.';

/** O que muda no bloco com a operação de uma interface do processo. */
const DECLARED_HINT: Partial<Record<BlockKind, string>> = {
  'automated-task': 'A atividade do bloco é quem chama o serviço.',
  'send-message':
    'A atividade do bloco é quem chama o serviço; a mensagem ainda preenche as chaves de correlação.',
};

interface CatalogOperationsParams {
  readonly node: ProcessNode;
  readonly choices: ActivityChoices;
}

/** As atividades que o bloco aceita, cada uma como a operação dela; nenhuma enquanto o catálogo não chega. */
function catalogOperations({
  node,
  choices,
}: CatalogOperationsParams): readonly OfferedOperation[] {
  const kind = kindOf(node);
  if (!usesActivity(kind) || choices.activities.kind !== 'ready') {
    return [];
  }
  return offeredActivities({
    activities: choices.activities.value.filter(
      (activity) => activity.contract === undefined,
    ),
    kind,
    current: node.data.operationRef,
  }).map((activity) => ({
    id: activityId(activity),
    name: activityLabel(activity),
  }));
}

export interface BlockOperationFieldProps {
  readonly node: ProcessNode;
  readonly issues: readonly ProcessIssue[];
  readonly commands: Pick<PanelCommands, 'updateBlock'>;
}

/** A operação de serviço que o bloco chama ou de que recebe a mensagem; a do catálogo escolhe também a atividade. */
export function BlockOperationField({
  node,
  issues,
  commands,
}: Readonly<BlockOperationFieldProps>) {
  const declarations = useDeclarations();
  const choices = useActivityChoicesContext();
  const { data } = node;
  const kind = kindOf(node);
  const isDeclared = hasOperationOf({ node, origin: 'declared' });

  function choose(operationRef: string | undefined) {
    const fromCatalog =
      operationRef !== undefined && operationOrigin(operationRef) === 'catalog';
    const activityPatch = fromCatalog
      ? activitySwitch({ data, id: operationRef, choices })
      : undefined;
    const patch =
      activityPatch === undefined
        ? declaredPatch(operationRef)
        : catalogOperationChange(activityPatch);
    commands.updateBlock({ nodeId: node.id, patch, typing: null });
  }

  /** A operação de uma interface ou nenhuma; no bloco que executa atividade, o contrato importado a preenche. */
  function declaredPatch(operationRef: string | undefined) {
    const patch = operationChange({ node, operationRef, declarations });
    if (!usesActivity(kind) || choices.activities.kind !== 'ready') {
      return patch;
    }
    const activities = choices.activities.value;
    const guided = guidedChange({
      data,
      operationRef,
      declarations,
      activities,
    });
    return { ...patch, ...guided };
  }

  const bound = boundOperation({
    declarations,
    operationRef: data.operationRef,
  });

  return (
    <>
      <OperationSelect
        label={FIELD_LABEL.operationRef}
        declarations={declarations}
        catalog={catalogOperations({ node, choices })}
        activityName={activityNameOf(choices)}
        messageRef={kind === 'automated-task' ? undefined : data.messageRef}
        inForce={operationInForce(node)}
        emptyHint={EMPTY_HINT[kind] ?? MESSAGE_EMPTY_HINT}
        chosenHint={isDeclared ? DECLARED_HINT[kind] : undefined}
        issue={blockIssue({ issues, codes: OPERATION_CODES, nodeId: node.id })}
        onChoose={choose}
      />
      {bound === undefined ? null : (
        <p className="small text-body-secondary text-break">
          {`Transporte: ${transportLine(bound.binding)}`}
        </p>
      )}
    </>
  );
}
