<script setup>
import 'leaflet/dist/leaflet.css'
import L from 'leaflet'
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'

// Leaflet's default marker icon references image files via relative URLs that don't
// survive a Vite bundle -- re-pointing to the CSS-bundled asset URLs is the standard
// workaround (see Leaflet's own webpack/vite integration notes).
import markerIcon2x from 'leaflet/dist/images/marker-icon-2x.png'
import markerIcon from 'leaflet/dist/images/marker-icon.png'
import markerShadow from 'leaflet/dist/images/marker-shadow.png'

delete L.Icon.Default.prototype._getIconUrl
L.Icon.Default.mergeOptions({
  iconRetinaUrl: markerIcon2x,
  iconUrl: markerIcon,
  shadowUrl: markerShadow,
})

const props = defineProps({
  center: { type: Object, default: null }, // { lat, lng }
  fenceType: { type: String, default: 'CIRCLE' }, // CIRCLE | POLYGON
  radiusMeters: { type: Number, default: 100 },
  polygonPoints: { type: Array, default: () => [] }, // [{ lat, lng }]
  height: { type: String, default: '320px' },
})

const emit = defineEmits(['update:center', 'update:polygonPoints'])

const DEFAULT_CENTER = { lat: 25.033, lng: 121.5645 } // Taipei -- arbitrary fallback when no location is set yet.

const mapEl = ref(null)
let map = null
let centerMarker = null
let circleOverlay = null
let polygonOverlay = null
let polygonMarkers = []

onMounted(() => {
  map = L.map(mapEl.value).setView(
    [props.center?.lat ?? DEFAULT_CENTER.lat, props.center?.lng ?? DEFAULT_CENTER.lng],
    16,
  )
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
    attribution: '&copy; OpenStreetMap contributors',
    maxZoom: 19,
  }).addTo(map)

  map.on('click', (event) => {
    if (props.fenceType === 'POLYGON') {
      emit('update:polygonPoints', [...props.polygonPoints, { lat: event.latlng.lat, lng: event.latlng.lng }])
    } else {
      emit('update:center', { lat: event.latlng.lat, lng: event.latlng.lng })
    }
  })

  redrawCenter()
  redrawPolygon()
})

onBeforeUnmount(() => {
  map?.remove()
  map = null
})

function redrawCenter() {
  if (!map) return
  if (centerMarker) {
    map.removeLayer(centerMarker)
    centerMarker = null
  }
  if (circleOverlay) {
    map.removeLayer(circleOverlay)
    circleOverlay = null
  }
  if (!props.center || props.fenceType !== 'CIRCLE') return

  centerMarker = L.marker([props.center.lat, props.center.lng], { draggable: true }).addTo(map)
  centerMarker.on('dragend', () => {
    const pos = centerMarker.getLatLng()
    emit('update:center', { lat: pos.lat, lng: pos.lng })
  })
  circleOverlay = L.circle([props.center.lat, props.center.lng], {
    radius: props.radiusMeters || 0,
    color: '#8f7132',
    fillColor: '#b9974a',
    fillOpacity: 0.15,
  }).addTo(map)

  // Re-centers the view too -- matters when the coordinate came from typed lat/lng
  // inputs rather than a map click/drag, which could be far outside the current view.
  if (!map.getBounds().contains([props.center.lat, props.center.lng])) {
    map.setView([props.center.lat, props.center.lng], map.getZoom())
  }
}

function redrawPolygon() {
  if (!map) return
  polygonMarkers.forEach((marker) => map.removeLayer(marker))
  polygonMarkers = []
  if (polygonOverlay) {
    map.removeLayer(polygonOverlay)
    polygonOverlay = null
  }
  if (props.fenceType !== 'POLYGON' || props.polygonPoints.length === 0) return

  props.polygonPoints.forEach((point, index) => {
    const marker = L.marker([point.lat, point.lng], { draggable: true }).addTo(map)
    marker.on('dragend', () => {
      const pos = marker.getLatLng()
      const next = [...props.polygonPoints]
      next[index] = { lat: pos.lat, lng: pos.lng }
      emit('update:polygonPoints', next)
    })
    polygonMarkers.push(marker)
  })

  if (props.polygonPoints.length >= 3) {
    polygonOverlay = L.polygon(
      props.polygonPoints.map((p) => [p.lat, p.lng]),
      { color: '#8f7132', fillColor: '#b9974a', fillOpacity: 0.15 },
    ).addTo(map)
  }
}

function clearPolygon() {
  emit('update:polygonPoints', [])
}

function undoLastPolygonPoint() {
  emit('update:polygonPoints', props.polygonPoints.slice(0, -1))
}

watch(() => [props.center, props.fenceType], redrawCenter, { deep: true })
watch(() => props.radiusMeters, redrawCenter)
watch(() => [props.polygonPoints, props.fenceType], redrawPolygon, { deep: true })

defineExpose({ clearPolygon, undoLastPolygonPoint })
</script>

<template>
  <div class="stack">
    <div ref="mapEl" class="map-container" :style="{ height }"></div>
    <div v-if="fenceType === 'POLYGON'" class="row">
      <button class="btn btn-secondary" type="button" @click="undoLastPolygonPoint">復原上一點</button>
      <button class="btn btn-secondary" type="button" @click="clearPolygon">清除重畫</button>
      <span class="muted">已選 {{ polygonPoints.length }} 個頂點（至少 3 個才會顯示圍籬）</span>
    </div>
    <p v-else class="muted">點擊地圖設定中心點，或拖曳圖釘微調位置。</p>
  </div>
</template>

<style scoped>
.map-container {
  width: 100%;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  overflow: hidden;
}
</style>
