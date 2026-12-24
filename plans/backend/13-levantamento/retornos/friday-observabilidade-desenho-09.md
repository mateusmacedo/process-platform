# Retorno: observabilidade no desenho da parte 9 (#164)

Arquivo alterado: `plans/backend/13-partes/09-recursos-e-interacao-humana.md`, na worktree GH-224 (de 1.006 para 1.337 linhas). Nada mais foi editado, e nada foi validado.

## O que mudou, por seção

- **Seção 1 (resumo):** uma linha sobre a observabilidade; a contagem passa a 42 decisões, 19 do mantenedor, com a fatia que espera cada uma; seis siglas novas na tabela de caminhos (GUIA, OX, RE, OB, RWT e TPT).
- **Seção 3:** decisões D33 a D42.
- **Seção 4.11 (nova):** por camada, o que vem sozinho e o que falta escrever; linhas de log, com nível e campos; motivos; traces; painéis e alertas; como quem opera vê cada elemento; limites herdados da base; conta das estimativas.
- **Seção 6:** risco 12, a tarefa parada sem aviso.
- **Seção 7:** o que não foi conferido da 4.11.

## O que mudou, por fatia

Toda fatia ganhou o item "Observabilidade", com o que vem sozinho, log, fato, medida, trace, tela, arquivos, prova e conferência local.

| Fatia | Sinal novo                                                                                                                                                                                 |
| ----- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 9.1   | O fato da prioridade e o texto dele. O item diz o que a fatia tem de ter; não afirma o que o código faz                                                                                    |
| 9.2   | Linhas `directory_group_changed` e `directory_member_attributes_changed`; filtro de correlação no `access`; `task.assigned.v1` com a lista; texto de `not_eligible`                        |
| 9.3   | Só o aviso do parâmetro sem atributo mapeado. Sem log, medida nem trace: a fatia não executa nada                                                                                          |
| 9.4   | Fato `run.resources-resolved.v1`; medida `UnassignedTasks`; linha "Recurso sem resultado"; reserva no `task.opened.v1`. Os projetos `outbox` e `task-persistence` entram na lista da fatia |
| 9.5   | Motivos da falha; linha do corte no teto; `X-Request-Id` na chamada ao `access`; história `resources` nas duas listas de replay                                                            |
| 9.6   | Motivo `filtered_out`; parâmetro usado, sobreposto ou ignorado, pelo nome, no fato                                                                                                         |
| 9.7   | O mesmo fato, no início da execução                                                                                                                                                        |
| 9.8   | Linha "Apresentação incompleta"; aviso da rendering que a plataforma não desenha; prioridade no `task.opened.v1`                                                                           |
| 9.9   | Nenhum: usa o da 9.4                                                                                                                                                                       |

Estimativas: nenhuma mudou, e o total segue 75. A observabilidade soma de 2 a 3 pontos espalhados, menos de 1 por fatia. É julgamento meu, sem medida.

## Decisões

As opções, com o que cada uma ganha e perde, estão na seção 3 do desenho.

| Decisão | Questão                                                   | Escolhida                                                                                                               | Mantenedor        |
| ------- | --------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------- | ----------------- |
| D33     | Quem registra por que o recurso ficou sem candidato       | O `access` devolve o motivo, e o workflow escreve uma linha só                                                          | não               |
| D34     | Que fato conta a resolução dos recursos                   | Um fato do `run`, `run.resources-resolved.v1`                                                                           | não               |
| D35     | Medida da tarefa sem candidato                            | `UnassignedTasks`, 1 ou 0 na criação da tarefa. A prioridade não entra na `HumanWaitTime`, como na auditoria do PR #227 | não               |
| D36     | Id da operação na consulta e nas linhas do workflow       | `X-Request-Id` no cliente novo e `operação={}` nas linhas novas                                                         | sim, antes da 9.5 |
| D37     | Chaves de correlação nas rotas novas do `access`          | A 9.2 leva o filtro ao `access`; o `process` fica para a base                                                           | não               |
| D38     | Registro de quem mudou o diretório                        | Linha `INFO` sem pessoa                                                                                                 | sim, antes da 9.2 |
| D39     | Painel e alarme                                           | Dashboard local pelo Loki, sem alarme (1 ponto, fora da conta)                                                          | sim, antes da 9.4 |
| D40     | Rendering e parâmetro ignorados                           | Aviso da validação                                                                                                      | não               |
| D41     | Prioridade e apresentação que não se calculam em execução | A tarefa abre com o padrão, com `WARN`                                                                                  | sim, antes da 9.8 |
| D42     | Consulta que passa do teto de 20 candidatos               | Corte em ordem estável, com `WARN` e registro no fato                                                                   | sim, antes da 9.5 |

