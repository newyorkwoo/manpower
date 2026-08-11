import { Device } from '@capacitor/device'

let cachedDeviceId = null

export async function getDeviceId() {
  if (cachedDeviceId) {
    return cachedDeviceId
  }
  const { identifier } = await Device.getId()
  cachedDeviceId = identifier
  return identifier
}
