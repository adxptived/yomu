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

async function loadRelease() {
  // Keep the versioned links usable offline and if the API rate limit is reached.
  const root = document.querySelector('.release')
  const origin = 'https://github.com/adxptived/yomu/releases/download/'
  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), 6000)
  try {
    const response = await fetch('https://api.github.com/repos/adxptived/yomu/releases/latest', {
      signal: controller.signal, credentials: 'omit'
    })
    if (!response.ok) return
    const data = await response.json()
    const links = document.createDocumentFragment()
    for (const asset of data.assets) {
      const abi = asset.name.match(/-(arm64-v8a|armeabi-v7a|x86_64|universal)\.apk$/i)?.[1]
      if (!abi || !asset.browser_download_url.startsWith(origin)) continue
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
      size.textContent = '↓ ' + (asset.size/1e6).toFixed(1) + localize(' MB',' МБ')
      info.append(name,note)
      a.append(info,size)
      links.append(a)
    }
    if (links.childElementCount) {
      root.querySelector('h2').textContent = 'Yomu ' + data.tag_name
      root.querySelector('.packages').replaceChildren(links)
    }
  } catch {
    // GitHub Releases and the bundled APK links are still available.
  } finally {
    clearTimeout(timer)
  }
}
if (document.body.classList.contains('guides')) searchGuides()
if (document.body.classList.contains('download')) loadRelease()
