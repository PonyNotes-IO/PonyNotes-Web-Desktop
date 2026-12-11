<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>共享链接</h2>
        <p>分享记录、内容查看与撤回</p>
      </div>
    </div>

    <div class="pn-note">
      <i class="el-icon-link" />
      <span>
        手动撤回后链接立即失效，记录不删除，可在「撤回记录」追溯。已失效的链接不能恢复；
        要重新分享需另起一个名称（同一工作区内文档名唯一，同名会提示冲突）。
        「复制链接」得到的是网页阅读地址，任何浏览器直接打开即可看正文。
      </span>
    </div>

    <div class="pn-card">
      <div class="pn-card-head">
        <div>
          <h3>共享链接列表</h3>
          <p>
            共 {{ fmt(stats.total) }} 条分享记录 · 生效中 {{ fmt(stats.activeTotal) }} 条
            <span class="pn-updated">数据来源：af_published_collab</span>
          </p>
        </div>
        <div class="pn-head-ops">
          <el-button
            size="mini"
            :disabled="selected.length === 0"
            @click="handleBatchRevoke"
          >批量撤回{{ selected.length ? ' ' + selected.length : '' }}</el-button>
          <el-button size="mini" icon="el-icon-download" @click="handleExport">导出记录</el-button>
          <el-button size="mini" type="primary" icon="el-icon-plus" @click="openCreate">新建分享</el-button>
        </div>
      </div>

      <div class="pn-toolbar">
        <el-form :model="queryParams" size="small" :inline="true" @submit.native.prevent>
          <el-form-item prop="keyword">
            <el-input
              v-model="queryParams.keyword"
              placeholder="搜索分享人 / 文档名 / 链接"
              clearable
              prefix-icon="el-icon-search"
              style="width: 240px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="status">
            <el-select v-model="queryParams.status" placeholder="全部状态" style="width: 150px" @change="handleQuery">
              <el-option label="全部状态" value="all" />
              <el-option label="生效中" value="active" />
              <el-option label="已撤回" value="revoked" />
              <el-option label="已过期（暂无数据源）" value="expired" disabled />
              <el-option label="已删除（暂无数据源）" value="deleted" disabled />
            </el-select>
          </el-form-item>
          <el-form-item prop="scope">
            <el-select v-model="queryParams.scope" placeholder="全部分享范围" style="width: 170px" disabled>
              <el-option label="全部分享范围" value="all" />
              <el-option label="外部分享（暂无数据源）" value="external" />
              <el-option label="内部协作（暂无数据源）" value="internal" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
            <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="pn-toolbar-spacer" />
        <span class="sort-hint">按创建时间倒序</span>
      </div>

      <el-table v-loading="loading" :data="list" @selection-change="handleSelectionChange">
        <el-table-column type="selection" width="42" />
        <el-table-column label="分享人" min-width="150" show-overflow-tooltip>
          <template slot-scope="scope">
            <div class="cell-user">
              <div class="info">
                <span class="pn-cell-strong">{{ scope.row.ownerName }}</span>
                <span class="pn-cell-sub">{{ maskPhone(scope.row.phone) }}</span>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="文档名称" min-width="200" show-overflow-tooltip>
          <template slot-scope="scope">
            <span class="pn-link" @click="openDetail(scope.row)">{{ scope.row.publishName }}</span>
          </template>
        </el-table-column>
        <el-table-column label="分享范围 / 有效期 / 访问" min-width="180">
          <template slot-scope="scope">
            <span class="pn-na" title="测试库没有这几个字段，不做推导">未记录</span>
          </template>
        </el-table-column>
        <el-table-column label="最后访问" width="140">
          <template slot-scope="scope">
            <span class="pn-na">未记录</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="130">
          <template slot-scope="scope">
            <div class="cell-status">
              <span class="pn-chip" :class="statusOf(scope.row.status).cls">{{ statusOf(scope.row.status).label }}</span>
              <span v-if="scope.row.status === 'revoked'" class="pn-cell-sub">
                {{ scope.row.revokerName ? '后台·' + scope.row.revokerName : '用户自助' }}
              </span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="215" align="right">
          <template slot-scope="scope">
            <div class="pn-ops ops-nowrap" style="justify-content: flex-end">
              <span class="pn-op" @click="openDetail(scope.row)">查看内容</span>
              <span
                v-if="scope.row.status === 'active'"
                class="pn-op"
                @click="copyLink(scope.row)"
              >复制链接</span>
              <span v-else class="pn-op is-muted" title="链接已失效，不能再复制">复制链接</span>
              <span
                v-if="scope.row.status === 'active'"
                class="pn-op is-danger"
                @click="handleRevoke(scope.row)"
              >撤回</span>
              <span v-else class="pn-op is-muted">已撤回</span>
            </div>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">
            暂无分享记录
            <p>App 端发布分享后会写入 af_published_collab，也可点右上角「新建分享」手动创建</p>
          </div>
        </template>
      </el-table>

      <div class="pn-pager">
        <span class="total-text">共 {{ fmt(total) }} 条</span>
        <pagination
          v-show="total > 0"
          :total="total"
          :page.sync="queryParams.pageNum"
          :limit.sync="queryParams.pageSize"
          layout="sizes, prev, pager, next, jumper"
          @pagination="getList"
        />
      </div>
    </div>

    <!-- 查看内容 -->
    <el-dialog title="分享内容" :visible.sync="detailOpen" width="560px" append-to-body>
      <div class="detail-grid">
        <div class="detail-item is-full">
          <span class="detail-label">文档名称</span>
          <span class="detail-value pn-cell-strong">{{ current.publishName }}</span>
        </div>
        <div class="detail-item">
          <span class="detail-label">分享人</span>
          <span class="detail-value">
            {{ current.ownerName }}<i class="sub">{{ maskPhone(current.phone) }}</i>
          </span>
        </div>
        <div class="detail-item">
          <span class="detail-label">所属工作区</span>
          <span class="detail-value">{{ current.workspaceName || '—' }}</span>
        </div>
        <div class="detail-item">
          <span class="detail-label">链接号</span>
          <span class="detail-value mono">{{ current.linkNo }}</span>
        </div>
        <div class="detail-item">
          <span class="detail-label">状态</span>
          <span class="detail-value">
            <span class="pn-chip" :class="statusOf(current.status).cls">{{ statusOf(current.status).label }}</span>
          </span>
        </div>
        <div class="detail-item">
          <span class="detail-label">创建时间</span>
          <span class="detail-value">{{ current.createdAt || '—' }}</span>
        </div>
        <div class="detail-item">
          <span class="detail-label">撤回时间</span>
          <span class="detail-value">{{ current.unpublishedAt || '—' }}</span>
        </div>
        <div class="detail-item">
          <span class="detail-label">撤回人</span>
          <span class="detail-value">
            {{ current.revokerName || (current.status === 'revoked' ? '用户自助撤回（App 端）' : '—') }}
          </span>
        </div>
        <div class="detail-item">
          <span class="detail-label">内容大小</span>
          <span class="detail-value">{{ fmt(current.blobBytes) }} 字节</span>
        </div>
        <div class="detail-item">
          <span class="detail-label">允许评论 / 复制</span>
          <span class="detail-value">{{ current.commentsEnabled ? '允许评论' : '禁止评论' }} · {{ current.duplicateEnabled ? '允许复制' : '禁止复制' }}</span>
        </div>
      </div>
      <div class="content-tip">
        <i class="el-icon-info" />
        分享内容是 Yjs 协作格式的二进制（起始字节 {{ current.headHex || '—' }}），后台不解码正文。
        需要原文件请点下方「下载原始内容」。
      </div>
      <div slot="footer">
        <el-button size="small" @click="detailOpen = false">关 闭</el-button>
        <el-button
          size="small"
          type="primary"
          icon="el-icon-download"
          :disabled="!current.blobBytes"
          @click="handleDownload"
        >下载原始内容</el-button>
      </div>
    </el-dialog>

    <!-- 新建分享 -->
    <el-dialog title="新建分享" :visible.sync="createOpen" width="480px" append-to-body>
      <el-form ref="createForm" :model="form" :rules="rules" label-width="100px" size="small">
        <el-form-item label="文档名称" prop="publishName">
          <el-input v-model="form.publishName" placeholder="请输入文档名称" maxlength="80" show-word-limit />
        </el-form-item>
        <el-form-item label="所属工作区" prop="workspaceId">
          <el-select v-model="form.workspaceId" placeholder="请选择工作区" style="width: 100%">
            <el-option
              v-for="w in workspaces"
              :key="w.value"
              :label="w.label"
              :value="w.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="分享人" prop="publishedBy">
          <el-select v-model="form.publishedBy" placeholder="请选择分享人" style="width: 100%">
            <el-option
              v-for="u in users"
              :key="u.value"
              :label="u.label + (u.phone ? '（' + maskPhone(u.phone) + '）' : '')"
              :value="u.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="说明">
          <div class="form-tip">
            会在 af_published_collab 写入一条真实记录，内容为空（后台无法生成文档正文，请在 App 端编辑后再分享）。
            同一工作区内文档名称不能重复。
          </div>
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button size="small" @click="createOpen = false">取 消</el-button>
        <el-button size="small" type="primary" :loading="saving" @click="submitCreate">确 定</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { listShares, getShareStats, getShareDetail, downloadShareContent, revokeShare, batchRevokeShare, createShare, getShareOptions } from '@/api/xmbj/share'

