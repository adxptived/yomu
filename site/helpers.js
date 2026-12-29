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

const STATS_KEY = 'yomu_gh_stats_v1'
const STATS_TTL = 10 * 60 * 1000
const fmt = new Intl.NumberFormat(russian ? 'ru-RU' : 'en-US')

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
      }
    }
    renderStats(stats)
    renderRelease(latest)
    if (stats.version || typeof stats.stars === 'number') {
      try { sessionStorage.setItem(STATS_KEY, JSON.stringify({ ts: Date.now(), stats, latest })) } catch {}
    }
  } catch {
    // Static fallback values and bundled APK links remain intact.
  } finally {
    clearTimeout(timer)
  }
}

if (document.body.classList.contains('guides')) searchGuides()
if (document.querySelector('[data-stat]') || document.body.classList.contains('download')) loadGitHubData()
