import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { criarApi, ErroApi } from './api'
import type { Conta, Evento, Identificacao, Operacao, Parcela, Solicitacao, StatusOperacao } from './api'
import { agendaFutura, chavePara, combinarOperacoes, dataEvento, dataParcela, envioExclusivo,
  estadoDasParcelas, moeda } from './portabilidade'
import './App.css'

const api = criarApi(import.meta.env.VITE_API_BASE_URL || '/api')
const demo = { beneficiarioId: 'BEN-DEMO', convenioId: 'CONV-DEMO' }
const contaDemo = { banco: 'Banco Fictício', agencia: 'AG-DEMO', conta: 'CONTA-DEMO' }
const cenarios = [
  ['CREDOR-DEMO', 'Confirmação'],
  ['SIMULAR_REJEICAO', 'Rejeição pela Central'],
  ['SIMULAR_TIMEOUT', 'Timeout com recuperação'],
  ['SIMULAR_INDISPONIBILIDADE', 'Central indisponível'],
  ['SIMULAR_RESPOSTA_INESPERADA', 'Resposta inesperada'],
]
const estados: Record<StatusOperacao, string> = {
  PENDENTE: 'Pendente', CONFIRMADA: 'Confirmada', REJEITADA: 'Rejeitada',
  FALHA_INTEGRACAO: 'Falha de integração',
}
const eventos: Record<string, string> = {
  SOLICITACAO_RECEBIDA: 'Solicitação recebida', TENTATIVA_ENVIO: 'Tentativa de envio',
  ENVIADA_CENTRAL: 'Protocolo recebido', TENTATIVA_CONSULTA: 'Consulta à Central',
  RESPOSTA_CENTRAL: 'Resposta da Central', FALHA_INTEGRACAO: 'Falha de integração',
  TRANSICAO: 'Mudança de estado',
}
type Aviso = { tipo: 'sucesso' | 'erro'; texto: string }

function mensagem(erro: unknown) {
  return erro instanceof Error ? erro.message : 'Ocorreu uma falha inesperada.'
}

