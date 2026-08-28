<script setup>
import { computed, onMounted, ref } from 'vue'
import DataTable from '../../../shared/components/DataTable.vue'
import MapLocationPicker from '../../../shared/components/MapLocationPicker.vue'
import { useApiError } from '../../../shared/composables/useApiError'
import * as adminApi from '../api'

const FENCE_TYPES = [
  { value: 'CIRCLE', label: '圓形圍籬' },
  { value: 'POLYGON', label: '多邊形圍籬' },
]

const GRANT_TYPE_LABELS = { GRANT: '授權', REVOKE: '撤銷覆蓋' }
const PERMISSION_SOURCE_LABELS = { INDIVIDUAL: '個人', DEPARTMENT: '部門', JOB_GROUP: '職務群組' }

function blankForm() {
  return {
    code: '',
    name: '',
    address: '',
    legalEntityId: '',
    fenceType: 'CIRCLE',
    center: null,
    radiusMeters: 100,
    polygonPoints: [],
    polygonClosed: false,
    auxVerificationRequired: false,
    nfcTagId: '',
    qrCodeEnabled: false,
    active: true,
  }
}

const legalEntities = ref([])
const departments = ref([])
const jobGroups = ref([])
const referenceDataLoaded = ref(false)

const locations = ref([])
const loadingLocations = ref(false)

const editingId = ref('')
const form = ref(blankForm())
const submitting = ref(false)
const { error: formError, setFromError: setFormError, clear: clearFormError } = useApiError('儲存失敗，請確認欄位內容。')

const deactivatingId = ref('')

// Lets an admin type exact coordinates (needed for real-world addresses, not just
// approximate map clicks) while staying in sync with MapLocationPicker's marker.
const latInput = computed({
  get: () => form.value.center?.lat ?? '',
  set: (lat) => {
    form.value.center = { lat, lng: form.value.center?.lng ?? 0 }
  },
})
const lngInput = computed({
  get: () => form.value.center?.lng ?? '',
  set: (lng) => {
    form.value.center = { lat: form.value.center?.lat ?? 0, lng }
  },
})

const selectedLocationId = ref('')
const selectedLocation = computed(() => locations.value.find((l) => l.id === selectedLocationId.value) || null)

const individualPermissions = ref([])
const individualSearchEmployeeNo = ref('')
const individualResolvedEmployee = ref(null)
const individualSearching = ref(false)
const { error: individualSearchError, setFromError: setIndividualSearchError, clear: clearIndividualSearchError } =
  useApiError('查無此員工編號。')
const individualGranting = ref(false)
const { error: individualGrantError, setFromError: setIndividualGrantError, clear: clearIndividualGrantError } =
  useApiError('授權失敗，請稍後再試。')
const individualRevokingId = ref('')

const groupPermissions = ref([])
const groupForm = ref({ targetType: 'DEPARTMENT', departmentId: '', jobGroupId: '' })
const groupGranting = ref(false)
const { error: groupGrantError, setFromError: setGroupGrantError, clear: clearGroupGrantError } =
  useApiError('授權失敗，請稍後再試。')
const groupActionId = ref('')
const { error: groupActionError, setFromError: setGroupActionError } = useApiError('操作失敗，請稍後再試。')

async function ensureReferenceData() {
  if (referenceDataLoaded.value) return
  const [le, dept, jg] = await Promise.all([
    adminApi.fetchLegalEntities(),
    adminApi.fetchDepartments(),
    adminApi.fetchJobGroups(),
  ])
  legalEntities.value = le.data
  departments.value = dept.data
  jobGroups.value = jg.data
  referenceDataLoaded.value = true
}

async function loadLocations() {
  loadingLocations.value = true
  try {
    const response = await adminApi.fetchLocations({ size: 100, sort: 'code,asc' })
    locations.value = response.data.content
  } finally {
    loadingLocations.value = false
  }
}

function legalEntityName(id) {
  return legalEntities.value.find((le) => le.id === id)?.name || '—'
}

function resetForm() {
  editingId.value = ''
  form.value = blankForm()
  clearFormError()
}

