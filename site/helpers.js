const russian = document.documentElement.lang === 'ru'
const localize = (en, ru) => russian ? ru : en

function searchGuides() {
  const guides = Array.from(document.querySelectorAll('.list section'))
  const field = document.createElement('input')
  const count = document.createElement('p')
  field.className = 'searchbox'
  field.type = 'search'
  field.placeholder = localize('Search guides, e.g. Mihon or Anki', 'Поиск по инструкциям, например Mihon')
  field.setAttribute('aria-label', localize('Search guides','Поиск по инструкциям'))
  count.className = 'matches'
  count.setAttribute('role', 'status')
  document.querySelector('.intro').append(field, count)
  const normalize = text => text.toLowerCase().replaceAll('ё','е').trim()
  const aliases = {
    words: 'anki flashcards перевод словари переводчик карточки офлайн dictionary',
    backup: 'restore import migration backup перенос копия импорт',
    tracking: 'anilist myanimelist shikimori mal sync синхронизация',
    books: 'epub mobi pdf docx fb2 книги файлы',
    manga: 'mihon lnreader extensions расширения каталог манга ранобэ',
    audio: 'm4b mp3 аудиокниги audio'
  }
  function search() {
    const query = normalize(field.value)
    let matches = 0
    for (const guide of guides) {
      const text = normalize(guide.textContent + ' ' + aliases[guide.id])
      guide.hidden = !query.split(/\s+/).every(word => text.includes(word))
      if (!guide.hidden) matches++
    }
    count.textContent = !query ? '' : matches
      ? localize('Results: ', 'Найдено: ') + matches
      : localize('No results. Try a shorter search.', 'Ничего не найдено. Попробуйте сократить запрос.')
  }
  field.addEventListener('input', search)
  window.addEventListener('hashchange', () => {
    field.value = ''
    search()
    document.getElementById(location.hash.slice(1))?.scrollIntoView()
  })
  search()
}

const STATS_KEY = 'yomu_gh_stats_v2'
const STATS_TTL = 10 * 60 * 1000
const fmt = new Intl.NumberFormat(russian ? 'ru-RU' : 'en-US')
const dateFmt = new Intl.DateTimeFormat(russian ? 'ru-RU' : 'en-US', { day: 'numeric', month: 'short' })

// Static snapshot of GitHub releases so the chart renders immediately offline or if rate-limited.
const FALLBACK_HISTORY = [
  ['2026-11-08','v2.0.5',13],['2026-11-08','v2.0.6',12],['2026-11-09','v2.1.0',22],
  ['2026-11-11','v2.1.1',17],['2026-11-12','v2.2.0',18],['2026-11-13','v2.3.0',10],
  ['2026-11-13','v2.4.0',22],['2026-11-14','v2.5.0',11],['2026-11-14','v2.6.0',19],
  ['2026-11-14','v2.7.0',10],['2026-11-15','v2.8.0',22],['2026-11-17','v2.9.1',14],
  ['2026-11-18','v2.9.4',16],['2026-11-21','v2.10.0',10],['2026-11-21','v2.11.0',11],
  ['2026-11-21','v2.11.1',10],['2026-11-22','v2.12.0',13],['2026-11-23','v2.13.0',8],
  ['2026-11-24','v2.14.0',11],['2026-11-25','v2.15.0',10],['2026-11-25','v2.16.0',10],
  ['2026-11-26','v2.18.0',9],['2026-11-26','v2.19.0',14],['2026-11-27','v2.20.0',22],
  ['2026-11-29','v2.21.0',19],['2026-12-16','v3.0.0',15],['2026-12-18','v3.0.1',6],
  ['2026-12-18','v3.0.2',14],['2026-12-21','v3.0.3',5],['2026-12-21','v3.0.4',13],
  ['2026-12-24','v3.0.5',17],['2026-12-25','nightly',5],['2026-12-27','v3.0.6',40],
  ['2026-12-28','v3.0.7',76]
]

