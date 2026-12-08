# Desafio Cielo · Portabilidade de descontos

Implementei um fluxo de portabilidade de descontos com React e TypeScript no frontend e Java 21 e Spring Boot no backend. Na aplicação, registro a autorização por convênio, consulto a agenda, seleciono parcelas futuras elegíveis e informo uma conta fictícia de destino. Acompanho cada operação pelo estado, pelo protocolo e pelo histórico. A conta efetivada aparece após a confirmação.

## Como executo

1. Uso Java 21, Node.js 22.17 ou superior e uma base PostgreSQL local dedicada à demonstração. Configuro `DB_URL`, `DB_USERNAME` e `DB_PASSWORD` para essa base local.
2. Em `backend`, executo `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=demo"`. O perfil `demo` cria 12 parcelas futuras fictícias para `BEN-DEMO` e `CONV-DEMO`, com 11 abertas e uma fechada. O opt-in é registrado pela interface.
3. Em `frontend`, executo `npm ci` e `npm run dev`. O Vite encaminha `/api` para `http://localhost:8080`. Posso definir `API_PROXY_TARGET` para mudar o destino nos modos de desenvolvimento e preview.
4. Abro a URL exibida pelo Vite, seleciono **Autorizar acesso** e escolho uma parcela aberta. Posso usar a conta fictícia preenchida e alternar os cinco cenários em **Cenário da Central Mock**. Uso parcelas diferentes para os cenários que terminam em confirmação ou em falha de integração.

No build publicado, uso `/api` na mesma origem por padrão. Posso definir `VITE_API_BASE_URL` antes do build para mudar a base usada pelo cliente. Quando uso origens diferentes, configuro o servidor ou proxy de destino para permitir a origem do frontend.

## Decisões e limitações

