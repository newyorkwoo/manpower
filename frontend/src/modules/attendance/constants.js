// 單一定義，取代舊版 PunchView.vue 與 AnomaliesView.vue 各自重複一份同樣的字典。
export const ANOMALY_LABELS = {
  UNAUTHORIZED_LOCATION: '非授權打卡地點',
  OUT_OF_FENCE: '超出地理圍籬範圍',
  LOW_GPS_ACCURACY: 'GPS 精度不足',
  UNRECOGNIZED_DEVICE: '裝置未綁定（已達裝置數上限）',
  CLOCK_DRIFT: '裝置時間與伺服器時間差異過大',
  CROSS_LOCATION: '當日跨地點打卡',
}
