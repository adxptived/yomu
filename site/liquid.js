// Preserve in-page destinations when switching languages.
const languageLink = document.querySelector('.language')
function syncAnchor() {
  languageLink.hash = location.hash
}
syncAnchor()
window.addEventListener('hashchange', syncAnchor)

const reduced = matchMedia('(prefers-reduced-motion: reduce)')
const hero = document.querySelector('.hero')
let pointerY = .5
let pressure = 0
// A single pointer listener drives both static and dynamically added controls.
const controlSelector = '.git,.btn,.outline,.picker button,nav a,.jump a,.package,.stat,.chart-toggle,.viewer button'
let activeControl
let releaseTimer

function leaveControl() {
  clearTimeout(releaseTimer)
  if (!activeControl) return
  activeControl.classList.remove('wet', 'pressing')
  activeControl = null
}

function lightControl(event) {
  if (reduced.matches) return
  const control = event.target.closest(controlSelector)
  if (activeControl !== control) leaveControl()
  if (!control || control.disabled) return
  activeControl = control
  clearTimeout(releaseTimer)
  const rect = control.getBoundingClientRect()
  const x = event.clientX - rect.left
  const y = event.clientY - rect.top
  let skin = control.querySelector('.liquid-skin')
  if (!skin) {
    skin = document.createElement('span')
    skin.className = 'liquid-skin'
    skin.setAttribute('aria-hidden','true')
    control.append(skin)
  }
  control.style.setProperty('--px', x + 'px')
  control.style.setProperty('--py', y + 'px')
  control.classList.add('wet')
  if (event.type !== 'pointerdown' || event.button !== 0) return
  control.classList.add('pressing')
  if (!skin.animate) return
  const wave = document.createElement('i')
  wave.className = 'ripple'
  const diameter = 2.7 * Math.hypot(Math.max(x,rect.width-x), Math.max(y,rect.height-y))
  Object.assign(wave.style, {left:x+'px', top:y+'px', width:diameter+'px', height:diameter+'px'})
  skin.append(wave)
  const pulse = wave.animate([
    {transform:'scale(.04)', opacity:0},
    {transform:'scale(.27)', opacity:.85, offset:.2},
    {transform:'scale(1)', opacity:0}
  ], {duration:610,easing:'cubic-bezier(.15,.55,.26,1)'})
  pulse.onfinish = () => wave.remove()
  pulse.oncancel = pulse.onfinish
  const side = (x / rect.width - .5) * 9
  skin.animate([
    {transform:'none'},
    {transform:`translateX(${side}px) scale(1.045,.94)`, offset:.25},
    {transform:`translateX(${-side/2}px) scale(.985,1.055)`, offset:.58},
    {transform:'none'}
  ], {duration:490, easing:'ease-out'})
}

function follow(event) {
  lightControl(event)
  if (!reduced.matches && hero && hero.contains(event.target)) {
    const rect = hero.getBoundingClientRect()
    pointerY = innerWidth <= 740 ? 1 - event.clientX / innerWidth : (event.clientY - rect.top) / rect.height
    pressure = 1
  }
}
document.addEventListener('pointermove', follow, {passive:true})
document.addEventListener('pointerdown', follow, {passive:true})
document.addEventListener('pointerup', event => {
  activeControl?.classList.remove('pressing')
  if (event.pointerType !== 'mouse') releaseTimer = setTimeout(leaveControl, 520)
})
document.addEventListener('pointercancel', leaveControl)
document.documentElement.addEventListener('pointerleave', leaveControl)
window.addEventListener('blur', leaveControl)
reduced.addEventListener('change', leaveControl)

if ('IntersectionObserver' in window) {
  const sections = new IntersectionObserver(entries => {
    for (const entry of entries) {
      if (!entry.isIntersecting) continue
      sections.unobserve(entry.target)
      if (!reduced.matches) entry.target.classList.add('arrive')
    }
  })
  document.querySelectorAll('.tour, .strip, .split, .stats, .list section').forEach(section => sections.observe(section))
}


