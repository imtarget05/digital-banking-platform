import { useMemo, useState } from 'react'
import type { FormEvent } from 'react'

type Account = { id: string; customerId: string; balance: string | number; currency: string }
type Transfer = { transferId: string; sourceAccountId: string; destinationAccountId: string; amount: string | number; currency: string; status: string; createdAt?: string }
type History = { items: Transfer[]; page: number; size: number; total: number }
type Retryable = { key: string; source: string; destination: string; amount: string }

const API_DEFAULT = import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8084'
const money = (amount: string | number, currency = 'VND') => new Intl.NumberFormat('vi-VN', { style: 'currency', currency }).format(Number(amount))
const short = (id: string) => `${id.slice(0, 8)}…${id.slice(-4)}`

async function api<T>(base: string, token: string, path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers)
  headers.set('Authorization', `Bearer ${token}`)
  headers.set('Content-Type', 'application/json')
  const response = await fetch(`${base.replace(/\/$/, '')}${path}`, {
    ...init,
    headers,
    cache: 'no-store',
  })
  const payload = await response.json().catch(() => null)
  if (!response.ok) throw new Error(payload?.detail ?? payload?.message ?? `Yêu cầu thất bại (${response.status})`)
  return payload as T
}

function App() {
  const [base, setBase] = useState(API_DEFAULT)
  const [tokenInput, setTokenInput] = useState('')
  const [token, setToken] = useState('')
  const [accountId, setAccountId] = useState('')
  const [account, setAccount] = useState<Account | null>(null)
  const [history, setHistory] = useState<History | null>(null)
  const [page, setPage] = useState(0)
  const [recipient, setRecipient] = useState('')
  const [amount, setAmount] = useState('')
  const [retryable, setRetryable] = useState<Retryable | null>(null)
  const [notice, setNotice] = useState<{ kind: 'ok' | 'error'; text: string } | null>(null)
  const [busy, setBusy] = useState(false)
  const [adminResult, setAdminResult] = useState<string[] | null>(null)
  const [openingBalance, setOpeningBalance] = useState('')
  const [currency, setCurrency] = useState('VND')
  const [health, setHealth] = useState<'unknown' | 'online' | 'offline'>('unknown')

  const role = useMemo(() => {
    try {
      const part = token.split('.')[1]
      const claims = JSON.parse(atob(part.replace(/-/g, '+').replace(/_/g, '/')))
      return (claims.roles as string[] | undefined)?.join(', ') ?? 'đã đăng nhập'
    } catch { return 'đã đăng nhập' }
  }, [token])

  async function run<T>(work: () => Promise<T>, success?: (result: T) => void) {
    setBusy(true); setNotice(null)
    try { const result = await work(); success?.(result); return result }
    catch (error) { setNotice({ kind: 'error', text: error instanceof Error ? error.message : 'Có lỗi xảy ra' }); return null }
    finally { setBusy(false) }
  }

  async function loadAccount(event?: FormEvent) {
    event?.preventDefault()
    if (!token || !accountId.trim()) return
    const result = await run(() => api<Account>(base, token, `/api/accounts/${encodeURIComponent(accountId.trim())}`), value => {
      setAccount(value); setPage(0); setHistory(null); setNotice({ kind: 'ok', text: 'Đã tải tài khoản từ API.' })
    })
    if (result) await loadHistory(accountId.trim(), 0)
  }

  async function loadHistory(id = accountId, pageNumber = page) {
    const result = await run(() => api<History>(base, token, `/api/accounts/${encodeURIComponent(id)}/transfers?page=${pageNumber}&size=8`), setHistory)
    if (result) setPage(pageNumber)
  }

  async function createAccount(event: FormEvent) {
    event.preventDefault()
    const value = await run(() => api<Account>(base, token, '/api/accounts', { method: 'POST', body: JSON.stringify({ openingBalance: Number(openingBalance), currency }) }), account => {
      setAccountId(account.id); setAccount(account); setHistory(null); setOpeningBalance('')
      setNotice({ kind: 'ok', text: `Tài khoản ${short(account.id)} đã được tạo.` })
    })
    if (value) await loadHistory(value.id, 0)
  }

  async function executeTransfer(request = retryable) {
    if (!request) return
    const result = await run(() => api<Transfer>(base, token, '/api/transfers', {
      method: 'POST', headers: { 'Idempotency-Key': request.key },
      body: JSON.stringify({ sourceAccountId: request.source, destinationAccountId: request.destination, amount: Number(request.amount) }),
    }), async transfer => {
      setRetryable(null); setRecipient(''); setAmount('')
      setNotice({ kind: 'ok', text: `Chuyển tiền thành công · ${money(transfer.amount, transfer.currency)} · ${short(transfer.transferId)}` })
      await loadAccount()
    })
    if (!result && !retryable) setRetryable(request)
  }

  function submitTransfer(event: FormEvent) {
    event.preventDefault()
    if (!account) return
    const request = { key: crypto.randomUUID(), source: account.id, destination: recipient.trim(), amount }
    setRetryable(request)
    void executeTransfer(request)
  }

  async function checkHealth() {
    try { const result = await fetch(`${base.replace(/\/$/, '')}/api/health`, { cache: 'no-store' }); setHealth(result.ok ? 'online' : 'offline') }
    catch { setHealth('offline') }
  }

  async function reconcile() {
    await run(async () => {
      const result = await api<{ unbalancedTransferIds: string[]; count: number }>(base, token, '/api/admin/reconciliation/unbalanced-transfers')
      setAdminResult(result.unbalancedTransferIds)
      return result
    }, result => setNotice({ kind: 'ok', text: `Đối soát hoàn tất · ${result.count} giao dịch mất cân bằng.` }))
  }

  function signOut() { setToken(''); setTokenInput(''); setAccount(null); setHistory(null); setAccountId(''); setAdminResult(null); setRetryable(null) }

  return <div className="min-h-screen bg-[#f3f5f8] text-slate-900">
    <header className="border-b border-slate-200 bg-white">
      <div className="mx-auto flex max-w-7xl items-center justify-between px-5 py-4 lg:px-8">
        <a className="flex items-center gap-3" href="#home" aria-label="Northstar Digital Banking trang chủ">
          <span className="grid h-10 w-10 place-items-center rounded-xl bg-[#142b47] text-lg font-bold text-white">N</span>
          <span><strong className="block text-sm tracking-wide">NORTHSTAR</strong><span className="text-xs text-slate-500">Digital banking · sandbox</span></span>
        </a>
        <div className="flex items-center gap-3 text-xs">
          <span className={`h-2 w-2 rounded-full ${health === 'online' ? 'bg-emerald-500' : health === 'offline' ? 'bg-rose-500' : 'bg-slate-300'}`} />
          <span className="hidden text-slate-500 sm:inline">{health === 'online' ? 'API sẵn sàng' : health === 'offline' ? 'API không kết nối' : 'Chưa kiểm tra API'}</span>
          <button onClick={checkHealth} className="rounded-lg border border-slate-200 px-3 py-2 font-semibold hover:bg-slate-50">Kiểm tra kết nối</button>
        </div>
      </div>
    </header>

    <main id="home" className="mx-auto grid max-w-7xl gap-6 px-5 py-8 lg:grid-cols-[280px_minmax(0,1fr)] lg:px-8">
      <aside className="space-y-5">
        <section className="rounded-2xl bg-[#142b47] p-5 text-white shadow-sm">
          <p className="text-xs font-semibold uppercase tracking-[.16em] text-sky-200">Workspace</p>
          <h1 className="mt-3 text-xl font-semibold">Ngân hàng số</h1>
          <p className="mt-2 text-sm leading-6 text-slate-300">Bảng điều khiển mô phỏng giao dịch, ledger và đối soát.</p>
          <div className="mt-5 rounded-xl border border-white/15 bg-white/5 p-3">
            <span className="text-xs text-slate-300">Trạng thái phiên</span>
            <p className="mt-1 truncate text-sm font-semibold">{token ? role : 'Chưa xác thực'}</p>
          </div>
        </section>

        <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="mb-4 flex items-center justify-between"><h2 className="font-semibold">Kết nối API</h2>{token && <button onClick={signOut} className="text-xs font-semibold text-rose-700">Đăng xuất</button>}</div>
          <label className="mb-1 block text-xs font-medium text-slate-600" htmlFor="api-url">API base URL</label>
          <input id="api-url" value={base} onChange={e => setBase(e.target.value)} className="field mb-4" placeholder="http://localhost:8084" />
          {!token ? <form onSubmit={e => { e.preventDefault(); if (tokenInput.trim()) { setToken(tokenInput.trim()); setNotice({ kind: 'ok', text: 'Token chỉ được giữ trong bộ nhớ tab này.' }) } }}>
            <label className="mb-1 block text-xs font-medium text-slate-600" htmlFor="token">Bearer JWT</label>
            <textarea id="token" required value={tokenInput} onChange={e => setTokenInput(e.target.value)} rows={4} className="field resize-y font-mono text-xs" placeholder="Dán access token do identity provider cấp" autoComplete="off" />
            <p className="mt-2 text-xs leading-5 text-slate-500">Token không được lưu vào localStorage. API hiện không cung cấp endpoint đăng nhập.</p>
            <button className="primary mt-4 w-full">Kết nối an toàn</button>
          </form> : <div className="break-all rounded-lg bg-emerald-50 p-3 text-xs text-emerald-900">Đã có bearer token trong bộ nhớ. Khi tải lại trang, cần nhập lại.</div>}
        </section>

        {token && <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
          <h2 className="font-semibold">Mở tài khoản</h2>
          <p className="mt-1 text-xs text-slate-500">Chủ tài khoản lấy từ JWT subject.</p>
          <form onSubmit={createAccount} className="mt-4 space-y-3">
            <label className="block text-xs font-medium text-slate-600" htmlFor="opening">Số dư ban đầu</label>
            <input id="opening" type="number" min="0" step="0.01" required value={openingBalance} onChange={e => setOpeningBalance(e.target.value)} className="field" placeholder="0.00" />
            <select value={currency} onChange={e => setCurrency(e.target.value)} className="field" aria-label="Đơn vị tiền tệ"><option value="VND">VND</option><option value="USD">USD</option></select>
            <button disabled={busy} className="secondary w-full">Tạo tài khoản</button>
          </form>
        </section>}
      </aside>

      <div className="min-w-0 space-y-6">
        {notice && <div role="status" className={`rounded-xl border px-4 py-3 text-sm ${notice.kind === 'ok' ? 'border-emerald-200 bg-emerald-50 text-emerald-900' : 'border-rose-200 bg-rose-50 text-rose-900'}`}>{notice.text}</div>}
        <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm sm:p-7">
          <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-end">
            <div><p className="text-xs font-semibold uppercase tracking-[.16em] text-slate-500">Tài khoản</p><h2 className="mt-1 text-2xl font-semibold tracking-tight">Tổng quan tài chính</h2><p className="mt-2 text-sm text-slate-500">Dữ liệu được đọc trực tiếp từ Banking API.</p></div>
            <form onSubmit={loadAccount} className="flex w-full gap-2 sm:max-w-md"><input aria-label="Mã tài khoản" value={accountId} onChange={e => setAccountId(e.target.value)} className="field" placeholder="Nhập account ID" required /><button disabled={!token || busy} className="primary shrink-0">Tải tài khoản</button></form>
          </div>
          {account ? <div className="mt-7 grid gap-4 sm:grid-cols-3">
            <div className="metric sm:col-span-2"><p className="text-xs font-semibold uppercase tracking-wider text-slate-500">Số dư hiện tại</p><p className="mt-2 text-3xl font-semibold tracking-tight">{money(account.balance, account.currency)}</p><p className="mt-3 text-xs text-slate-500">Số dư không được lưu cache ở trình duyệt.</p></div>
            <div className="metric"><p className="text-xs font-semibold uppercase tracking-wider text-slate-500">Account ID</p><p className="mt-3 break-all font-mono text-sm font-semibold">{account.id}</p><p className="mt-3 text-xs text-slate-500">Chủ: {account.customerId}</p></div>
          </div> : <div className="mt-7 rounded-xl border border-dashed border-slate-300 bg-slate-50 px-5 py-10 text-center"><span className="text-sm font-medium text-slate-700">Chưa tải tài khoản</span><p className="mt-1 text-xs text-slate-500">Nhập account ID để xem số dư và giao dịch.</p></div>}
        </section>

        <div className="grid gap-6 xl:grid-cols-[minmax(0,1fr)_minmax(280px,.72fr)]">
          <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm sm:p-6">
            <div className="flex items-start justify-between gap-4"><div><p className="text-xs font-semibold uppercase tracking-[.16em] text-slate-500">Payments</p><h2 className="mt-1 text-lg font-semibold">Chuyển khoản nội bộ</h2></div><span className="rounded-lg bg-slate-100 px-2.5 py-1 text-xs font-semibold text-slate-600">Idempotency</span></div>
            <form onSubmit={submitTransfer} className="mt-5 space-y-4">
              <div><label className="mb-1.5 block text-xs font-medium text-slate-600" htmlFor="destination">Tài khoản nhận</label><input id="destination" required value={recipient} onChange={e => setRecipient(e.target.value)} className="field" placeholder="Destination account ID" /></div>
              <div><label className="mb-1.5 block text-xs font-medium text-slate-600" htmlFor="amount">Số tiền</label><div className="relative"><input id="amount" type="number" min="0.01" step="0.01" required value={amount} onChange={e => setAmount(e.target.value)} className="field pr-16" placeholder="0.00" /><span className="absolute right-3 top-2.5 text-xs text-slate-400">{account?.currency ?? 'VND'}</span></div></div>
              <p className="text-xs leading-5 text-slate-500">Mỗi thao tác tạo một idempotency key. Nếu kết nối gián đoạn, nút retry sẽ gửi lại cùng yêu cầu và cùng key.</p>
              <button disabled={!token || !account || busy} className="primary w-full">{busy ? 'Đang xử lý…' : 'Xác nhận chuyển tiền'}</button>
              {retryable && <button type="button" disabled={busy} onClick={() => void executeTransfer(retryable)} className="secondary w-full">Thử lại cùng yêu cầu</button>}
            </form>
          </section>

          <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm sm:p-6">
            <p className="text-xs font-semibold uppercase tracking-[.16em] text-slate-500">Operations</p><h2 className="mt-1 text-lg font-semibold">Đối soát ledger</h2><p className="mt-2 text-sm leading-6 text-slate-500">Chạy kiểm tra read-only giao dịch có tổng debit/credit chưa cân bằng. Yêu cầu quyền ADMIN.</p>
            <button disabled={!token || busy} onClick={reconcile} className="secondary mt-5 w-full">Chạy đối soát</button>
            {adminResult && <div className="mt-4 rounded-xl bg-slate-50 p-4"><p className="text-sm font-semibold">{adminResult.length ? `${adminResult.length} giao dịch cần kiểm tra` : 'Ledger đang cân bằng'}</p>{adminResult.length > 0 && <ul className="mt-2 space-y-1 font-mono text-xs text-rose-700">{adminResult.map(id => <li key={id}>{id}</li>)}</ul>}</div>}
          </section>
        </div>

        <section className="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
          <div className="flex flex-col justify-between gap-3 border-b border-slate-200 p-5 sm:flex-row sm:items-center sm:px-6"><div><p className="text-xs font-semibold uppercase tracking-[.16em] text-slate-500">Activity</p><h2 className="mt-1 text-lg font-semibold">Lịch sử giao dịch</h2></div><button disabled={!account || !token || busy} onClick={() => void loadHistory(accountId, page)} className="secondary">Làm mới</button></div>
          {!history?.items.length ? <div className="px-6 py-10 text-center text-sm text-slate-500">Tải tài khoản để xem lịch sử giao dịch.</div> : <>
            <div className="overflow-x-auto"><table className="w-full min-w-[650px] text-left text-sm"><thead className="bg-slate-50 text-xs uppercase tracking-wide text-slate-500"><tr><th className="px-6 py-3 font-semibold">Giao dịch</th><th className="px-6 py-3 font-semibold">Tài khoản đối ứng</th><th className="px-6 py-3 font-semibold">Số tiền</th><th className="px-6 py-3 font-semibold">Trạng thái</th></tr></thead><tbody className="divide-y divide-slate-100">{history.items.map(tx => <tr key={tx.transferId} className="hover:bg-slate-50"><td className="px-6 py-4"><span className="block font-mono text-xs">{short(tx.transferId)}</span><span className="mt-1 block text-xs text-slate-500">{tx.createdAt ? new Date(tx.createdAt).toLocaleString('vi-VN') : 'Đã ghi nhận'}</span></td><td className="px-6 py-4 font-mono text-xs">{short(tx.sourceAccountId === accountId ? tx.destinationAccountId : tx.sourceAccountId)}</td><td className={`px-6 py-4 font-semibold ${tx.sourceAccountId === accountId ? 'text-slate-900' : 'text-emerald-700'}`}>{tx.sourceAccountId === accountId ? '−' : '+'}{money(tx.amount, tx.currency)}</td><td className="px-6 py-4"><span className="rounded-full bg-emerald-50 px-2.5 py-1 text-xs font-semibold text-emerald-700">{tx.status}</span></td></tr>)}</tbody></table></div>
            <div className="flex items-center justify-between border-t border-slate-200 px-6 py-3 text-xs text-slate-500"><span>{history.total} giao dịch · Trang {history.page + 1}</span><div className="flex gap-2"><button disabled={page <= 0 || busy} onClick={() => void loadHistory(accountId, page - 1)} className="secondary">Trước</button><button disabled={(page + 1) * history.size >= history.total || busy} onClick={() => void loadHistory(accountId, page + 1)} className="secondary">Tiếp</button></div></div>
          </>}
        </section>
      </div>
    </main>
    <footer className="mx-auto max-w-7xl px-5 pb-8 text-xs text-slate-500 lg:px-8">Môi trường mô phỏng dùng dữ liệu giả lập. Không kết nối ngân hàng thật. Không lưu token hoặc số dư vào trình duyệt.</footer>
  </div>
}

export default App