- Mantive os caminhos e os formatos existentes, com dois campos aditivos. A agenda informa a elegibilidade por data, estado e autorização do convênio. A resposta de operação inclui a conta efetivada somente no estado confirmado.
- Centralizei o acesso HTTP. Trato um 503 com operação registrada como uma resposta rastreável, mantenho a chave por conteúdo em `sessionStorage` e bloqueio envios concorrentes do formulário. A chave permanece disponível ao recarregar a mesma aba.
- Consulto as operações a cada 1,5 segundo enquanto houver pendências. O backend é a fonte da verdade para reservas e concorrência. Atualizo o histórico aberto quando a operação muda.
- O navegador usa a data local para exibir descontos futuros. O backend aplica a data local do servidor ao validar elegibilidade. A Central Mock mantém os protocolos em memória e uma falha que esgota as retentativas pode manter parcelas reservadas para conciliação. A carga fictícia mantém os registros existentes e cria as datas a partir do dia da primeira inclusão.
- Investiguei os avisos `Hook failed`. O Git local tinha apenas hooks de exemplo e nenhum caminho de hooks configurado. Encontrei hooks `SessionStart` e `PermissionRequest` do Codex apontando para um executável Python e scripts do JARVIS ausentes da Área de Trabalho. Essa é a origem mais provável dos avisos. Preservei a configuração e as proteções. [Documentação de hooks do Codex](https://learn.chatgpt.com/docs/hooks)
- Preservei a documentação existente. Consultei o [README do backend](backend/README.md) para os estados, endpoints e cenários da Central.

## Validação efetiva

- Executei `npm run build` e `npm run lint` com sucesso. O build gerou os arquivos em `frontend/dist`.
- Executei `npm test` com 7 testes aprovados e `mvnw.cmd clean test` com 16 testes aprovados. A suíte do backend usa H2.
- Validei o build no Edge com o proxy Vite e o Spring Boot local usando H2 e dados de demonstração. Conferi autorização, agenda, moeda, elegibilidade, duplo envio, reenvio com a mesma chave após perda da resposta, confirmação, rejeição, timeout da Central, indisponibilidade, resposta inesperada e histórico automático. Conferi a conta efetivada após recarregar a página e o layout em 1280 e 390 pixels.

## Evidências de desenvolvimento assistido por IA

Usei o Codex para inspecionar a base, implementar o fluxo, escrever testes e executar as verificações registradas acima. Abaixo transcrevo os dois prompts usados nas etapas PP02 e PP03.

### Prompt PP02

````text
EXECUTAR PP02 — FINALIZAÇÃO DO BACKEND

Diretório autorizado: .

Branch: feature/portabilidade-assincrona

Checkpoint inicial: 1a02b48

OBJETIVO

Concluir os requisitos obrigatórios do backend do desafio de portabilidade Cielo, aproveitando a implementação existente.

1. CENTRAL MOCK
- Preservar HMAC SHA-256.
- Garantir idempotência na Central.
- Preservar geração imediata de protocolo e confirmação assíncrona.
- Simular confirmação, rejeição, indisponibilidade, timeout e resposta inesperada.
- Utilizar exclusivamente dados fictícios.

2. PROCESSAMENTO ASSÍNCRONO
- Implementar consulta automática das operações pendentes.
- Implementar retry com backoff e limite de tentativas.
- Impedir alterações indevidas de estados terminais.
- Diferenciar rejeição de negócio de falha de integração.
- Tratar reenvios após timeout sem duplicar operações.

3. IDEMPOTÊNCIA E CONSISTÊNCIA
- Garantir proteção contra solicitações simultâneas duplicadas.
- Rejeitar reutilização da mesma chave com conteúdo diferente.
- Utilizar transações para preservar consistência.
- Impedir portabilidade simultânea da mesma parcela.
- Validar titularidade, autorização, data futura e elegibilidade.
- Atualizar a conta de recebimento somente após confirmação.
- Liberar parcelas reservadas quando houver rejeição definitiva.

4. AUDITORIA E API
- Preservar histórico append-only.
- Registrar solicitação, protocolo, tentativas, respostas, falhas e transições.
- Disponibilizar consulta individual, listagem de operações e histórico.
- Retornar mensagens claras para consumo pelo frontend.

5. TESTES AUTOMATIZADOS
- Preservar os cinco testes existentes.
- Testar idempotência local e na Central.
- Testar solicitações concorrentes.
- Testar assinatura inválida.
- Testar confirmação, rejeição, timeout e indisponibilidade.
- Testar retry e transições de estado.
- Testar atualização da conta somente após confirmação.

RESTRIÇÕES

- Não extrapolar o escopo do desafio.
- Não utilizar serviços financeiros reais.
- Não adicionar infraestrutura desnecessária.
- Não modificar arquivos externos ao projeto.
- Não implementar o frontend nesta etapa.
- Não inserir credenciais reais.
- Preservar Java, Spring Boot e arquitetura modular existentes.
- Registrar decisões arquiteturais e utilização de IA de maneira factual.
- Priorizar simplicidade, manutenção e testabilidade.

EXECUÇÃO

Inspecionar, implementar, compilar, testar e corrigir eventuais falhas.

Executar mvnw.cmd clean test no diretório backend.

Autorizo a execução sequencial das etapas dentro do escopo, sem solicitar confirmações intermediárias quando as permissões da ferramenta permitirem.

Interromper somente diante de impedimento técnico, risco ou necessidade de extrapolar o escopo.

Se todos os testes passarem, executar git diff --check e criar o commit:

feat: complete asynchronous portability backend

Não realizar push.

RELATÓRIO FINAL

Apresentar somente:
- Requisitos atendidos.
- Arquivos modificados.
- Quantidade de testes aprovados.
- Falhas ou limitações existentes.
- Hash do commit.
- Tempo decorrido.
````

### Prompt PP03

````text
EXECUTAR PP03 — FINALIZAÇÃO DO FRONTEND

Diretório autorizado: .

Branch: feature/portabilidade-assincrona

Checkpoint: 07caec40b5dbde8bd7e6c9863fc87d013f6740ab

OBJETIVO

Implementar o frontend completo do desafio Cielo utilizando React e TypeScript, integrado ao backend existente.

1. VERIFICAÇÃO INICIAL

- Verificar git status e checkpoint.
- Investigar a origem dos erros Hook failed, sem desativar mecanismos de segurança.
- Inspecionar os contratos reais da API implementada.
- Não inventar endpoints ou estruturas de resposta.

2. FUNCIONALIDADES

- Cadastro de autorização do beneficiário (opt-in).
- Consulta da agenda de descontos futuros.
- Exibição de valor, data, convênio e status.
- Seleção de parcelas elegíveis.
- Formulário de conta de recebimento de destino.
- Solicitação de portabilidade.
- Preservação da chave de idempotência durante reenvios da mesma solicitação.
- Acompanhamento automático das operações pendentes.
- Exibição dos estados pendente, confirmado, rejeitado e falhas de integração, conforme contratos existentes.
- Histórico de eventos por operação.
- Exibição da atualização da conta de recebimento após confirmação.

3. EXPERIÊNCIA DO USUÁRIO

- Interface profissional, limpa e responsiva.
- Feedback visual de carregamento.
- Validação dos formulários.
- Mensagens claras de sucesso e erro.
- Prevenção de duplo clique.
- Formatação monetária brasileira.
- Acessibilidade básica.
- Utilizar exclusivamente dados fictícios.

4. INTEGRAÇÃO

- Centralizar as chamadas HTTP.
- Configurar a URL da API por variável de ambiente ou proxy de desenvolvimento.
- Garantir comunicação entre frontend e backend.
- Disponibilizar dados fictícios suficientes para demonstrar todos os fluxos.
- Não utilizar serviços financeiros reais.

5. VALIDAÇÃO

- Testar os fluxos principais.
- Testar erros de integração.
- Testar prevenção de solicitações duplicadas.
- Testar acompanhamento assíncrono.
- Executar build do frontend.
- Executar lint e testes automatizados disponíveis.
- Reexecutar os testes do backend caso seja necessário modificá-lo.
- Executar git diff --check.

6. DOCUMENTAÇÃO

- Preservar a documentação existente.
- Criar ou atualizar o README principal na raiz do projeto.
- Escrever a documentação em primeira pessoa.
- Incluir integralmente os prompts PP02 e PP03 como evidências do desenvolvimento assistido por IA.
- Registrar resultados efetivos, decisões técnicas e limitações.
- Não inventar resultados.

RESTRIÇÕES

- Cumprir somente os requisitos obrigatórios e diferenciais do desafio.
- Preservar a arquitetura existente.
- Não adicionar complexidade desnecessária.
- Não modificar arquivos externos ao projeto.
- Não utilizar credenciais ou dados financeiros reais.
- Não realizar push.

EXECUÇÃO

Autorizo a execução sequencial de todas as etapas dentro do escopo, respeitando as permissões da ferramenta.

Interromper somente diante de impedimento técnico, risco ou necessidade de extrapolar o escopo.

Após aprovação das validações, criar o commit:

feat: complete portability frontend integration

RELATÓRIO FINAL

Apresentar somente:

- Requisitos atendidos.
- Arquivos modificados.
- Testes aprovados.
- Resultado do build.
- Falhas ou limitações.
- Hash do commit.
- Tempo decorrido.
````
