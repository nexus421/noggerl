// Comfort on top of pages that work without it. The server keeps the logic: swap() takes over parts of the page it would show anyway.
const all = (selector, root = document) => [...root.querySelectorAll(selector)]
const one = (selector, root = document) => root.querySelector(selector)
document.documentElement.classList.add('js')
async function swap(url, selector, options) {
  const answer = await fetch(url, options)
  if (answer.redirected && selector === '.errors') return new Promise(() => location.assign(answer.url))
  const page = new DOMParser().parseFromString(await answer.text(), 'text/html')
  const fresh = all(selector, page)
  if (fresh.length === 0) throw Object.assign(new Error('unexpected answer'), { text: one('.message h1', page)?.textContent })
  all(selector).forEach((old, i) => fresh[i] && old.replaceWith(fresh[i]))
}

// List: filter while typing, and light on the cards that follows the mouse. fold() does the same as foldForSearch() in Search.kt
const search = one('.search input')
const fold = text => text.toLowerCase().replaceAll('ß', 'ss').normalize('NFD').replace(/\p{M}+/gu, '')
search?.addEventListener('input', () => {
  const cards = all('.grid .card')
  cards.forEach(card => { card.hidden = !fold(search.value).split(/\s+/).every(word => card.dataset.search.includes(word)) })
  one('.hand')?.toggleAttribute('hidden', search.value.trim() !== '')
  one('.all .empty')?.toggleAttribute('hidden', cards.some(card => !card.hidden))
})
document.addEventListener('pointermove', ({ pointerType, target, clientX, clientY }) => {
  const card = pointerType === 'mouse' && target.closest('.face')
  const box = card && card.getBoundingClientRect()
  if (card) card.style.cssText = `--x: ${(clientX - box.left) / box.width}; --y: ${(clientY - box.top) / box.height}`
})

// Recipe: servings, trump, and a screen that stays on. The number changes at once, so fast taps all count
const turnDial = () => one('.servings')?.style.setProperty('--servings', one('.servings output').textContent)
addEventListener('pageshow', turnDial)
let latest = new AbortController()
document.addEventListener('click', event => {
  const link = event.target.closest('.servings a')
  if (!link) return
  event.preventDefault()
  latest.abort()
  latest = new AbortController()
  const output = one('.servings output')
  output.textContent = Math.min(999, Math.max(1, Number(output.textContent) + (link.matches(':last-child') ? 1 : -1)))
  turnDial()
  const url = `${location.pathname}?servings=${output.textContent}`
  swap(url, '.servings a, .ingredients .list b', { signal: latest.signal })
    .then(() => history.replaceState(null, '', url), error => { if (error.name !== 'AbortError') location = url })
})
const wake = one('#wake')
const keepAwake = async () => {
  if (!wake.checked) return wake.lock?.release()
  if (document.visibilityState === 'visible') wake.lock = await navigator.wakeLock.request('screen').catch(() => null)
  wake.checked = !!wake.lock
}
if (wake && 'wakeLock' in navigator) {
  wake.closest('label').hidden = false
  for (const [target, event] of [[wake, 'change'], [document, 'visibilitychange']]) target.addEventListener(event, keepAwake)
}

// Form: a failed request never leaves the page, so nothing typed gets lost. (editor.action is the button with that name)
const editor = one('.editor')
const storedPhoto = one('.drop img')?.src
const complain = text => { Object.assign(one('.errors'), { textContent: text, hidden: false }); scrollTo(0, 0) }
document.addEventListener('submit', event => {
  const form = event.target
  const path = form.getAttribute('action')
  const trump = path.endsWith('/favorite')
  if (!trump && form !== editor) return
  event.preventDefault()
  if (form.inert) return
  const action = event.submitter?.value
  const part = trump ? `form[action="${path}"]` : action === 'save' ? '.errors' : '#ingredients, #steps'
  const body = trump ? new URLSearchParams(new FormData(form)) : new FormData(form, event.submitter)
  if (action !== 'save') body.delete('photo')
  form.inert = true
  swap(path, part, { method: 'POST', body }).finally(() => { form.inert = false }).then(() => {
    if (trump) all(`.card:has([href="${path.replace('/favorite', '')}"]), .card.big`).forEach(card => card.classList.toggle('trump'))
    if (action === 'save') scrollTo(0, 0)
    all({ 'add-ingredient': '[name^=amount]', 'add-step': '[name^=step]' }[action] ?? 'none').at(-1)?.focus()
  }, error => trump ? location.reload() : complain(error.text ?? editor.dataset.failed))
})
editor?.addEventListener('click', ({ target }) => {
  all('details[open]', editor).filter(open => !open.contains(target)).forEach(open => { open.open = false })
  const list = target.closest('.suggestions button')?.parentElement
  if (list) one('input', list.parentElement).value = target.textContent
  list?.replaceChildren()
})
editor?.addEventListener('change', ({ target }) => {
  const unit = target.type === 'radio' && target.closest('details')
  if (unit) Object.assign(unit, { open: false }).querySelector('summary span').textContent = target.value
  const photo = target.type === 'file' && target.files[0]
  const image = photo && (one('.drop img') ?? one('.drop').insertAdjacentElement('afterbegin', new Image()))
  const refuse = () => { target.value = ''; storedPhoto ? image.src = storedPhoto : image.remove(); complain(editor.dataset.unreadable) }
  if (photo) Object.assign(image, { onerror: refuse, src: URL.createObjectURL(photo) })
})
editor?.addEventListener('input', ({ target }) => {
  const names = all('#names li').map(item => item.textContent).filter(name => target.value && fold(name).includes(fold(target.value)))
  const buttons = names.slice(0, 5).map(name => Object.assign(document.createElement('button'), { type: 'button', textContent: name }))
  target.closest('.row .name')?.querySelector('.suggestions').replaceChildren(...buttons)
})
editor?.addEventListener('keydown', event => {
  if (event.key === 'Enter' && event.target.matches('.row input')) { event.preventDefault(); one('[value=add-ingredient]').click() }
})

// Import: the prompt ends with the typed link or text. Without access to the clipboard it is shown and selected
const material = one('#material')
const promptText = one('#prompt')
const copyLabel = one('#copy span')
const copyHint = copyLabel?.textContent
const fillPrompt = () => {
  promptText.value = promptText.defaultValue + material.value.trim()
  one('#cut').hidden = material.value.length < material.maxLength
  copyLabel.textContent = copyHint
}
material?.addEventListener('input', fillPrompt)
if (material) addEventListener('pageshow', fillPrompt)
one('#copy')?.addEventListener('click', async ({ currentTarget }) => {
  fillPrompt()
  const copied = await navigator.clipboard?.writeText(promptText.value).then(() => true, () => false)
  if (copied) return copyLabel.textContent = currentTarget.dataset.done
  promptText.closest('details').open = true
  promptText.select()
})
