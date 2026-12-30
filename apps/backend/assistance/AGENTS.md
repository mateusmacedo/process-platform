# assistance: instruções para agentes

API da operação assistida e o `assistance-consumer`, que responde pela fila ([ADR 0065](../../../docs/adr/0065-operacao-assistida-e-porta-de-inferencia.md)). São três projetos: `assistance-core` (`core/`), `assistance` (`src/`) e `assistance-consumer` (`consumer/`). Rotas, dados e comandos estão no [README](./README.md) e no [README do consumidor](./consumer/README.md). Vale também para o `core/`.

## O que é só deste serviço

- O modelo entra pela porta `TurnInference` da lib `packages/inference`; o núcleo não importa SDK de fornecedor.
- A fila leva só os identificadores. O token da pessoa não vai para a fila nem para a tabela.
- **OBRIGATÓRIO**: texto da pessoa, resposta do modelo, argumento e resultado de ferramenta não vão para log, medida nem trace. Da falha sai só o tipo dela, porque a mensagem pode trazer o texto. O que o modelo nomeia (ferramenta desconhecida, por exemplo) só vai para medida depois de conferido.
- Medida não leva pessoa, pedido nem espaço como dimensão: vão como propriedade.
- Sinal novo entra no quadro do README, no painel `grafana-dashboard-assistance.json` e na lista de medidas do teste do `observability-stack`.
