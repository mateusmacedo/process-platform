## Resumo

**Operação assistida**

- **Serviço `assistance` (#276)**: recebe o pedido de sugestão, responde na hora com um identificador e gera a resposta por fila. Lê os outros serviços só para consulta, com a permissão da pessoa. Desligado por padrão: a administração do espaço liga, escolhe o fornecedor e vê o gasto do mês, com limite de US$ 10 por espaço.
- **Descrever processo (#278)**: a pessoa descreve o processo em texto, e os blocos, as ligações e os parâmetros aparecem no editor um a um, à medida que a resposta chega. Ela aceita tudo ou em parte, desfaz com um comando e responde às perguntas de lacuna. Nada é publicado sozinho, e etapa sem responsável escolhido barra a publicação.
- **Porta de inferência**: laço de ferramentas com limites, reserva de gasto e parada, separado dos fornecedores. A OpenAI e a Anthropic entram por configuração, com a chave no Secrets Manager e um disjuntor por fornecedor; o padrão é o determinístico, sem custo e sem chave ([guia](https://github.com/mateusmacedo/process-platform/blob/main/docs/guides/fornecedor-de-inferencia.md)). A #277 continua aberta até a avaliação paga e a escolha do fornecedor.

**Formulários (#352)**

- O grupo de linhas aceita texto longo, lista, arquivo, conferência por API e condição de exibição por subcampo, com até 100 KiB por grupo.
- A conferência vai em lote, com até 50 valores distintos por pedido, e vale também na resolução de um incidente. Quem tem `executions:override-check` pode passar um valor recusado, com justificativa registrada.
- Condição que cita opção que não existe mais não é publicada, e a condição acompanha a chave renomeada.

**Simulação, rascunho e repetição (#353 e #325)**

- Simulação com dados de exemplo e até 20 conjuntos guardados por processo; histórico do rascunho com comparação e volta a uma revisão.
- `process`, `run` e `task` exigem `Idempotency-Key`, com o recibo na mesma transação da gravação.
- Medidas do navegador (parte da #355, que continua aberta).

As decisões estão em `plans/backend/GH-275-relatorio-de-decisoes.md` e `plans/backend/GH-313-relatorio-de-decisoes.md`; a arquitetura, nos ADRs 0041, 0054 e 0065.

## Como voltar atrás

- Desligar a operação assistida no espaço para os pedidos na hora. A tabela e as filas dela são novas, e nenhum outro serviço depende delas.
- Reverter o PR basta para o resto, com uma ressalva: depois do primeiro incidente resolvido com exceção, a versão anterior do `run` não lê esse registro.
- Ordem de implantação: painel e BFF antes de `process`, `run` e `task`, porque os serviços novos recusam pedido sem a chave.

## Plano de teste

- [x] Testes dos projetos alterados em Java e Go, e os specs alterados do painel
- [x] Cada proteção desligada, uma por vez, derruba o teste dela
- [ ] Esteira do PR, com o e2e no navegador
- [ ] Conferência no Floci, uma vez, no fim da entrega

Closes #276
Closes #278
Closes #352
Closes #353
Closes #325
