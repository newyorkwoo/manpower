import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import StatusBadge from './StatusBadge.vue'

describe('StatusBadge', () => {
  it('renders the mapped label and badge class', () => {
    const wrapper = mount(StatusBadge, {
      props: {
        status: 'APPROVED',
        labels: { APPROVED: '已核准' },
        badgeClasses: { APPROVED: 'badge-approved' },
      },
    })

    expect(wrapper.text()).toBe('已核准')
    expect(wrapper.classes()).toContain('badge-approved')
  })

  it('falls back to the raw status when no label mapping exists', () => {
    const wrapper = mount(StatusBadge, { props: { status: 'UNKNOWN', labels: {}, badgeClasses: {} } })

    expect(wrapper.text()).toBe('UNKNOWN')
  })
})
