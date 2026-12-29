# GH-313: maturidade do produto

Milestone [Maturidade do produto](https://github.com/mateusmacedo/process-platform/milestone/38), trabalho por tema, sem entrega do roadmap. Nasceu da revisão do projeto inteiro de 29/12/2026. As decisões estão em [GH-313-relatorio-de-decisoes.md](./GH-313-relatorio-de-decisoes.md).

Princípio do mantenedor: maturidade, robustez, desempenho, qualidade e segurança vêm antes de velocidade de entrega, de simplicidade e de facilidade de manter.

Primeiro vêm as correções que afetam a Operação assistida, por ordem do mantenedor: [GH-313-antes-da-operacao-assistida.md](./GH-313-antes-da-operacao-assistida.md).

## Escopo confirmado em 29/12/2026

São nove issues por propósito e 39 partes, com 312 pontos. O contexto, o escopo e os critérios de aceite estão em cada issue.

### [#313](https://github.com/mateusmacedo/process-platform/issues/313) Dado e acesso protegidos em todos os serviços

| Parte                                                               | Título                                                        | Prioridade | Pontos |
| ------------------------------------------------------------------- | ------------------------------------------------------------- | ---------- | ------ |
| [#322](https://github.com/mateusmacedo/process-platform/issues/322) | Espaço excluído deixa de ter efeito em todos os serviços      | P0         | 8      |
| [#323](https://github.com/mateusmacedo/process-platform/issues/323) | Edição simultânea não apaga a mudança de outra pessoa         | P0         | 13     |
| [#324](https://github.com/mateusmacedo/process-platform/issues/324) | Registro de mudanças mostra só a tarefa que a pessoa pode ler | P0         | 5      |
| [#325](https://github.com/mateusmacedo/process-platform/issues/325) | Pedido repetido não cria dois registros                       | P1         | 8      |
| [#326](https://github.com/mateusmacedo/process-platform/issues/326) | Falha do serviço de acesso não vira erro interno nos outros   | P1         | 5      |
| [#327](https://github.com/mateusmacedo/process-platform/issues/327) | Escritas simultâneas não gravam estado inválido               | P1         | 8      |
| [#328](https://github.com/mateusmacedo/process-platform/issues/328) | Tempo real e sessão com limites próprios                      | P1         | 5      |

### [#314](https://github.com/mateusmacedo/process-platform/issues/314) Operação confiável de eventos, arquivos, traces e ambiente

| Parte                                                               | Título                                                            | Prioridade | Pontos |
| ------------------------------------------------------------------- | ----------------------------------------------------------------- | ---------- | ------ |
| [#329](https://github.com/mateusmacedo/process-platform/issues/329) | Evento, lote e gravação repetida nunca somem sem registro         | P0         | 8      |
| [#330](https://github.com/mateusmacedo/process-platform/issues/330) | Ambiente local não alcança a AWS real nem expõe medidas sem login | P1         | 3      |
| [#333](https://github.com/mateusmacedo/process-platform/issues/333) | Arquivo órfão é removido e arquivo ausente tem erro próprio       | P2         | 5      |
| [#334](https://github.com/mateusmacedo/process-platform/issues/334) | Trace sai do serviço já sem endereço nem identificador            | P2         | 3      |
| [#335](https://github.com/mateusmacedo/process-platform/issues/335) | Limites e capacidade medidos, com a fonte escrita                 | P2         | 8      |

### [#315](https://github.com/mateusmacedo/process-platform/issues/315) Integrações com sistemas externos seguras e completas

| Parte                                                               | Título                                                               | Prioridade | Pontos |
| ------------------------------------------------------------------- | -------------------------------------------------------------------- | ---------- | ------ |
| [#336](https://github.com/mateusmacedo/process-platform/issues/336) | Resposta externa grande não vira dado incompleto                     | P0         | 5      |
| [#337](https://github.com/mateusmacedo/process-platform/issues/337) | Entrada pública e saída para fora com limite e revisão de segurança  | P0         | 8      |
| [#338](https://github.com/mateusmacedo/process-platform/issues/338) | Entrada externa com resultado real, tipo de cartão e campos mapeados | P1         | 13     |

### [#316](https://github.com/mateusmacedo/process-platform/issues/316) Automações do quadro que alcançam todos os cartões e agem fora dele

| Parte                                                               | Título                                                     | Prioridade | Pontos |
| ------------------------------------------------------------------- | ---------------------------------------------------------- | ---------- | ------ |
| [#339](https://github.com/mateusmacedo/process-platform/issues/339) | Automação agendada alcança todos os cartões da coluna      | P0         | 5      |
| [#340](https://github.com/mateusmacedo/process-platform/issues/340) | Automações que notificam pessoas e chamam conectores       | P1         | 13     |
| [#341](https://github.com/mateusmacedo/process-platform/issues/341) | Cartão criado por evento: escolher o tipo e tentar de novo | P1         | 8      |

### [#317](https://github.com/mateusmacedo/process-platform/issues/317) Quadro e cartões com todas as funções que já tiveram

| Parte                                                               | Título                                                            | Prioridade | Pontos |
| ------------------------------------------------------------------- | ----------------------------------------------------------------- | ---------- | ------ |
| [#342](https://github.com/mateusmacedo/process-platform/issues/342) | Excluir cartão e excluir de vez do arquivo                        | P1         | 8      |
| [#343](https://github.com/mateusmacedo/process-platform/issues/343) | Copiar só o cartão ou com os filhos, levando comentários e anexos | P1         | 8      |
| [#344](https://github.com/mateusmacedo/process-platform/issues/344) | Hierarquia completa no progresso e na conclusão dos cartões       | P1         | 8      |
| [#345](https://github.com/mateusmacedo/process-platform/issues/345) | Processo no cartão com situação completa e todas as ações         | P1         | 13     |
| [#346](https://github.com/mateusmacedo/process-platform/issues/346) | Quadro novo pronto para uso e escolha de exibição lembrada        | P2         | 3      |

### [#318](https://github.com/mateusmacedo/process-platform/issues/318) Execução e migração de processos sem ponto cego

| Parte                                                               | Título                                                                     | Prioridade | Pontos |
| ------------------------------------------------------------------- | -------------------------------------------------------------------------- | ---------- | ------ |
| [#347](https://github.com/mateusmacedo/process-platform/issues/347) | Execução mostra nova tentativa e espera por vaga, sem travar ramo paralelo | P1         | 13     |
| [#348](https://github.com/mateusmacedo/process-platform/issues/348) | Migração de execuções: análise completa antes de uma ação sem volta        | P1         | 13     |
| [#349](https://github.com/mateusmacedo/process-platform/issues/349) | Gateways exclusivo, inclusivo e paralelo com os requisitos que faltam      | P1         | 8      |
| [#350](https://github.com/mateusmacedo/process-platform/issues/350) | Motor de execução dividido e dívida de código sem exceção aberta           | P2         | 13     |

### [#319](https://github.com/mateusmacedo/process-platform/issues/319) Tarefas, formulários e rascunho do processo completos

| Parte                                                               | Título                                                                                | Prioridade | Pontos |
| ------------------------------------------------------------------- | ------------------------------------------------------------------------------------- | ---------- | ------ |
| [#351](https://github.com/mateusmacedo/process-platform/issues/351) | Filtros por responsável, papel e atraso nas tarefas e nas etapas do quadro            | P1         | 5      |
| [#352](https://github.com/mateusmacedo/process-platform/issues/352) | Formulários: grupo de linhas completo, conferência no incidente e regra sempre válida | P1         | 13     |
| [#353](https://github.com/mateusmacedo/process-platform/issues/353) | Simulação com dados de exemplo e histórico de revisões do rascunho                    | P2         | 8      |

### [#320](https://github.com/mateusmacedo/process-platform/issues/320) Acompanhamento do trabalho e experiência do painel

| Parte                                                               | Título                                                                              | Prioridade | Pontos |
| ------------------------------------------------------------------- | ----------------------------------------------------------------------------------- | ---------- | ------ |
| [#354](https://github.com/mateusmacedo/process-platform/issues/354) | Atividade recente do espaço, linha do tempo única e histórico da tarefa na execução | P1         | 13     |
| [#355](https://github.com/mateusmacedo/process-platform/issues/355) | Painel com contraste, foco e consultas corretos                                     | P1         | 8      |
| [#356](https://github.com/mateusmacedo/process-platform/issues/356) | Telas de automação, integração e migração atualizam sozinhas e listam tudo          | P2         | 5      |
| [#357](https://github.com/mateusmacedo/process-platform/issues/357) | Tempo por etapa e definição de tempo reutilizável                                   | P2         | 13     |

### [#321](https://github.com/mateusmacedo/process-platform/issues/321) Provas, esteira e documentação que sustentam a qualidade

| Parte                                                               | Título                                                                 | Prioridade | Pontos |
| ------------------------------------------------------------------- | ---------------------------------------------------------------------- | ---------- | ------ |
| [#358](https://github.com/mateusmacedo/process-platform/issues/358) | Testes contra o Floci com rodada obrigatória e prova guardada          | P1         | 8      |
| [#359](https://github.com/mateusmacedo/process-platform/issues/359) | Esteira barra perda de função, simulado divergente e decisão sem fonte | P1         | 8      |
| [#360](https://github.com/mateusmacedo/process-platform/issues/360) | Dependências atualizadas e vigiadas sem trabalho manual                | P1         | 5      |
| [#361](https://github.com/mateusmacedo/process-platform/issues/361) | Documentação igual ao que o código faz                                 | P2         | 5      |
| [#362](https://github.com/mateusmacedo/process-platform/issues/362) | Esteira sem verificação repetida                                       | P2         | 3      |

## Ordem

1. As 7 partes P0: [#322](https://github.com/mateusmacedo/process-platform/issues/322), [#323](https://github.com/mateusmacedo/process-platform/issues/323), [#324](https://github.com/mateusmacedo/process-platform/issues/324), [#329](https://github.com/mateusmacedo/process-platform/issues/329), [#336](https://github.com/mateusmacedo/process-platform/issues/336), [#337](https://github.com/mateusmacedo/process-platform/issues/337), [#339](https://github.com/mateusmacedo/process-platform/issues/339).
2. As partes P1. A divisão do motor ([#350](https://github.com/mateusmacedo/process-platform/issues/350), P2) é avaliada antes das partes que mudam a execução.
3. As partes P2.

Cada parte tem plano próprio antes do código, com a tela e a observabilidade dela. O achado que só foi lido no código começa por ser reproduzido.

## Fora do escopo

- Já têm issue: a compensação (#168, #197 e #222), o subprocesso de evento (#166, #196 e #207) e a partida lenta do `access` (#303 e #311).
- Esperam decisão do mantenedor: as escolhas da #275; o movimento manual de coluna durante a execução; o início de processo não vinculado ao quadro; quem remove comentário e anexo de outra pessoa, e os limites do cartão; o token de máquina autorizado só pelo escopo; quem delega etapa e o teto diário da conferência por API; e as duas regras do repositório escritas como definição dele sem a fala que as sustente.
- A conferência dos 801 critérios de aceite das issues fechadas está em andamento. O que ela achar é apresentado ao mantenedor antes de virar issue nesta milestone.
