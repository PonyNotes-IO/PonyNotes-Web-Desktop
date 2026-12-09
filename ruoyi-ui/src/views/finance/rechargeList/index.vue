<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>充值列表</h2>
        <p>充值订单、支付渠道、到账状态与退款</p>
      </div>
    </div>

    <div class="pn-card">
      <div class="pn-card-head">
        <div>
          <h3>充值列表</h3>
          <p>
            充值订单、支付渠道、到账状态与退款 · 共 {{ fmt(stats.total) }} 条 · 已到账 {{ fmt(stats.paidTotal) }} · 累计 {{ money(stats.amountTotal) }}
            <span v-if="stats.sourceLabel" class="pn-updated">数据来源：{{ stats.sourceLabel }}</span>
          </p>
        </div>
        <div class="pn-head-ops">
          <el-button size="mini" icon="el-icon-download" @click="handleExport">导出对账</el-button>
        </div>
      </div>

      <div class="pn-toolbar">
        <el-form :model="queryParams" ref="queryForm" size="small" :inline="true" v-show="showSearch" @submit.native.prevent>
          <el-form-item prop="keyword">
            <el-input
              v-model="queryParams.keyword"
              placeholder="搜索订单号 / 用户"
              clearable
              prefix-icon="el-icon-search"
              style="width: 220px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="channel">
            <el-select v-model="queryParams.channel" placeholder="全部渠道" style="width: 130px" @change="handleQuery">
              <el-option label="全部渠道" value="all" />
              <el-option v-for="c in channelOptions" :key="c.value" :label="c.label" :value="c.value" />
            </el-select>
          </el-form-item>
          <el-form-item prop="status">
            <el-select v-model="queryParams.status" placeholder="全部状态" style="width: 130px" @change="handleQuery">
              <el-option label="全部状态" value="all" />
              <el-option label="已到账" value="paid" />
              <el-option label="待支付" value="pending" />
              <el-option label="已退款" value="refunded" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
            <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="pn-toolbar-spacer" />
        <span class="stat-inline">今日实收 <b>{{ money(stats.todayAmount) }}</b></span>
      </div>

      <el-table v-loading="loading" :data="list">
        <el-table-column label="订单号" min-width="150">
          <template slot-scope="scope">
            <span class="mono">{{ scope.row.rechargeNo }}</span>
          </template>
        </el-table-column>
        <el-table-column label="用户" min-width="170" show-overflow-tooltip>
          <template slot-scope="scope">
            <div class="cell-user">
              <div class="info">
                <span class="pn-cell-strong">{{ scope.row.userName }}</span>
                <span class="pn-cell-sub">{{ maskPhone(scope.row.phone) }}</span>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="充值金额" width="130">
          <template slot-scope="scope">
            <span class="amount">{{ money(scope.row.amount) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="支付渠道" width="120">
          <template slot-scope="scope">
            <span class="pn-chip" :class="channelOf(scope.row.channel).cls">{{ channelOf(scope.row.channel).label }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template slot-scope="scope">
            <span class="pn-chip" :class="statusOf(scope.row.status).cls">{{ statusOf(scope.row.status).label }}</span>
          </template>
        </el-table-column>
        <el-table-column label="下单时间" width="150">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ scope.row.createdAt || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="到账时间" width="150">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ scope.row.paidAt || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100" align="right">
          <template slot-scope="scope">
            <div class="pn-ops" style="justify-content: flex-end">
              <span v-if="scope.row.status === 'paid' && scope.row.subId && scope.row.refundable" class="pn-op is-danger" @click="handleRefund(scope.row)">退款</span>
              <span v-else class="pn-op is-muted">—</span>
            </div>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">
            暂无充值记录
            <p>af_recharge_order 表已就绪（当前 {{ fmt(stats.realRows) }} 行），App 端支付回调接入后自动写入</p>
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
import { listRecharges, getRechargeStats, refundOrder } from '@/api/xmbj/finance'

export default {
  name: 'FinanceRechargeList',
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
        channel: 'all',
        status: 'all'
      },
      channelOptions: [
        { label: '未记录', value: 'unrecorded' },
        { label: '微信支付', value: 'wechat' },
        { label: '支付宝', value: 'alipay' },
        { label: '抖音支付', value: 'douyin' },
        { label: 'Apple 内购', value: 'apple' }
      ]
    }
  },
  created() {
    if (this.$route.query.status) {
      this.queryParams.status = this.$route.query.status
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
    getList() {
      this.loading = true
      listRecharges(this.queryParams).then(res => {
        this.list = res.rows || []
        this.total = res.total || 0
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    getStats() {
      getRechargeStats({
        keyword: this.queryParams.keyword,
        channel: this.queryParams.channel,
        status: this.queryParams.status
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
      this.queryParams.channel = 'all'
      this.queryParams.status = 'all'
      this.handleQuery()
    },
    handleRefund(row) {
      this.$modal.confirm(`确认对订单「${row.rechargeNo}」退款？退款会同时关闭该用户对应的会员订阅，并给用户发一条退款通知。仅做后台登记，不会调用支付渠道退款接口。`).then(() => {
        return refundOrder(row.subId)
      }).then(() => {
        this.$modal.msgSuccess('已退款并关闭会员')
        this.getList()
        this.getStats()
      }).catch(() => {})
    },
    handleExport() {
      const rows = [['订单号', '用户', '手机号', '充值金额', '支付渠道', '状态', '下单时间', '到账时间']]
      this.list.forEach(r => {
        rows.push([
          r.rechargeNo,
          r.userName,
          r.phone || '',
          Number(r.amount || 0).toFixed(2),
          this.channelOf(r.channel).label,
          this.statusOf(r.status).label,
          r.createdAt || '',
          r.paidAt || ''
        ])
      })
      const csv = rows.map(line => line.map(c => '"' + String(c).replace(/"/g, '""') + '"').join(',')).join('\r\n')
      const blob = new Blob(['\ufeff' + csv], { type: 'text/csv;charset=utf-8' })
      const url = URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url
      a.download = '充值对账单_' + new Date().getTime() + '.csv'
      a.click()
      URL.revokeObjectURL(url)
      this.$modal.msgSuccess(`已导出当前页 ${this.list.length} 条`)
    },
    channelOf(channel) {
      const map = {
        unrecorded: { label: '未记录', cls: 'is-gray' },
        wechat: { label: '微信支付', cls: 'is-green' },
        alipay: { label: '支付宝', cls: 'is-blue' },
        douyin: { label: '抖音支付', cls: 'is-orange' },
        apple: { label: 'Apple 内购', cls: 'is-gray' }
      }
      return map[channel] || { label: channel || '—', cls: 'is-gray' }
    },
    statusOf(status) {
      const map = {
        paid: { label: '已到账', cls: 'is-green' },
        pending: { label: '待支付', cls: 'is-orange' },
        refunded: { label: '已退款', cls: 'is-red' },
        closed: { label: '已关闭', cls: 'is-gray' }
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

.amount {
  font-weight: 600;
  color: var(--text);
}

.stat-inline {
  font-size: 12px;
  color: var(--muted);

  b {
    color: var(--text);
    font-weight: 600;
    margin-left: 4px;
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
