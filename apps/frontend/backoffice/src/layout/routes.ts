import type { RouteTitles } from './breadcrumbs';

/** Títulos que o breadcrumb mostra. Cada página nova do painel ganha uma entrada aqui. */
export const routeTitles: RouteTitles = {
  '/': 'Início',
  '/quadro': 'Quadro',
  '/processos': 'Processos',
  '/processos/execucao': 'Execuções',
  '/processos/tarefas': 'Minhas tarefas',
  '/processos/intervencoes': 'Intervenções',
  '/administracao/espacos': 'Espaços de trabalho',
  '/administracao/espacos/espaco': 'Espaço de trabalho',
  '/administracao/conexoes': 'Conexões',
  '/administracao/pessoas': 'Pessoas',
  '/perfil': 'Perfil',
  '/sem-acesso': 'Sem acesso',
};
