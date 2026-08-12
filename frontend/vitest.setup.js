// Vitest's jsdom environment (populateGlobal) only copies window's OWN enumerable keys onto
// the global object; jsdom defines `localStorage` as an accessor on Window.prototype, not an
// own property, so it's never copied and `globalThis.localStorage` silently falls through to
// Node's own built-in global localStorage instead (a stub without a working .clear() here).
// Vitest does stash the real jsdom instance at `global.jsdom`, so pull the real Storage from there.
globalThis.localStorage = globalThis.jsdom.window.localStorage
