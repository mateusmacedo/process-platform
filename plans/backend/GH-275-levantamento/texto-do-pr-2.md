## Resumo

**Regras e prazos em linguagem comum (#279)**

- "Descrever a regra" na decisão, no campo de formulário e no prazo: a pessoa escreve o que quer, vê o antes e o depois, com o valor interpretado, e aplica, testa antes ou descarta. A regra escrita à mão em CEL não é reescrita.
- O serviço recusa regra que cita dado inexistente, tipo errado ou valor ambíguo, e pergunta em vez de adivinhar.

**Conferir a regra antes de publicar (#280)**

- Tabela de expectativas na simulação: propõe os casos da fronteira (999,99; 1.000,00; 1.000,01), a pessoa diz o que espera, e a tela mostra o que diverge. A mudança no desenho marca o resultado como desatualizado.
- Condição com dado que não existe: a tela localiza o ramo, propõe a troca e pede confirmação.

**Cartão e tarefa (#281)**

- "Explicar caminho" no cartão: a versão, a regra e os valores gravados, sem usar modelo. O que os registros não provam aparece como limitação.
- "Propor ajuste no processo" abre o editor no bloco certo; o pedido em curso segue na versão dele.
- "Ajudar a preencher" na tarefa: sugere o texto com o trecho e a fonte de cada um. A tela relê a tarefa e a permissão antes de inserir e antes de concluir, e a pessoa é quem envia.

**Também nesta entrega**: a reversão com pedido pendente e o roteiro do piloto (#282), e as intenções novas pelos dois fornecedores (#277). As duas continuam abertas: a #277 espera a avaliação com os fornecedores reais, e a #282, o piloto.

As decisões estão em `plans/backend/GH-275-relatorio-de-decisoes.md` (entradas 109 em diante), e a arquitetura, no [ADR 0065](https://github.com/mateusmacedo/process-platform/blob/main/docs/adr/0065-operacao-assistida-e-porta-de-inferencia.md).

## Como voltar atrás

- Desligar a operação assistida no espaço tira os botões, recusa pedido novo e invalida o pendente. Rascunho aceito, versão publicada, tarefa e cartão ficam como estão.
- Reverter o PR basta: não há mudança de dado. Os pedidos de ajuda guardados saem pela validade de um dia.
- Ordem de implantação: `process`, `board`, `run` e `task` antes do `assistance`, que lê os endereços deles; o painel por último.

## Plano de teste

- [x] Testes dos projetos Java, do BFF e do painel, cada um com o código parado
- [x] Proteções principais desligadas, uma por vez, para ver o teste falhar
- [x] Contratos conferidos entre serviço, BFF e painel, e auditoria de segurança
- [ ] Esteira do PR, com o e2e no navegador
- [ ] Conferência no Floci, uma vez, no fim da entrega

Closes #279
Closes #280
Closes #281
