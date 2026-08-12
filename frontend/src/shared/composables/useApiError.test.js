import { describe, expect, it } from 'vitest'
import { extractApiErrorMessage, useApiError } from './useApiError'

describe('extractApiErrorMessage', () => {
  it('returns the server-provided detail message', () => {
    const error = { response: { data: { detail: '欄位錯誤' } } }
    expect(extractApiErrorMessage(error)).toBe('欄位錯誤')
  })

  it('falls back to the default message when detail is missing', () => {
    expect(extractApiErrorMessage({}, '預設錯誤')).toBe('預設錯誤')
  })
})

describe('useApiError', () => {
  it('setFromError populates the reactive error ref', () => {
    const { error, setFromError, clear } = useApiError('預設錯誤')

    setFromError({ response: { data: { detail: '壞掉了' } } })
    expect(error.value).toBe('壞掉了')

    clear()
    expect(error.value).toBe('')
  })

  it('setFromError uses the instance fallback when the error has no detail', () => {
    const { error, setFromError } = useApiError('預設錯誤')

    setFromError({})

    expect(error.value).toBe('預設錯誤')
  })
})