function renderStats(stats) {
  if (!stats) return
  const set = (key, val) => {
    if (val === undefined || val === null || val === '') return
    document.querySelectorAll(`[data-stat="${key}"]`).forEach(el => {
      el.textContent = typeof val === 'number' ? fmt.format(val) : String(val)
    })
  }
  if (stats.downloads > 0) set('downloads', stats.downloads)
  if (typeof stats.stars === 'number') set('stars', stats.stars)
  if (stats.releases > 0) set('releases', stats.releases)
  if (stats.version) set('version', stats.version)
}

function renderChart(history) {
  const host = document.querySelector('[data-chart]')
  if (!host || !Array.isArray(history) || history.length < 2) return
  const W = 760, H = 250, pad = { l: 44, r: 16, t: 16, b: 30 }
  const iw = W - pad.l - pad.r, ih = H - pad.t - pad.b
  let total = 0
  const points = history.map(([date, tag, dl], i) => {
    total += dl
    return { date, tag, dl, total, i }
  })
  const maxVal = Math.max(10, Math.ceil(total / 50) * 50)
  const xAt = i => pad.l + (i / (points.length - 1)) * iw
  const yAt = v => pad.t + ih - (v / maxVal) * ih
  const coords = points.map(p => ({ ...p, x: xAt(p.i), y: yAt(p.total) }))

  // Smooth monotone-ish cubic path through cumulative points.
  let line = `M${coords[0].x.toFixed(1)},${coords[0].y.toFixed(1)}`
  for (let i = 0; i < coords.length - 1; i++) {
    const p0 = coords[Math.max(0, i - 1)]
    const p1 = coords[i]
    const p2 = coords[i + 1]
    const p3 = coords[Math.min(coords.length - 1, i + 2)]
    const c1x = p1.x + (p2.x - p0.x) / 6
    const c1y = Math.min(pad.t + ih, Math.max(pad.t, p1.y + (p2.y - p0.y) / 6))
    const c2x = p2.x - (p3.x - p1.x) / 6
    const c2y = Math.min(pad.t + ih, Math.max(pad.t, p2.y - (p3.y - p1.y) / 6))
    line += ` C${c1x.toFixed(1)},${c1y.toFixed(1)} ${c2x.toFixed(1)},${c2y.toFixed(1)} ${p2.x.toFixed(1)},${p2.y.toFixed(1)}`
  }
  const base = (pad.t + ih).toFixed(1)
  const area = `${line} L${coords[coords.length - 1].x.toFixed(1)},${base} L${coords[0].x.toFixed(1)},${base} Z`

  const ticks = [0, Math.round(maxVal / 2), maxVal]
  const grid = ticks.map(v => {
    const y = yAt(v).toFixed(1)
    return `<line class="chart-grid" x1="${pad.l}" x2="${W - pad.r}" y1="${y}" y2="${y}"/>` +
      `<text class="chart-axis" x="${pad.l - 8}" y="${(+y + 4).toFixed(1)}" text-anchor="end">${fmt.format(v)}</text>`
  }).join('')

  const formatDate = iso => {
    const d = new Date(iso + 'T00:00:00')
    return isNaN(d) ? iso : dateFmt.format(d)
  }
  const xTicks = [0, Math.floor((coords.length - 1) / 2), coords.length - 1].map((idx, pos) => {
    const p = coords[idx]
    const anchor = pos === 0 ? 'start' : pos === 2 ? 'end' : 'middle'
    return `<text class="chart-axis" x="${p.x.toFixed(1)}" y="${H - 6}" text-anchor="${anchor}">${formatDate(p.date)}</text>`
  }).join('')

  host.innerHTML = `<svg class="chart-svg" viewBox="0 0 ${W} ${H}" role="img" aria-label="${localize('Cumulative downloads chart', 'График роста скачиваний')}">
    <defs><linearGradient id="yomu-area" x1="0" y1="0" x2="0" y2="1">
      <stop offset="0%" stop-color="#cbbeff" stop-opacity=".38"/>
      <stop offset="100%" stop-color="#cbbeff" stop-opacity="0"/>
    </linearGradient></defs>
    ${grid}${xTicks}
    <path d="${area}" fill="url(#yomu-area)"/>
    <path class="chart-line" d="${line}"/>
    <line class="chart-guide" x1="0" x2="0" y1="${pad.t}" y2="${pad.t + ih}"/>
    <circle class="chart-dot" r="5" cx="0" cy="0"/>
  </svg>`

  const svg = host.querySelector('svg')
  const guide = svg.querySelector('.chart-guide')
  const dot = svg.querySelector('.chart-dot')
  const readout = document.querySelector('[data-chart-readout]')

  function select(idx) {
    const p = coords[Math.max(0, Math.min(coords.length - 1, idx))]
    guide.setAttribute('x1', p.x.toFixed(1))
    guide.setAttribute('x2', p.x.toFixed(1))
    dot.setAttribute('cx', p.x.toFixed(1))
    dot.setAttribute('cy', p.y.toFixed(1))
    if (readout) {
      readout.innerHTML = `${p.tag} · ${formatDate(p.date)} · +${fmt.format(p.dl)} · <b>${localize('total ', 'всего ')}${fmt.format(p.total)}</b>`
    }
  }
  select(coords.length - 1)

  function scrub(event) {
    const rect = svg.getBoundingClientRect()
    const x = ((event.clientX - rect.left) / rect.width) * W
    const ratio = Math.max(0, Math.min(1, (x - pad.l) / iw))
    select(Math.round(ratio * (coords.length - 1)))
  }
  svg.addEventListener('pointermove', scrub)
  svg.addEventListener('pointerdown', scrub)
  svg.addEventListener('pointerleave', () => select(coords.length - 1))
}