function App() {
  const [identificacao, setIdentificacao] = useState<Identificacao>(demo)
  const [beneficiario, setBeneficiario] = useState(demo.beneficiarioId)
  const [agenda, setAgenda] = useState<Parcela[] | null>(null)
  const [selecionadas, setSelecionadas] = useState<string[]>([])
  const [conta, setConta] = useState<Conta>(contaDemo)
  const [cenario, setCenario] = useState(cenarios[0][0])
  const [operacoes, setOperacoes] = useState<Operacao[]>([])
  const [aberta, setAberta] = useState<string | null>(null)
  const [acaoAgenda, setAcaoAgenda] = useState<'autorizar' | 'consultar' | null>(null)
  const [enviando, setEnviando] = useState(false)
  const [avisoAgenda, setAvisoAgenda] = useState<Aviso | null>(null)
  const [avisoEnvio, setAvisoEnvio] = useState<Aviso | null>(null)
  const [erroOperacoes, setErroOperacoes] = useState('')
  const [carregandoOperacoes, setCarregandoOperacoes] = useState(true)
  const [recarga, setRecarga] = useState(0)
  const agirNaAgenda = useRef(false)
  const enviarUmaVez = useRef(envioExclusivo<Operacao>())
  const deveAcompanhar = operacoes.some(operacao => operacao.status === 'PENDENTE')

  useEffect(() => {
    const controle = new AbortController()
    let timer: ReturnType<typeof setTimeout>
    async function atualizar() {
      try {
        const dados = await api.listar(controle.signal)
        if (controle.signal.aborted) return
        setOperacoes(atuais => combinarOperacoes(atuais, dados))
        setErroOperacoes('')
      } catch (erro) {
        if (controle.signal.aborted) return
        setErroOperacoes(mensagem(erro))
      } finally {
        if (!controle.signal.aborted) {
          setCarregandoOperacoes(false)
          if (deveAcompanhar) timer = setTimeout(atualizar, 1_500)
        }
      }
    }
    void atualizar()
    return () => {
      controle.abort()
      clearTimeout(timer)
    }
  }, [deveAcompanhar, recarga])

  const operacoesBeneficiario = operacoes.filter(operacao => operacao.beneficiarioId === beneficiario)
  const estadosParcelas = estadoDasParcelas(operacoesBeneficiario)
  const elegiveis = (agenda || []).filter(parcela => parcela.elegivel && !estadosParcelas.has(parcela.parcelaId))
  const itens = elegiveis.filter(parcela => selecionadas.includes(parcela.parcelaId))
  const total = itens.reduce((soma, parcela) => soma + Math.round(parcela.valor * 100), 0) / 100
  const pendentes = operacoesBeneficiario.filter(operacao => operacao.status === 'PENDENTE').length

  async function abrirAgenda(form: FormEvent<HTMLFormElement>) {
    form.preventDefault()
    if (agirNaAgenda.current) return
    const botao = (form.nativeEvent as SubmitEvent).submitter
    const autorizar = !(botao instanceof HTMLButtonElement) || botao.value === 'autorizar'
    const dados = {
      beneficiarioId: identificacao.beneficiarioId.trim(), convenioId: identificacao.convenioId.trim(),
    }
    if (!dados.beneficiarioId || (autorizar && !dados.convenioId)) {
      setAvisoAgenda({ tipo: 'erro', texto: 'Preencha os identificadores exigidos para continuar.' })
      return
    }

    agirNaAgenda.current = true
    setAcaoAgenda(autorizar ? 'autorizar' : 'consultar')
    setBeneficiario(dados.beneficiarioId)
    setAgenda(null)
    setSelecionadas([])
    setAvisoAgenda(null)
    setAvisoEnvio(null)
    let autorizada = false
    try {
      if (autorizar) {
        await api.autorizar(dados)
        autorizada = true
      }
      setAgenda(agendaFutura(await api.agenda(dados.beneficiarioId)))
      if (autorizada) setAvisoAgenda({ tipo: 'sucesso', texto: 'Autorização registrada e agenda carregada.' })
    } catch (erro) {
      const detalhe = erro instanceof ErroApi && erro.status === 403 && !autorizar
        ? 'Registre a autorização deste beneficiário antes de consultar a agenda.'
        : mensagem(erro)
      setAvisoAgenda({ tipo: 'erro', texto: autorizada ? `Autorização registrada. ${detalhe}` : detalhe })
    } finally {
      agirNaAgenda.current = false
      setAcaoAgenda(null)
      setRecarga(atual => atual + 1)
    }
  }

  async function solicitar(form: FormEvent<HTMLFormElement>) {
    form.preventDefault()
    if (enviando) return
    const destino = { banco: conta.banco.trim(), agencia: conta.agencia.trim(), conta: conta.conta.trim() }
    if (!itens.length || !destino.banco || !destino.agencia || !destino.conta) {
      setAvisoEnvio({ tipo: 'erro', texto: 'Selecione ao menos uma parcela e preencha a conta de recebimento.' })
      return
    }

    const pedido: Solicitacao = {
      beneficiarioId: beneficiario, parcelas: itens.map(parcela => parcela.parcelaId),
      credorCessionario: cenario, contaRecebimento: destino,
    }
    setAvisoEnvio(null)
    setEnviando(true)
    try {
      const operacao = await enviarUmaVez.current(() => api.solicitar(pedido, chavePara(pedido, sessionStorage)))
      setOperacoes(atuais => combinarOperacoes(atuais, [operacao]))
      setAberta(operacao.operacaoId)
      setSelecionadas([])
      setAvisoEnvio({
        tipo: operacao.status === 'FALHA_INTEGRACAO' ? 'erro' : 'sucesso',
        texto: operacao.mensagem,
      })
    } catch (erro) {
      setAvisoEnvio({ tipo: 'erro', texto: mensagem(erro) })
    } finally {
      setEnviando(false)
    }
  }

  return (
    <>
      <a className="skip" href="#conteudo">Ir para o conteúdo</a>
      <header className="topo">
        <div className="wrap top-inner">
          <a className="marca" href="#conteudo" aria-label="Cielo, início">
            <span className="marca-sinal" aria-hidden="true" />cielo<span className="marca-ponto">.</span>
          </a>
          <nav aria-label="Navegação principal">
            <a href="#agenda">Agenda</a><a href="#operacoes">Operações</a>
          </nav>
          <span className="demo"><span aria-hidden="true" /> Ambiente fictício</span>
        </div>
      </header>

      <main id="conteudo" className="wrap">
        <section className="hero" aria-labelledby="titulo">
          <div className="hero-conteudo">
            <h1 id="titulo">Portabilidade<br className="hero-break" /> de descontos</h1>
            <p>Selecione parcelas futuras, indique a conta de destino e acompanhe a resposta da Central.</p>
          </div>
          <a href="#operacoes" className="hero-indicador">
            <span className="hero-numero">{pendentes.toString().padStart(2, '0')}</span>
            <span>Em acompanhamento</span>
            <span className="hero-link">Ver operações <span aria-hidden="true">↗</span></span>
          </a>
        </section>

        <section className="painel acesso" aria-labelledby="titulo-acesso">
          <div className="secao-intro">
            <h2 id="titulo-acesso">Autorização do beneficiário</h2>
            <p>Registre o opt-in por convênio para liberar a consulta.</p>
          </div>
          <form onSubmit={abrirAgenda}>
            <fieldset disabled={acaoAgenda !== null || enviando}>
              <div className="acesso-campos">
                <label>Beneficiário
                  <input value={identificacao.beneficiarioId} required maxLength={100}
                    onChange={e => setIdentificacao({ ...identificacao, beneficiarioId: e.target.value })} />
                </label>
                <label>Convênio
                  <input value={identificacao.convenioId} required maxLength={100}
                    onChange={e => setIdentificacao({ ...identificacao, convenioId: e.target.value })} />
                </label>
                <div className="acoes">
                  <button type="submit" value="autorizar" className="primario">
                    {acaoAgenda === 'autorizar' ? 'Autorizando…' : 'Autorizar acesso'}
                  </button>
                  <button type="submit" value="consultar" formNoValidate className="secundario">
                    {acaoAgenda === 'consultar' ? 'Consultando…' : 'Consultar agenda'}
                  </button>
                </div>
              </div>
            </fieldset>
          </form>
          {avisoAgenda && <Feedback aviso={avisoAgenda} />}
        </section>

        <div className="grade">
          <section id="agenda" className="painel agenda" aria-labelledby="titulo-agenda" aria-busy={acaoAgenda !== null}>
            <div className="painel-topo">
              <div><h2 id="titulo-agenda">Agenda de descontos</h2><p>Parcelas futuras de {beneficiario}</p></div>
              {agenda && <span className="contador">{agenda.length} {agenda.length === 1 ? 'parcela' : 'parcelas'}</span>}
            </div>
            {acaoAgenda ? <div className="vazio"><span className="spinner" />Carregando agenda…</div>
              : !agenda?.length ? <div className="vazio">
                <span className="icone-vazio" aria-hidden="true">≡</span>
                <strong>{agenda ? 'Nenhuma parcela futura' : 'Agenda ainda não consultada'}</strong>
                <span>{agenda ? 'As próximas parcelas aparecerão aqui.' : 'Autorize o beneficiário ou consulte uma agenda já autorizada.'}</span>
              </div> : <div className="tabela-scroll" tabIndex={0} role="region" aria-label="Parcelas da agenda">
                <table>
                  <thead><tr><th scope="col"><span className="sr-only">Selecionar</span></th>
                    <th scope="col">Parcela / convênio</th><th scope="col">Desconto</th>
                    <th scope="col" className="numero">Valor</th><th scope="col">Status</th></tr></thead>
                  <tbody>{agenda.map(parcela => {
                    const estadoOperacao = parcela.status === 'ABERTA' ? estadosParcelas.get(parcela.parcelaId) : undefined
                    const elegivel = parcela.elegivel && !estadoOperacao
                    const selecionada = elegivel && selecionadas.includes(parcela.parcelaId)
                    return <tr key={parcela.parcelaId} className={selecionada ? 'selecionada' : undefined}>
                      <td><input type="checkbox" aria-label={`Selecionar ${parcela.parcelaId}`}
                        checked={selecionada}
                        disabled={!elegivel || enviando || (!selecionada && itens.length >= 50)}
                        onChange={e => {
                          const marcada = e.target.checked
                          setSelecionadas(atuais => marcada
                            ? [...atuais, parcela.parcelaId]
                            : atuais.filter(id => id !== parcela.parcelaId))
                        }} /></td>
                      <td><strong>{parcela.parcelaId}</strong><small>{parcela.convenioId}</small></td>
                      <td>{dataParcela(parcela.dataDesconto)}</td><td className="numero">{moeda(parcela.valor)}</td>
                      <td><span className={`status ${elegivel ? 'aberta' : 'neutra'}`}>
                        {estadoOperacao ?? (parcela.status === 'ABERTA' ? (elegivel ? 'Aberta' : 'Sem autorização')
                          : parcela.status === 'PORTADA' ? 'Portada' : parcela.status === 'FECHADA' ? 'Fechada' : parcela.status)}
                      </span></td>
                    </tr>
                  })}</tbody>
                </table>
              </div>}
          </section>

          <section className="painel destino" aria-labelledby="titulo-destino">
            <div className="painel-topo"><div><h2 id="titulo-destino">Conta de destino</h2>
              <p>Use dados de recebimento fictícios.</p></div></div>
            <form onSubmit={solicitar}>
              <fieldset disabled={enviando || acaoAgenda !== null}>
                <label>Banco
                  <input value={conta.banco} required maxLength={100}
                    onChange={e => setConta({ ...conta, banco: e.target.value })} />
                </label>
                <div className="conta-campos">
                  <label>Agência
                    <input value={conta.agencia} required maxLength={30}
                      onChange={e => setConta({ ...conta, agencia: e.target.value })} />
                  </label>
                  <label>Conta
                    <input value={conta.conta} required maxLength={30}
                      onChange={e => setConta({ ...conta, conta: e.target.value })} />
                  </label>
                </div>
                <label>Cenário da Central Mock
                  <select value={cenario} onChange={e => setCenario(e.target.value)}>
                    {cenarios.map(([valor, rotulo]) => <option value={valor} key={valor}>{rotulo}</option>)}
                  </select>
                </label>
                <div className="resumo">
                  <span>{itens.length} {itens.length === 1 ? 'parcela selecionada' : 'parcelas selecionadas'}</span>
                  <strong>{moeda(total)}</strong>
                </div>
                <button type="submit" className="primario largura" disabled={itens.length === 0}>
                  {enviando ? 'Enviando…' : 'Solicitar portabilidade'} <span aria-hidden="true">→</span>
                </button>
              </fieldset>
              {avisoEnvio && <Feedback aviso={avisoEnvio} />}
            </form>
          </section>
        </div>

        <section id="operacoes" className="painel operacoes" aria-labelledby="titulo-operacoes"
          aria-busy={carregandoOperacoes}>
          <div className="painel-topo">
            <div><h2 id="titulo-operacoes">Operações</h2><p>Acompanhe os protocolos e o histórico de {beneficiario}.</p></div>
            <button type="button" className="secundario" disabled={carregandoOperacoes}
              onClick={() => { setCarregandoOperacoes(true); setRecarga(atual => atual + 1) }}>Atualizar</button>
          </div>
          {erroOperacoes && <Feedback aviso={{ tipo: 'erro', texto: erroOperacoes }} />}
          {carregandoOperacoes && <div className="vazio"><span className="spinner" />Consultando operações…</div>}
          {!carregandoOperacoes && !erroOperacoes && operacoesBeneficiario.length === 0
            && <div className="vazio">As solicitações deste beneficiário aparecerão aqui.</div>}
          <div className="lista-operacoes">
            {operacoesBeneficiario.map(operacao => <CartaoOperacao key={operacao.operacaoId}
              operacao={operacao} expandido={aberta === operacao.operacaoId}
              alternar={() => setAberta(atual => atual === operacao.operacaoId ? null : operacao.operacaoId)} />)}
          </div>
        </section>
      </main>
      <footer className="wrap rodape"><span>Cielo · Desafio de portabilidade</span><span>Dados exclusivamente fictícios</span></footer>
    </>
  )
}

