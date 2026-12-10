<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>系统通知</h2>
        <p>后台编辑 · APP 端消息通道未接入</p>
      </div>
      <div class="pn-head-ops">
        <el-button size="small" icon="el-icon-download" @click="exportRecords">导出记录</el-button>
        <el-button type="primary" size="small" icon="el-icon-plus" @click="openCreate">新建通知</el-button>
      </div>
    </div>

    <div class="pn-tip">
      <i class="el-icon-warning-outline" />
      <span>
        <b>系统通知</b>：APP 端消息中心目前由 AppFlowy Cloud 提供，尚未接入本页数据，
        此处新建/发布的通知只在后台留存，客户端收不到。
        发布前可点「APP 预览」核对文案与版式。
      </span>
    </div>

    <div class="pn-card">
      <div class="pn-card-head">
        <div>
          <h3>系统通知列表</h3>
          <p>
            共 {{ fmt(stats.total) }} 条 · 已发布 {{ fmt(stats.publishedTotal) }} 条 ·
            草稿 {{ fmt(stats.draftTotal) }} 条<template v-if="stats.offlineTotal"> ·
            已下线 {{ fmt(stats.offlineTotal) }} 条</template>
          </p>
        </div>
      </div>

      <div class="pn-toolbar">
        <el-input
          v-model="queryParams.keyword"
          size="small"
          placeholder="搜索通知标题 / 内容"
          clearable
          prefix-icon="el-icon-search"
          style="width: 260px"
          @keyup.enter.native="handleQuery"
          @clear="handleQuery"
        />
        <el-select v-model="queryParams.state" size="small" style="width: 130px" @change="handleQuery">
          <el-option label="全部状态" value="all" />
          <el-option label="已发布" value="published" />
          <el-option label="草稿" value="draft" />
          <el-option label="已下线" value="offline" />
        </el-select>
        <el-select v-model="queryParams.kind" size="small" style="width: 140px" @change="handleQuery">
          <el-option label="全部类型" value="all" />
          <el-option v-for="item in kindOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
        <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
        <div class="pn-toolbar-spacer" />
        <span class="sort-note">按发布时间倒序</span>
      </div>

      <el-table v-loading="loading" :data="list">
        <el-table-column label="通知标题" min-width="330">
          <template slot-scope="scope">
            <div class="pn-cell-strong notice-title">{{ scope.row.title }}</div>
            <div class="pn-cell-sub notice-summary">{{ plain(scope.row.summary) || '无正文' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="130">
          <template slot-scope="scope">
            <span class="pn-chip dot-chip" :class="kindClass(scope.row.kind)">
              <i class="dot" />{{ kindLabel(scope.row.kind) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="推送对象" width="120">
          <template slot-scope="scope">
            <span class="cell-text">{{ targetLabel(scope.row.target) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template slot-scope="scope">
            <span class="pn-chip dot-chip" :class="stateClass(scope.row.state)">
              <i class="dot" />{{ stateLabel(scope.row.state) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="阅读率" width="90">
          <template slot-scope="scope">
            <span class="cell-text">{{ readRateText(scope.row.readRate) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="发布时间" width="150">
          <template slot-scope="scope">
            <span class="cell-text">{{ scope.row.publishTime || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="180" align="right">
          <template slot-scope="scope">
            <div class="pn-ops" style="justify-content: flex-end">
              <span class="pn-op" @click="openPreview(scope.row)">APP 预览</span>
              <span class="pn-op" @click="openEdit(scope.row)">编辑</span>
              <span v-if="scope.row.state === 'published'" class="pn-op" @click="handleOffline(scope.row)">下线</span>
              <span v-else class="pn-op" @click="handlePublish(scope.row)">发布</span>
            </div>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">还没有通知，点右上角「新建通知」创建第一条</div>
        </template>
      </el-table>

      <div class="pn-pager">
        <span class="total-text">共 {{ fmt(total) }} 条</span>
        <el-pagination
          background
          layout="prev, pager, next"
          :total="total"
          :page-size="queryParams.pageSize"
          :current-page.sync="queryParams.pageNum"
          @current-change="getList"
        />
      </div>
    </div>

    <!-- 新建 / 编辑 -->
    <el-dialog
      :title="form.noticeId ? '编辑通知' : '新建通知'"
      :visible.sync="editOpen"
      width="640px"
      append-to-body
      :close-on-click-modal="false"
    >
      <el-form ref="noticeForm" :model="form" :rules="rules" label-width="88px" size="small">
        <el-form-item label="通知标题" prop="title">
          <el-input v-model="form.title" maxlength="50" show-word-limit placeholder="例如：V3.2 版本更新公告" />
        </el-form-item>
        <el-form-item label="通知类型" prop="kind">
          <el-radio-group v-model="form.kind" class="kind-group">
            <el-radio-button v-for="item in kindOptions" :key="item.value" :label="item.value">{{ item.label }}</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="推送对象" prop="target">
          <el-select v-model="form.target" style="width: 100%">
            <el-option v-for="item in targetOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="列表摘要">
          <el-input v-model="form.summary" maxlength="120" show-word-limit placeholder="选填，留空自动取正文前 120 字" />
        </el-form-item>
        <el-form-item label="通知正文" prop="content">
          <el-input v-model="form.content" type="textarea" :rows="5" maxlength="2000" show-word-limit placeholder="APP 端消息详情展示的正文内容" />
        </el-form-item>
      </el-form>
      <span slot="footer" class="dialog-footer">
        <span v-if="form.noticeId" class="pn-op is-danger footer-del" @click="handleDelete">删除通知</span>
        <el-button size="small" @click="editOpen = false">取消</el-button>
        <el-button size="small" :loading="saving" @click="submit('draft')">存草稿</el-button>
        <el-button type="primary" size="small" :loading="saving" @click="submit('published')">保存并发布</el-button>
      </span>
    </el-dialog>

    <!-- APP 预览 -->
    <el-dialog title="APP 预览" :visible.sync="previewOpen" width="380px" append-to-body>
      <div class="phone">
        <div class="phone-status">
          <span>9:41</span>
          <span class="phone-icons">●●● ⌁ ▮</span>
        </div>
        <div class="phone-title">消息中心</div>
        <div class="phone-body">
          <div class="app-msg">
            <div class="app-msg-title">{{ preview.title }}</div>
            <div class="app-msg-text">{{ plain(preview.summary) }}</div>
            <div class="app-msg-time">{{ preview.publishTime || '预览' }}</div>
          </div>
          <div class="app-msg is-ghost">
            <div class="app-msg-title">其他消息</div>
            <div class="app-msg-text">这里是与当前通知无关的历史消息</div>
          </div>
        </div>
      </div>
      <div class="preview-note">
        预览仅还原文案与列表版式。APP 端消息通道尚未接入，这张图不代表真实推送效果。
      </div>
    </el-dialog>
  </div>
</template>

<script>
import {
  listNotices, getNoticeStats, getNotice, saveNotice, publishNotice, offlineNotice, delNotice
} from '@/api/xmbj/notice'

const KIND_OPTIONS = [
  { value: 'system', label: '系统公告' },
  { value: 'version', label: '版本更新' },
  { value: 'promo', label: '营销活动' },
  { value: 'maintain', label: '维护通知' }
]
const TARGET_OPTIONS = [
  { value: 'all', label: '全部用户' },
  { value: 'member', label: '会员用户' },
  { value: 'non_member', label: '非会员用户' }
]

export default {
  name: 'NoticeCenter',
  data() {
    return {
      loading: true,
      saving: false,
      list: [],
      total: 0,
      stats: {},
      queryParams: { pageNum: 1, pageSize: 10, keyword: '', state: 'all', kind: 'all' },
      kindOptions: KIND_OPTIONS,
      targetOptions: TARGET_OPTIONS,
      editOpen: false,
      previewOpen: false,
      preview: {},
      form: this.emptyForm(),
      rules: {
        title: [{ required: true, message: '请输入通知标题', trigger: 'blur' }],
        content: [{ required: true, message: '请输入通知正文', trigger: 'blur' }]
      }
    }
  },
  created() {
    this.getList()
    this.getStats()
  },
  methods: {
    emptyForm() {
      return { noticeId: null, title: '', kind: 'system', target: 'all', summary: '', content: '' }
    },
    fmt(n) {
      return n === undefined || n === null ? 0 : n
    },
    plain(text) {
      return (text || '').replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ').trim()
    },
    kindLabel(value) {
      const item = KIND_OPTIONS.find(i => i.value === value)
      return item ? item.label : '系统公告'
    },
    kindClass(value) {
      if (value === 'promo') return 'is-orange'
      if (value === 'maintain') return 'is-red'
      return 'is-blue'
    },
    targetLabel(value) {
      const item = TARGET_OPTIONS.find(i => i.value === value)
      return item ? item.label : '全部用户'
    },
    stateLabel(value) {
      if (value === 'published') return '已发布'
      if (value === 'offline') return '已下线'
      return '草稿'
    },
    stateClass(value) {
      if (value === 'published') return 'is-blue'
      return 'is-gray'
    },
    readRateText(value) {
      if (value === null || value === undefined || value === '') return '—'
      const n = Number(value)
      return isNaN(n) ? '—' : n.toFixed(1) + '%'
    },
    getList() {
      this.loading = true
      listNotices(this.queryParams).then(res => {
        this.list = res.rows || []
        this.total = res.total || 0
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    getStats() {
      getNoticeStats(this.queryParams).then(res => {
        this.stats = res.data || {}
      }).catch(() => {})
    },
    resetQuery() {
      this.queryParams.keyword = ''
      this.queryParams.state = 'all'
      this.queryParams.kind = 'all'
      this.handleQuery()
    },
    handleQuery() {
      this.queryParams.pageNum = 1
      this.getList()
      this.getStats()
    },
    openCreate() {
      this.form = this.emptyForm()
      this.editOpen = true
      this.$nextTick(() => {
        this.$refs.noticeForm && this.$refs.noticeForm.clearValidate()
      })
    },
    openEdit(row) {
      getNotice(row.noticeId).then(res => {
        const data = res.data || {}
        this.form = {
          noticeId: data.noticeId,
          title: data.title || '',
          kind: data.kind || 'system',
          target: data.target || 'all',
          summary: data.summary || '',
          content: data.content || ''
        }
        this.editOpen = true
        this.$nextTick(() => {
          this.$refs.noticeForm && this.$refs.noticeForm.clearValidate()
        })
      }).catch(() => {})
    },
    submit(state) {
      this.$refs.noticeForm.validate(valid => {
        if (!valid) return
        const data = { ...this.form, state: state }
        this.saving = true
        saveNotice(data).then(res => {
          this.$modal.msgSuccess(res.msg || '已保存')
          this.editOpen = false
          this.saving = false
          this.getList()
          this.getStats()
        }).catch(() => {
          this.saving = false
        })
      })
    },
    handlePublish(row) {
      this.$modal.confirm('发布后 APP 端消息中心即可看到「' + row.title + '」，确认发布？').then(() => {
        return publishNotice(row.noticeId)
      }).then(res => {
        this.$modal.msgSuccess(res.msg || '已发布')
        this.getList()
        this.getStats()
      }).catch(() => {})
    },
    handleOffline(row) {
      this.$modal.confirm('下线后 APP 端不再展示「' + row.title + '」，确认下线？').then(() => {
        return offlineNotice(row.noticeId)
      }).then(res => {
        this.$modal.msgSuccess(res.msg || '已下线')
        this.getList()
        this.getStats()
      }).catch(() => {})
    },
    handleDelete() {
      this.$modal.confirm('删除后不可恢复，确认删除「' + this.form.title + '」？').then(() => {
        return delNotice(this.form.noticeId)
      }).then(res => {
        this.$modal.msgSuccess(res.msg || '已删除')
        this.editOpen = false
        this.getList()
        this.getStats()
      }).catch(() => {})
    },
    openPreview(row) {
      this.preview = { ...row }
      this.previewOpen = true
    },
    exportRecords() {
      const header = ['通知标题', '类型', '推送对象', '状态', '阅读率', '发布时间']
      const lines = [header.join(',')]
      this.list.forEach(row => {
        lines.push([
          this.csv(row.title),
          this.csv(this.kindLabel(row.kind)),
          this.csv(this.targetLabel(row.target)),
          this.csv(this.stateLabel(row.state)),
          this.csv(this.readRateText(row.readRate)),
          this.csv(row.publishTime || '')
        ].join(','))
      })
      const blob = new Blob(['\ufeff' + lines.join('\r\n')], { type: 'text/csv;charset=utf-8' })
      const link = document.createElement('a')
      link.href = URL.createObjectURL(blob)
      link.download = '系统通知_' + this.parseTime(new Date(), '{y}{m}{d}') + '.csv'
      link.click()
      URL.revokeObjectURL(link.href)
    },
    csv(value) {
      return '"' + String(value === undefined || value === null ? '' : value).replace(/"/g, '""') + '"'
    }
  }
}
</script>

<style lang="scss" scoped>
.pn-page {
  padding-top: 20px;
}

.pn-tip {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  padding: 10px 14px;
  margin-bottom: 16px;
  border-radius: 10px;
  background: var(--brand-soft);
  color: #2a4a99;
  font-size: 12px;
  line-height: 1.7;

  i {
    font-size: 14px;
    color: var(--brand);
    margin-top: 2px;
  }

  b {
    color: var(--brand);
  }
}

.sort-note {
  font-size: 12px;
  color: var(--muted-light);
}

.notice-title {
  font-weight: 600;
}

.notice-summary {
  margin-top: 3px;
  max-width: 420px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cell-text {
  font-size: 13px;
  color: var(--text-sub);
}

.dot-chip {
  gap: 5px;

  .dot {
    width: 5px;
    height: 5px;
    border-radius: 50%;
    background: currentColor;
    display: inline-block;
  }
}

.total-text {
  font-size: 13px;
  color: var(--muted);
}

.pn-pager {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 18px 6px;
}

.kind-group {
  display: flex;
  flex-wrap: wrap;
}

.footer-del {
  float: left;
  line-height: 32px;
}

/* ---------------- APP 预览 ---------------- */
.phone {
  width: 300px;
  margin: 0 auto;
  border-radius: 22px;
  border: 6px solid #1c2333;
  background: #f7f8fb;
  overflow: hidden;
  position: relative;
}

.phone-status {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 6px 14px 2px;
  font-size: 10px;
  color: #4b5568;
}

.phone-icons {
  letter-spacing: 1px;
}

.phone-title {
  text-align: center;
  font-size: 13px;
  font-weight: 700;
  color: var(--text);
  padding: 8px 0 10px;
  border-bottom: 1px solid #e9edf5;
  background: #fff;
}

.phone-body {
  position: relative;
  height: 318px;
  padding: 10px;
  overflow: hidden;
}

.app-msg {
  background: #fff;
  border-radius: 10px;
  padding: 12px;
  margin-bottom: 8px;
  box-shadow: 0 1px 2px rgba(27, 36, 55, 0.05);

  &.is-ghost {
    opacity: 0.45;
  }
}

.app-msg-title {
  font-size: 12px;
  font-weight: 700;
  color: var(--text);
  line-height: 1.5;
}

.app-msg-text {
  font-size: 11px;
  color: var(--muted);
  line-height: 1.6;
  margin-top: 4px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.app-msg-time {
  font-size: 10px;
  color: var(--muted-light);
  margin-top: 6px;
}

.preview-note {
  margin-top: 12px;
  font-size: 11px;
  color: var(--muted);
  text-align: center;
  line-height: 1.6;
}
</style>