function startEdit(location) {
  editingId.value = location.id
  const polygonPoints = polygonRingToPoints(location.fencePolygon)
  form.value = {
    code: location.code,
    name: location.name,
    address: location.address || '',
    legalEntityId: location.legalEntityId,
    fenceType: location.fenceType,
    center: location.point ? { lat: location.point.coordinates[1], lng: location.point.coordinates[0] } : null,
    radiusMeters: location.fenceRadiusMeters || 100,
    polygonPoints,
    // An existing saved polygon is already a valid, closed fence -- show it that way
    // instead of forcing the admin to press "C" again just to see the fill.
    polygonClosed: polygonPoints.length >= 3,
    auxVerificationRequired: location.auxVerificationRequired,
    nfcTagId: location.nfcTagId || '',
    qrCodeEnabled: location.qrCodeEnabled,
    active: location.active,
  }
  clearFormError()
}

function polygonRingToPoints(fencePolygon) {
  if (!fencePolygon) return []
  const ring = fencePolygon.coordinates[0].map(([lng, lat]) => ({ lat, lng }))
  // The backend always stores a closed ring (first === last); the picker only needs the distinct vertices.
  if (ring.length > 1 && ring[0].lat === ring[ring.length - 1].lat && ring[0].lng === ring[ring.length - 1].lng) {
    ring.pop()
  }
  return ring
}

async function handleFormSubmit() {
  clearFormError()
  if (!form.value.center) {
    setFormError({ response: { data: { detail: '請先在地圖上點選一個中心點。' } } })
    return
  }
  if (form.value.fenceType === 'POLYGON' && form.value.polygonPoints.length < 3) {
    setFormError({ response: { data: { detail: '多邊形圍籬至少需要 3 個頂點。' } } })
    return
  }
  if (form.value.fenceType === 'POLYGON' && !form.value.polygonClosed) {
    setFormError({ response: { data: { detail: '請按 C 鍵封閉多邊形圍籬後再儲存。' } } })
    return
  }

  submitting.value = true
  try {
    const payload = {
      code: form.value.code,
      name: form.value.name,
      address: form.value.address,
      legalEntityId: form.value.legalEntityId,
      point: { type: 'Point', coordinates: [form.value.center.lng, form.value.center.lat] },
      fenceType: form.value.fenceType,
      fenceRadiusMeters: form.value.fenceType === 'CIRCLE' ? form.value.radiusMeters : null,
      fencePolygon:
        form.value.fenceType === 'POLYGON'
          ? { type: 'Polygon', coordinates: [form.value.polygonPoints.map((p) => [p.lng, p.lat])] }
          : null,
      auxVerificationRequired: form.value.auxVerificationRequired,
      nfcTagId: form.value.nfcTagId || null,
      qrCodeEnabled: form.value.qrCodeEnabled,
      ...(editingId.value ? { active: form.value.active } : {}),
    }
    if (editingId.value) {
      await adminApi.updateLocation(editingId.value, payload)
    } else {
      await adminApi.createLocation(payload)
    }
    resetForm()
    await loadLocations()
  } catch (err) {
    setFormError(err)
  } finally {
    submitting.value = false
  }
}

async function deactivateLocation(location) {
  deactivatingId.value = location.id
  try {
    await adminApi.deactivateLocation(location.id)
    await loadLocations()
  } finally {
    deactivatingId.value = ''
  }
}

async function selectLocationForPermissions(location) {
  selectedLocationId.value = location.id
  individualResolvedEmployee.value = null
  individualSearchEmployeeNo.value = ''
  clearIndividualSearchError()
  clearIndividualGrantError()
  await Promise.all([loadIndividualPermissions(), loadGroupPermissions()])
}

async function loadIndividualPermissions() {
  const response = await adminApi.fetchEmployeeLocationPermissions(selectedLocationId.value)
  individualPermissions.value = response.data
}

async function loadGroupPermissions() {
  const response = await adminApi.fetchLocationGroupPermissions(selectedLocationId.value)
  groupPermissions.value = response.data
}

