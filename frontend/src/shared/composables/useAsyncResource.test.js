import { describe, expect, it, vi } from 'vitest'
import { useAsyncResource } from './useAsyncResource'

describe('useAsyncResource', () => {
  it('sets loading during the call and populates data on success', async () => {
    const fetcher = vi.fn().mockResolvedValue({ foo: 'bar' })
    const { data, loading, error, load } = useAsyncResource(fetcher)

    const promise = load()
    expect(loading.value).toBe(true)
    const result = await promise

    expect(loading.value).toBe(false)
    expect(data.value).toEqual({ foo: 'bar' })
    expect(result).toEqual({ foo: 'bar' })
    expect(error.value).toBe('')
  })

  it('sets the error message and returns null on failure', async () => {
    const fetcher = vi.fn().mockRejectedValue({ response: { data: { detail: '失敗' } } })
    const { error, data, load } = useAsyncResource(fetcher, { fallbackErrorMessage: '預設' })

    const result = await load()

    expect(error.value).toBe('失敗')
    expect(result).toBeNull()
    expect(data.value).toBeNull()
  })

  it('forwards call arguments to the fetcher', async () => {
    const fetcher = vi.fn().mockResolvedValue('ok')
    const { load } = useAsyncResource(fetcher)

    await load('a', 'b')

    expect(fetcher).toHaveBeenCalledWith('a', 'b')
  })
})
