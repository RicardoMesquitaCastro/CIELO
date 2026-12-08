import assert from 'node:assert/strict'
import test from 'node:test'
import { criarApi, ErroApi } from '../src/api.ts'
import type { Operacao, Parcela, Solicitacao } from '../src/api.ts'
import { agendaFutura, chavePara, combinarOperacoes, envioExclusivo,
  estadoDasParcelas, moeda } from '../src/portabilidade.ts'

const pedido: Solicitacao = {
  beneficiarioId: 'BEN-DEMO', parcelas: ['DEMO-P01', 'DEMO-P02'],
  credorCessionario: 'CREDOR-DEMO',
  contaRecebimento: { banco: 'BANCO-DEMO', agencia: 'AG-DEMO', conta: 'CONTA-DEMO' },
}
const pendente: Operacao = {
  operacaoId: 'operacao-demo', protocolo: null, beneficiarioId: 'BEN-DEMO',
  parcelas: ['DEMO-P01'], status: 'PENDENTE', mensagem: 'Aguardando reenvio automático.',
  solicitadaEm: '2026-12-08T10:00:00Z', atualizadaEm: '2026-12-08T10:00:00Z',
  contaRecebimento: null,
}
const confirmada: Operacao = {
  ...pendente, status: 'CONFIRMADA', protocolo: 'protocolo-demo', contaRecebimento: pedido.contaRecebimento,
  atualizadaEm: '2026-12-08T10:00:05Z',
}

test('seleciona apenas datas futuras e formata valores em reais', () => {
  const base = { convenioId: 'CONV-DEMO', valor: 1234.56, status: 'ABERTA', elegivel: true }
  const parcelas: Parcela[] = [
    { ...base, parcelaId: 'ontem', dataDesconto: '2026-12-07' },
    { ...base, parcelaId: 'hoje', dataDesconto: '2026-12-08' },
    { ...base, parcelaId: 'amanha', dataDesconto: '2026-12-09' },
  ]
  assert.deepEqual(agendaFutura(parcelas, new Date(2026, 11, 8, 23)).map(p => p.parcelaId), ['amanha'])
  assert.match(moeda(base.valor), /^R\$\s1\.234,56$/)
})

test('reserva pendências e falhas e reflete confirmações e rejeições', () => {
  const falha: Operacao = { ...pendente, parcelas: ['DEMO-P02'], status: 'FALHA_INTEGRACAO' }
  const rejeitada: Operacao = { ...pendente, parcelas: ['DEMO-P03'], status: 'REJEITADA' }
  assert.deepEqual([...estadoDasParcelas([pendente, falha, rejeitada, confirmada])],
    [['DEMO-P01', 'Portada'], ['DEMO-P02', 'Reservada']])
})

test('a chave sobrevive ao reenvio e ignora a ordem das parcelas', () => {
  const dados = new Map<string, string>()
  const storage = {
    getItem: (chave: string) => dados.get(chave) ?? null,
    setItem: (chave: string, valor: string) => { dados.set(chave, valor) },
  }
  const inicial = chavePara(pedido, storage, () => 'chave-1')
  const reenviada = chavePara({ ...pedido, parcelas: [...pedido.parcelas].reverse() }, storage, () => 'nova')
  assert.equal(reenviada, inicial)
  assert.equal(chavePara({ ...pedido, contaRecebimento: { ...pedido.contaRecebimento, conta: 'OUTRA-DEMO' } },
    storage, () => 'chave-2'), 'chave-2')
})

test('duas chamadas simultâneas compartilham o envio e é possível reenviar após falha', async () => {
  const enviar = envioExclusivo<number>()
  let chamadas = 0
  const primeira = enviar(async () => { chamadas++; throw new Error('timeout') })
  const segunda = enviar(async () => { chamadas++; return 2 })
  assert.equal(primeira, segunda)
  await assert.rejects(segunda, /timeout/)
  assert.equal(chamadas, 1)
  assert.equal(await enviar(async () => 3), 3)
})

test('a resposta antiga de acompanhamento não desfaz um estado terminal', () => {
  assert.deepEqual(combinarOperacoes([pendente], [confirmada]), [confirmada])
  assert.deepEqual(combinarOperacoes([confirmada], [pendente]), [confirmada])
})

test('envia a chave no contrato real e aceita 503 com operação rastreável', async () => {
  const api = criarApi('/api/', async (url, opcoes) => {
    assert.equal(url, '/api/operacoes-portabilidade')
    assert.equal(opcoes?.method, 'POST')
    assert.equal(new Headers(opcoes?.headers).get('Idempotency-Key'), 'chave-demo')
    assert.deepEqual(JSON.parse(String(opcoes?.body)), pedido)
    return Response.json(pendente, { status: 503 })
  })
  assert.deepEqual(await api.solicitar(pedido, 'chave-demo'), pendente)
})

test('preserva mensagens da API e diferencia indisponibilidade sem operação e falha de rede', async () => {
  const erroHttp = criarApi('/api', async () =>
    Response.json({ detail: 'Chave já usada.' }, { status: 409 }))
  await assert.rejects(erroHttp.solicitar(pedido, 'chave-demo'),
    (erro: unknown) => erro instanceof ErroApi && erro.status === 409 && erro.message === 'Chave já usada.')
  const indisponivel = criarApi('/api', async () => new Response('Offline', { status: 503 }))
  await assert.rejects(indisponivel.solicitar(pedido, 'chave-demo'),
    (erro: unknown) => erro instanceof ErroApi && erro.status === 503)
  const erroRede = criarApi('/api', async () => { throw new TypeError('Network error') })
  await assert.rejects(erroRede.listar(),
    (erro: unknown) => erro instanceof ErroApi && erro.status === 0 && /conectar/.test(erro.message))
})