export default {
  name: 'DocShareLink',
  data() {
    return {
      loading: true,
      saving: false,
      total: 0,
      list: [],
      stats: {},
      selected: [],
      current: {},
      detailOpen: false,
      createOpen: false,
      workspaces: [],
      users: [],
      form: {
        publishName: '',
        workspaceId: '',
        publishedBy: ''
      },
      rules: {
        publishName: [{ required: true, message: '请填写文档名称', trigger: 'blur' }],
        workspaceId: [{ required: true, message: '请选择工作区', trigger: 'change' }],
        publishedBy: [{ required: true, message: '请选择分享人', trigger: 'change' }]
      },
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        keyword: '',
        status: 'all',
        scope: 'all'
      }
    }
  },
  created() {
    if (this.$route.query.status) {
      this.queryParams.status = this.$route.query.status
    }
    this.getList()
    this.getStats()
    this.loadOptions()
  },
  methods: {
    fmt(n) {
      return n === undefined || n === null ? 0 : n
    },
    getList() {
      this.loading = true
      listShares(this.queryParams).then(res => {
        this.list = res.rows || []
        this.total = res.total || 0
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    getStats() {
      getShareStats({
        keyword: this.queryParams.keyword,
        status: this.queryParams.status
      }).then(res => {
        this.stats = res.data || {}
      }).catch(() => {})
    },
    loadOptions() {
      getShareOptions().then(res => {
        this.workspaces = res.workspaces || []
        this.users = res.users || []
      }).catch(() => {})
    },
    handleQuery() {
      this.queryParams.pageNum = 1
      this.getList()
      this.getStats()
    },
    resetQuery() {
      this.queryParams.keyword = ''
      this.queryParams.status = 'all'
      this.handleQuery()
    },
    handleSelectionChange(rows) {
      this.selected = rows || []
    },
    openDetail(row) {
      getShareDetail(row.workspaceId, row.viewId).then(res => {
        this.current = res.data || row
        this.detailOpen = true
      }).catch(() => {
        this.current = row
        this.detailOpen = true
      })
    },
    handleDownload() {
      downloadShareContent(this.current.workspaceId, this.current.viewId, this.current.publishName)
    },
    copyLink(row) {
      if (row.status !== 'active') {
        this.$modal.msgWarning('该分享已撤回，链接已失效，无法复制')
        return
      }
      const text = this.shareUrlOf(row)
      const done = () => this.$modal.msgSuccess('已复制分享链接，可直接在浏览器打开')
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(text).then(done).catch(() => this.fallbackCopy(text, done))
      } else {
        this.fallbackCopy(text, done)
      }
    },
    // 分享链接走后台自带的网页阅读页 /s/{workspaceId}/{viewId}，任何浏览器都能直接看正文。
    // 不要改回官网的 /share?workspaceId=..&viewId=..：那个页面只负责尝试唤起 App，
    // 浏览器里永远只有一句「笔记分享」，看不到内容。
    // 后台在 manager.xiaomabiji.com 时分享页在主站 www.xiaomabiji.com，故需换主域。
    shareBase() {
      const cfg = process.env.VUE_APP_SHARE_BASE
      if (cfg) return String(cfg).replace(/\/+$/, '')
      const { origin, hostname } = window.location
      if (/^manager\./i.test(hostname)) return origin.replace('//manager.', '//www.')
      return origin
    },
    shareUrlOf(row) {
      // 注意 shareBase 是方法，必须调用；漏掉括号会把函数源码拼进链接
      return this.shareBase() + '/s/' + row.workspaceId + '/' + row.viewId
    },
    fallbackCopy(text, done) {
      const el = document.createElement('textarea')
      el.value = text
      document.body.appendChild(el)
      el.select()
      try {
        document.execCommand('copy')
        done()
      } catch (e) {
        this.$modal.msgWarning('复制失败，请手动复制：' + text)
      }
      document.body.removeChild(el)
    },
    handleRevoke(row) {
      this.$modal.confirm('撤回后「' + row.publishName + '」的链接立即失效，记录会保留在撤回记录中，确定撤回？').then(() => {
        return revokeShare(row.workspaceId, row.viewId)
      }).then(() => {
        this.$modal.msgSuccess('已撤回')
        this.getList()
        this.getStats()
      }).catch(() => {})
    },
    handleBatchRevoke() {
      if (!this.selected.length) return
      const active = this.selected.filter(r => r.status === 'active')
      if (!active.length) {
        this.$modal.msgWarning('选中的记录都已撤回，无需重复操作')
        return
      }
      this.$modal.confirm('将撤回 ' + active.length + ' 条分享，链接立即失效且不可恢复，确定继续？').then(() => {
        const items = active.map(r => ({ workspaceId: r.workspaceId, viewId: r.viewId }))
        return batchRevokeShare(items)
      }).then(res => {
        this.$modal.msgSuccess(res.msg || '已批量撤回')
        this.getList()
        this.getStats()
      }).catch(() => {})
    },
    openCreate() {
      this.form = { publishName: '', workspaceId: '', publishedBy: '' }
      this.createOpen = true
      this.$nextTick(() => {
        if (this.$refs.createForm) this.$refs.createForm.clearValidate()
      })
    },
    submitCreate() {
      this.$refs.createForm.validate(valid => {
        if (!valid) return
        this.saving = true
        createShare({
          publishName: this.form.publishName,
          workspaceId: this.form.workspaceId,
          publishedBy: this.form.publishedBy
        }).then(res => {
          this.saving = false
          this.createOpen = false
          const no = res.linkNo ? '（链接号 ' + res.linkNo + '）' : ''
          this.$modal.msgSuccess('分享已创建' + no + '，内容为空，需在 App 端编辑')
          this.handleQuery()
        }).catch(() => {
          this.saving = false
        })
      })
    },
    handleExport() {
      const rows = [['分享人', '手机号', '文档名称', '分享地址', '状态', '撤回人', '创建时间', '撤回时间', '内容大小(字节)', '所属工作区']]
      this.list.forEach(r => {
        rows.push([
          r.ownerName,
          r.phone || '',
          r.publishName,
          r.status === 'active' ? this.shareUrlOf(r) : '',
          this.statusOf(r.status).label,
          r.status === 'revoked' ? (r.revokerName ? '后台·' + r.revokerName : '用户自助') : '',
          r.createdAt || '',
          r.unpublishedAt || '',
          this.fmt(r.blobBytes),
          r.workspaceName || ''
        ])
      })
      const csv = rows.map(line => line.map(c => '"' + String(c).replace(/"/g, '""') + '"').join(',')).join('\r\n')
      const blob = new Blob(['\ufeff' + csv], { type: 'text/csv;charset=utf-8' })
      const url = URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url
      a.download = '共享链接_' + new Date().getTime() + '.csv'
      a.click()
      URL.revokeObjectURL(url)
      this.$modal.msgSuccess(`已导出当前页 ${this.list.length} 条`)
    },
    statusOf(status) {
      const map = {
        active: { label: '生效中', cls: 'is-green' },
        revoked: { label: '已撤回', cls: 'is-orange' },
        expired: { label: '已过期', cls: 'is-gray' },
        deleted: { label: '已删除', cls: 'is-gray' }
      }
      return map[status] || { label: status || '—', cls: 'is-gray' }
    },
    maskPhone(phone) {
      if (!phone) return '未绑定手机号'
      const p = String(phone)
      if (p.length < 7) return p
      return p.slice(0, 3) + '****' + p.slice(-4)
    }
  }
}
</script>

<style lang="scss" scoped>
.pn-page {
  padding-top: 20px;
}

.pn-updated {
  margin-left: 10px;
}

.pn-note {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  margin-bottom: 16px;
  padding: 12px 16px;
  border-radius: 10px;
  background: rgba(47, 107, 255, 0.06);
  border: 1px solid rgba(47, 107, 255, 0.14);
  font-size: 13px;
  line-height: 1.7;
  color: #445c8a;

  i {
    color: #2f6bff;
    font-size: 15px;
    margin-top: 2px;
  }
}

.sort-hint {
  font-size: 12px;
  color: var(--muted);
}

.mono {
  font-family: Consolas, Monaco, 'Courier New', monospace;
  font-size: 12px;
  color: var(--text);
}

.cell-user .info {
  display: flex;
  flex-direction: column;
  line-height: 1.45;
  min-width: 0;
}

.pn-link {
  color: #2f6bff;
  cursor: pointer;

  &:hover {
    text-decoration: underline;
  }
}

.pn-na {
  color: #a8b2c4;
  font-size: 12px;
}

.cell-status {
  display: flex;
  flex-direction: column;
  gap: 3px;
  line-height: 1.4;
}

.ops-nowrap {
  white-space: nowrap;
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

  ::v-deep .pagination-container {
    margin-top: 0;
  }
}

.detail-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px 20px;
}

.detail-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;

  &.is-full {
    grid-column: 1 / -1;
  }
}

.detail-label {
  font-size: 12px;
  color: var(--muted);
}

.detail-value {
  font-size: 13px;
  color: var(--text);
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  word-break: break-all;

  .sub {
    font-style: normal;
    font-size: 11px;
    color: var(--muted);
  }
}

.content-tip {
  display: flex;
  gap: 6px;
  margin-top: 18px;
  padding: 10px 12px;
  border-radius: 8px;
  background: rgba(47, 107, 255, 0.06);
  border: 1px solid rgba(47, 107, 255, 0.14);
  font-size: 12px;
  line-height: 1.7;
  color: #445c8a;

  i {
    margin-top: 2px;
    color: #2f6bff;
  }
}

.form-tip {
  font-size: 12px;
  line-height: 1.7;
  color: #77839a;
}

.pn-op.is-danger {
  color: #e5484d;
}
</style>
