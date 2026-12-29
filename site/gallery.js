// Native links still open the originals when dialog support is unavailable.
if (window.HTMLDialogElement?.prototype.showModal) {
  const ru = document.documentElement.lang === 'ru'
  const choose = (en, translated) => ru ? translated : en
  const home = document.querySelector('.sample')
  const items = [...document.querySelectorAll(home ? '[data-screen]' : '.phone')]
  const icon = paths => `<svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">${paths}</svg>`
  const fullIcons = {
    enter: icon('<path d="M8 4H4v4M16 4h4v4M8 20H4v-4M16 20h4v-4"/>'),
    exit: icon('<path d="M4 8h4V4M20 8h-4V4M4 16h4v4M20 16h-4v4"/>')
  }
  const dialog = document.createElement('dialog')
  dialog.className = 'viewer'
  dialog.setAttribute('aria-labelledby', 'shot-name')
  dialog.innerHTML = `
    <div class="viewer-top">
      <strong id="shot-name" aria-live="polite"></strong>
      <a class="original" target="_blank" rel="noopener">${choose('Original ↗','Оригинал ↗')}</a>
      <button data-action="full">${fullIcons.enter}</button>
      <button data-action="close" autofocus>${icon('<path d="M6 6l12 12M18 6L6 18"/>')}</button>
    </div>
    <div class="stage"><img draggable="false" alt=""></div>
    <div class="tools">
      <button data-action="back">${icon('<path d="M15 6l-6 6 6 6"/>')}</button>
      <div class="zoom">
        <button data-action="out">${icon('<path d="M6 12h12"/>')}</button>
        <button data-action="fit">100%</button>
        <button data-action="in">${icon('<path d="M12 6v12M6 12h12"/>')}</button>
      </div>
      <button data-action="next">${icon('<path d="M9 6l6 6-6 6"/>')}</button>
    </div>`
  document.body.append(dialog)
  const stage = dialog.querySelector('.stage')
  const photo = stage.querySelector('img')
  const original = dialog.querySelector('.original')
  const actions = {}
  const names = {
    back: choose('Previous screenshot','Предыдущий снимок'),
    next: choose('Next screenshot','Следующий снимок'),
    in: choose('Zoom in','Увеличить'), out: choose('Zoom out','Уменьшить'),
    fit: choose('Fit to screen','По размеру экрана'),
    full: choose('Full screen','Во весь экран'), close: choose('Close','Закрыть')
  }
  for (const button of dialog.querySelectorAll('button')) {
    const key = button.dataset.action
    actions[key] = button
    button.title = names[key]
    button.setAttribute('aria-label', names[key])
  }
  actions.full.hidden = !document.fullscreenEnabled
  let index = 0, scale = 1, x = 0, y = 0
  let start, lastTap
  const pointers = new Map()
  const limit = (v, extent) => Math.max(-extent, Math.min(extent, v))
  function render() {
    x = limit(x, Math.max(0, (photo.offsetWidth * scale - stage.clientWidth) / 2))
    y = limit(y, Math.max(0, (photo.offsetHeight * scale - stage.clientHeight) / 2))
    photo.style.transform = `translate(${x}px,${y}px) scale(${scale})`
    stage.classList.toggle('magnified', scale > 1)
    actions.fit.textContent = Math.round(scale * 100) + '%'
    actions.out.disabled = scale <= 1
    actions.in.disabled = scale >= 6
  }
  // Keep the point under the cursor or between the fingers stationary.
  function zoom(value, point) {
    const next = Math.max(1, Math.min(value, 6))
    const rect = stage.getBoundingClientRect()
    const px = point ? point.clientX - rect.left - rect.width/2 : 0
    const py = point ? point.clientY - rect.top - rect.height/2 : 0
    x = px - (px - x) * next / scale
    y = py - (py - y) * next / scale
    scale = next
    render()
  }
  function show(n, opening = false) {
    const direction = Math.sign(n - index)
    if (!matchMedia('(prefers-reduced-motion: reduce)').matches && photo.animate) {
      photo.animate([
        {opacity:.3, translate:opening ? '0 0' : direction*48+'px 0', scale:opening ? '.88' : '.98'},
        {opacity:1, translate:'0 0', scale:'1'}
      ], {duration:245, easing:'cubic-bezier(.2,.7,.26,1)'})
    }
    index = (n + items.length) % items.length
    const item = items[index]
    if (home && item.getAttribute('aria-pressed') !== 'true') item.click()
    const link = home || item
    const title = home ? item.textContent : item.closest('section').querySelector('h2').textContent
    dialog.querySelector('strong').textContent = `${index + 1} / ${items.length} · ${title}`
    original.href = link.href
    photo.alt = link.querySelector('img').alt
    photo.src = link.href
    lastTap = start = null
    pointers.clear()
    zoom(1)
  }
  photo.onload = render
  new ResizeObserver(render).observe(stage)
  if (home) document.querySelector('.shot figcaption').onclick = () => {
    home.focus({preventScroll:true})
    home.click()
  }
  for (const link of home ? [home] : items) {
    link.setAttribute('aria-haspopup','dialog')
    link.title = choose('Open and zoom','Открыть и увеличить')
    link.addEventListener('click', e => {
      if (e.ctrlKey || e.shiftKey || e.metaKey || e.altKey) return
      e.preventDefault()
      dialog.showModal()
      show(home ? items.findIndex(b => b.getAttribute('aria-pressed') === 'true') : items.indexOf(link), true)
    })
  }
  document.addEventListener('fullscreenchange', () => {
    const active = Boolean(document.fullscreenElement)
    actions.full.title = active ? choose('Exit full screen','Выйти из полноэкранного режима') : names.full
    actions.full.setAttribute('aria-label', actions.full.title)
    const glyph = actions.full.querySelector('svg')
    if (glyph) glyph.outerHTML = active ? fullIcons.exit : fullIcons.enter
  })
  // A modal dialog cannot itself be the Fullscreen API target.
  let entered = false
  async function toggleFull() {
    try {
      if (entered && document.fullscreenElement) await document.exitFullscreen()
      else if (!document.fullscreenElement) {
        await document.documentElement.requestFullscreen()
        entered = true
      }
    } catch { actions.full.hidden = true }
  }
  dialog.addEventListener('close', () => {
    if (entered && document.fullscreenElement) document.exitFullscreen().catch(() => {})
    entered = false
    pointers.clear()
  })
  const commands = {
    back: () => show(index - 1), next: () => show(index + 1),
    fit: () => zoom(1), in: () => zoom(scale * 1.5), out: () => zoom(scale / 1.5),
    close: () => dialog.close(), full: toggleFull
  }
  dialog.addEventListener('click', e => {
    const action = e.target.closest('[data-action]')?.dataset.action
    if (action) commands[action]?.()
  })
  dialog.addEventListener('keydown', e => {
    if (e.ctrlKey || e.metaKey || e.altKey) return
    const key = {ArrowLeft:'back',ArrowRight:'next','+':'in','=':'in','-':'out','0':'fit',f:'full'}[e.key]
    if (key) { e.preventDefault(); commands[key]() }
  })
  stage.addEventListener('wheel', e => {
    e.preventDefault()
    zoom(scale * Math.exp(-limit(e.deltaY, 120) * .003), e)
  }, {passive:false})
  function pinch() {
    const [a,b] = pointers.values()
    return {clientX:(a.clientX+b.clientX)/2, clientY:(a.clientY+b.clientY)/2,
      distance:Math.max(1,Math.hypot(a.clientX-b.clientX,a.clientY-b.clientY))}
  }
  stage.onpointerdown = e => {
    if (e.button !== 0 || pointers.size >= 2) return
    stage.setPointerCapture(e.pointerId)
    pointers.set(e.pointerId,e)
    start = pointers.size === 1 ? e : null
  }
  stage.onpointermove = e => {
    const old = pointers.get(e.pointerId)
    if (!old) return
    if (pointers.size === 2) {
      const prev = pinch()
      pointers.set(e.pointerId,e)
      const now = pinch()
      x += now.clientX-prev.clientX
      y += now.clientY-prev.clientY
      zoom(scale * now.distance/prev.distance, now)
    } else {
      pointers.set(e.pointerId,e)
      if (scale > 1) {
        x += e.clientX-old.clientX
        y += e.clientY-old.clientY
        render()
      }
    }
  }
  stage.onpointercancel = e => { pointers.delete(e.pointerId); start = null }
  stage.onpointerup = e => {
    if (!pointers.delete(e.pointerId) || !start) return
    const dx = e.clientX-start.clientX, dy = e.clientY-start.clientY
    if (scale === 1 && Math.abs(dx) > Math.max(48,Math.abs(dy)*1.4)) {
      show(index + (dx < 0 ? 1 : -1))
    } else if (Math.hypot(dx,dy) < 7) {
      if (start.target === stage && scale === 1 && e.pointerType === 'mouse') {
        dialog.close()
        return
      }
      const twice = lastTap && e.timeStamp-lastTap.timeStamp < 350 &&
        Math.hypot(e.clientX-lastTap.clientX,e.clientY-lastTap.clientY) < 32
      if (e.pointerType === 'mouse' ? !twice : twice) zoom(scale > 1 ? 1 : 2.5,e)
      lastTap = twice ? null : e
    }
  }
}