function initStatsModal() {
  const trigger = document.querySelector('.stats-trigger')
  if (!trigger || !window.HTMLDialogElement?.prototype.showModal) return
  const dialog = document.createElement('dialog')
  dialog.className = 'stats-modal'
  dialog.setAttribute('aria-labelledby', 'stats-modal-title')
  dialog.innerHTML = `<div class="chart-card">
    <div class="modal-head">
      <strong id="stats-modal-title">${localize('Yomu statistics', 'Статистика Yomu')}</strong>
      <button class="modal-close" type="button" aria-label="${localize('Close', 'Закрыть')}"><svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M6 6l12 12M18 6L6 18"/></svg></button>
    </div>
    <div class="modal-kpis">
      <div class="modal-kpi"><strong data-stat="downloads">544</strong><span>${localize('Downloads', 'Скачиваний')}</span></div>
      <div class="modal-kpi"><strong data-stat="stars">8</strong><span>${localize('GitHub stars', 'Звёзд')}</span></div>
      <div class="modal-kpi"><strong data-stat="releases">34</strong><span>${localize('Releases', 'Релизов')}</span></div>
      <div class="modal-kpi"><strong data-stat="version">v3.0.7</strong><span>${localize('Latest', 'Версия')}</span></div>
    </div>
    <div class="chart-head">
      <span>${localize('Cumulative downloads by release', 'Рост скачиваний по релизам')}</span>
      <span class="chart-readout" data-chart-readout></span>
    </div>
    <div data-chart></div>
  </div>`
  document.body.append(dialog)
  renderChart(FALLBACK_HISTORY)
  dialog.querySelector('.modal-close').addEventListener('click', () => dialog.close())
  dialog.addEventListener('click', e => { if (e.target === dialog) dialog.close() })
  trigger.addEventListener('click', () => dialog.showModal())
}

