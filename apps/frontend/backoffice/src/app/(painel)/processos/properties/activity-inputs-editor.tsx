import type {
  ActivityProperty,
  ActivityType,
} from '@/shared/api/activity-type-contract';

import { propertyTypeLabel } from '../activity-choices';
import { MISSING_INPUT } from '../activity-problems';
import { inputExpression } from '../model/activity-inputs';
import { FIELD_LABEL } from '../model/conversion';
import type { ProcessIssue } from '../model/issues';
import type { ProcessNode } from '../process-graph';
import { ExpressionInput, itemIssue } from './expression-input';
import type { ActivityCommands } from './panel-commands';

const PLACEHOLDER = 'etapas.<bloco>.<campo>';

/** Os problemas que a validação do `process` prende ao campo da entrada, pelo nome dele. */
const INPUT_CODES = ['activity-input-missing', 'activity-input-expression'];

interface InputRowProps {
  readonly node: ProcessNode;
  readonly property: ActivityProperty;
  readonly missing: boolean;
  readonly issues: readonly ProcessIssue[];
  readonly commands: ActivityCommands;
}

/** O aviso local do campo obrigatório sem expressão, no formato que o campo de expressão mostra. */
function missingIssue(params: InputRowProps): ProcessIssue | undefined {
  const { node, property, missing } = params;
  if (!missing) {
    return undefined;
  }
  return {
    key: `activity-input-missing:${node.id}:${property.name}`,
    message: MISSING_INPUT,
    severity: 'error',
    nodeId: node.id,
  };
}

/**
 * O problema da linha: o aviso local do campo obrigatório vazio, que aparece na hora e diz o mesmo que o da validação,
 * e, sem ele, o que o `process` apontou para o campo.
 */
function rowIssue(params: InputRowProps): ProcessIssue | undefined {
  const { node, property, issues } = params;
  return (
    missingIssue(params) ??
    itemIssue({
      issues,
      codes: INPUT_CODES,
      nodeId: node.id,
      itemId: property.name,
    })
  );
}

function InputRow(props: Readonly<InputRowProps>) {
  const { node, property, commands } = props;
  const kind = propertyTypeLabel(property);
  const requirement = property.required ? 'obrigatório' : 'opcional';
  const accepted =
    property.options.length > 0
      ? ` Valores aceitos: ${property.options.join(', ')}.`
      : '';
  return (
    <li>
      <div className="small">
        <span className="fw-semibold">{property.title}</span>
        <span className="text-body-secondary">{` · ${kind} · ${requirement}.${accepted}`}</span>
      </div>
      <ExpressionInput
        name={`Expressão de ${property.title}`}
        placeholder={PLACEHOLDER}
        value={inputExpression({ data: node.data, key: property.name })}
        issue={rowIssue(props)}
        onChange={(expression) =>
          commands.setActivityInput({
            nodeId: node.id,
            key: property.name,
            expression,
          })
        }
      />
    </li>
  );
}

export interface ActivityInputsEditorProps {
  readonly node: ProcessNode;
  readonly activity: ActivityType;
  /** Os campos obrigatórios ainda sem expressão. */
  readonly missing: ReadonlySet<string>;
  readonly issues: readonly ProcessIssue[];
  readonly commands: ActivityCommands;
}

/** Uma expressão por campo da entrada da atividade, com o nome, o tipo e se é obrigatório, lidos do esquema dela. */
export function ActivityInputsEditor({
  node,
  activity,
  missing,
  issues,
  commands,
}: Readonly<ActivityInputsEditorProps>) {
  return (
    <fieldset className="mb-3">
      <legend className="fs-6 fw-semibold">{FIELD_LABEL.inputMappings}</legend>
      {activity.input.length === 0 ? (
        <p className="small text-body-secondary mb-0">
          A atividade não recebe dados.
        </p>
      ) : (
        <ul className="list-unstyled d-grid gap-3 mb-0">
          {activity.input.map((property) => (
            <InputRow
              key={property.name}
              node={node}
              property={property}
              missing={missing.has(property.name)}
              issues={issues}
              commands={commands}
            />
          ))}
        </ul>
      )}
    </fieldset>
  );
}
