import { StrictMode, act } from 'react'
import { createRoot } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'

/**
 * Mounting scaffolding for component tests (.test.jsx, run by vitest).
 *
 * Everything is mounted under StrictMode, because development runs under it
 * and its second setup pass is what catches effects that cannot survive
 * being torn down and started again — the fault that left the settlement
 * page blank. A router is always provided: any component may hold a Link.
 */
export function mountComponent(element, { route = '/' } = {}) {
  globalThis.IS_REACT_ACT_ENVIRONMENT = true

  const container = document.createElement('div')
  document.body.append(container)
  let root

  async function render() {
    await act(async () => {
      root = createRoot(container)
      root.render(
        <StrictMode>
          <MemoryRouter initialEntries={[route]}>{element}</MemoryRouter>
        </StrictMode>,
      )
    })
  }

  return {
    container,
    render,
    text: () => container.textContent,
    unmount: async () => {
      await act(async () => root?.unmount())
      container.remove()
    },
    // Clicks go through act so the state they cause is flushed before the
    // assertion reads the DOM.
    click: async (element) => {
      await act(async () => {
        element.dispatchEvent(new MouseEvent('click', { bubbles: true }))
      })
    },
    type: async (input, value) => {
      await act(async () => {
        const setter = Object.getOwnPropertyDescriptor(
          window.HTMLInputElement.prototype,
          'value',
        ).set
        setter.call(input, value)
        input.dispatchEvent(new Event('input', { bubbles: true }))
      })
    },
  }
}

/** A canvas 2D context that records nothing: jsdom has no renderer. */
export function stubCanvas() {
  window.HTMLCanvasElement.prototype.getContext = () => ({
    clearRect() {}, beginPath() {}, arc() {}, stroke() {},
    set lineWidth(_value) {}, set strokeStyle(_value) {},
  })
}
