import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import ExportCsvButton from './ExportCsvButton.vue'

vi.mock('../api/download', () => ({
  downloadCsv: vi.fn(),
}))

import { downloadCsv } from '../api/download'

beforeEach(() => {
  vi.clearAllMocks()
})

describe('ExportCsvButton', () => {
  it('downloads with export=csv appended to the caller-supplied params', async () => {
    downloadCsv.mockResolvedValue()
    const wrapper = mount(ExportCsvButton, {
      props: { url: '/api/reports/monthly-attendance', filename: 'report.csv', params: { year: 2026, month: 8 } },
    })

    await wrapper.find('button').trigger('click')
    await flushPromises()

    expect(downloadCsv).toHaveBeenCalledWith(
      '/api/reports/monthly-attendance',
      'report.csv',
      { year: 2026, month: 8, export: 'csv' },
    )
  })

  it('shows an error message and re-enables the button when the download fails', async () => {
    downloadCsv.mockRejectedValue({ response: { data: { detail: '匯出次數已達上限' } } })
    const wrapper = mount(ExportCsvButton, {
      props: { url: '/api/reports/monthly-attendance', filename: 'report.csv' },
    })

    await wrapper.find('button').trigger('click')
    await flushPromises()

    expect(wrapper.find('.error-text').text()).toBe('匯出次數已達上限')
    expect(wrapper.find('button').attributes('disabled')).toBeUndefined()
  })
})
