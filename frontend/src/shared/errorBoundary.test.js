import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fatalError, reportFatalError } from './errorBoundary'

beforeEach(() => {
  fatalError.value = null
})

describe('errorBoundary', () => {
  it('reportFatalError sets the shared fatalError ref and logs to the console', () => {
    const consoleSpy = vi.spyOn(console, 'error').mockImplementation(() => {})
    const err = new Error('boom')

    reportFatalError(err)

    expect(fatalError.value).toBe(err)
    expect(consoleSpy).toHaveBeenCalledWith(err)
    consoleSpy.mockRestore()
  })
})
