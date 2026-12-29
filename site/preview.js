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

picker.addEventListener('click', event => {
  const key = event.target.dataset.screen
  if (!key) return
  const [heading, text, link, href, alt] = screens[key]
  caption.querySelector('h3').textContent = heading
  caption.querySelector('p').textContent = text
  guide.textContent = link
  guide.href = href
  sample.href = 'assets/' + key + '.png'
  image.src = 'assets/' + key + '.webp'
  image.alt = alt
  for (const button of picker.children) {
    button.setAttribute('aria-pressed', String(button === event.target))
  }
})
picker.hidden = false