A D41 e a D42 são lacunas do desenho, e não só da observabilidade: ele não dizia o que acontece nos dois casos. D36 e D39 são as perguntas M4 e M1 do retorno do mapa e valem para a entrega inteira.

Escolhas de forma, minhas:

- **Onde pôr as decisões:** no fim da 3.2, para não renumerar a 3.3. A alternativa era uma subseção própria.
- **Risco 12:** o pedido não falava da seção 6. Acrescentei porque a tarefa sem candidato para em silêncio. A alternativa era deixar só na 4.11.
- **Grupo vazio:** a referência simples não é conferida na abertura, então a tarefa apontada a um grupo sem ninguém nasce presa e fora da `UnassignedTasks`. Registrei como limite, porque conferir mudaria a regra da seção 4.5.

## Fora da minha lista, para quem orquestra

1. `plans/backend/13-relatorio-de-decisoes.md`: registrar D33 a D42.
2. `friday-13/decisoes-09.md` (scratchpad): a seção 3 do desenho diz que ele tem o mesmo conteúdo, e ele para na D32.
3. `docs/guides/observabilidade-de-recurso-novo.md`: quando a 9.2 entrar, tirar o `access` da lacuna 4.
4. `apps/backend/access/src/main/resources/application.properties:44` (`quarkus.oidc.authentication.user-info-required=true`): o `access` exige os dados da pessoa em todo token, e o token de máquina do `run` pode não os ter. Não testei. A 9.5 depende disso e a seção 7 do desenho já diz que a aceitação do token não foi lida por inteiro.
5. As rotas do `access` não têm `/v1` no caminho (`openapi.yaml`, `/workspaces/{id}`), e a seção 4.5 do desenho escreve a consulta com `/v1`. Não mudei.

## Conferências mecânicas

`confere_desenho_09.py`, nesta pasta, passou sem falha:

- as 9 fatias têm um item de observabilidade cada;
- as 77 citações novas de arquivo e linha têm o trecho na linha citada;
- os pontos somam 75 no resumo, nas fatias e nas contas, e os requisitos somam 72;
- as 42 decisões estão em sequência, com os cinco campos.

O texto sai de `desenho-09.src.md`, montado pelo `desenho_09_gera.py` a partir do `HEAD`. Se o código andar, o `confere_desenho_09.py` aponta a citação deslocada: `TaskFact.java`, `EventBodies.java`, `HumanTask.java` e `task-activity-text.ts` têm alteração da auditoria ainda sem commit. Depois do commit do desenho, não rode o gerador de novo: ele inseriria tudo outra vez.

## Não conferido

- Nenhum sinal foi visto rodando: a pilha local está parada.
- As consultas do Loki da 4.11 e da D39 não foram executadas.
- O `CapturedLog` nunca foi usado com o logger do InterpreterWorkflow; a prova da 9.4 supõe que funcione.
- Não há teste do `traceparent` no item que uma atividade do workflow grava. O link entre a execução e a mensagem da tarefa depende dele.
- O Biome não rodou no arquivo; as tabelas novas foram alinhadas por script.
