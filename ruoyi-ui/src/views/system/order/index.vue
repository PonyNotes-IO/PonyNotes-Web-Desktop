<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>订单管理</h2>
        <p>微信、支付宝与 Apple 内购的全部交易流水</p>
      </div>
      <div class="pn-ops">
        <el-button
          size="mini"
          icon="el-icon-download"
          @click="handleExport"
        >导出</el-button>
      </div>
    </div>

    <div class="pn-kpi-grid">
      <div class="pn-kpi">
        <div class="pn-kpi-label">订单总数</div>
        <div class="pn-kpi-val">{{ stats.orderTotal || 0 }}<small>笔</small></div>
        <div class="pn-kpi-trend">失败 {{ stats.failedCount || 0 }} 笔</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">已支付</div>
        <div class="pn-kpi-val">{{ stats.paidCount || 0 }}<small>笔</small></div>
        <div class="pn-kpi-trend">支付成功率 {{ payRate }}%</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">成交金额</div>
        <div class="pn-kpi-val">{{ money(stats.paidAmount) }}<small>元</small></div>
        <div class="pn-kpi-trend">仅统计已支付订单</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">待支付</div>
        <div class="pn-kpi-val">{{ stats.pendingCount || 0 }}<small>笔</small></div>
        <div class="pn-kpi-trend">超时未付会自动关闭</div>
      </div>
    </div>

    <div class="pn-card">
      <div class="pn-toolbar">
        <el-form :model="queryParams" ref="queryForm" size="small" :inline="true" v-show="showSearch" @submit.native.prevent>
          <el-form-item prop="orderNo">
            <el-input
              v-model="queryParams.orderNo"
              placeholder="订单编号"
              clearable
              style="width: 190px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="userInfo">
            <el-input
              v-model="queryParams.userInfo"
              placeholder="用户标识"
              clearable
              style="width: 160px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="paymentType">
            <el-select v-model="queryParams.paymentType" placeholder="支付方式" clearable style="width: 130px">
              <el-option label="微信" value="wechat" />
              <el-option label="支付宝" value="alipay" />
              <el-option label="Apple 内购" value="apple" />
            </el-select>
          </el-form-item>
          <el-form-item prop="status">
            <el-select v-model="queryParams.status" placeholder="订单状态" clearable style="width: 130px">
              <el-option label="待支付" value="pending" />
              <el-option label="已支付" value="success" />
              <el-option label="失败" value="failed" />
              <el-option label="已退款" value="refunded" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-date-picker
              v-model="dateRange"
              size="small"
              style="width: 240px"
              value-format="yyyy-MM-dd"
              type="daterange"
              range-separator="-"
              start-placeholder="开始日期"
              end-placeholder="结束日期"
            />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
            <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="pn-toolbar-spacer" />
        <right-toolbar :showSearch.sync="showSearch" @queryTable="getList" />
      </div>

      <el-table v-loading="loading" :data="orderList">
        <el-table-column label="订单" min-width="230">
          <template slot-scope="scope">
            <div class="pn-cell-strong">{{ scope.row.orderNo }}</div>
            <div class="pn-cell-sub">{{ scope.row.productName || '未标注商品' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="用户" width="150" show-overflow-tooltip>
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ scope.row.userInfo || scope.row.userId || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="金额" width="110" align="right">
          <template slot-scope="scope">
            <span class="pn-cell-strong">¥{{ money(scope.row.amount) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="支付方式" width="120">
          <template slot-scope="scope">
            <span class="pn-chip" :class="payChip(scope.row.paymentType)">{{ payText(scope.row.paymentType) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template slot-scope="scope">
            <span class="pn-chip" :class="statusChip(scope.row.status)">{{ statusText(scope.row.status) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="170">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ parseTime(scope.row.createTime) || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="支付时间" width="170">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ parseTime(scope.row.payTime) || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="90" align="right">
          <template slot-scope="scope">
            <div class="pn-ops" style="justify-content: flex-end">
              <span class="pn-op" @click="handleDetail(scope.row)">详情</span>
            </div>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">暂无订单记录</div>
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

    <!-- 订单详情抽屉 -->
    <el-drawer title="订单详情" :visible.sync="detailOpen" direction="rtl" size="560px" append-to-body>
      <div class="pn-detail">
        <div class="pn-detail-title">{{ detail.orderNo }}</div>
        <div class="pn-detail-meta">
          <span>{{ detail.productName || '未标注商品' }}</span>
          <span class="dot">·</span>
          <span>{{ parseTime(detail.createTime) || '—' }}</span>
        </div>

        <div class="pn-detail-chips">
          <span class="pn-chip" :class="statusChip(detail.status)">{{ statusText(detail.status) }}</span>
          <span class="pn-chip" :class="payChip(detail.paymentType)">{{ payText(detail.paymentType) }}</span>
          <span class="pn-chip is-blue">¥{{ money(detail.amount) }}</span>
        </div>

        <div class="pn-detail-block">
          <div class="pn-detail-label">用户</div>
          <div class="pn-detail-value">{{ detail.userInfo || detail.userId || '—' }}</div>
        </div>
        <div class="pn-detail-block">
          <div class="pn-detail-label">支付时间</div>
          <div class="pn-detail-value">{{ parseTime(detail.payTime) || '未支付' }}</div>
        </div>
        <div class="pn-detail-block" v-if="detail.appleTransactionId || detail.appleProductId">
          <div class="pn-detail-label">Apple 内购信息</div>
          <div class="pn-detail-value">
            商品 {{ detail.appleProductId || '—' }}<br />
            交易号 {{ detail.appleTransactionId || '—' }}<br />
            原始交易号 {{ detail.originalTransactionId || '—' }}
          </div>
        </div>
        <div class="pn-detail-block" v-if="detail.planId || detail.addonId || detail.quantity">
          <div class="pn-detail-label">订阅关联</div>
          <div class="pn-detail-value">
            套餐 {{ detail.planId || '—' }} · 补充包 {{ detail.addonId || '—' }} · 数量 {{ detail.quantity || 1 }}
          </div>
        </div>
        <div class="pn-detail-block" v-if="detail.qrCodeUrl">
          <div class="pn-detail-label">支付二维码</div>
          <div class="pn-detail-value" style="word-break: break-all">{{ detail.qrCodeUrl }}</div>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<script>
import { listOrder, getOrderStats } from "@/api/system/order"

export default {
  name: "Order",
  data() {
    return {
      loading: true,
      showSearch: true,
      total: 0,
      orderList: [],
      stats: {},
      dateRange: [],
      detailOpen: false,
      detail: {},
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        orderNo: null,
        userInfo: null,
        paymentType: null,
        status: null
      }
    }
  },
  computed: {
    payRate() {
      const total = Number(this.stats.orderTotal) || 0
      const paid = Number(this.stats.paidCount) || 0
      if (!total) return 0
      return Math.round((paid / total) * 100)
    }
  },
  created() {
    this.getList()
    this.getStats()
  },
  methods: {
    getList() {
      this.loading = true
      listOrder(this.addDateRange(this.queryParams, this.dateRange)).then(response => {
        this.orderList = response.rows
        this.total = response.total
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    getStats() {
      getOrderStats().then(response => {
        this.stats = response.data || {}
      }).catch(() => {})
    },
    handleDetail(row) {
      this.detail = row
      this.detailOpen = true
    },
    money(value) {
      const n = Number(value)
      if (!n) return '0.00'
      return n.toFixed(2)
    },
    payText(type) {
      const map = { wechat: '微信', alipay: '支付宝', apple: 'Apple 内购', wxpay: '微信' }
      return map[type] || type || '未知'
    },
    payChip(type) {
      if (type === 'wechat' || type === 'wxpay') return 'is-green'
      if (type === 'alipay') return 'is-blue'
      if (type === 'apple') return 'is-gray'
      return 'is-gray'
    },
    statusText(status) {
      const map = { pending: '待支付', success: '已支付', failed: '失败', refunded: '已退款', closed: '已关闭' }
      return map[status] || status || '未知'
    },
    statusChip(status) {
      if (status === 'success') return 'is-green'
      if (status === 'pending') return 'is-orange'
      if (status === 'failed') return 'is-red'
      return 'is-gray'
    },
    handleQuery() {
      this.queryParams.pageNum = 1
      this.getList()
    },
    resetQuery() {
      this.dateRange = []
      this.resetForm("queryForm")
      this.handleQuery()
    },
    handleExport() {
      this.download('system/payment/export', {
        ...this.addDateRange(this.queryParams, this.dateRange)
      }, `order_${new Date().getTime()}.xlsx`)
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
</style>