async function searchIndividualEmployee() {
  clearIndividualSearchError()
  individualSearching.value = true
  try {
    const response = await adminApi.fetchEmployeeByNo(individualSearchEmployeeNo.value.trim())
    const employee = response.data.content[0]
    if (!employee) throw new Error('not-found')
    individualResolvedEmployee.value = employee
  } catch (err) {
    individualResolvedEmployee.value = null
    setIndividualSearchError(err)
  } finally {
    individualSearching.value = false
  }
}

async function grantIndividualPermission() {
  clearIndividualGrantError()
  individualGranting.value = true
  try {
    await adminApi.createEmployeeLocationPermission({
      employeeId: individualResolvedEmployee.value.id,
      locationId: selectedLocationId.value,
      permissionSource: 'INDIVIDUAL',
      grantType: 'GRANT',
      primary: false,
      sourceGroupPermissionId: null,
    })
    await loadIndividualPermissions()
  } catch (err) {
    setIndividualGrantError(err)
  } finally {
    individualGranting.value = false
  }
}

async function revokeIndividualPermission(permission) {
  individualRevokingId.value = permission.id
  try {
    await adminApi.revokeEmployeeLocationPermission(permission.id)
    await loadIndividualPermissions()
  } finally {
    individualRevokingId.value = ''
  }
}

async function grantGroupPermission() {
  clearGroupGrantError()
  groupGranting.value = true
  try {
    await adminApi.createLocationGroupPermission({
      locationId: selectedLocationId.value,
      departmentId: groupForm.value.targetType === 'DEPARTMENT' ? groupForm.value.departmentId : null,
      jobGroupId: groupForm.value.targetType === 'JOB_GROUP' ? groupForm.value.jobGroupId : null,
    })
    groupForm.value = { targetType: 'DEPARTMENT', departmentId: '', jobGroupId: '' }
    await loadGroupPermissions()
  } catch (err) {
    setGroupGrantError(err)
  } finally {
    groupGranting.value = false
  }
}

async function resyncGroup(group) {
  groupActionId.value = group.id
  try {
    await adminApi.resyncLocationGroupPermission(group.id)
    await loadGroupPermissions()
  } catch (err) {
    setGroupActionError(err)
  } finally {
    groupActionId.value = ''
  }
}

async function revokeGroup(group) {
  groupActionId.value = group.id
  try {
    await adminApi.revokeLocationGroupPermission(group.id)
    await loadGroupPermissions()
  } catch (err) {
    setGroupActionError(err)
  } finally {
    groupActionId.value = ''
  }
}

onMounted(() => {
  ensureReferenceData()
  loadLocations()
})
</script>

