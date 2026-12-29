const picker = document.querySelector('.picker')
const sample = document.querySelector('.sample')
const image = sample.querySelector('img')
const caption = document.querySelector('.caption')
const guide = caption.querySelector('a')
const screens = {
  library: [caption.querySelector('h3').textContent, caption.querySelector('p').textContent,
    guide.textContent, guide.getAttribute('href'), image.alt],
  manga: ['Read on the go', 'Download chapters for the train. Long-press a page to translate text in speech bubbles.',
    'Add manga sources →', 'guides.html#manga', 'Manga reader with page controls'],
  discover: ['Find your next chapter', 'Browse manga and light novels from your Mihon and LNReader sources. Check the latest releases from the Discover tab.',
    'Explore sources →', 'guides.html#manga', 'Discover tab with recent releases'],
  dictionary: ['Learn as you read', 'Tap a word for an offline definition or translation. Save the sentence for flashcards and export your words to Anki.',
    'Set up a dictionary →', 'guides.html#words', 'Dictionary and vocabulary review']
}

if (document.documentElement.lang === 'ru') {
  Object.assign(screens, {
    manga: ['Манга в дороге', 'Загрузите главы перед поездкой. Нажмите и удерживайте страницу, чтобы перевести реплики персонажей.',
      'Добавить источники →', 'guides.ru.html#manga', 'Страница манги с панелью управления'],
    discover: ['Новые главы', 'Ищите мангу и ранобэ в источниках Mihon и LNReader. В каталоге можно посмотреть свежие главы.',
      'Настроить источники →', 'guides.ru.html#manga', 'Каталог с последними обновлениями'],
    dictionary: ['Учите язык за чтением', 'Нажмите на слово, чтобы посмотреть его значение или перевод. Сохраните пример в карточках и экспортируйте слова в Anki.',
      'Подключить словарь →', 'guides.ru.html#words', 'Словарь и повторение слов']
  })
}

const buttons = Array.from(picker.querySelectorAll('button'))
const pager = document.createElement('div')
pager.className = 'pager'
const dots = document.createElement('div')
dots.className = 'dots'
dots.setAttribute('aria-hidden', 'true')
buttons.forEach(() => dots.append(document.createElement('i')))
dots.firstElementChild.className = 'current'
picker.before(pager)
pager.append(dots, picker)

picker.addEventListener('keydown', event => {
  if (!['ArrowLeft', 'ArrowRight'].includes(event.key)) return
  event.preventDefault()
  const step = event.key === 'ArrowRight' ? 1 : -1
  const next = buttons[(buttons.indexOf(event.target) + step + buttons.length) % buttons.length]
  next.focus()
  next.click()
})

picker.addEventListener('click', event => {
  const key = event.target.dataset.screen
  if (!key || event.target.getAttribute('aria-pressed') === 'true') return
  const previous = buttons.findIndex(button => button.getAttribute('aria-pressed') === 'true')
  const direction = Math.sign(buttons.indexOf(event.target) - previous)
  if (!matchMedia('(prefers-reduced-motion: reduce)').matches && image.animate) {
    image.animate([
      {opacity:.35, translate:direction*22+'px 0', scale:'.965'},
      {opacity:1, translate:'0 0', scale:'1'}
    ], {duration:320, easing:'cubic-bezier(.18,.75,.24,1)'})
    caption.animate([{opacity:.4,translate:'0 7px'}, {opacity:1,translate:'0 0'}], {duration:240})
  }
  const [heading, text, link, href, alt] = screens[key]
  caption.querySelector('h3').textContent = heading
  caption.querySelector('p').textContent = text
  guide.textContent = link
  guide.href = href
  sample.href = 'assets/' + key + '.png'
  image.src = 'assets/' + key + '.webp'
  image.alt = alt
  picker.style.setProperty('--selected', buttons.indexOf(event.target))
  for (const [i, button] of buttons.entries()) {
    dots.children[i].classList.toggle('current', button === event.target)
    button.setAttribute('aria-pressed', String(button === event.target))
  }
})
picker.hidden = false