function flowingPages() {
  const canvas = document.createElement('canvas')
  canvas.setAttribute('aria-hidden', 'true')
  const ctx = canvas.getContext('2d')
  if (!ctx || !window.IntersectionObserver) return
  hero.prepend(canvas)
  let visible = false
  let frame = 0
  let last = 0
  let time = 0
  let focus = .5

  // Draw the same fan of curved pages as the cover, with a travelling bend.
  function draw(now) {
    frame = requestAnimationFrame(draw)
    if (now - last < 32) return
    const dt = Math.min(.06, (now - last) / 1000)
    time += dt
    last = now
    focus += (pointerY - focus) * (1 - Math.exp(-dt * 9))
    pressure *= Math.exp(-dt * 2)
    ctx.clearRect(0, 0, 1360, 1280)
    // Use shared tangents at segment boundaries and stroke the edges only
    // after filling every page. No neighbouring fill can clip a highlight.
    const edges = new Path2D()
    const step = 64
    const touchOffsets = []
    for (let y = -step; y <= 1280 + step; y += step) {
      touchOffsets.push(72 * pressure * Math.exp(-40 * (focus - y / 1280) ** 2))
    }
    for (let i = 0; i < 33; i++) {
      const t = i / 32
      const xs = touchOffsets.map((touch, row) => {
        const u = (1430 - (row - 1) * step) / 1650
        const bend = Math.sin(time * .85 + u * 5 - t * 2) * 34
        return 140 + 985*t + 460*u + 180*Math.sin(u*5 - 2.6*t - .9) + bend + touch
      })
      const path = new Path2D()
      path.moveTo(xs[1], 0)
      for (let j = 1; j < xs.length - 2; j++) {
        path.bezierCurveTo(
          xs[j] + (xs[j+1]-xs[j-1])/6, (j-2/3)*step,
          xs[j+1] - (xs[j+2]-xs[j])/6, (j-1/3)*step,
          xs[j+1], j*step)
      }
      edges.addPath(path)
      const gradient = ctx.createLinearGradient(0, 0, 0, 1280)
      const tone = .62 + .38 * Math.sin(t * Math.PI)
      for (let j = 0; j <= 16; j++) {
        const u = (1430 - 80*j) / 1650
        const light = .5 + .5 * Math.sin(u*6.8 + 3.7*t - 2.1 + .28*Math.sin(time))
        gradient.addColorStop(j/16, `rgb(${(39+198*light)*tone},${(18+200*light)*tone},${(95+160*light)*tone})`)
      }
      path.lineTo(xs[xs.length-2]+100, 1280)
      for (let j = xs.length - 2; j > 1; j--) {
        path.bezierCurveTo(
          xs[j]+100 - (xs[j+1]-xs[j-1])/6, (j-4/3)*step,
          xs[j-1]+100 + (xs[j]-xs[j-2])/6, (j-5/3)*step,
          xs[j-1]+100, (j-2)*step)
      }
      ctx.fillStyle = gradient
      ctx.fill(path)
    }
    ctx.lineWidth = 4.2
    ctx.strokeStyle = 'rgba(40,23,79,.58)'
    ctx.stroke(edges)
    ctx.lineWidth = 2.15
    ctx.strokeStyle = '#ece1ff'
    ctx.stroke(edges)
    hero.classList.add('flowing')
  }
  function update() {
    cancelAnimationFrame(frame)
    if (reduced.matches) {
      leaveControl()
      hero.classList.remove('flowing')
    } else if (visible && !document.hidden) {
      frame = requestAnimationFrame(draw)
    }
  }
  function resize() {
    const scale = Math.min(1.5, Math.max(canvas.clientWidth / 1360, canvas.clientHeight / 1280) * Math.max(1.8, devicePixelRatio))
    canvas.width = Math.round(1360 * scale)
    canvas.height = Math.round(1280 * scale)
    ctx.setTransform(scale, 0, 0, scale, 0, 0)
  }
  resize()
  window.addEventListener('resize', resize)
  new IntersectionObserver(([entry]) => {
    visible = entry.isIntersecting
    update()
  }).observe(hero)
  reduced.addEventListener('change', update)
  document.addEventListener('visibilitychange', update)
}
if (hero) flowingPages()
