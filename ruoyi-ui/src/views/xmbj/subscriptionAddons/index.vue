<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>订阅补充包</h2>
        <p>在套餐之外单独加购的存储空间与 AI 配额</p>
      </div>
      <div class="pn-ops">
        <el-button
          type="primary"
          icon="el-icon-plus"
          size="mini"
          @click="handleAdd"
          v-hasPermi="['xmbj:subscriptionAddons:add']"
        >新增补充包</el-button>
      </div>
    </div>

    <div class="pn-kpi-grid">
      <div class="pn-kpi">
        <div class="pn-kpi-label">补充包总数</div>
        <div class="pn-kpi-val">{{ total }}<small>个</small></div>
        <div class="pn-kpi-trend">含未激活的草稿</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">已激活</div>
        <div class="pn-kpi-val">{{ stats.activeCount }}<small>个</small></div>
        <div class="pn-kpi-trend">未激活的不会在 App 露出</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">存储包</div>
        <div class="pn-kpi-val">{{ stats.storageCount }}<small>个</small></div>
        <div class="pn-kpi-trend">按容量加购</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">AI 配额包</div>
        <div class="pn-kpi-val">{{ stats.aiCount }}<small>个</small></div>
        <div class="pn-kpi-trend">按对话 / 图片次数计价</div>
      </div>
    </div>

    <div class="pn-card">
      <div class="pn-toolbar">
        <el-form :model="queryParams" ref="queryForm" size="small" :inline="true" v-show="showSearch" @submit.native.prevent>
          <el-form-item prop="addonCode">
            <el-input
              v-model="queryParams.addonCode"
              placeholder="补充包代码"
              clearable
              style="width: 150px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="addonNameCn">
            <el-input
              v-model="queryParams.addonNameCn"
              placeholder="补充包名称"
              clearable
              style="width: 160px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="addonType">
            <el-select v-model="queryParams.addonType" placeholder="类型" clearable style="width: 130px">
              <el-option label="存储" value="storage" />
              <el-option label="AI 令牌" value="ai_token" />
            </el-select>
          </el-form-item>
          <el-form-item prop="isActive">
            <el-select v-model="queryParams.isActive" placeholder="激活状态" clearable style="width: 130px">
              <el-option label="已激活" :value="true" />
              <el-option label="未激活" :value="false" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
            <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="pn-toolbar-spacer" />
        <el-button
          size="mini"
          icon="el-icon-download"
          @click="handleExport"
          v-hasPermi="['xmbj:subscriptionAddons:export']"
        >导出</el-button>
        <right-toolbar :showSearch.sync="showSearch" @queryTable="getList" />
      </div>

      <el-table v-loading="loading" :data="subscriptionAddonsList">
        <el-table-column label="补充包" min-width="230">
          <template slot-scope="scope">
            <div class="pn-cell-strong">{{ scope.row.addonNameCn || scope.row.addonName || '未命名补充包' }}</div>
            <div class="pn-cell-sub">{{ scope.row.addonCode }}</div>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="120">
          <template slot-scope="scope">
            <span class="pn-chip" :class="scope.row.addonType === 'storage' ? 'is-blue' : 'is-orange'">
              {{ scope.row.addonType === 'storage' ? '存储' : (scope.row.addonType === 'ai_token' ? 'AI 令牌' : '未知') }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="价格" width="120" align="right">
          <template slot-scope="scope">
            <span class="pn-cell-strong">¥{{ scope.row.priceYuan || 0 }}</span>
          </template>
        </el-table-column>
        <el-table-column label="含配额" min-width="200">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ quotaText(scope.row) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template slot-scope="scope">
            <span class="pn-chip" :class="scope.row.isActive === true ? 'is-green' : 'is-gray'">
              {{ scope.row.isActive === true ? '已激活' : '未激活' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="更新时间" width="170">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ parseTime(scope.row.updatedAt) || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="140" align="right">
          <template slot-scope="scope">
            <div class="pn-ops" style="justify-content: flex-end">
              <span class="pn-op" @click="handleUpdate(scope.row)" v-hasPermi="['xmbj:subscriptionAddons:edit']">编辑</span>
              <span class="pn-op is-danger" @click="handleDelete(scope.row)" v-hasPermi="['xmbj:subscriptionAddons:remove']">删除</span>
            </div>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">暂无补充包，点击右上角新增</div>
        </template>
      </el-table>

      <div class="pn-pager">
        <pagination
          v-show="total > 0"
          :total="total"
          :page.sync="queryParams.pageNum"
          :limit.sync="queryParams.pageSize"
          @pagination="getList"
        />
      </div>
    </div>

    <el-dialog :title="title" :visible.sync="open" width="700px" append-to-body>
      <el-form ref="form" :model="form" :rules="rules" label-width="140px">
        <el-form-item label="补充包代码" prop="addonCode">
          <el-input v-model="form.addonCode" placeholder="请输入补充包代码" />
        </el-form-item>
        <el-form-item label="补充包名称" prop="addonName">
          <el-input v-model="form.addonName" placeholder="请输入补充包名称" />
        </el-form-item>
        <el-form-item label="补充包中文名称" prop="addonNameCn">
          <el-input v-model="form.addonNameCn" placeholder="请输入补充包中文名称" />
        </el-form-item>
        <el-form-item label="补充包类型" prop="addonType">
          <el-select v-model="form.addonType" placeholder="请选择补充包类型" @change="handleAddonTypeChange">
            <el-option label="存储" value="storage" />
            <el-option label="AI令牌" value="ai_token" />
          </el-select>
        </el-form-item>
        <el-form-item label="价格（元）" prop="priceYuan">
          <el-input-number v-model="form.priceYuan" :precision="2" :min="0" placeholder="请输入价格" />
        </el-form-item>
        <el-form-item label="存储空间（GB）" prop="storageGb" v-if="form.addonType === 'storage'">
          <el-input-number v-model="form.storageGb" :min="1" placeholder="请输入存储空间（GB）" />
          <span class="pn-form-tip">按 GB 计，与 App 内展示的「云存储空间 5GB」一致</span>
        </el-form-item>
        <el-form-item label="AI对话次数" prop="aiChatCount" v-if="form.addonType === 'ai_token'">
          <el-input-number v-model="form.aiChatCount" :min="0" placeholder="请输入AI对话次数" />
        </el-form-item>
        <el-form-item label="AI图片生成次数" prop="aiImageCount" v-if="form.addonType === 'ai_token'">
          <el-input-number v-model="form.aiImageCount" :min="0" placeholder="请输入AI图片生成次数" />
        </el-form-item>
        <el-form-item label="是否激活" prop="isActive">
          <el-radio-group v-model="form.isActive">
            <el-radio :label="true">激活</el-radio>
            <el-radio :label="false">未激活</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button type="primary" @click="submitForm">确 定</el-button>
        <el-button @click="cancel">取 消</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { listSubscriptionAddons, getSubscriptionAddons, getSubscriptionAddonsStats, delSubscriptionAddons, addSubscriptionAddons, updateSubscriptionAddons, exportSubscriptionAddons } from "@/api/xmbj/subscriptionAddons"

export default {
  name: "SubscriptionAddons",
  data() {
    return {
      loading: true,
      ids: [],
      single: true,
      multiple: true,
      showSearch: true,
      total: 0,
      subscriptionAddonsList: [],
      stats: { total: 0, activeCount: 0, storageCount: 0, aiCount: 0 },
      title: "",
      open: false,
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        addonCode: null,
        addonName: null,
        addonNameCn: null,
        addonType: null,
        isActive: null
      },
      form: {},
      rules: {
        addonCode: [
          { required: true, message: "补充包代码不能为空", trigger: "blur" },
          { pattern: /^[a-z0-9_]{2,50}$/, message: "只能用小写字母、数字和下划线，长度 2-50", trigger: "blur" }
        ],
        addonName: [
          { required: true, message: "补充包名称不能为空", trigger: "blur" }
        ],
        addonNameCn: [
          { required: true, message: "补充包中文名称不能为空", trigger: "blur" }
        ],
        addonType: [
          { required: true, message: "补充包类型不能为空", trigger: "change" }
        ],
        priceYuan: [
          { required: true, message: "价格不能为空", trigger: "blur" }
        ],
        isActive: [
          { required: true, message: "是否激活不能为空", trigger: "change" }
        ]
      }
    }
  },
  created() {
    this.getList()
    this.getStats()
  },
  methods: {
    /** 配额文案：按类型拼装 */
    quotaText(row) {
      if (row.addonType === 'storage') {
        return row.storageGb ? `${row.storageGb} GB 存储` : '—'
      }
      const parts = []
      if (row.aiChatCount) parts.push(`${row.aiChatCount} 次对话`)
      if (row.aiImageCount) parts.push(`${row.aiImageCount} 张图片`)
      return parts.length ? parts.join(' · ') : '—'
    },
    /** KPI 走全量统计，避免用当前页数据算出与「总数」矛盾的数字 */
    getStats() {
      getSubscriptionAddonsStats().then(res => {
        const d = res.data || {}
        this.stats = {
          total: Number(d.total || 0),
          activeCount: Number(d.activeCount || 0),
          storageCount: Number(d.storageCount || 0),
          aiCount: Number(d.aiCount || 0)
        }
      }).catch(() => {})
    },
    getList() {
      this.loading = true
      listSubscriptionAddons(this.queryParams).then(response => {
        this.subscriptionAddonsList = response.rows
        this.total = response.total
        this.loading = false
      })
    },
    cancel() {
      this.open = false
      this.reset()
    },
    reset() {
      this.form = {
        id: null,
        addonCode: null,
        addonName: null,
        addonNameCn: null,
        addonType: "storage",
        priceYuan: null,
        storageGb: null,
        aiChatCount: null,
        aiImageCount: null,
        isActive: true,
        createdAt: null,
        updatedAt: null
      }
      this.resetForm("form")
    },
    handleAddonTypeChange(value) {
      if (value === 'storage') {
        this.form.storageGb = null
        this.form.aiChatCount = null
        this.form.aiImageCount = null
      } else if (value === 'ai_token') {
        this.form.storageGb = null
        this.form.aiChatCount = null
        this.form.aiImageCount = null
      }
    },
    handleQuery() {
      this.queryParams.pageNum = 1
      this.getList()
    },
    resetQuery() {
      this.resetForm("queryForm")
      this.handleQuery()
    },
    handleSelectionChange(selection) {
      this.ids = selection.map(item => item.id)
      this.single = selection.length !== 1
      this.multiple = !selection.length
    },
    handleAdd() {
      this.reset()
      this.open = true
      this.title = "添加订阅补充包"
    },
    handleUpdate(row) {
      this.reset()
      const id = row.id || this.ids[0]
      getSubscriptionAddons(id).then(response => {
        this.form = response.data
        this.open = true
        this.title = "修改订阅补充包"
      })
    },
    submitForm() {
      this.$refs["form"].validate(valid => {
        if (valid) {
          // 配额按类型必填：否则会存进「买了但没到账」的包
          if (this.form.addonType === 'storage' && !(this.form.storageGb > 0)) {
            this.$modal.msgWarning("存储包必须填写大于 0 的存储空间（GB）")
            return
          }
          if (this.form.addonType === 'ai_token' && !(this.form.aiChatCount > 0) && !(this.form.aiImageCount > 0)) {
            this.$modal.msgWarning("AI 令牌包至少要填写对话次数或生图次数其中一项")
            return
          }
          if (this.form.id != null) {
            updateSubscriptionAddons(this.form).then(response => {
              this.$modal.msgSuccess("修改成功")
              this.open = false
              this.getList()
              this.getStats()
            })
          } else {
            addSubscriptionAddons(this.form).then(response => {
              this.$modal.msgSuccess("新增成功")
              this.open = false
              this.getList()
              this.getStats()
            })
          }
        }
      })
    },
    handleDelete(row) {
      const ids = row.id || this.ids
      this.$modal.confirm('是否确认删除订阅补充包编号为"' + ids + '"的数据项？').then(function() {
        return delSubscriptionAddons(ids)
      }).then(() => {
        this.getList()
        this.getStats()
        this.$modal.msgSuccess("删除成功")
      }).catch(() => {})
    },
    handleExport() {
      this.download('xmbj/subscriptionAddons/export', {
        ...this.queryParams
      }, `subscriptionaddons_${new Date().getTime()}.xlsx`)
    }
  }
}
</script>

<style lang="scss" scoped>
.pn-page {
  padding-top: 20px;
}

.pn-empty {
  padding: 30px 0;
  font-size: 13px;
  color: #a9b3c5;
}

.pn-form-tip {
  display: block;
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.4;
  color: var(--muted, #77839a);
}
</style>
