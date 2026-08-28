<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useApiError } from '../../../shared/composables/useApiError'
import * as adminApi from '../api'

const legalEntities = ref([])
const departments = ref([])
const jobGroups = ref([])

const form = ref({
  employeeNo: '',
  name: '',
  nationalId: '',
  legalEntityId: '',
  departmentId: '',
  jobGroupId: '',
  managerEmployeeNo: '',
  hireDate: '',
})
const submitting = ref(false)
const successMessage = ref('')
const referenceError = ref('')
const { error, setFromError, clear } = useApiError('新增員工失敗，請確認欄位內容。')

class ManagerNotFoundError extends Error {}

const departmentsInLegalEntity = computed(() =>
  form.value.legalEntityId ? departments.value.filter((d) => d.legalEntityId === form.value.legalEntityId) : [],
)

watch(
  () => form.value.legalEntityId,
  () => {
    form.value.departmentId = ''
  },
)

async function loadReferenceData() {
  referenceError.value = ''
  try {
    const [legalEntityResponse, departmentResponse, jobGroupResponse] = await Promise.all([
      adminApi.fetchLegalEntities(),
      adminApi.fetchDepartments(),
      adminApi.fetchJobGroups(),
    ])
    legalEntities.value = legalEntityResponse.data
    departments.value = departmentResponse.data
    jobGroups.value = jobGroupResponse.data
  } catch {
    referenceError.value = '載入法人／部門／職務群組資料失敗，請重新整理頁面再試。'
  }
}

async function resolveManagerId() {
  const employeeNo = form.value.managerEmployeeNo.trim()
  if (!employeeNo) {
    return null
  }
  const response = await adminApi.fetchEmployeeByNo(employeeNo)
  const manager = response.data.content[0]
  if (!manager) {
    throw new ManagerNotFoundError('manager-not-found')
  }
  return manager.id
}

async function handleSubmit() {
  clear()
  successMessage.value = ''
  submitting.value = true
  try {
    let managerId = null
    try {
      managerId = await resolveManagerId()
    } catch (err) {
      if (!(err instanceof ManagerNotFoundError)) {
        throw err
      }
      setFromError(null, '找不到主管的員工編號，請確認後再試，或留空不指定主管。')
      return
    }

    await adminApi.createEmployee({
      employeeNo: form.value.employeeNo.trim(),
      name: form.value.name.trim(),
      nationalId: form.value.nationalId.trim(),
      legalEntityId: form.value.legalEntityId,
      departmentId: form.value.departmentId,
      jobGroupId: form.value.jobGroupId || null,
      managerId,
      hireDate: form.value.hireDate,
    })

    successMessage.value = `已新增員工「${form.value.name.trim()}」（員工編號：${form.value.employeeNo.trim()}）。`
    form.value = {
      employeeNo: '',
      name: '',
      nationalId: '',
      legalEntityId: '',
      departmentId: '',
      jobGroupId: '',
      managerEmployeeNo: '',
      hireDate: '',
    }
  } catch (err) {
    setFromError(err)
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  loadReferenceData()
})
</script>

<template>
  <div class="stack">
    <form class="card" @submit.prevent="handleSubmit">
      <h3>新增員工</h3>
      <p class="muted">建立新進同仁的員工主檔。此畫面只建立員工資料，登入帳號密碼另由本人於首次登入時設定。</p>
      <p v-if="referenceError" class="error-text">{{ referenceError }}</p>

      <div class="field">
        <label for="emp-no">員工編號</label>
        <input id="emp-no" v-model="form.employeeNo" type="text" required />
      </div>
      <div class="field">
        <label for="emp-name">姓名</label>
        <input id="emp-name" v-model="form.name" type="text" required />
      </div>
      <div class="field">
        <label for="emp-national-id">身分證字號</label>
        <input id="emp-national-id" v-model="form.nationalId" type="text" required />
      </div>
      <div class="field">
        <label for="emp-legal-entity">法人</label>
        <select id="emp-legal-entity" v-model="form.legalEntityId" required>
          <option value="" disabled>請選擇法人</option>
          <option v-for="le in legalEntities" :key="le.id" :value="le.id">{{ le.name }}（{{ le.code }}）</option>
        </select>
      </div>
      <div class="field">
        <label for="emp-department">部門</label>
        <select id="emp-department" v-model="form.departmentId" required :disabled="!form.legalEntityId">
          <option value="" disabled>{{ form.legalEntityId ? '請選擇部門' : '請先選擇法人' }}</option>
          <option v-for="d in departmentsInLegalEntity" :key="d.id" :value="d.id">{{ d.name }}</option>
        </select>
      </div>
      <div class="field">
        <label for="emp-job-group">職務群組（選填）</label>
        <select id="emp-job-group" v-model="form.jobGroupId">
          <option value="">不指定</option>
          <option v-for="jg in jobGroups" :key="jg.id" :value="jg.id">{{ jg.name }}</option>
        </select>
      </div>
      <div class="field">
        <label for="emp-manager">直屬主管的員工編號（選填）</label>
        <input id="emp-manager" v-model="form.managerEmployeeNo" type="text" placeholder="留空表示不指定" />
      </div>
      <div class="field">
        <label for="emp-hire-date">到職日</label>
        <input id="emp-hire-date" v-model="form.hireDate" type="date" required />
      </div>

      <p v-if="error" class="error-text">{{ error }}</p>
      <p v-if="successMessage" class="success-text">{{ successMessage }}</p>
      <button class="btn btn-primary" type="submit" :disabled="submitting">新增員工</button>
    </form>
  </div>
</template>
