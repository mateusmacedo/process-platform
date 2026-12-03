import { blockName, type Duration, type GraphNode, kindOf } from './blocks';
import { FIELD_LABEL } from './conversion';
import { isDateTime, isDuration, isSchedule } from './fields';
import { nameKey } from './names';
import type { NewIssue, NodeRulesParams } from './validation-rule';

type DurationField = 'dueIn' | 'deadline' | 'duration' | 'timeout';

const DURATION_FIELDS: readonly DurationField[] = [
  'dueIn',
  'deadline',
  'duration',
  'timeout',
];

function isBlank(value: string | undefined): boolean {
  return (value ?? '').trim() === '';
}

function invalidDurations(node: GraphNode): NewIssue[] {
  const issues: NewIssue[] = [];
  for (const field of DURATION_FIELDS) {
    const value: Duration | undefined = node.data[field];
    if (value !== undefined && !isDuration(value)) {
      issues.push({
        code: `invalid-${field}`,
        message: `${blockName(node)}: ${FIELD_LABEL[field].toLowerCase()} inválido.`,
      });
    }
  }
  return issues;
}

function startModeIssues(node: GraphNode): NewIssue[] {
  const { data } = node;
  if (data.trigger === 'schedule' && !isSchedule(data.schedule)) {
    return [
      {
        code: 'missing-schedule',
        message: `${blockName(node)}: o agendamento está incompleto.`,
      },
    ];
  }
  if (data.trigger === 'message' && isBlank(data.triggerMessage)) {
    return [
      {
        code: 'missing-trigger-message',
        message: `${blockName(node)}: indique a mensagem que inicia o processo.`,
      },
    ];
  }
  return [];
}

function timerModeIssues(node: GraphNode): NewIssue[] {
  const { data } = node;
  if (data.timerMode === 'until') {
    if (isDateTime(data.until)) {
      return [];
    }
    return [
      {
        code: 'missing-until',
        message: `${blockName(node)}: indique a data e o horário.`,
      },
    ];
  }
  if (data.duration !== undefined) {
    return [];
  }
  return [
    {
      code: 'missing-duration',
      message: `${blockName(node)}: indique a duração da espera.`,
    },
  ];
}

function exceptionModeIssues(node: GraphNode): NewIssue[] {
  const { data } = node;
  if (data.exceptionTrigger === 'timeout' && data.timeout === undefined) {
    return [
      {
        code: 'missing-timeout',
        message: `${blockName(node)}: indique o tempo limite.`,
      },
    ];
  }
  return [];
}

function endModeIssues(node: GraphNode): NewIssue[] {
  const { data } = node;
  if (data.outcome === 'other' && isBlank(data.outcomeLabel)) {
    return [
      {
        code: 'missing-outcome-label',
        message: `${blockName(node)}: dê um nome ao desfecho.`,
      },
    ];
  }
  return [];
}

/** O que cada tipo exige conforme o modo escolhido: o modo vale só com o dado que ele pede. */
function modeIssues(node: GraphNode): NewIssue[] {
  switch (kindOf(node)) {
    case 'start':
      return startModeIssues(node);
    case 'timer':
      return timerModeIssues(node);
    case 'exception':
      return exceptionModeIssues(node);
    case 'end':
      return endModeIssues(node);
    default:
      return [];
  }
}

/** Campos com formato próprio: durações válidas e o dado que cada modo pede. */
export function fieldRules(params: NodeRulesParams): NewIssue[] {
  const { node } = params;
  return [...invalidDurations(node), ...modeIssues(node)];
}

/**
 * Ramos precisam de nome, de nomes distintos (o nome vira o rótulo da conexão e o da porta) e de um caminho padrão
 * sem condição, porque ele é justamente o que segue quando nenhuma condição é atendida.
 */
export function branchNameRules(params: NodeRulesParams): NewIssue[] {
  const { node } = params;
  const name = blockName(node);
  const issues: NewIssue[] = [];
  const seen = new Set<string>();
  for (const branch of node.data.branches ?? []) {
    const key = nameKey(branch.label);
    if (key === '') {
      issues.push({
        code: 'unnamed-branch',
        branchId: branch.id,
        message: `${name}: há um ramo sem nome.`,
      });
    } else if (seen.has(key)) {
      issues.push({
        code: 'duplicate-branch',
        branchId: branch.id,
        message: `${name}: há mais de um ramo chamado "${branch.label.trim()}".`,
      });
    }
    seen.add(key);
    const isDefault = branch.id === node.data.defaultBranchId;
    if (isDefault && !isBlank(branch.condition)) {
      issues.push({
        code: 'default-with-condition',
        branchId: branch.id,
        message: `${name}: o caminho padrão "${branch.label}" não pode ter condição.`,
      });
    }
  }
  return issues;
}
