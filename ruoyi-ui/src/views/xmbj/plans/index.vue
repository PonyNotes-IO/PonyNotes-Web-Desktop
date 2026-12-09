<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>会员套餐</h2>
        <p>套餐配置与上下架</p>
      </div>
    </div>

    <div class="pn-card">
      <div class="pn-card-head">
        <div>
          <h3>会员套餐配置</h3>
          <p>套餐价格、时长、权益说明与上下架 · 共 {{ plans.length }} 个套餐，已上架 {{ onCount }} 个</p>
        </div>
        <div class="pn-head-ops">
          <el-button size="mini" type="primary" icon="el-icon-plus" @click="handleAdd" v-hasPermi="['xmbj:plans:add']">新建套餐</el-button>
        </div>
      </div>

      <div class="pn-toolbar">
        <el-form size="small" :inline="true" @submit.native.prevent>
          <el-form-item>
            <el-input
              v-model="keyword"
              placeholder="搜索套餐名称 / 编码"
              clearable
              prefix-icon="el-icon-search"
              style="width: 200px"
              @keyup.enter.native="noop"
            />
          </el-form-item>
          <el-form-item>
            <el-select v-model="statusFilter" placeholder="全部状态" style="width: 130px">
              <el-option label="全部状态" value="all" />
              <el-option label="已上架" value="on" />
              <el-option label="已下架" value="off" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="pn-toolbar-spacer" />
        <span class="pn-updated">数据来源：af_subscription_plans</span>
      </div>

      <el-table v-loading="loading" :data="plansList">
        <el-table-column label="排序" width="70" align="center">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ scope.$index + 1 }}</span>
          </template>
        </el-table-column>
        <el-table-column label="套餐名称" min-width="170">
          <template slot-scope="scope">
            <div class="plan-name">
              <span class="pn-cell-strong">{{ scope.row.planNameCn || scope.row.planName }}</span>
              <span class="pn-cell-sub">{{ scope.row.planName }} · {{ scope.row.planCode }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="价格" width="150">
          <template slot-scope="scope">
            <div class="price">
              <span class="price-main">{{ money(scope.row.monthlyPriceYuan) }}<i>/月</i></span>
              <span class="pn-cell-sub">{{ money(scope.row.yearlyPriceYuan) }}/年</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="时长" width="120">
          <template slot-scope="scope">
            <span class="pn-cell-sub">30 天 / 365 天</span>
          </template>
        </el-table-column>
        <el-table-column label="权益说明" min-width="300">
          <template slot-scope="scope">
            <div class="benefits">
              <span v-for="(b, i) in benefits(scope.row)" :key="i" class="pn-chip is-gray">{{ b }}</span>
              <span v-if="!benefits(scope.row).length" class="pn-cell-sub">—</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template slot-scope="scope">
            <span class="pn-chip" :class="scope.row.isActive === 1 ? 'is-green' : 'is-gray'">
              {{ scope.row.isActive === 1 ? '已上架' : '已下架' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="140" align="right">
          <template slot-scope="scope">
            <div class="pn-ops" style="justify-content: flex-end">
              <span class="pn-op" @click="handleEdit(scope.row)" v-hasPermi="['xmbj:plans:edit']">编辑</span>
              <span
                class="pn-op"
                :class="{ 'is-danger': scope.row.isActive === 1 }"
                @click="handleToggle(scope.row)"
                v-hasPermi="['xmbj:plans:edit']"
              >{{ scope.row.isActive === 1 ? '下架' : '上架' }}</span>
            </div>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">
            暂无套餐
            <p>点右上角「新建套餐」添加第一档方案</p>
          </div>
        </template>
      </el-table>
    </div>

    <el-dialog :title="form.id ? '编辑套餐' : '新建套餐'" :visible.sync="dialogOpen" width="620px" append-to-body>
      <el-form ref="form" :model="form" :rules="rules" label-width="110px" size="small">
        <el-divider content-position="left">基本信息</el-divider>
        <el-row>
          <el-col :span="12">
            <el-form-item label="套餐名称" prop="planNameCn">
              <el-input v-model="form.planNameCn" placeholder="如 标准版" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="英文名称" prop="planName">
              <el-input v-model="form.planName" placeholder="如 Standard" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row>
          <el-col :span="12">
            <el-form-item label="套餐编码" prop="planCode">
              <el-input v-model="form.planCode" placeholder="留空自动生成，如 standard" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="状态">
              <el-radio-group v-model="form.isActive">
                <el-radio :label="1">上架</el-radio>
                <el-radio :label="0">下架</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
        </el-row>

        <el-divider content-position="left">价格与容量</el-divider>
        <el-row>
          <el-col :span="12">
            <el-form-item label="月付价（元）">
              <el-input-number v-model="form.monthlyPriceYuan" :min="0" :precision="2" :step="1" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="年付价（元）">
              <el-input-number v-model="form.yearlyPriceYuan" :min="0" :precision="2" :step="10" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row>
          <el-col :span="12">
            <el-form-item label="云空间（GB）">
              <el-input-number v-model="form.cloudStorageGb" :precision="0" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="版本历史（天）">
              <el-input-number v-model="form.versionHistoryDays" :min="0" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>

        <el-divider content-position="left">协作与 AI</el-divider>
        <el-row>
          <el-col :span="12">
            <el-form-item label="成员上限">
              <el-input-number v-model="form.workspaceMemberLimit" :min="0" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="协作空间数">
              <el-input-number v-model="form.collaborativeWorkspaceLimit" :min="0" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row>
          <el-col :span="12">
            <el-form-item label="AI 对话/月">
              <el-input-number v-model="form.aiChatCountPerMonth" :min="0" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="AI 生图/月">
              <el-input-number v-model="form.aiImageGenerationPerMonth" :min="0" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>

        <el-divider content-position="left">功能开关</el-divider>
        <el-form-item label="包含功能">
          <el-checkbox :value="form.hasShareLink === 1" @change="v => (form.hasShareLink = v ? 1 : 0)">分享链接</el-checkbox>
          <el-checkbox :value="form.hasPublish === 1" @change="v => (form.hasPublish = v ? 1 : 0)">对外发布</el-checkbox>
          <el-checkbox :value="form.hasInbox === 1" @change="v => (form.hasInbox = v ? 1 : 0)">收件箱</el-checkbox>
          <el-checkbox :value="form.hasMultiDeviceSync === 1" @change="v => (form.hasMultiDeviceSync = v ? 1 : 0)">多端同步</el-checkbox>
          <el-checkbox :value="form.hasApiSupport === 1" @change="v => (form.hasApiSupport = v ? 1 : 0)">API 支持</el-checkbox>
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button size="small" @click="dialogOpen = false">取 消</el-button>
        <el-button size="small" type="primary" :loading="saving" @click="submitForm">保 存</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { listPlans, togglePlan, savePlan } from '@/api/xmbj/member'

const emptyForm = () => ({
  id: null,
  planNameCn: '',
  planName: '',
  planCode: '',
  monthlyPriceYuan: 0,
  yearlyPriceYuan: 0,
  cloudStorageGb: 0,
  versionHistoryDays: 0,
  workspaceMemberLimit: 0,
  collaborativeWorkspaceLimit: 0,
  aiChatCountPerMonth: 0,
  aiImageGenerationPerMonth: 0,
  hasShareLink: 0,
  hasPublish: 0,
  hasInbox: 0,
  hasMultiDeviceSync: 0,
  hasApiSupport: 0,
  isActive: 1
})

export default {
  name: 'MemberPlans',
  data() {
    return {
      loading: true,
      saving: false,
      keyword: '',
      statusFilter: 'all',
      plans: [],
      dialogOpen: false,
      form: emptyForm(),
      rules: {
        planNameCn: [{ required: true, message: '套餐名称不能为空', trigger: 'blur' }],
        // plan_name 在库里是 NOT NULL，留空会直接抛 PostgreSQL 约束错误，必须前端先拦住
        planName: [{ required: true, message: '英文名称不能为空', trigger: 'blur' }],
        // 留空表示自动生成编码，只在填了内容时才校验格式
        planCode: [{ validator: (rule, value, callback) => {
          if (!value) return callback()
          if (!/^[a-z0-9_]{2,50}$/.test(value)) {
            return callback(new Error('只能用小写字母、数字和下划线，长度 2-50'))
          }
          callback()
        }, trigger: 'blur' }]
      }
    }
  },
  computed: {
    onCount() {
      return this.plans.filter(p => p.isActive === 1).length
    },
    // 筛选在前端做：套餐只有个位数，不必为它再写一套查询接口
    plansList() {
      const kw = (this.keyword || '').trim().toLowerCase()
      return this.plans.filter(p => {
        if (this.statusFilter === 'on' && p.isActive !== 1) return false
        if (this.statusFilter === 'off' && p.isActive === 1) return false
        if (!kw) return true
        return ((p.planNameCn || '') + (p.planName || '') + (p.planCode || '')).toLowerCase().indexOf(kw) >= 0
      })
    }
  },
  created() {
    this.getList()
  },
  methods: {
    noop() {},
    getList() {
      this.loading = true
      listPlans({}).then(res => {
        this.plans = res.data || []
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    resetQuery() {
      this.keyword = ''
      this.statusFilter = 'all'
    },
    money(v) {
      const n = Number(v || 0)
      if (!n) return '免费'
      return '¥' + n.toFixed(2).replace(/\.00$/, '')
    },
    /** 权益说明：由套餐字段拼出来，负值容量视为不限 */
    benefits(plan) {
      const out = []
      const gb = Number(plan.cloudStorageGb)
      if (gb < 0) out.push('云空间不限')
      else if (gb >= 1024) out.push(+(gb / 1024).toFixed(1) + ' TB 云空间')
      else if (gb > 0) out.push(gb + ' GB 云空间')
      if (plan.workspaceMemberLimit > 0) out.push('成员 ' + plan.workspaceMemberLimit + ' 人')
      if (plan.collaborativeWorkspaceLimit > 0) out.push('协作空间 ' + plan.collaborativeWorkspaceLimit + ' 个')
      if (plan.aiChatCountPerMonth > 0) out.push('AI 对话 ' + plan.aiChatCountPerMonth + ' 次/月')
      if (plan.aiImageGenerationPerMonth > 0) out.push('AI 生图 ' + plan.aiImageGenerationPerMonth + ' 张/月')
      if (plan.versionHistoryDays > 0) out.push('版本历史 ' + plan.versionHistoryDays + ' 天')
      if (plan.hasShareLink === 1) out.push('分享链接')
      if (plan.hasPublish === 1) out.push('对外发布')
      if (plan.hasInbox === 1) out.push('收件箱')
      if (plan.hasMultiDeviceSync === 1) out.push('多端同步')
      if (plan.hasApiSupport === 1) out.push('API')
      return out
    },
    handleAdd() {
      this.form = emptyForm()
      this.dialogOpen = true
      this.$nextTick(() => this.$refs.form && this.$refs.form.clearValidate())
    },
    handleEdit(row) {
      this.form = Object.assign(emptyForm(), row)
      this.dialogOpen = true
      this.$nextTick(() => this.$refs.form && this.$refs.form.clearValidate())
    },
    submitForm() {
      this.$refs.form.validate(valid => {
        if (!valid) return
        const m = Number(this.form.monthlyPriceYuan || 0)
        const y = Number(this.form.yearlyPriceYuan || 0)
        if (m > 0 && y < m) {
          this.$modal.msgWarning('年付价不能低于月付价')
          return
        }
        this.saving = true
        savePlan(this.form).then(() => {
          this.saving = false
          this.dialogOpen = false
          this.$modal.msgSuccess(this.form.id ? '已保存' : '已新建套餐')
          this.getList()
        }).catch(() => {
          this.saving = false
        })
      })
    },
    handleToggle(row) {
      const next = row.isActive === 1 ? 0 : 1
      const tip = next === 1 ? '上架后 App 内可购买' : '下架后 App 内不再展示'
      this.$modal.confirm(`确认${next === 1 ? '上架' : '下架'}「${row.planNameCn || row.planName}」？${tip}。`).then(() => {
        return togglePlan(row.id, next)
      }).then(() => {
        this.$modal.msgSuccess(next === 1 ? '已上架' : '已下架')
        this.getList()
      }).catch(() => {})
    }
  }
}
</script>

<style lang="scss" scoped>
.pn-page {
  padding-top: 20px;
}

.plan-name {
  display: flex;
  flex-direction: column;
  line-height: 1.45;
}

.price {
  display: flex;
  flex-direction: column;
  line-height: 1.4;

  .price-main {
    font-size: 14px;
    font-weight: 600;
    color: #1f2a44;

    i {
      font-style: normal;
      font-size: 11px;
      font-weight: 400;
      color: #a9b3c5;
      margin-left: 1px;
    }
  }
}

.benefits {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;

  .pn-chip {
    height: 20px;
    padding: 0 7px;
    font-size: 11px;
  }
}

.pn-op.is-danger {
  color: #e5484d;
}

.pn-empty {
  padding: 30px 0;
  font-size: 13px;
  color: #a9b3c5;

  p {
    margin: 6px 0 0;
    font-size: 12px;
    color: #bcc5d4;
  }
}
</style>
