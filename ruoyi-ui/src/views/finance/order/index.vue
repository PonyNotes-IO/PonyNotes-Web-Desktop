<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>订单管理</h2>
        <p>业务订单与售后</p>
      </div>
    </div>

    <div class="pn-card">
      <div class="pn-card-head">
        <div>
          <h3>订单管理</h3>
          <p>
            业务订单、状态变更与售后记录 · 共 {{ fmt(stats.total) }} 笔 · 已完成 {{ fmt(stats.completedTotal) }} · 成交 {{ money(stats.amountTotal) }}
            <span class="pn-updated">数据来源：af_user_subscriptions</span>
          </p>
        </div>
        <div class="pn-head-ops">
          <el-button size="mini" icon="el-icon-download" @click="handleExport">导出订单</el-button>
        </div>
      </div>

      <div class="pn-toolbar">
        <el-form :model="queryParams" ref="queryForm" size="small" :inline="true" v-show="showSearch" @submit.native.prevent>
          <el-form-item prop="keyword">
            <el-input
              v-model="queryParams.keyword"
              placeholder="搜索订单号 / 用户 / 套餐"
              clearable
              prefix-icon="el-icon-search"
              style="width: 230px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="status">
            <el-select v-model="queryParams.status" placeholder="全部状态" style="width: 130px" @change="handleQuery">
              <el-option label="全部状态" value="all" />
              <el-option label="已完成" value="completed" />
              <el-option label="已到期" value="expired" />
              <el-option label="已退款" value="refunded" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
            <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="pn-toolbar-spacer" />
        <span class="stat-inline">今日成交 <b>{{ money(stats.todayAmount) }}</b></span>
      </div>

      <el-table v-loading="loading" :data="list">
        <el-table-column label="订单号" min-width="150">
          <template slot-scope="scope">
            <span class="mono">{{ scope.row.orderNo }}</span>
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
        <el-table-column label="业务" min-width="150" show-overflow-tooltip>
          <template slot-scope="scope">
            <span class="pn-cell-strong">{{ scope.row.bizName }}</span>
          </template>
        </el-table-column>
        <el-table-column label="金额" width="120">
          <template slot-scope="scope">
            <span class="amount">{{ money(scope.row.amount) }}</span>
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
        <el-table-column label="操作" width="130" align="right">
          <template slot-scope="scope">
            <div class="pn-ops" style="justify-content: flex-end">
              <span class="pn-op" @click="openDetail(scope.row)">详情</span>
              <!-- 只有真的收过钱的订单才有售后：0 元（免费版）订单点退款会提示「退款金额 ¥0.00」，
                   还会给用户发「已退款」通知，容易被误读；要停免费版会员请到会员列表点「关闭会员」 -->
              <span v-if="scope.row.status === 'completed' && Number(scope.row.amount) > 0" class="pn-op is-danger" @click="openRefund(scope.row)">售后</span>
              <span v-else class="pn-op is-muted">—</span>
            </div>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">
            暂无订单
            <p>订单由 af_user_subscriptions 的订阅记录生成，可到「会员列表」手动开通</p>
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

    <!-- 订单详情 -->
    <el-dialog title="订单详情" :visible.sync="detailOpen" width="520px" append-to-body>
      <div class="detail-grid">
        <div class="detail-item">
          <span class="detail-label">订单号</span>
          <span class="detail-value mono">{{ current.orderNo }}</span>
        </div>
        <div class="detail-item">
          <span class="detail-label">用户</span>
          <span class="detail-value">{{ current.userName }}<i class="sub">{{ maskPhone(current.phone) }}</i></span>
        </div>
        <div class="detail-item">
          <span class="detail-label">业务</span>
          <span class="detail-value">{{ current.bizName }}</span>
        </div>
        <div class="detail-item">
          <span class="detail-label">金额</span>
          <span class="detail-value">{{ money(current.amount) }}</span>
        </div>
        <div class="detail-item">
          <span class="detail-label">状态</span>
          <span class="detail-value">
            <span class="pn-chip" :class="statusOf(current.status).cls">{{ statusOf(current.status).label }}</span>
          </span>
        </div>
        <div class="detail-item">
          <span class="detail-label">下单时间</span>
          <span class="detail-value">{{ current.createdAt || '—' }}</span>
        </div>
        <div class="detail-item">
          <span class="detail-label">生效日期</span>
          <span class="detail-value">{{ current.startDate || '—' }}</span>
        </div>
        <div class="detail-item">
          <span class="detail-label">到期日期</span>
          <span class="detail-value">
            {{ current.endDate || '—' }}
            <i v-if="current.status === 'completed'" class="sub">剩余 {{ fmt(current.daysLeft) }} 天</i>
          </span>
        </div>
        <div class="detail-item">
          <span class="detail-label">关闭时间</span>
          <span class="detail-value">{{ current.canceledAt || '—' }}</span>
        </div>
      </div>
      <div slot="footer">
        <el-button size="small" @click="detailOpen = false">关 闭</el-button>
      </div>
    </el-dialog>

    <!-- 售后 -->
    <el-dialog title="售后退款" :visible.sync="refundOpen" width="460px" append-to-body>
      <el-form label-width="86px" size="small">
        <el-form-item label="订单号">
          <span class="pn-cell-strong mono">{{ current.orderNo }}</span>
        </el-form-item>
        <el-form-item label="业务">
          <span class="pn-cell-strong">{{ current.bizName }}</span>
        </el-form-item>
        <el-form-item label="退款金额">
          <span class="pn-cell-strong">{{ money(current.amount) }}</span>
        </el-form-item>
        <el-form-item label="说明">
          <div class="form-tip">
            退款会把该订单对应的订阅置为「已关闭」，会员权益立即结束，并给用户发一条退款通知；
            之后可在会员列表重新开通。
          </div>
          <div class="form-tip is-warn">
            此处只做后台登记，不会调用微信 / 支付宝退款接口，请先在线下完成实际退款再点确认。
          </div>
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button size="small" @click="refundOpen = false">取 消</el-button>
        <el-button size="small" type="primary" :loading="saving" @click="submitRefund">确认退款</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { listOrders, getOrderStats, refundOrder } from '@/api/xmbj/finance'

