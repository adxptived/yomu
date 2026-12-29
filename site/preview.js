const picker = document.querySelector('.picker')
const descriptions = {
  library: 'Yomu library with books and manga',
  manga: 'Manga reader with page controls',
  discover: 'Discover tab with recent chapter releases',
  dictionary: 'Dictionary lookup and vocabulary review'
}

function showScreen(link, screen) {
  link.href = 'assets/' + screen + '.png'
  const image = link.querySelector('img')
  image.src = 'assets/' + screen + '.webp'
  image.alt = descriptions[screen]
}

picker.addEventListener('click', event => {
  const screen = event.target.dataset.screen
  if (!screen) return
  showScreen(document.querySelector('.pair .library'), screen)
  showScreen(document.querySelector('.pair .manga'), screen === 'manga' ? 'library' : 'manga')
  for (const button of picker.children) {
    button.setAttribute('aria-pressed', String(button === event.target))
  }
})
picker.hidden = false
