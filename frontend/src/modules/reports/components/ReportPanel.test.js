import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../../../shared/api/client', () => ({
  default: { get: vi.fn() },
}))

import apiClient from '../../../shared/api/client'
import ReportPanel from './ReportPanel.vue'

beforeEach(() => {
  vi.clearAllMocks()
})

describe('ReportPanel', () => {
  it('queries the endpoint with current filter values and renders the results', async () => {
    apiClient.get.mockResolvedValue({ data: { results: [{ id: 1, name: '王小明', work_days: 5 }] } })

    const wrapper = mount(ReportPanel, {
      props: {
        title: '測試報表',
        endpoint: '/api/reports/test/',
        columns: [
          { key: 'name', label: '姓名' },
          { key: 'work_days', label: '出勤天數' },
        ],
        filters: [{ key: 'year', label: '年', type: 'number', default: () => 2026 }],
        exportFilenamePrefix: 'test-report',
      },
    })

    await wrapper.find('button.btn-primary').trigger('click')
    await flushPromises()

    expect(apiClient.get).toHaveBeenCalledWith('/api/reports/test/', { params: { year: 2026 } })
    expect(wrapper.text()).toContain('王小明')
    expect(wrapper.find('.export-csv-button').exists()).toBe(true)
  })

  it('shows the export button only after a successful query, not before', () => {
    const wrapper = mount(ReportPanel, {
      props: {
        title: '測試報表',
        endpoint: '/api/reports/test/',
        columns: [{ key: 'name', label: '姓名' }],
        filters: [],
        exportFilenamePrefix: 'test-report',
      },
    })

    expect(wrapper.find('.export-csv-button').exists()).toBe(false)
  })

  it('shows a translated error message when the query fails', async () => {
    apiClient.get.mockRejectedValue({ response: { data: { detail: '查詢失敗了' } } })

    const wrapper = mount(ReportPanel, {
      props: {
        title: '測試報表',
        endpoint: '/api/reports/test/',
        columns: [{ key: 'name', label: '姓名' }],
        filters: [],
        exportFilenamePrefix: 'test-report',
      },
    })

    await wrapper.find('button.btn-primary').trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('查詢失敗了')
  })

  it('applies a per-column format function for computed cells (e.g. combined date ranges)', async () => {
    apiClient.get.mockResolvedValue({ data: { results: [{ start: '2026-01-01', end: '2026-01-05' }] } })

    const wrapper = mount(ReportPanel, {
      props: {
        title: '測試報表',
        endpoint: '/api/reports/test/',
        columns: [{ key: 'start', label: '期間', format: (_, row) => `${row.start} ~ ${row.end}` }],
        filters: [],
        exportFilenamePrefix: 'test-report',
      },
    })

    await wrapper.find('button.btn-primary').trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('2026-01-01 ~ 2026-01-05')
  })
})