export default {
  name: 'FinanceOrder',
  data() {
    return {
      loading: true,
      saving: false,
      showSearch: true,
      total: 0,
      list: [],
      stats: {},
      current: {},
      detailOpen: false,
      refundOpen: false,
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        keyword: '',
        status: 'all'
      }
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
      listOrders(this.queryParams).then(res => {
        this.list = res.rows || []
        this.total = res.total || 0
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    getStats() {
      getOrderStats({
        keyword: this.queryParams.keyword,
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
      this.queryParams.status = 'all'
      this.handleQuery()
    },
    openDetail(row) {
      this.current = row
      this.detailOpen = true
    },
    openRefund(row) {
      this.current = row
      this.refundOpen = true
    },
    submitRefund() {
      this.saving = true
      refundOrder(this.current.id).then(() => {
        this.saving = false
        this.refundOpen = false
        this.$modal.msgSuccess('已退款并关闭该会员')
        this.getList()
        this.getStats()
      }).catch(() => {
        this.saving = false
      })
    },
    handleExport() {
      const rows = [['订单号', '用户', '手机号', '业务', '金额', '状态', '下单时间', '生效日期', '到期日期']]
      this.list.forEach(r => {
        rows.push([
          r.orderNo,
          r.userName,
          r.phone || '',
          r.bizName,
          Number(r.amount || 0).toFixed(2),
          this.statusOf(r.status).label,
          r.createdAt || '',
          r.startDate || '',
          r.endDate || ''
        ])
      })
      const csv = rows.map(line => line.map(c => '"' + String(c).replace(/"/g, '""') + '"').join(',')).join('\r\n')
      const blob = new Blob(['\ufeff' + csv], { type: 'text/csv;charset=utf-8' })
      const url = URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url
      a.download = '订单_' + new Date().getTime() + '.csv'
      a.click()
      URL.revokeObjectURL(url)
      this.$modal.msgSuccess(`已导出当前页 ${this.list.length} 条`)
    },
    statusOf(status) {
      const map = {
        completed: { label: '已完成', cls: 'is-green' },
        expired: { label: '已到期', cls: 'is-gray' },
        refunded: { label: '已退款', cls: 'is-orange' }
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

.form-tip {
  font-size: 12px;
  line-height: 1.7;
  color: #77839a;

  /* 关键提醒：后台登记式退款不调支付渠道，必须显式告知，避免运营误以为钱已退 */
  &.is-warn {
    margin-top: 4px;
    color: #c26a00;
  }
}

.pn-op.is-danger {
  color: #e5484d;
}
</style>
