import type { RouteTitles } from './breadcrumbs';

/** Títulos que o breadcrumb mostra. Cada página nova do painel ganha uma entrada aqui. */
export const routeTitles: RouteTitles = {
  '/': 'Início',
  '/quadro': 'Quadro',
  '/quadro/automacoes': 'Automações',
  '/processos': 'Processos',
  '/processos/execucao': 'Execuções',
  '/processos/tarefas': 'Minhas tarefas',
  '/processos/intervencoes': 'Intervenções',
  '/processos/migracoes': 'Migração de execuções',
  '/administracao/espacos': 'Espaços de trabalho',
  '/administracao/espacos/espaco': 'Espaço de trabalho',
  '/administracao/conexoes': 'Conexões',
  '/administracao/parceiros': 'Parceiros',
  '/administracao/integracoes': 'Integrações',
  '/administracao/pessoas': 'Pessoas',
  '/perfil': 'Perfil',
  '/sem-acesso': 'Sem acesso',
};