function renderRelease(latest) {
  const root = document.querySelector('.release')
  if (!root || !latest?.assets) return
  const origin = 'https://github.com/adxptived/yomu/releases/download/'
  const links = document.createDocumentFragment()
  for (const asset of latest.assets) {
    const abi = asset.name.match(/-(arm64-v8a|armeabi-v7a|x86_64|universal)\.apk$/i)?.[1]
    if (!abi || !asset.browser_download_url?.startsWith(origin)) continue
    const a = document.createElement('a')
    a.className = 'package'
    a.href = asset.browser_download_url
    const info = document.createElement('div')
    const name = document.createElement('strong')
    name.textContent = abi
    const note = document.createElement('small')
    note.textContent = {
      'arm64-v8a': localize('Most Android phones', 'Большинство смартфонов'),
      'armeabi-v7a': localize('32-bit ARM devices', '32-битные устройства ARM'),
      'x86_64': localize('x86 devices and emulators', 'Устройства x86 и эмуляторы'),
      'universal': localize('Universal build', 'Универсальная версия')
    }[abi]
    const size = document.createElement('span')
    size.textContent = '↓ ' + (asset.size / 1e6).toFixed(1) + localize(' MB', ' МБ')
    info.append(name, note)
    a.append(info, size)
    links.append(a)
  }
  if (links.childElementCount) {
    root.querySelector('h2').textContent = 'Yomu ' + latest.tag_name
    root.querySelector('.packages').replaceChildren(links)
  }
}

async function loadGitHubData() {
  // Keep static stats & versioned APK links usable offline or if API rate-limited.
  try {
    const cached = JSON.parse(sessionStorage.getItem(STATS_KEY) || 'null')
    if (cached && Date.now() - cached.ts < STATS_TTL) {
      renderStats(cached.stats)
      renderRelease(cached.latest)
      if (cached.history) renderChart(cached.history)
      return
    }
  } catch {}

  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), 6000)
  const opts = { signal: controller.signal, credentials: 'omit' }
  try {
    const [repoRes, relRes] = await Promise.all([
      fetch('https://api.github.com/repos/adxptived/yomu', opts),
      fetch('https://api.github.com/repos/adxptived/yomu/releases?per_page=100', opts)
    ])
    const stats = {}
    let latest = null
    let history = null
    if (repoRes.ok) {
      const repo = await repoRes.json()
      if (typeof repo.stargazers_count === 'number') stats.stars = repo.stargazers_count
    }
    if (relRes.ok) {
      const releases = await relRes.json()
      if (Array.isArray(releases) && releases.length) {
        stats.releases = releases.length
        stats.version = releases[0].tag_name
        stats.downloads = releases.reduce((sum, r) =>
          sum + (r.assets || []).reduce((s, a) => s + (a.download_count || 0), 0), 0)
        latest = {
          tag_name: releases[0].tag_name,
          assets: (releases[0].assets || []).map(a => ({
            name: a.name, size: a.size, browser_download_url: a.browser_download_url
          }))
        }
        history = releases
          .filter(r => !r.draft)
          .sort((a, b) => new Date(a.published_at) - new Date(b.published_at))
          .map(r => [
            (r.published_at || '').slice(0, 10),
            r.tag_name,
            (r.assets || []).reduce((s, a) => s + (a.download_count || 0), 0)
          ])
      }
    }
    renderStats(stats)
    renderRelease(latest)
    if (history && history.length >= 2) renderChart(history)
    if (stats.version || typeof stats.stars === 'number') {
      try { sessionStorage.setItem(STATS_KEY, JSON.stringify({ ts: Date.now(), stats, latest, history })) } catch {}
    }
  } catch {
    // Static fallback values and bundled APK links remain intact.
  } finally {
    clearTimeout(timer)
  }
}

if (document.body.classList.contains('guides')) searchGuides()
initStatsModal()
if (document.querySelector('[data-stat]') || document.body.classList.contains('download')) loadGitHubData()
