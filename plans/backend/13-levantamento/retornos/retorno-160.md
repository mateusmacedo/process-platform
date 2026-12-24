# Retorno do primeiro passo da parte 5 (#160): eventos de fim e término

Documento: `tmp/bpmn-13/partes/05-eventos-de-fim.md`. Base: `main` em `8adf06af9`. Nenhum arquivo versionado foi alterado.

## Resultado

- 81 requisitos: 55 ausentes, 11 parciais, 15 atendidos; nenhum estado mudou; 183 citações conferidas por programa.
- 8 fatias, 43 pontos (o plano registra 13): T1 13, T2 8, T3 5, T4 5, T5 5, T6 3, T7 3, T8 1.
- Todo requisito está em exatamente uma fatia (conferido por programa).
- Só 22 dos 81 requisitos estão no índice da suíte de conformidade: 3 já têm caso e 19 ganham caso.
- Além das partes 1 e 2, o fechamento depende das partes 3, 10, 13, 17 e 18.

## Decisões que só o mantenedor fecha

| Decisão                                                  | Opções                                                                              | Recomendada | Por quê                                                                     |
| -------------------------------------------------------- | ----------------------------------------------------------------------------------- | ----------- | --------------------------------------------------------------------------- |
| D02: depois do término num Sub-Process, o de fora segue? | A segue; B não põe ficha na saída; C vira incidente                                 | A           | o término não afeta os níveis de cima (L20670-20672)                        |
| D03: como a execução terminada aparece                   | A `completed` com `termination`; B causa `terminated`; C sem distinção              | A           | distingue sem quebrar o `run.closed.v1`                                     |
| D04: filha da atividade de chamada no término            | A encerra todas; B segue `cancelPropagation`, sem compensar; C cancelamento de hoje | B           | um só significado para o campo; C compensaria                               |
| D12: `operationRef` no evento de mensagem                | A operação embutida por padrão; B exigir a escolha; C opcional                      | A           | a tabela exige em processo executável (L12530-12531); revê o D21 da parte 1 |
| D13: requisitos que fecham com outra parte               | A fatias de fechamento aqui; B mover                                                | A           | mesmo padrão das partes 1 e 2                                               |

## Escolhas pelo caminho recomendado

D01 (todo publicável é executável), D05 (retirar tudo na hora, sem compensar), D06 (motivo `terminated`), D07 (desfecho do último Fim), D08 (ordem: resultados, término, erro), D09 (fim implícito só sem Início e sem Fim), D10 (desfecho Concluído), D11 (sem semântica nova) e D14 (ordem de chegada de hoje). Opções, ganhos, perdas e fontes na seção 3 do documento.

## Limites

- Nada foi executado; comportamento afirmado só por leitura de código.
- Partes 1 a 3 ainda não estão na `main`; nomes delas podem mudar. A branch da P1-F1 não foi lida.
- Não lidos: OpenAPI do `backoffice-bff`, apoio do e2e, cancelamento no `activity-worker` além do heartbeat.
- Camunda 8 conferido só na documentação; BPMN 2.0.2 não obtida.
- O documento foi montado por um programa no scratchpad (`scratchpad/gen160.py`), que confere os requisitos, as citações e os caminhos.
