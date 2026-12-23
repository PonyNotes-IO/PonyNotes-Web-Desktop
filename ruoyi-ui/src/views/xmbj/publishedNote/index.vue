<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>发布复核</h2>
        <p>打开「详情」核对发布内容、外链和审核说明，再按需下架或恢复。</p>
        <p>「重新审核」会再次运行审核引擎。发布失败的版本无法在此放行，需作者在 App 重新提交。</p>
      </div>
      <div class="pn-ops">
        <el-button size="mini" icon="el-icon-refresh" @click="getList">刷新</el-button>
      </div>
    </div>

    <!-- 概览 -->
    <div class="pn-kpi-grid">
      <div class="pn-kpi">
        <div class="pn-kpi-label">发布笔记总数</div>
        <div class="pn-kpi-val">{{ overview.stats.total || 0 }}<small>条</small></div>
        <div class="pn-kpi-trend">在架 {{ onlineCount }} 条 · 已下架 {{ overview.stats.offline || 0 }} 条</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">判定违规</div>
        <div class="pn-kpi-val">{{ overview.stats.reject_cnt || 0 }}<small>条</small></div>
        <div class="pn-kpi-trend">命中高危标签后自动下架</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">待人工复核</div>
        <div class="pn-kpi-val">{{ overview.stats.review_cnt || 0 }}<small>条</small></div>
        <div class="pn-kpi-trend">另有 {{ overview.stats.pending || 0 }} 条待审核</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">今日审核笔记</div>
        <div class="pn-kpi-val">{{ overview.stats.today_audited || 0 }}<small>条</small></div>
        <div class="pn-kpi-trend">审核引擎 {{ providerText }}</div>
      </div>
    </div>

    <div class="pn-card">
      <div class="pn-toolbar">
        <el-form :model="queryParams" ref="queryForm" size="small" :inline="true" v-show="showSearch" @submit.native.prevent>
          <el-form-item prop="publishName">
            <el-input
              v-model="queryParams.publishName"
              placeholder="搜索笔记名称"
              clearable
              style="width: 180px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="auditStatus">
            <el-select v-model="queryParams.auditStatus" placeholder="审核状态" clearable style="width: 130px">
              <el-option label="待审核" value="pending" />
              <el-option label="通过" value="pass" />
              <el-option label="待人工复核" value="review" />
              <el-option label="违规" value="reject" />
            </el-select>
          </el-form-item>
          <el-form-item prop="riskLevel">
            <el-select v-model="queryParams.riskLevel" placeholder="风险等级" clearable style="width: 130px">
              <el-option label="无风险" value="none" />
              <el-option label="低" value="low" />
              <el-option label="中" value="medium" />
              <el-option label="高" value="high" />
            </el-select>
          </el-form-item>
          <el-form-item prop="offlineFlag">
            <el-select v-model="queryParams.offlineFlag" placeholder="上架状态" clearable style="width: 130px">
              <el-option label="在架" value="0" />
              <el-option label="已下架" value="1" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
            <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
          </el-form-item>
        </el-form>

        <div class="pn-toolbar-spacer" />

        <el-button
          type="primary"
          icon="el-icon-s-check"
          size="mini"
          :disabled="multiple"
          :loading="auditing"
          @click="handleBatchAudit"
          v-hasPermi="['xmbj:publishedNote:audit']"
        >批量重新审核</el-button>
        <right-toolbar :showSearch.sync="showSearch" @queryTable="getList" />
      </div>

      <el-table
        v-loading="loading"
        :data="noteList"
        row-key="viewId"
        @selection-change="handleSelectionChange"
      >
        <el-table-column type="selection" width="46" align="center" />
        <el-table-column label="笔记名称" min-width="200" show-overflow-tooltip>
          <template slot-scope="scope">
            <div class="pn-cell-strong">{{ scope.row.publishName || '未命名笔记' }}</div>
            <div class="pn-cell-sub">{{ scope.row.workspaceName || '-' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="作者" prop="publisherName" width="150" show-overflow-tooltip />
        <el-table-column label="发布时间" prop="createdAt" width="160" />
        <el-table-column label="审核状态" width="140">
          <template slot-scope="scope">
            <span class="pn-chip" :class="auditChip(scope.row.auditStatus)">
              {{ auditText(scope.row.auditStatus) }}
            </span>
            <div v-if="scope.row.restrictedHosts" class="host-warning" :title="scope.row.restrictedHosts">外链无法访问 · 未核验</div>
          </template>
        </el-table-column>
        <el-table-column label="风险等级" width="100">
          <template slot-scope="scope">
            <span class="pn-chip" :class="riskChip(scope.row.riskLevel)">
              {{ riskText(scope.row.riskLevel) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="命中标签" width="130" show-overflow-tooltip>
          <template slot-scope="scope">
            <span :class="scope.row.label && scope.row.label !== 'normal' ? 'pn-cell-strong' : 'pn-cell-sub'">
              {{ scope.row.label || '-' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="上架状态" width="120">
          <template slot-scope="scope">
            <span class="pn-chip" :class="shelfChip(scope.row)">{{ shelfText(scope.row) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="210" align="right">
          <template slot-scope="scope">
            <div class="pn-ops" style="justify-content: flex-end">
              <span class="pn-op" @click="handleDetail(scope.row)">详情</span>
              <span
                class="pn-op"
                v-hasPermi="['xmbj:publishedNote:audit']"
                @click="handleAudit(scope.row)"
              >重新审核</span>
              <span
                v-if="!scope.row.unpublishedAt"
                class="pn-op is-danger"
                v-hasPermi="['xmbj:publishedNote:offline']"
                @click="handleOffline(scope.row)"
              >下架</span>
              <span
                v-else
                class="pn-op"
                v-hasPermi="['xmbj:publishedNote:restore']"
                @click="handleRestore(scope.row)"
              >恢复</span>
            </div>
          </template>
        </el-table-column>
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

    <!-- 详情抽屉 -->
    <el-drawer
      title="发布笔记详情"
      :visible.sync="detailOpen"
      direction="rtl"
      size="min(760px, 100vw)"
      append-to-body
      @closed="detail = {}"
    >
      <div class="pn-detail">
        <div class="pn-detail-title">{{ detail.publishName || '未命名笔记' }}</div>
        <div class="pn-detail-meta">
          <span>{{ detail.publisherName || '-' }}</span>
          <span class="dot">·</span>
          <span>{{ detail.workspaceName || '-' }}</span>
          <span class="dot">·</span>
          <span>{{ detail.createdAt || '-' }}</span>
        </div>

        <div class="pn-detail-chips">
          <span class="pn-chip" :class="auditChip(detail.auditStatus)">{{ auditText(detail.auditStatus) }}</span>
          <span class="pn-chip" :class="riskChip(detail.riskLevel)">风险 {{ riskText(detail.riskLevel) }}</span>
          <span class="pn-chip" :class="shelfChip(detail)">{{ shelfText(detail) }}</span>
        </div>

        <div v-if="detail.restrictedHosts" class="host-warning host-notice">
          发布时无法访问，审核引擎未核验网页内容：{{ detail.restrictedHosts }}
        </div>
        <div class="pn-detail-block">
          <div class="pn-detail-value">审核引擎：{{ detail.provider || '-' }}　命中标签：{{ detail.label || '-' }}</div>
          <div class="pn-detail-value">审核说明：{{ detail.reason || '-' }}</div>
        </div>
        <h3>发布内容</h3>
        <note-preview v-if="detailOpen && detail.viewId" :key="detail.viewId" :note="detail" />
      </div>
    </el-drawer>
  </div>
</template>

<script>
import NotePreview from './NotePreview.vue'
import {
  listPublishedNote,
  getPublishedNote,
  auditPublishedNote,
  auditPublishedNoteBatch,
  offlinePublishedNote,
  restorePublishedNote,
  getPublishedNoteOverview
} from "@/api/xmbj/publishedNote"

export default {
  name: "PublishedNote",
  components: { NotePreview },
  data() {
    return {
      loading: true,
      auditing: false,
      showSearch: true,
      total: 0,
      noteList: [],
      selected: [],
      single: true,
      multiple: true,
      detailOpen: false,
      detail: {},
      overview: { stats: {}, trend: [] },
      providerText: '-',
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        publishName: null,
        auditStatus: null,
        riskLevel: null,
        offlineFlag: null
      }
    }
  },
  computed: {
    onlineCount() {
      const s = this.overview.stats || {}
      return Math.max((s.total || 0) - (s.offline || 0), 0)
    }
  },
  created() {
    this.getList()
    this.getOverview()
  },
  methods: {
    getList() {
      this.loading = true
      listPublishedNote(this.queryParams).then(response => {
        this.noteList = response.rows
        this.total = response.total
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    getOverview() {
      getPublishedNoteOverview(14).then(response => {
        this.overview = response.data || { stats: {}, trend: [] }
        const p = (this.overview.stats || {}).provider
        if (p) {
          this.providerText = p
        }
      }).catch(() => {})
    },
    // 审核结论「违规」但当前在架 = 管理员人工恢复放行，需要跟「正常在架」区分开
    shelfText(row) {
      if (row.unpublishedAt) {
        return '已下架'
      }
      return row.auditStatus === 'reject' ? '在架·人工放行' : '在架'
    },
    shelfChip(row) {
      if (row.unpublishedAt) {
        return 'is-gray'
      }
      return row.auditStatus === 'reject' ? 'is-orange' : 'is-green'
    },
    handleQuery() {
      this.queryParams.pageNum = 1
      this.getList()
    },
    resetQuery() {
      this.$refs["queryForm"].resetFields()
      this.handleQuery()
    },
    handleSelectionChange(selection) {
      this.selected = selection
      this.single = selection.length !== 1
      this.multiple = !selection.length
    },
    auditText(status) {
      return { pending: "待审核", pass: "通过", review: "待人工复核", reject: "违规" }[status] || status || "待审核"
    },
    auditChip(status) {
      return { pass: "is-green", review: "is-orange", reject: "is-red" }[status] || "is-gray"
    },
    riskText(level) {
      return { none: "无", low: "低", medium: "中", high: "高" }[level] || level || "无"
    },
    riskChip(level) {
      return { high: "is-red", medium: "is-orange", low: "is-blue" }[level] || "is-gray"
    },
    handleDetail(row) {
      getPublishedNote(row.workspaceId, row.viewId).then(response => {
        this.detail = response.data || {}
        this.detailOpen = true
      })
    },
    handleAudit(row) {
      this.$confirm(`确认使用审核引擎重新审核「${row.publishName}」？高危内容会自动下架并通知作者。`, "重新审核", {
        confirmButtonText: "开始审核",
        cancelButtonText: "取消",
        type: "warning"
      }).then(() => {
        this.auditing = true
        return auditPublishedNote({ workspaceId: row.workspaceId, viewId: row.viewId, autoHandle: true })
      }).then(response => {
        this.auditing = false
        const r = response.data || {}
        this.$modal.msgSuccess(r.auditStatus === 'pending'
          ? '图片和附件正在审核，稍后刷新查看结果。'
          : `审核完成：${this.auditText(r.auditStatus)}，风险 ${this.riskText(r.riskLevel)}`)
        this.getList()
        this.getOverview()
      }).catch(() => {
        this.auditing = false
      })
    },
    handleBatchAudit() {
      const items = this.selected.map(item => ({ workspaceId: item.workspaceId, viewId: item.viewId }))
      this.$confirm(`确认使用审核引擎重新审核选中的 ${items.length} 条笔记？高危内容会自动下架并通知作者。`, "批量重新审核", {
        confirmButtonText: "开始审核",
        cancelButtonText: "取消",
        type: "warning"
      }).then(() => {
        this.auditing = true
        return auditPublishedNoteBatch({ items: items, autoHandle: true })
      }).then(response => {
        this.auditing = false
        const d = response.data || {}
        this.$alert(
          `共 ${d.total} 条：审核中 ${d.pending || 0} 条，通过 ${d.passed} 条，违规 ${d.rejected} 条，待人工复核 ${d.review} 条，失败 ${d.failed} 条`,
          "批量审核结果",
          { confirmButtonText: "确定" }
        )
        this.getList()
        this.getOverview()
      }).catch(() => {
        this.auditing = false
      })
    },
    handleOffline(row) {
      this.$prompt("请输入下架原因，该原因会通知给作者", "下架笔记", {
        confirmButtonText: "确定下架",
        cancelButtonText: "取消",
        inputPlaceholder: "例如：内容涉及违规信息",
        inputValidator: value => (value && value.trim() ? true : "下架原因不能为空")
      }).then(({ value }) => {
        return offlinePublishedNote({ workspaceId: row.workspaceId, viewId: row.viewId, reason: value })
      }).then(() => {
        this.$modal.msgSuccess("已下架并通知作者")
        this.getList()
        this.getOverview()
      }).catch(() => {})
    },
    handleRestore(row) {
      this.$confirm(`确认恢复「${row.publishName}」上架？恢复后已发布版本将重新公开，原审核结论不变。`, "恢复上架", {
        confirmButtonText: "恢复",
        cancelButtonText: "取消",
        type: "warning"
      }).then(() => {
        return restorePublishedNote({ workspaceId: row.workspaceId, viewId: row.viewId })
      }).then(() => {
        this.$modal.msgSuccess("已恢复上架")
        this.getList()
        this.getOverview()
      }).catch(() => {})
    }
  }
}
</script>

<style lang="scss" scoped>
.pn-page {
  padding-top: 20px;
}

.pn-toolbar {
  ::v-deep .el-form-item {
    margin-bottom: 0;
    margin-right: 10px;
  }
}

.pn-pager {
  padding: 0 18px;
}

.pn-detail-title {
  font-size: 18px;
  font-weight: 700;
  color: #1b2437;
}

.pn-detail-meta {
  margin-top: 6px;
  font-size: 12px;
  color: #77839a;

  .dot {
    margin: 0 6px;
    color: #c3cbd9;
  }
}

.pn-detail-chips {
  display: flex;
  gap: 8px;
  margin: 14px 0 20px;
}

.pn-detail-block {
  padding: 12px 14px;
  background: #f7f9fd;
  border-radius: 8px;
  margin-bottom: 10px;
}

.host-warning {
  margin-top: 4px;
  color: #935000;
  font-size: 12px;
  overflow-wrap: anywhere;
}

.host-notice {
  margin-bottom: 10px;
  padding: 10px 14px;
  background: #fff6e5;
  border-radius: 8px;
  line-height: 1.6;
  font-size: 14px;
}

.pn-detail {
  overflow-wrap: anywhere;
  padding-bottom: 24px;
}

.pn-detail-value {
  font-size: 13px;
  color: #1b2437;
  line-height: 1.6;
  word-break: break-all;
}
</style>
