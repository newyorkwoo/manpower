import { Geolocation } from '@capacitor/geolocation'

// 過去 PunchView.vue 直接呼叫 @capacitor/geolocation，與 device.js 把原生 API
// 包一層的作法不一致（裝置代碼有包、定位沒包）。統一成同樣的封裝方式。
export async function getCurrentPosition() {
  return Geolocation.getCurrentPosition({ enableHighAccuracy: true, timeout: 10000 })
}
