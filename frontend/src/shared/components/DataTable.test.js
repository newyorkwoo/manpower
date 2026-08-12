import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import DataTable from './DataTable.vue'

const columns = [
  { key: 'name', label: '姓名' },
  { key: 'status', label: '狀態' },
]

describe('DataTable', () => {
  it('renders one row per item using the default cell rendering', () => {
    const wrapper = mount(DataTable, {
      props: { columns, rows: [{ id: '1', name: '王小明', status: 'OK' }] },
    })

    const cells = wrapper.findAll('tbody td')
    expect(cells.map((c) => c.text())).toEqual(['王小明', 'OK'])
  })

  it('lets a named cell-<key> slot override that column\'s rendering', () => {
    const wrapper = mount(DataTable, {
      props: { columns, rows: [{ id: '1', name: '王小明', status: 'APPROVED' }] },
      slots: {
        'cell-status': `<template #cell-status="{ value }">狀態：{{ value }}</template>`,
      },
    })

    expect(wrapper.find('tbody td:nth-child(2)').text()).toBe('狀態：APPROVED')
  })

  it('shows the empty-text message and no table when there are no rows', () => {
    const wrapper = mount(DataTable, {
      props: { columns, rows: [], emptyText: '這裡什麼都沒有。' },
    })

    expect(wrapper.find('table').exists()).toBe(false)
    expect(wrapper.text()).toBe('這裡什麼都沒有。')
  })
})
