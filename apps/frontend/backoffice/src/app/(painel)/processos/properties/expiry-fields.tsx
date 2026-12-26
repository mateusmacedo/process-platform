import { CFormSelect } from '@coreui/react';
import { useId } from 'react';

import type { BlockData, Duration, ExpiryPolicy } from '../model/blocks';
import { FIELD_LABEL } from '../model/conversion';
import { isRepeated } from '../model/repeated-steps';
import { AssigneeField } from './assignee-field';
import type { ChoiceOption, FieldProps } from './field-controls';

const POLICIES: readonly ChoiceOption<ExpiryPolicy>[] = [
  { value: 'expired-path', label: 'Seguir pela saída "Prazo expirado"' },
  { value: 'open-incident', label: 'Abrir uma intervenção' },
  { value: 'reassign', label: 'Reatribuir a tarefa' },
];

const REMOVES_EXIT =
  ' A saída "Prazo expirado" deixa de existir, e a conexão que saía dela é removida.';

const POLICY_HELP: Readonly<Record<ExpiryPolicy, string>> = {
  'expired-path': 'A tarefa vencida segue pela saída "Prazo expirado".',
  'open-incident': `A etapa para, e uma pessoa resolve na tela "Intervenções": repetir, pular, confirmar o resultado ou reatribuir.${REMOVES_EXIT}`,
  reassign: `A tarefa vencida sai como vencida, e a etapa reabre com o responsável escolhido e o mesmo prazo.${REMOVES_EXIT}`,
};

/** Na etapa que se repete, o prazo é de cada instância, e a saída "Prazo expirado" não existe. */
const INSTANCE_POLICIES: readonly ChoiceOption<ExpiryPolicy>[] = [
  { value: 'expired-path', label: 'Encerrar a instância sem resposta' },
  { value: 'open-incident', label: 'Abrir uma intervenção' },
  { value: 'reassign', label: 'Reatribuir a tarefa' },
];

const INSTANCE_POLICY_HELP: Readonly<Record<ExpiryPolicy, string>> = {
  'expired-path':
    'A instância vencida termina sem resposta, e a etapa segue com as outras.',
  'open-incident':
    'A instância para, e uma pessoa resolve na tela "Intervenções": repetir, pular, confirmar o resultado ou reatribuir.',
  reassign:
    'A tarefa vencida sai como vencida, e a instância reabre com o responsável escolhido e o mesmo prazo.',
};

function isPolicy(value: string): value is ExpiryPolicy {
  return POLICIES.some((option) => option.value === value);
}

/** Tirar o prazo tira também a política de vencimento e o responsável dela, que só valem com prazo. */
export function dueInPatch(dueIn: Duration | undefined): Partial<BlockData> {
  if (dueIn === undefined) {
    return { dueIn, onExpiry: undefined, expiryAssignee: undefined };
  }
  return { dueIn };
}

/** O padrão (seguir a saída de vencimento) não grava nada, e a política que não reatribui apaga o responsável dela. */
export function expiryPatch(policy: ExpiryPolicy): Partial<BlockData> {
  return {
    onExpiry: policy === 'expired-path' ? undefined : policy,
    ...(policy === 'reassign' ? {} : { expiryAssignee: undefined }),
  };
}

/** O que a tarefa humana ou a aprovação faz quando o prazo de atendimento vence; só existe com prazo. */
export function ExpiryPolicyField({ node, update }: Readonly<FieldProps>) {
  const id = useId();
  if (node.data.dueIn === undefined) {
    return null;
  }
  const policy = node.data.onExpiry ?? 'expired-path';
  const repeated = isRepeated(node);
  const policies = repeated ? INSTANCE_POLICIES : POLICIES;
  const help = repeated ? INSTANCE_POLICY_HELP : POLICY_HELP;
  return (
    <div className="mb-3">
      <CFormSelect
        id={id}
        label={FIELD_LABEL.onExpiry}
        value={policy}
        text={help[policy]}
        onChange={(event) => {
          const chosen = event.target.value;
          if (isPolicy(chosen)) {
            update(expiryPatch(chosen));
          }
        }}
      >
        {policies.map((option) => (
          <option key={option.value} value={option.value}>
            {option.label}
          </option>
        ))}
      </CFormSelect>
    </div>
  );
}

/** Quem recebe a tarefa quando o prazo vence e a política é reatribuir; nas outras políticas, não aparece. */
export function ExpiryAssigneeField(props: Readonly<FieldProps>) {
  const { data } = props.node;
  if (data.dueIn === undefined || data.onExpiry !== 'reassign') {
    return null;
  }
  return <AssigneeField {...props} />;
}
