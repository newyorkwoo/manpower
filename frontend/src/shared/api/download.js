import apiClient from './client'

function triggerBlobDownload(blob, filename) {
  const blobUrl = window.URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = blobUrl
  link.download = filename
  document.body.appendChild(link)
  link.click()
  link.remove()
  window.URL.revokeObjectURL(blobUrl)
}

export async function downloadCsv(url, filename, params) {
  const response = await apiClient.get(url, { params, responseType: 'blob' })
  triggerBlobDownload(response.data, filename)
}

export function downloadJson(data, filename) {
  const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' })
  triggerBlobDownload(blob, filename)
}
