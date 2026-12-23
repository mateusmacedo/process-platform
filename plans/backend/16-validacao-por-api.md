# 16. Validação por API

Estado: não iniciada | Issue: [#116](https://github.com/mateusmacedo/process-platform/issues/116) (milestone `16 Validação por API`) | Depende de: [15](./15-arquivos-no-formulario.md)

## Objetivo

Conferir o valor de um campo numa API externa enquanto a pessoa preenche, e de novo ao concluir a tarefa.

## O que já está decidido

Decisões do mantenedor de 22/12/2026, no [relatório da entrega 12](./12-relatorio-de-decisoes.md): o campo aponta para uma conexão já cadastrada no workspace, e o `activity-worker` faz a chamada. Endereço livre no formulário fica fora, porque abriria acesso à rede interna (SSRF). O tempo de resposta é medido antes do ADR.

## O que já foi levantado (22/12/2026, conferir de novo no 16.1)

- A conexão é um agregado do `process` (destino, capacidade, limite por minuto e referência do segredo), administrada com `workspace:manage` (ADR 0044).
- O `activity-worker` é a única saída HTTP para fora com as proteções prontas: só as portas 80 e 443, recusa de faixas privadas depois da resolução de nome e sem redirecionamento.
- Ele é um worker do Temporal: só executa o que um workflow agenda, e a chamada seria assíncrona. O caminho até a tela pode usar o tempo real por SSE (ADR 0045).
- Consulta de leitura entre serviços é permitida; operação, só por mensagem (ADR 0024).

## Passos

- [ ] 16.1 Refazer o levantamento contra a `main`, medir o tempo de ida e volta no Floci e escrever aqui os passos definitivos.
- [ ] 16.2 ADR: caminho da chamada, prazo, cache, repetição, limite por pessoa e o que acontece com a API fora do ar.
- [ ] 16.3 Contratos e serviços: configuração da conferência no campo, pedido, resultado e nova conferência ao concluir.
- [ ] 16.4 Painel: configuração no construtor e estados "conferindo", aceito, recusado e indisponível.
- [ ] 16.5 E2E, documentação, conferência no navegador e esteira completa.

## Perguntas em aberto para o 16.1

- Com a API fora do ar, a tarefa conclui com aviso ou fica retida?
- Que parte da resposta da API decide se o valor vale: o status HTTP ou uma expressão sobre o corpo?

## Registro

- 22/12/2026: plano aberto na sessão da entrega 12, com as decisões e o levantamento acima.
