<script setup>
import { computed, ref } from 'vue'
import { useApiError } from '../../../shared/composables/useApiError'
import * as adminApi from '../api'

const ROLES = [
  { value: 'SUPER_ADMIN', label: '最高管理者' },
  { value: 'SYSTEM_ADMIN', label: '系統管理者' },
  { value: 'DEPT_MANAGER', label: '部門主管' },
  { value: 'EMPLOYEE', label: '一般員工' },
]

const SCOPE_TYPES = [
  { value: 'COMPANY_WIDE', label: '全公司' },
  { value: 'LEGAL_ENTITY', label: '特定法人' },
  { value: 'DEPARTMENT', label: '特定部門' },
  { value: 'SELF', label: '僅本人' },
]

const searchEmployeeNo = ref('')
const searching = ref(false)
const targetUserId = ref('')
const assignments = ref([])
const searched = ref(false)
const { error: searchError, setFromError: setSearchError, clear: clearSearchError } = useApiError('查無此員工編號的帳號。')

const legalEntities = ref([])
const departments = ref([])
const form = ref({ role: '', scopeType: '', legalEntityId: '', departmentId: '' })
const submitting = ref(false)
const { error: submitError, setFromError: setSubmitError, clear: clearSubmitError } = useApiError('新增失敗，請確認欄位內容。')
const revokingId = ref('')
const { error: revokeError, setFromError: setRevokeError } = useApiError('撤銷失敗，請稍後再試。')

const needsLegalEntity = computed(() => form.value.scopeType === 'LEGAL_ENTITY')
const needsDepartment = computed(() => form.value.scopeType === 'DEPARTMENT')

async function ensureReferenceData() {
  if (legalEntities.value.length === 0) {
    legalEntities.value = (await adminApi.fetchLegalEntities()).data
  }
  if (departments.value.length === 0) {
    departments.value = (await adminApi.fetchDepartments()).data
  }
}

async function search() {
  clearSearchError()
  searched.value = false
  searching.value = true
  try {
    const employeeResponse = await adminApi.fetchEmployeeByNo(searchEmployeeNo.value.trim())
    const employee = employeeResponse.data.content[0]
    if (!employee || !employee.userId) {
      throw new Error('not-found')
    }
    targetUserId.value = employee.userId
    const response = await adminApi.fetchRoleAssignments(searchEmployeeNo.value.trim())
    assignments.value = response.data
    searched.value = true
    await ensureReferenceData()
  } catch (err) {
    assignments.value = []
    targetUserId.value = ''
    setSearchError(err)
  } finally {
    searching.value = false
  }
}

async function handleSubmit() {
  clearSubmitError()
  submitting.value = true
  try {
    await adminApi.createRoleAssignment({
      userId: targetUserId.value,
      role: form.value.role,
      scopeType: form.value.scopeType,
      legalEntityId: needsLegalEntity.value ? form.value.legalEntityId : null,
      departmentId: needsDepartment.value ? form.value.departmentId : null,
    })
    form.value = { role: '', scopeType: '', legalEntityId: '', departmentId: '' }
    const response = await adminApi.fetchRoleAssignments(searchEmployeeNo.value.trim())
    assignments.value = response.data
  } catch (err) {
    setSubmitError(err)
  } finally {
    submitting.value = false
  }
}

async function revoke(assignment) {
  revokeError.value = ''
  revokingId.value = assignment.id
  try {
    await adminApi.revokeRoleAssignment(assignment.id)
    const response = await adminApi.fetchRoleAssignments(searchEmployeeNo.value.trim())
    assignments.value = response.data
  } catch (err) {
    setRevokeError(err)
  } finally {
    revokingId.value = ''
  }
}

function roleLabel(value) {
  return ROLES.find((r) => r.value === value)?.label || value
}

function scopeLabel(assignment) {
  const base = SCOPE_TYPES.find((s) => s.value === assignment.scopeType)?.label || assignment.scopeType
  if (assignment.scopeType === 'LEGAL_ENTITY') {
    return `${base}：${legalEntities.value.find((le) => le.id === assignment.legalEntityId)?.name || assignment.legalEntityId}`
  }
  if (assignment.scopeType === 'DEPARTMENT') {
    return `${base}：${departments.value.find((d) => d.id === assignment.departmentId)?.name || assignment.departmentId}`
  }
  return base
}
</script>

<template>
  <div class="stack">
    <div class="card">
      <h3>查詢員工角色權限</h3>
      <div class="row">
        <div class="field" style="flex: 1">
          <label for="ra-search">員工編號</label>
          <input id="ra-search" v-model="searchEmployeeNo" type="text" @keyup.enter="search" />
        </div>
      </div>
      <button class="btn btn-primary" type="button" :disabled="searching || !searchEmployeeNo.trim()" @click="search">
        查詢
      </button>
      <p v-if="searchError" class="error-text">{{ searchError }}</p>
    </div>

    <div v-if="searched" class="card">
      <h3>目前角色</h3>
      <p v-if="assignments.length === 0" class="muted">此員工目前沒有任何角色指派。</p>
      <table v-else>
        <thead>
          <tr>
            <th>角色</th>
            <th>適用範圍</th>
            <th>生效日</th>
            <th></th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="a in assignments" :key="a.id">
            <td>{{ roleLabel(a.role) }}</td>
            <td>{{ scopeLabel(a) }}</td>
            <td>{{ a.effectiveFrom }}</td>
            <td>
              <button class="btn btn-danger" type="button" :disabled="revokingId === a.id" @click="revoke(a)">
                撤銷
              </button>
            </td>
          </tr>
        </tbody>
      </table>
      <p v-if="revokeError" class="error-text">{{ revokeError }}</p>

      <form class="stack" style="margin-top: 1.5rem" @submit.prevent="handleSubmit">
        <h3>新增角色指派</h3>
        <div class="field">
          <label for="ra-role">角色</label>
          <select id="ra-role" v-model="form.role" required>
            <option value="" disabled>請選擇角色</option>
            <option v-for="r in ROLES" :key="r.value" :value="r.value">{{ r.label }}</option>
          </select>
        </div>
        <div class="field">
          <label for="ra-scope">適用範圍</label>
          <select id="ra-scope" v-model="form.scopeType" required>
            <option value="" disabled>請選擇適用範圍</option>
            <option v-for="s in SCOPE_TYPES" :key="s.value" :value="s.value">{{ s.label }}</option>
          </select>
        </div>
        <div v-if="needsLegalEntity" class="field">
          <label for="ra-legal-entity">法人</label>
          <select id="ra-legal-entity" v-model="form.legalEntityId" required>
            <option value="" disabled>請選擇法人</option>
            <option v-for="le in legalEntities" :key="le.id" :value="le.id">{{ le.name }}</option>
          </select>
        </div>
        <div v-if="needsDepartment" class="field">
          <label for="ra-department">部門</label>
          <select id="ra-department" v-model="form.departmentId" required>
            <option value="" disabled>請選擇部門</option>
            <option v-for="d in departments" :key="d.id" :value="d.id">{{ d.name }}</option>
          </select>
        </div>
        <p v-if="submitError" class="error-text">{{ submitError }}</p>
        <button class="btn btn-primary" type="submit" :disabled="submitting">新增</button>
      </form>
    </div>
  </div>
</template>
