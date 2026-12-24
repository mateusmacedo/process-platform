# Retorno: observabilidade no desenho da parte 15 (#170)

Arquivo alterado: `plans/backend/13-partes/15-processo-raias-instancias.md`, e só ele. Nada foi commitado, e nenhuma validação foi rodada.

Apoio nesta pasta, em `desenho-15/`: `decisoes.txt`, `secao.txt` e `fatias.txt` (o texto, com as citações em macro), `monta.py` (monta a partir da versão do HEAD e falha se um trecho não está no arquivo) e `confere15.py` (as conferências). Depois do commit do desenho, o `monta.py` deixa de servir, porque parte do HEAD.

## O que mudou, por seção

- **Seção 1**: a linha da observabilidade (24/12/2026), o total (108 para 110), a F2 na tabela (3 para 5), a contagem das decisões do mantenedor (dez para catorze) e 14 siglas novas na tabela de caminhos.
- **Seção 3**: D34 a D43. A D33 passou a citar 110 pontos, e a D08 ganhou um "Ver também" para a D36. O resto das decisões está igual.
- **Seção 4**: a 4.11, com o que a base pega e o que a parte escreve no `process`, no `run`, no `run-worker`, na `run-persistence`, no `task`, no `integration`, no `board`, nas mensagens, nos traces, no BFF e no painel; 10 linhas de log, 8 entradas de fatos, 1 medida e 1 propriedade, 6 quadros; e o quadro de como quem opera vê cada elemento.
- **Seção 5**: um item "Observabilidade" em cada uma das 13 fatias; projetos a mais na F2, F7, F9, F10 e F11.
- **Seção 7**: quatro linhas do que não foi conferido.

## Por fatia

| Fatia | Sinal novo                                                                                                         | Pontos           |
| ----- | ------------------------------------------------------------------------------------------------------------------ | ---------------- |
| F1    | Nenhum: só desenho no navegador. O BFF registra os pedidos que a tela já fazia                                     | 2                |
| F2    | Duas linhas `WARN` no workflow (regra que não decidiu e mapeamento não calculado) e o dashboard local de execuções | 3 para 5         |
| F3    | Nenhum no log; códigos na resposta e mudança de raias na comparação                                                | 13               |
| F4    | Nenhum: orientação é apresentação                                                                                  | 8                |
| F5    | Nenhum no log; códigos na resposta, com os nós que divergem                                                        | 8                |
| F6    | `WARN` "Execução recusada no início", também para versão ausente e desativada; três códigos na tela                | 13 (14 na conta) |
| F7    | `INFO` de quem leu de fora, `WARN` do `process` fora do ar, caminho novo sem confiar no trace de fora              | 8 (9)            |
| F8    | Resultado "não conferido" e `WARN` da dependência                                                                  | 8 (9)            |
| F9    | Fato da interação, linha `INFO`, motivo `process_closed`, `suppressed` na linha do fan-out                         | 8 (9)            |
| F10   | Três fatos, linha da execução que espera a avulsa, `adHoc` na `HumanWaitTime`, história nas duas listas de replay  | 8 (10)           |
| F11   | Medida `MonitoredElementDuration`; valores do auditing só no fato                                                  | 13 (14)          |
| F12   | Nenhum: a abertura usa o mesmo efeito e o mesmo fato das outras etapas                                             | 3                |
| F13   | Dois fatos do escopo de subprocesso; história nas duas listas                                                      | 13 (14)          |

## Decisões

Opções, porquê e fonte com arquivo e linha estão na seção 3 do desenho.

