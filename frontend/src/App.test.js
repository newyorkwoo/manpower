import { mount } from '@vue/test-utils'
import { afterEach, describe, expect, it } from 'vitest'
import App from './App.vue'
import { fatalError } from './shared/errorBoundary'

afterEach(() => {
  fatalError.value = null
})

describe('App', () => {
  it('renders the router view when there is no fatal error', () => {
    const wrapper = mount(App, { global: { stubs: { RouterView: { template: '<div id="stub-route" />' } } } })

    expect(wrapper.find('#stub-route').exists()).toBe(true)
  })

  it('swaps to ServerErrorView once a fatal error is reported, as the last line of defense against a blank screen', async () => {
    const wrapper = mount(App, { global: { stubs: { RouterView: { template: '<div id="stub-route" />' } } } })

    fatalError.value = new Error('boom')
    await wrapper.vm.$nextTick()

    expect(wrapper.find('#stub-route').exists()).toBe(false)
    expect(wrapper.text()).toContain('系統發生錯誤')
  })
})