<template>
  <div class="stack">
    <div class="card">
      <h3>{{ editingId ? '編輯打卡地點' : '新增打卡地點' }}</h3>
      <form class="stack" @submit.prevent="handleFormSubmit">
        <div class="row">
          <div class="field" style="flex: 1">
            <label for="loc-code">地點代碼</label>
            <input id="loc-code" v-model="form.code" type="text" required />
          </div>
          <div class="field" style="flex: 1">
            <label for="loc-name">地點名稱</label>
            <input id="loc-name" v-model="form.name" type="text" required />
          </div>
        </div>
        <div class="field">
          <label for="loc-address">地址（選填）</label>
          <input id="loc-address" v-model="form.address" type="text" />
        </div>
        <div class="row">
          <div class="field" style="flex: 1">
            <label for="loc-legal-entity">法人</label>
            <select id="loc-legal-entity" v-model="form.legalEntityId" required>
              <option value="" disabled>請選擇法人</option>
              <option v-for="le in legalEntities" :key="le.id" :value="le.id">{{ le.name }}（{{ le.code }}）</option>
            </select>
          </div>
          <div class="field" style="flex: 1">
            <label for="loc-fence-type">圍籬類型</label>
            <select id="loc-fence-type" v-model="form.fenceType">
              <option v-for="ft in FENCE_TYPES" :key="ft.value" :value="ft.value">{{ ft.label }}</option>
            </select>
          </div>
        </div>

        <MapLocationPicker
          :center="form.center"
          :fence-type="form.fenceType"
          :radius-meters="form.radiusMeters"
          :polygon-points="form.polygonPoints"
          :polygon-closed="form.polygonClosed"
          @update:center="form.center = $event"
          @update:polygon-points="form.polygonPoints = $event"
          @update:polygon-closed="form.polygonClosed = $event"
        />

        <div class="row">
          <div class="field" style="flex: 1">
            <label for="loc-lat">緯度</label>
            <input id="loc-lat" v-model.number="latInput" type="number" step="0.000001" min="-90" max="90" />
          </div>
          <div class="field" style="flex: 1">
            <label for="loc-lng">經度</label>
            <input id="loc-lng" v-model.number="lngInput" type="number" step="0.000001" min="-180" max="180" />
          </div>
          <div v-if="form.fenceType === 'CIRCLE'" class="field" style="flex: 1">
            <label for="loc-radius">半徑（公尺）</label>
            <input id="loc-radius" v-model.number="form.radiusMeters" type="number" min="50" max="200" required />
          </div>
        </div>

        <div class="row">
          <label><input v-model="form.auxVerificationRequired" type="checkbox" /> 需要輔助驗證</label>
          <label><input v-model="form.qrCodeEnabled" type="checkbox" /> 啟用 QR Code 打卡</label>
        </div>
        <div class="field">
          <label for="loc-nfc">NFC 標籤 ID（選填）</label>
          <input id="loc-nfc" v-model="form.nfcTagId" type="text" />
        </div>
        <div v-if="editingId" class="row">
          <label><input v-model="form.active" type="checkbox" /> 啟用中</label>
        </div>

        <p v-if="formError" class="error-text">{{ formError }}</p>
        <div class="row">
          <button class="btn btn-primary" type="submit" :disabled="submitting">{{ editingId ? '儲存變更' : '新增地點' }}</button>
          <button v-if="editingId" class="btn btn-secondary" type="button" @click="resetForm">取消編輯</button>
        </div>
      </form>
    </div>

    <div class="card">
      <h3>打卡地點清單</h3>
      <DataTable
        :columns="[
          { key: 'code', label: '代碼' },
          { key: 'name', label: '名稱' },
          { key: 'legalEntityId', label: '法人' },
          { key: 'fenceType', label: '圍籬類型' },
          { key: 'active', label: '狀態' },
          { key: 'id', label: '操作' },
        ]"
        :rows="locations"
        :empty-text="loadingLocations ? '載入中…' : '尚無打卡地點。'"
      >
        <template #cell-legalEntityId="{ value }">{{ legalEntityName(value) }}</template>
        <template #cell-fenceType="{ value }">{{ FENCE_TYPES.find((f) => f.value === value)?.label || value }}</template>
        <template #cell-active="{ value }">{{ value ? '啟用' : '停用' }}</template>
        <template #cell-id="{ row }">
          <div class="row">
            <button class="btn btn-secondary" type="button" @click="startEdit(row)">編輯</button>
            <button class="btn btn-secondary" type="button" @click="selectLocationForPermissions(row)">管理授權</button>
            <button
              v-if="row.active"
              class="btn btn-danger"
              type="button"
              :disabled="deactivatingId === row.id"
              @click="deactivateLocation(row)"
            >
              停用
            </button>
          </div>
        </template>
      </DataTable>
    </div>

    <div v-if="selectedLocation" class="card">
      <h3>地點授權管理：{{ selectedLocation.name }}</h3>

      <div class="stack">
        <h4>個人授權</h4>
        <div class="row">
          <div class="field" style="flex: 1">
            <label for="ind-search">員工編號</label>
            <input id="ind-search" v-model="individualSearchEmployeeNo" type="text" @keyup.enter="searchIndividualEmployee" />
          </div>
          <button class="btn btn-secondary" type="button" :disabled="individualSearching || !individualSearchEmployeeNo.trim()" @click="searchIndividualEmployee">
            查詢
          </button>
        </div>
        <p v-if="individualSearchError" class="error-text">{{ individualSearchError }}</p>
        <div v-if="individualResolvedEmployee" class="row">
          <span>{{ individualResolvedEmployee.name }}（{{ individualResolvedEmployee.employeeNo }}）</span>
          <button class="btn btn-primary" type="button" :disabled="individualGranting" @click="grantIndividualPermission">
            授權此地點
          </button>
        </div>
        <p v-if="individualGrantError" class="error-text">{{ individualGrantError }}</p>

        <DataTable
          :columns="[
            { key: 'employeeNo', label: '員工編號' },
            { key: 'employeeName', label: '姓名' },
            { key: 'permissionSource', label: '來源' },
            { key: 'grantType', label: '類型' },
            { key: 'effectiveTo', label: '狀態' },
            { key: 'id', label: '操作' },
          ]"
          :rows="individualPermissions"
          empty-text="尚無個人授權紀錄。"
        >
          <template #cell-permissionSource="{ value }">{{ PERMISSION_SOURCE_LABELS[value] || value }}</template>
          <template #cell-grantType="{ value }">{{ GRANT_TYPE_LABELS[value] || value }}</template>
          <template #cell-effectiveTo="{ value }">{{ value ? `已於 ${value} 停止生效` : '生效中' }}</template>
          <template #cell-id="{ row }">
            <button
              v-if="!row.effectiveTo && row.grantType === 'GRANT'"
              class="btn btn-danger"
              type="button"
              :disabled="individualRevokingId === row.id"
              @click="revokeIndividualPermission(row)"
            >
              撤銷
            </button>
          </template>
        </DataTable>
      </div>

      <div class="stack" style="margin-top: 1.5rem">
        <h4>部門／職務群組授權</h4>
        <p class="muted">
          授權會立即展開給部門/職務群組「目前」所有在職員工；之後新加入的員工需按「重新同步」才會取得權限。撤銷將於隔日生效。
        </p>
        <form class="row" @submit.prevent="grantGroupPermission">
          <div class="field">
            <label for="grp-type">授權對象</label>
            <select id="grp-type" v-model="groupForm.targetType">
              <option value="DEPARTMENT">部門</option>
              <option value="JOB_GROUP">職務群組</option>
            </select>
          </div>
          <div v-if="groupForm.targetType === 'DEPARTMENT'" class="field" style="flex: 1">
            <label for="grp-dept">部門</label>
            <select id="grp-dept" v-model="groupForm.departmentId" required>
              <option value="" disabled>請選擇部門</option>
              <option v-for="d in departments" :key="d.id" :value="d.id">{{ d.name }}</option>
            </select>
          </div>
          <div v-else class="field" style="flex: 1">
            <label for="grp-jg">職務群組</label>
            <select id="grp-jg" v-model="groupForm.jobGroupId" required>
              <option value="" disabled>請選擇職務群組</option>
              <option v-for="jg in jobGroups" :key="jg.id" :value="jg.id">{{ jg.name }}</option>
            </select>
          </div>
          <button class="btn btn-primary" type="submit" :disabled="groupGranting">新增授權</button>
        </form>
        <p v-if="groupGrantError" class="error-text">{{ groupGrantError }}</p>
        <p v-if="groupActionError" class="error-text">{{ groupActionError }}</p>

        <DataTable
          :columns="[
            { key: 'departmentName', label: '部門' },
            { key: 'jobGroupName', label: '職務群組' },
            { key: 'memberCount', label: '目前已展開人數' },
            { key: 'effectiveTo', label: '狀態' },
            { key: 'id', label: '操作' },
          ]"
          :rows="groupPermissions"
          empty-text="尚無部門/職務群組授權。"
        >
          <template #cell-departmentName="{ value }">{{ value || '—' }}</template>
          <template #cell-jobGroupName="{ value }">{{ value || '—' }}</template>
          <template #cell-effectiveTo="{ value }">{{ value ? `已於 ${value} 撤銷` : '生效中' }}</template>
          <template #cell-id="{ row }">
            <div v-if="!row.effectiveTo" class="row">
              <button class="btn btn-secondary" type="button" :disabled="groupActionId === row.id" @click="resyncGroup(row)">
                重新同步
              </button>
              <button class="btn btn-danger" type="button" :disabled="groupActionId === row.id" @click="revokeGroup(row)">
                撤銷
              </button>
            </div>
          </template>
        </DataTable>
      </div>
    </div>
  </div>
</template>
