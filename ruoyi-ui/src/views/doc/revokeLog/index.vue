<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>撤回记录</h2>
        <p>记录 App 和后台的每次撤回。重新发布后，原撤回记录仍保留。</p>
      </div>
    </div>

    <div class="pn-card">
      <div class="pn-card-head">
        <div>
          <h3>撤回记录</h3>
          <p>
            共 {{ fmt(stats.total) }} 条 · App 撤回 {{ fmt(stats.selfRevoked) }} 条 · 后台撤回 {{ fmt(stats.adminRevoked) }} 条
          </p>
        </div>
        <div class="pn-head-ops">
          <el-button size="mini" icon="el-icon-download" @click="handleExport">导出记录</el-button>
        </div>
      </div>

      <el-table v-loading="loading" :data="list">
        <el-table-column label="撤回时间" width="150">
          <template slot-scope="scope">
            <span class="mono">{{ scope.row.revokedAt }}</span>
          </template>
        </el-table-column>
        <el-table-column label="撤回人" min-width="150" show-overflow-tooltip>
          <template slot-scope="scope">
            <div class="cell-user">
              <div class="info">
                <span class="pn-cell-strong">
                  {{ scope.row.revokerName || scope.row.operatorName || '未记录' }}
                  <span class="pn-chip is-gray tag-inline">{{ scope.row.revokerName ? '后台' : 'App' }}</span>
                </span>
                <span class="pn-cell-sub">分享人：{{ scope.row.sharerName }}{{ scope.row.phone ? '（' + maskPhone(scope.row.phone) + '）' : '' }}</span>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="文档名称" min-width="200" show-overflow-tooltip>
          <template slot-scope="scope">
            <span class="pn-cell-strong">{{ scope.row.publishName }}</span>
          </template>
        </el-table-column>
        <el-table-column label="撤回原因" width="130">
          <template slot-scope="scope">
            <span class="pn-chip is-gray">未记录</span>
          </template>
        </el-table-column>
        <el-table-column label="撤回前访问" width="120">
          <template slot-scope="scope">
            <span class="pn-na">未记录</span>
          </template>
        </el-table-column>
        <el-table-column label="原链接号" width="130">
          <template slot-scope="scope">
            <span class="mono">{{ scope.row.linkNo }}</span>
          </template>
        </el-table-column>
        <el-table-column label="说明" min-width="200">
          <template slot-scope="scope">
            <span class="pn-desc-text">撤回时链接失效，当前状态见「共享链接」</span>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">
            暂无撤回记录
            <p>在 App 或后台撤回分享后，可在这里查看记录</p>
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
  </div>
</template>

<script>
import { listRevocations, getRevokeStats } from '@/api/xmbj/share'

export default {
  name: 'DocRevokeLog',
  data() {
    return {
      loading: true,
      total: 0,
      list: [],
      stats: {},
      queryParams: {
        pageNum: 1,
        pageSize: 10
      }
    }
  },
  created() {
    this.getList()
    this.getStats()
  },
  methods: {
    fmt(n) {
      return n === undefined || n === null ? 0 : n
    },
    getList() {
      this.loading = true
      listRevocations(this.queryParams).then(res => {
        this.list = res.rows || []
        this.total = res.total || 0
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    getStats() {
      getRevokeStats().then(res => {
        this.stats = res.data || {}
      }).catch(() => {})
    },
    handleExport() {
      const rows = [['撤回时间', '撤回人', '撤回来源', '分享人', '手机号', '文档名称', '撤回原因', '撤回前访问', '原链接号', '说明']]
      this.list.forEach(r => {
        rows.push([
          r.revokedAt || '',
          r.revokerName || r.operatorName || '未记录',
          r.revokerName ? '后台' : 'App',
          r.sharerName || '',
          r.phone || '',
          r.publishName,
          '未记录',
          '未记录',
          r.linkNo || '',
          '撤回时链接失效，当前状态见「共享链接」'
        ])
      })
      const csv = rows.map(line => line.map(c => '"' + String(c).replace(/"/g, '""') + '"').join(',')).join('\r\n')
      const blob = new Blob(['\ufeff' + csv], { type: 'text/csv;charset=utf-8' })
      const url = URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url
      a.download = '撤回记录_' + new Date().getTime() + '.csv'
      a.click()
      URL.revokeObjectURL(url)
      this.$modal.msgSuccess(`已导出当前页 ${this.list.length} 条`)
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

.pn-na {
  color: #a8b2c4;
  font-size: 12px;
}

.pn-desc-text {
  font-size: 12px;
  color: #77839a;
}

.tag-inline {
  margin-left: 4px;
  padding: 0 5px;
  line-height: 16px;
  font-size: 11px;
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
</style>
