# Backend de portabilidade Cielo

Use identificadores e contas fictícios. A aplicação usa Java 21 e Spring Boot. O perfil padrão usa PostgreSQL e o perfil demo usa H2 em memória por padrão. A suíte usa H2 e roda com `.\mvnw.cmd clean test` no diretório `backend`.

## Integração e estados

A Central Mock roda dentro da aplicação. O envio assina os campos da solicitação e a chave de idempotência com HMAC SHA-256. A consulta assina o protocolo, e o backend verifica as assinaturas das respostas com protocolo e estado. O valor padrão de `central.mock.hmac-secret` é fictício. No fluxo comum, a Central devolve o protocolo imediatamente e disponibiliza o resultado após quatro segundos.

| Valor de `credorCessionario` | Resultado da simulação |
| --- | --- |
| Credor fictício sem marcador | Confirmação |
| `SIMULAR_REJEICAO` | Rejeição de negócio |
| `SIMULAR_FALHA` ou `SIMULAR_INDISPONIBILIDADE` | Indisponibilidade em todos os envios |
| `SIMULAR_TIMEOUT` | A Central registra a operação, mas o primeiro envio perde a resposta. O reenvio recupera o mesmo protocolo. |
| `SIMULAR_RESPOSTA_INESPERADA` | A Central entrega o protocolo e devolve uma resposta inválida nas consultas. |

O agendador consulta o banco a cada 500 ms. Operações pendentes sem protocolo são reenviadas com a chave original. Operações com protocolo são consultadas. Uma consulta bem-sucedida que ainda retorna pendência é repetida após um segundo. As falhas consecutivas têm backoff de 1, 2 e 4 segundos. A quarta falha encerra a operação em `FALHA_INTEGRACAO`. Uma resposta válida reinicia a contagem de falhas.

A restrição única sobre a chave preserva a idempotência local. A ordem das parcelas é irrelevante para comparar o conteúdo. A criação bloqueia as parcelas em ordem de identificador e valida titularidade, autorização por convênio, data futura, estado aberto e reservas existentes. A associação com uma operação pendente constitui a reserva. A confirmação grava a conta de recebimento e marca as parcelas como `PORTADA` na mesma transação da mudança de estado e dos eventos. A rejeição libera a reserva. O esgotamento por falha de integração mantém as parcelas reservadas para conciliação. O desafio não inclui um fluxo de conciliação.

A Central Mock conserva registros e chaves em memória durante a execução. Após reinício, protocolos anteriores podem ficar indisponíveis na Central e atingir o limite de consultas. Operações e eventos locais continuam no banco. O histórico é append-only pelo fluxo da aplicação.

## API

| Método e caminho | Retorno |
| --- | --- |
| `POST /api/autorizacoes` | Retorna 201 com a autorização. Repetições para o mesmo beneficiário e convênio retornam o mesmo identificador. |
| `GET /api/beneficiarios/{beneficiarioId}/agenda` | Agenda do beneficiário autorizado. |
| `POST /api/operacoes-portabilidade` | Envie o cabeçalho `Idempotency-Key`. Retorna 202 no fluxo aceito e 503 com o identificador local quando a integração está pendente de reenvio ou terminou em falha. Reutilizar a chave com outro conteúdo retorna 409. |
| `GET /api/operacoes-portabilidade` | Lista as operações da mais recente à mais antiga. |
| `GET /api/operacoes-portabilidade/{id}` | Estado atual e mensagem para o frontend. |
| `GET /api/operacoes-portabilidade/{id}/historico` | Eventos em ordem cronológica. |

Erros de validação e consulta usam Problem Details. Para acompanhar um envio que retornou 503, use o identificador da operação na resposta ou repita a solicitação com a mesma chave e o mesmo conteúdo.

## Uso de IA

O Codex inspecionou o checkpoint existente, implementou as alterações do PP02, escreveu testes automatizados e executou a validação local. Os dados usados nos testes e na Central são fictícios.
