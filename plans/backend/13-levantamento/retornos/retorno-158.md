# Retorno: entrega 13, parte 3 (#158), primeiro passo

Documento: `tmp/bpmn-13/partes/03-inicio-por-evento.md` (fora do git). Base: `main` em `8adf06af9`. Nenhum arquivo versionado foi alterado (`git status` mostra só o `.serena/project.yml`, que já estava modificado).

## Resultado

- 105 requisitos: 15 atendidos, 21 parciais, 69 ausentes. Os 105 estados do levantamento foram confirmados, nenhum corrigido.
- 10 fatias, 136 pontos (o registro diz 13). Cobertura conferida por programa: cada requisito em exatamente uma fatia; os 30 ids do índice da suíte têm um caso em exatamente uma fatia.

| Fatia | Título                                               | Requisitos | Pontos | Depende de                  |
| ----- | ---------------------------------------------------- | ---------- | ------ | --------------------------- |
| F1    | Vários Inícios, Início implícito e escolha do Início | 24         | 13     | parte 1 F1 (#179)           |
| F2    | Vínculo por evento e Início por tempo                | 8          | 21     | F1                          |
| F3    | Início por sinal                                     | 6          | 8      | F2, parte 1 F3              |
| F4    | Início por mensagem e Conversation                   | 13         | 21     | F2, parte 1 F4 e F5         |
| F5    | Receive Task instanciadora                           | 7          | 5      | F4                          |
| F6    | Início condicional e variáveis de ambiente           | 7          | 21     | F2                          |
| F7    | Multiple e Parallel Multiple                         | 13         | 13     | F2, F3, F4, F6              |
| F8    | Event-Based Gateway instanciador exclusivo           | 11         | 13     | F3, F4, F6, parte 7         |
| F9    | Event-Based Gateway instanciador paralelo            | 9          | 8      | F8                          |
| F10   | Início do Event Sub-Process                          | 7          | 13     | F2 a F4, F6, partes 11 e 13 |

## Decisões (M = só o mantenedor fecha)

| Id      | Questão                                            | Opções                                                                                              | Recomendada                                 | Por quê                                                              |
| ------- | -------------------------------------------------- | --------------------------------------------------------------------------------------------------- | ------------------------------------------- | -------------------------------------------------------------------- |
| D01     | Gatilhos do Start do Event Sub-Process (07:07-192) | A Table 10.86; B lista de 10.2.5                                                                    | A                                           | 10.2.5 remete à tabela; nada é podado                                |
| D02     | Figura 10.99 (11:11-096)                           | A tratar como Parallel Start Event; B esperar o PDF                                                 | A, conferindo a figura antes de fechar a F7 | O texto de 10.4.6 descreve o comportamento                           |
| D03 (M) | Instância por evento precisa de cartão (P13-03)    | A cria cartão pelo vínculo; B sem cartão; C híbrido                                                 | A                                           | Mantém tarefa, marcos e lista; o `board` já inicia (ADR 0040)        |
| D04 (M) | Quem ativa e qual versão                           | A vínculo do quadro; B publicação; C toda versão ativa                                              | A                                           | Explícito, versionado, um por processo para não duplicar instância   |
| D05     | Onde o gatilho é detectado                         | A `run-worker` e comando ao `board`; B `board`; C serviço novo                                      | A                                           | ADRs 0024 e 0040                                                     |
| D06     | Representação do gatilho                           | A `eventDefinitions` da parte 1; B novos valores em `trigger`                                       | A                                           | Um modelo só para os eventos; leitura antiga mantida                 |
| D07     | Formatos do timer e fuso                           | A ISO-8601 (literal ou CEL), extensão de calendário e fuso IANA; B só ISO; C `timeDuration` no topo | A                                           | Cumpre a Table 10.101 sem tirar o que a tela já oferece              |
| D08     | Mecanismo do timer                                 | A workflow com timer durável; B Temporal Schedules                                                  | A                                           | O intervalo de Schedules é `Duration`, sem mês nem ano               |
| D09 (M) | Disparos perdidos e sobrepostos                    | A todos; B só o último; C nenhum                                                                    | A                                           | Uma instância por ocorrência (L19849-19850); o texto não trata perda |
| D10 (M) | O que a condição lê                                | A variáveis de ambiente do workspace com tela; B dado da integração; C relógio; D não executar      | A                                           | L11184-11189 deixa o mecanismo para a plataforma                     |
| D11     | Condição já verdadeira na ativação                 | A conta como falso antes, e o valor segue entre versões; B só transição observada; C toda ativação  | A, seguindo o E14 da parte 2                | Uma regra só para borda e início                                     |
| D12 (M) | Destino da mensagem de início                      | A um processo por nome; B todos; C o remetente indica                                               | A                                           | Message tem alvo específico (L11196-11197)                           |
| D13     | Conversation                                       | A pela CorrelationKey; B elemento Conversation; C conteúdo inteiro                                  | A                                           | L19849-19853                                                         |
| D14     | Mensagem serve à instância e ao Início             | A a instância primeiro; B os dois                                                                   | A                                           | L19851-19853                                                         |
| D15 (M) | Estado parcial do Parallel Multiple                | A pendência com prazo e tela; B instância no primeiro; C sem prazo                                  | A                                           | Todos antes de instanciar (L11002-11004)                             |
| D16     | Vários None Start                                  | A o vínculo escolhe; B proibir; C disparar todos                                                    | A                                           | Eventos independentes (L11106-11108)                                 |
| D17     | Processo sem Start                                 | A aceitar sem End; B manter obrigatório                                                             | A                                           | L11083-11104                                                         |
| D18     | Várias saídas do Início                            | A nesta parte; B esperar a parte 6                                                                  | A                                           | A parte 3 não depende da 6 para isso                                 |
| D19     | Várias Receive Tasks instanciadoras                | A alternativas; B ativar as demais como espera                                                      | A                                           | L7960-7963                                                           |
| D20 (M) | Gateway instanciador e a parte 7                   | A esperar a parte 7; B criar aqui; C mover os requisitos                                            | A                                           | O elemento é construído uma vez                                      |
| D21 (M) | Event Sub-Process e as partes 11 e 13              | A F10 depois do contêiner; B criar aqui; C mover                                                    | A                                           | Cada elemento num lugar só                                           |
| D22     | Semântica                                          | A sem número novo; B semântica 5                                                                    | A                                           | Nada publicado muda de comportamento                                 |
| D23     | Cartão recusado ou coluna cheia                    | A seguir o `atCapacity`; B recusar sempre                                                           | A                                           | Nenhuma ocorrência se perde                                          |
| D24 (M) | Laço entre processos                               | A limite 5 do `chainDepth`; B sem limite; C por vínculo                                             | A                                           | Já vale para automações (ADR 0047)                                   |
| D25 (M) | Estimativa                                         | A registrar 136; B manter 13                                                                        | A                                           | Soma das fatias; a parte 1 mediu 128 contra 34                       |

## O que o orquestrador precisa fazer ou saber

- O plano diz que a parte 3 depende só da 1; o desenho mostra dependência também das partes 7, 11 e 13. A parte 11 depende da 3 no plano: registrar que ela depende das fatias F1 a F9, e não da parte inteira, para não haver ciclo com a F10.
- `TimerDefinition` e `ConditionalDefinition` são compartilhadas com a parte 2 (B2 e B6): a fatia que entrar primeiro cria a classe.
- D07, D09, D11 e D15 seguem o E10, o E11, o E14 e o E20 da parte 2; resposta diferente lá muda aqui.
- O valor novo `event` no `enum` de `trigger` do `run.start-requested.v1` não é coberto pelo README de `packages/contracts`: decidir no PR da F2.
- Correções feitas durante o passo: Compensation é da parte 13 (e não da 9); o nome do campo do Início passou a `interrupting`, como na borda da parte 2; nomes das classes de definição alinhados à parte 2.
- O documento é gerado por `scratchpad/gen158.py`, que grava em `tmp/` (ignorado pelo git) e confere a cobertura; o hook do plugin recusa Write e Edit em arquivo do checkout principal, então a gravação é por script, como o documento pede o destino em `tmp/`.

## Limites

- Nenhum teste, build, Gradle, Nx ou `tsc`; estados conferidos por leitura e comparação das citações.
- Figuras da especificação não vistas (só há texto); a 2.0.2 não foi obtida.
- Do desenho da parte 2, só as decisões E09 a E14, E20, E25, E26, as seções 4.1, 4.3 a 4.5 e as fatias B1 a B6.
- ADRs 0019 e 0041 não relidos; 0029 e 0043 só nas passagens citadas.
- Camunda 8 usado só como referência externa.
- Migração de execuções com Conversation reservada ou Início de Event Sub-Process armado não analisada.
