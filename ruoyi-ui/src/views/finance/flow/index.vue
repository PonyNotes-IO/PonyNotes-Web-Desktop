<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>资金流水</h2>
        <p>余额变动明细</p>
      </div>
    </div>

    <div class="pn-card">
      <div class="pn-card-head">
        <div>
          <h3>资金流水</h3>
          <p>
            充值、消费、退款、赠送的每笔余额变动 · 共 {{ fmt(stats.total) }} 条
            <span v-if="stats.sourceLabel" class="pn-updated">数据来源：{{ stats.sourceLabel }}</span>
          </p>
        </div>
        <div class="pn-head-ops">
          <el-button size="mini" icon="el-icon-download" @click="handleExport">导出流水</el-button>
        </div>
      </div>

      <div class="pn-toolbar">
        <el-form :model="queryParams" ref="queryForm" size="small" :inline="true" v-show="showSearch" @submit.native.prevent>
          <el-form-item prop="keyword">
            <el-input
              v-model="queryParams.keyword"
              placeholder="搜索用户 / 备注"
              clearable
              prefix-icon="el-icon-search"
              style="width: 220px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="flowType">
            <el-select v-model="queryParams.flowType" placeholder="全部类型" style="width: 140px" @change="handleQuery">
              <el-option label="全部类型" value="all" />
              <el-option label="充值" value="recharge" />
              <el-option label="消费" value="consume" />
              <el-option label="退款" value="refund" />
              <el-option label="开通会员" value="membership" />
              <el-option label="赠送" value="gift" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
            <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="pn-toolbar-spacer" />
        <span class="stat-inline">
          今日收入 <b class="is-in">{{ money(stats.todayIncome) }}</b>
          <i class="dot">·</i>
          支出 <b class="is-out">{{ money(Math.abs(stats.todayExpense || 0)) }}</b>
        </span>
      </div>

      <el-table v-loading="loading" :data="list">
        <el-table-column label="时间" width="160">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ scope.row.createdAt || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="用户" min-width="180" show-overflow-tooltip>
          <template slot-scope="scope">
            <div class="cell-user">
              <div class="info">
                <span class="pn-cell-strong">{{ scope.row.userName }}</span>
                <span class="pn-cell-sub">{{ maskPhone(scope.row.phone) }}</span>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="110">
          <template slot-scope="scope">
            <span class="pn-chip" :class="typeOf(scope.row.flowType).cls">{{ typeOf(scope.row.flowType).label }}</span>
          </template>
        </el-table-column>
        <el-table-column label="金额" width="130">
          <template slot-scope="scope">
            <span class="amount" :class="Number(scope.row.amount) >= 0 ? 'is-in' : 'is-out'">
              {{ signed(scope.row.amount) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="变动后余额" width="130">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ scope.row.balance === null || scope.row.balance === undefined ? '—' : money(scope.row.balance) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="备注" min-width="240" show-overflow-tooltip>
          <template slot-scope="scope">
            <span class="remark">{{ scope.row.remark || '—' }}</span>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">
            暂无资金流水
            <p v-if="queryParams.flowType && queryParams.flowType !== 'all'">
              当前类型下没有记录。数据由订阅记录推导时只有「充值 / 开通会员 / 退款」，消费、赠送要等 af_wallet_flow 接上才有
            </p>
            <p v-else>
              af_wallet_flow 表已就绪（当前 {{ fmt(stats.realRows) }} 行），接入后充值、消费、退款、赠送自动写入
            </p>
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
import { listFlows, getFlowStats } from '@/api/xmbj/finance'

export default {
  name: 'FinanceFlow',
  data() {
    return {
      loading: true,
      showSearch: true,
      total: 0,
      list: [],
      stats: {},
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        keyword: '',
        flowType: 'all'
      }
    }
  },
  created() {
    if (this.$route.query.flowType) {
      this.queryParams.flowType = this.$route.query.flowType
    }
    this.getList()
    this.getStats()
  },
  methods: {
    fmt(n) {
      return n === undefined || n === null ? 0 : n
    },
    money(v) {
      const n = Number(v || 0)
      return '¥' + n.toFixed(2).replace(/\B(?=(\d{3})+(?!\d))/g, ',')
    },
    signed(v) {
      const n = Number(v || 0)
      const sign = n >= 0 ? '+' : '-'
      return sign + '¥' + Math.abs(n).toFixed(2).replace(/\B(?=(\d{3})+(?!\d))/g, ',')
    },
    getList() {
      this.loading = true
      listFlows(this.queryParams).then(res => {
        this.list = res.rows || []
        this.total = res.total || 0
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    getStats() {
      getFlowStats({
        keyword: this.queryParams.keyword,
        flowType: this.queryParams.flowType
      }).then(res => {
        this.stats = res.data || {}
      }).catch(() => {})
    },
    handleQuery() {
      this.queryParams.pageNum = 1
      this.getList()
      this.getStats()
    },
    resetQuery() {
      this.queryParams.keyword = ''
      this.queryParams.flowType = 'all'
      this.handleQuery()
    },
    handleExport() {
      const rows = [['时间', '用户', '手机号', '类型', '金额', '变动后余额', '单号', '备注']]
      this.list.forEach(r => {
        rows.push([
          r.createdAt || '',
          r.userName,
          r.phone || '',
          this.typeOf(r.flowType).label,
          Number(r.amount || 0).toFixed(2),
          r.balance === null || r.balance === undefined ? '' : Number(r.balance).toFixed(2),
          r.refNo || '',
          r.remark || ''
        ])
      })
      const csv = rows.map(line => line.map(c => '"' + String(c).replace(/"/g, '""') + '"').join(',')).join('\r\n')
      const blob = new Blob(['\ufeff' + csv], { type: 'text/csv;charset=utf-8' })
      const url = URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url
      a.download = '资金流水_' + new Date().getTime() + '.csv'
      a.click()
      URL.revokeObjectURL(url)
      this.$modal.msgSuccess(`已导出当前页 ${this.list.length} 条`)
    },
    typeOf(type) {
      const map = {
        recharge: { label: '充值', cls: 'is-green' },
        consume: { label: '消费', cls: 'is-blue' },
        refund: { label: '退款', cls: 'is-orange' },
        membership: { label: '开通会员', cls: 'is-blue' },
        gift: { label: '赠送', cls: 'is-gray' }
      }
      return map[type] || { label: type || '—', cls: 'is-gray' }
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

.cell-user .info {
  display: flex;
  flex-direction: column;
  line-height: 1.45;
  min-width: 0;
}

.amount {
  font-weight: 600;

  &.is-in {
    color: #16a34a;
  }

  &.is-out {
    color: #e5484d;
  }
}

.remark {
  font-size: 12px;
  color: var(--muted);
}

.stat-inline {
  font-size: 12px;
  color: var(--muted);

  b {
    font-weight: 600;
    margin-left: 4px;
  }

  .is-in {
    color: #16a34a;
  }

  .is-out {
    color: #e5484d;
  }

  .dot {
    font-style: normal;
    margin: 0 6px;
    color: var(--line);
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

  ::v-deep .pagination-container {
    margin-top: 0;
  }
}
</style>