- **D34** (mantenedor): painel e alerta. A dashboard local pelo Loki, sem alarme; B com alarme; C nenhum. Escolhida: A.
- **D35** (mantenedor): lacunas da base. A issue só para a base, antes da F3; B cada fatia conserta a sua; C aceitar. Escolhida: A.
- **D36** (mantenedor, completa a D08): medida do Monitoring. A uma medida, com o elemento em propriedade; B só a marca na tela; C medida e aviso por timer. Escolhida: A. O argumento da cardinalidade, que derrubou a métrica na D08, não vale para propriedade.
- **D37** (mantenedor): `operação={}` nas linhas novas do workflow; B propagador de contexto; C só `run={}`. Escolhida: A.
- **D38**: regra que não se calcula na execução. A linha `WARN`; B fato na linha do tempo; C deixar. Escolhida: A.
- **D39**: recusa do início. A linha e resultado como valor; B só o fato; C contar na `RunTransitions`. Escolhida: A.
- **D40**: leitura de fora. A linha `INFO` com a integração; B só a `request_completed`; C registro durável. Escolhida: A.
- **D41**: medidas da interação, da avulsa e do suprimido. A nenhuma nova, só `adHoc`; B uma para cada; C nada. Escolhida: A.
- **D42**: escopo vira fato? A só o do subprocesso embutido; B todos; C nenhum. Escolhida: A.
- **D43** (fecha com a D33): peso na estimativa. A degrau mais próximo, com a conta à vista (118 na conta, 110 na escala); B subir o degrau (154); C fatia própria. Escolhida: A.

## Achados no código

1. **O motivo da regra que não decide se perde na execução real.** O interpretador produz o efeito, a simulação o mostra, e o worker o descarta: `InterpreterWorkflow.java:1477` (`default -> List.of();`). Não está nas lacunas do guia. A F2 conserta.
2. **A execução recusada no início não deixa linha nem medida**: `StartRequestedRoute.java:41` (`.replaceWithVoid();`) descarta o resultado, e a `RunTransitions` só sai em `save`, não em `create`. A F6 conserta.
3. **O workflow que falha ao carregar a versão fecha sem linha**: `InterpreterWorkflow.java:669` (`private boolean fail(String reason) {`). Vai na issue da base (D35).
4. **A ativação não guarda o instante em que abriu**: `Activation.java:30`. A marca de "acima do esperado" da F11 já precisava disso.

## Mudanças fora da minha lista

- `plans/backend/13-catalogo-de-nos-bpmn.md:136`: "treze fatias (108 pontos)" para 110.
- `plans/backend/13-relatorio-de-decisoes.md:616`: "33 decisões, 13 fatias, 108 pontos" para 43 decisões e 110 pontos; na linha 737, "D33 (108 pontos)" para 110, e acrescentar D34 a D37. As dez decisões precisam de entrada no relatório.
- `docs/guides/observabilidade-de-recurso-novo.md`, seção "Lacunas da base": acrescentar os achados 1 e 3 e o valor inicial de campo que não se calcula (`RunOpenSteps.java:110`).
- **Nome do dashboard**: os rascunhos das partes 8 e 10 dão nomes diferentes ("Processos" e "Execuções"). Aqui ficou "dashboard local de execuções", em `grafana-dashboard-runs.json`, como na parte 10. Falta escolher um para as três.

## Pontos do desenho que não mudei

- A 4.7 só lista a mensagem do pedido da avulsa, mas o cancelamento, que é rota na 4.6, também precisa de uma. A 4.11 e a F10 a acrescentam, com o nome proposto `run.ad-hoc-activity-cancel-requested.v1`; o texto da 4.7 ficou como estava.
- Os projetos da F9 não listam `integration-persistence`, que grava o estado da entrega (`DynamoWebhookDeliveries.java` e `WebhookItems.java`). Um estado "suprimida" passa por ela.

## Conferências mecânicas

`confere15.py`: 0 problemas. As 13 fatias têm o item, com prova e conferência no fechamento; as 117 citações novas existem com o trecho; a soma das fatias, a tabela, o total e o resumo dão 110; cada conta fecha com a estimativa; as decisões vão de D01 a D43 sem salto; os arquivos citados existem, e os marcados "(novo)" não existem.

## Não testado

- Nenhum teste, build, formatação ou lint. O alinhamento das tabelas foi feito por script; falta o `pnpm format:check`.

## Não conferido

- Nenhum sinal foi visto rodando: a pilha local está desligada. As seis consultas do dashboard não foram executadas.
- Se o `CapturedLog` captura a linha do logger do SDK do Temporal: nenhum teste o usa assim hoje.
- O `traceparent` no fato gravado por uma atividade do workflow: não há teste.
- Se o quadro deixa mover o cartão de um vínculo cuja versão foi desativada, que é como o fechamento da F6 provoca a recusa. Li que a versão é conferida ao ativar o vínculo, e não o caminho do movimento.
- Os nomes de fato, `code`, medida e linha são propostos.
