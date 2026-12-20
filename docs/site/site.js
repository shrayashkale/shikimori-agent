/* OpenPhoneUse site. No dependencies, no requests, nothing stored. */
const $ = (s, el = document) => el.querySelector(s)
const $$ = (s, el = document) => [...el.querySelectorAll(s)]
const press = (group, on) => group.forEach((b) => b.setAttribute('aria-pressed', b === on))

/* The original emulator recording stays in the same frame throughout playback. */
const video = $('#order')
if (video) {
  const controls = $('.demo-controls')
  const button = $('button', controls), seek = $('input', controls), time = $('time', controls)
  const sync = () => {
    controls.classList.toggle('playing', !video.paused)
    $('span', button).textContent = video.ended ? button.dataset.replay : video.paused ? button.dataset.play : button.dataset.pause
    if (!Number.isFinite(video.duration)) return
    seek.max = video.duration
    seek.value = video.currentTime
    seek.style.setProperty('--played', 100 * video.currentTime / video.duration + '%')
    const left = Math.round(video.duration - video.currentTime)
    time.textContent = '0:' + String(left).padStart(2, '0')
  }
  const toggle = async () => {
    if (!video.paused) return video.pause()
    try {
      await video.play()
      const rect = video.getBoundingClientRect()
      if (rect.bottom > innerHeight || rect.top < $('.top').offsetHeight) {
        video.scrollIntoView({ block: 'center' })
      }
    } catch (error) {
      if (error.name !== 'AbortError') {
        controls.hidden = true
        video.controls = true
      }
    }
  }
  for (const event of ['loadedmetadata', 'play', 'pause', 'ended', 'timeupdate']) video.addEventListener(event, sync)
  button.addEventListener('click', toggle)
  video.addEventListener('click', () => { if (!video.controls) toggle() })
  seek.addEventListener('input', () => { video.currentTime = Number(seek.value) })
  video.controls = false
  controls.hidden = false
  sync()
}

/* ---------- confirm ---------- */
const gates = $$('[data-gate]'), judge = $('.judge')
const settle = (card, answer) => {
  const said = $('.said', card), text = $('b', said)
  $('.answer', card).hidden = !!answer
  said.hidden = !answer
  if (answer) text.textContent = text.dataset[answer]
}
gates.forEach((b) => b.addEventListener('click', () => {
  press(gates, b)
  $$('[data-verdict]').forEach((v) => { v.hidden = v.dataset.verdict !== b.dataset.gate })
  $$('.confirm').forEach((c) => settle(c))
  judge.dataset.mood = $('[data-verdict]:not([hidden])').classList.contains('pass') ? 'happy' : 'asking'
}))
$$('[data-answer]').forEach((b) => b.addEventListener('click', () => {
  const card = b.closest('.confirm'), answer = b.dataset.answer === 'reset' ? '' : b.dataset.answer
  settle(card, answer)
  judge.dataset.mood = { yes: 'happy', no: 'idle' }[answer] || 'asking'
  $(answer ? '.said button' : '.answer .no', card).focus({ preventScroll: true })
}))

/* Keep the gallery controls in sync with touch and keyboard scrolling. */
const gallery = $('.shots')
if (gallery) {
  const nav = $('.shot-nav'), [prev, next] = $$('button', nav)
  const slides = [...gallery.children]
  const offset = (slide) => slide.offsetLeft - slides[0].offsetLeft
  const update = () => {
    const index = slides.findLastIndex((slide) => gallery.scrollLeft >= offset(slide) - slide.offsetWidth / 2)
    prev.disabled = index <= 0
    next.disabled = index === slides.length - 1
    $('span', nav).textContent = `${index + 1} / ${slides.length}`
  }
  nav.hidden = false
  prev.onclick = () => gallery.scrollBy({ left: -offset(slides[1]) })
  next.onclick = () => gallery.scrollBy({ left: offset(slides[1]) })
  gallery.addEventListener('scroll', update)
  new ResizeObserver(update).observe(gallery)
}

/* ---------- models: a wire from the phone to the chosen provider ---------- */
const map = $('[data-models]')
if (map) {
  const buttons = $$('[data-model]', map), wire = $('.wire', map)
  const draw = () => {
    const box = map.getBoundingClientRect(), a = $('.mini', map).getBoundingClientRect()
    const b = $('[aria-pressed=true] > b', map).getBoundingClientRect()
    const x1 = a.right - box.left, y1 = a.top + a.height / 2 - box.top, x2 = b.left - box.left - 18, y2 = b.top + b.height / 2 - box.top
    const d = `M${x1} ${y1}C${x1 + (x2 - x1) * .55} ${y1} ${x1 + (x2 - x1) * .45} ${y2} ${x2} ${y2}`
    $('path', wire).setAttribute('d', d)
    $$('circle', wire).forEach((c) => { c.style.offsetPath = `path("${d}")` })
  }
  buttons.forEach((b) => b.addEventListener('click', () => { press(buttons, b); draw() }))
  new ResizeObserver(draw).observe(map)
  new IntersectionObserver(([e]) => wire.classList.toggle('run', e.isIntersecting)).observe(map)
}

/* ---------- routines ---------- */
const tabs = $$('[data-r]')
tabs.forEach((b) => b.addEventListener('click', () => {
  press(tabs, b)
  $('.routines').dataset.routine = b.dataset.r
  $$('[data-say]').forEach((p) => { p.hidden = p.dataset.say !== b.dataset.r })
}))

/* ---------- skydive orb: drag it, it settles on the nearer edge ---------- */
const orb = $('[data-orb]')
if (orb) {
  const pad = orb.parentElement, gap = 20
  let x = gap, y = 110, hold = null
  const move = () => { orb.style.setProperty('--x', x + 'px'); orb.style.setProperty('--y', y + 'px') }
  const maxX = () => pad.clientWidth - orb.offsetWidth - gap, maxY = () => pad.clientHeight - orb.offsetHeight - gap
  const clamp = (v, hi) => Math.max(gap, Math.min(hi, v))
  const dock = (right) => { orb.classList.add('settle'); x = right ? maxX() : gap; move() }
  orb.addEventListener('pointerdown', (e) => { orb.setPointerCapture(e.pointerId); orb.classList.remove('settle'); hold = [e.clientX - x, e.clientY - y] })
  orb.addEventListener('pointermove', (e) => { if (hold) { x = clamp(e.clientX - hold[0], maxX()); y = clamp(e.clientY - hold[1], maxY()); move() } })
  const release = () => { if (hold) { hold = null; dock(x > maxX() / 2) } }
  orb.addEventListener('pointerup', release)
  orb.addEventListener('pointercancel', release)
  orb.addEventListener('keydown', (e) => { if (e.key === 'ArrowLeft' || e.key === 'ArrowRight') { e.preventDefault(); dock(e.key === 'ArrowRight') } })
  new ResizeObserver(() => { if (!hold) dock(x > gap) }).observe(pad)
}