function Feedback({ aviso }: { aviso: Aviso }) {
  return <p className={`aviso ${aviso.tipo}`} role={aviso.tipo === 'erro' ? 'alert' : 'status'}>{aviso.texto}</p>
}

function CartaoOperacao({ operacao, expandido, alternar }: {
  operacao: Operacao; expandido: boolean; alternar: () => void
}) {
  const [tentativa, setTentativa] = useState(0)
  const [historico, setHistorico] = useState<Evento[] | null>(null)
  const [erro, setErro] = useState('')
  const { operacaoId, atualizadaEm } = operacao
  const regiao = `historico-${operacaoId}`

  useEffect(() => {
    if (!expandido) return
    const controle = new AbortController()
    api.historico(operacaoId, controle.signal).then(dados => {
      if (!controle.signal.aborted) {
        setHistorico(dados)
        setErro('')
      }
    }).catch(falha => { if (!controle.signal.aborted) setErro(mensagem(falha)) })
    return () => controle.abort()
  }, [expandido, operacaoId, atualizadaEm, tentativa])

  return <article className="operacao">
    <div className="operacao-linha">
      <div>
        <strong>{operacao.protocolo ? `Protocolo ${operacao.protocolo}` : 'Aguardando protocolo'}</strong>
        <small>{dataEvento(operacao.solicitadaEm)} · {operacao.parcelas.length} {operacao.parcelas.length === 1 ? 'parcela' : 'parcelas'}</small>
      </div>
      <span className={`status ${operacao.status.toLowerCase()}`} aria-live="polite">{estados[operacao.status]}</span>
      <button type="button" className="secundario" aria-expanded={expandido} aria-controls={regiao}
        onClick={alternar}>{expandido ? 'Ocultar histórico' : 'Ver histórico'}</button>
    </div>
    <p className="mensagem-operacao">{operacao.mensagem}</p>
    {operacao.status === 'CONFIRMADA' && operacao.contaRecebimento && <div className="conta-confirmada">
      <strong>Conta de recebimento atualizada</strong>
      <span>{operacao.contaRecebimento.banco} · Agência {operacao.contaRecebimento.agencia} · Conta {operacao.contaRecebimento.conta}</span>
    </div>}
    <div id={regiao} className="historico" hidden={!expandido}>
      <h3>Histórico da operação</h3>
      <p className="codigo">ID {operacaoId} · {operacao.parcelas.join(', ')}</p>
      {erro && <><Feedback aviso={{ tipo: 'erro', texto: erro }} />
        <button type="button" className="secundario" onClick={() => setTentativa(atual => atual + 1)}>Tentar novamente</button></>}
      {!historico && !erro && <p role="status">Carregando histórico…</p>}
      {historico?.length === 0 && <p>Nenhum evento registrado.</p>}
      {historico && <ol>{historico.map(evento => <li key={evento.eventoId}>
        <time dateTime={evento.ocorridoEm}>{dataEvento(evento.ocorridoEm)}</time>
        <div><strong>{eventos[evento.tipo] || evento.tipo}</strong><p>{evento.descricao}</p>
          {evento.retornoCentral && <small>{evento.retornoCentral}</small>}</div>
      </li>)}</ol>}
    </div>
  </article>
}

export default App
