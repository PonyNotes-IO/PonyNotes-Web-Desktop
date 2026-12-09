<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>在线用户</h2>
        <p>当前持有有效登录态的会话，强退后该用户需要重新登录</p>
      </div>
      <div class="pn-ops">
        <el-button
          size="mini"
          icon="el-icon-refresh"
          @click="getList"
        >刷新</el-button>
        <el-button
          size="mini"
          type="danger"
          plain
          icon="el-icon-switch-button"
          :disabled="multiple"
          @click="handleBatchForceLogout"
          v-hasPermi="['monitor:online:batchLogout']"
        >批量强退</el-button>
      </div>
    </div>

    <div class="pn-kpi-grid">
      <div class="pn-kpi">
        <div class="pn-kpi-label">在线会话</div>
        <div class="pn-kpi-val">{{ total }}<small>个</small></div>
        <div class="pn-kpi-trend">同一账号多端登录会各计一次</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">独立账号</div>
        <div class="pn-kpi-val">{{ userCount }}<small>人</small></div>
        <div class="pn-kpi-trend">去重后的登录人数</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">本页会话</div>
        <div class="pn-kpi-val">{{ pageCount }}<small>个</small></div>
        <div class="pn-kpi-trend">每页 {{ pageSize }} 条</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">最近登录</div>
        <div class="pn-kpi-val kpi-date">{{ lastLogin }}</div>
        <div class="pn-kpi-trend">本页最新的一条</div>
      </div>
    </div>

    <div class="pn-card">
      <div class="pn-toolbar">
        <el-form :model="queryParams" ref="queryForm" size="small" :inline="true" @submit.native.prevent>
          <el-form-item prop="ipaddr">
            <el-input v-model="queryParams.ipaddr" placeholder="登录地址" clearable style="width: 160px" @keyup.enter.native="handleQuery" />
          </el-form-item>
          <el-form-item prop="userName">
            <el-input v-model="queryParams.userName" placeholder="用户名称" clearable style="width: 160px" @keyup.enter.native="handleQuery" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
            <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="pn-toolbar-spacer" />
      </div>

      <el-table
        v-loading="loading"
        :data="list.slice((pageNum - 1) * pageSize, pageNum * pageSize)"
        @selection-change="handleSelectionChange"
      >
        <el-table-column type="selection" width="46" align="center" />
        <el-table-column label="用户" min-width="180">
          <template slot-scope="scope">
            <div class="pn-cell-strong">{{ scope.row.userName }}</div>
            <div class="pn-cell-sub">{{ scope.row.deptName || '无部门' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="主机 / 地点" min-width="200">
          <template slot-scope="scope">
            <div class="pn-cell-strong">{{ scope.row.ipaddr }}</div>
            <div class="pn-cell-sub">{{ scope.row.loginLocation || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="环境" min-width="190">
          <template slot-scope="scope">
            <div class="pn-cell-strong">{{ scope.row.browser || '—' }}</div>
            <div class="pn-cell-sub">{{ scope.row.os || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="登录时间" width="180">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ parseTime(scope.row.loginTime) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="会话编号" min-width="220" show-overflow-tooltip>
          <template slot-scope="scope">
            <span class="pn-cell-sub mono">{{ scope.row.tokenId }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100" align="right">
          <template slot-scope="scope">
            <div class="pn-ops" style="justify-content: flex-end">
              <span
                class="pn-op is-danger"
                @click="handleForceLogout(scope.row)"
                v-hasPermi="['monitor:online:forceLogout']"
              >强退</span>
            </div>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">当前没有在线会话</div>
        </template>
      </el-table>

      <div class="pn-pager">
        <pagination v-show="total > 0" :total="total" :page.sync="pageNum" :limit.sync="pageSize" />
      </div>
    </div>
  </div>
</template>

<script>
import { list, forceLogout, batchForceLogout } from "@/api/monitor/online"

export default {
  name: "Online",
  data() {
    return {
      loading: true,
      total: 0,
      list: [],
      pageNum: 1,
      pageSize: 10,
      ids: [],
      multiple: true,
      queryParams: {
        ipaddr: undefined,
        userName: undefined
      }
    }
  },
  computed: {
    userCount() {
      return new Set(this.list.map(i => i.userName)).size
    },
    pageCount() {
      return this.list.slice((this.pageNum - 1) * this.pageSize, this.pageNum * this.pageSize).length
    },
    lastLogin() {
      const times = this.list
        .map(i => i.loginTime)
        .filter(Boolean)
        .map(t => new Date(t).getTime())
        .filter(t => !isNaN(t))
      if (!times.length) return '—'
      return this.parseTime(new Date(Math.max.apply(null, times)), '{y}-{m}-{d}')
    }
  },
  created() {
    this.getList()
  },
  methods: {
    /** 查询在线会话 */
    getList() {
      this.loading = true
      list(this.queryParams).then(response => {
        this.list = response.rows
        this.total = response.total
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    handleQuery() {
      this.pageNum = 1
      this.getList()
    },
    resetQuery() {
      this.resetForm("queryForm")
      this.handleQuery()
    },
    handleForceLogout(row) {
      this.$modal.confirm(`确认强退用户「${row.userName}」吗？该会话会立即失效。`).then(() => {
        return forceLogout(row.tokenId)
      }).then(() => {
        this.getList()
        this.$modal.msgSuccess("强退成功")
      }).catch(() => {})
    },
    // 多选框选中数据
    handleSelectionChange(selection) {
      this.ids = selection.map(item => item.tokenId)
      this.multiple = !selection.length
    },
    /** 批量强退（权限点 1047 原来只有权限没有入口） */
    handleBatchForceLogout() {
      const tokenIds = this.ids.join(',')
      this.$modal.confirm(`确认强退选中的 ${this.ids.length} 个会话吗？对应用户会立即退出登录。`).then(() => {
        return batchForceLogout(tokenIds)
      }).then(() => {
        this.getList()
        this.$modal.msgSuccess("批量强退成功")
      }).catch(() => {})
    }
  }
}
</script>

<style lang="scss" scoped>
.pn-page {
  padding-top: 20px;
}

.mono {
  font-family: Consolas, Monaco, monospace;
  font-size: 12px;
}

.kpi-date {
  font-size: 20px;
  letter-spacing: 0;
}

.pn-empty {
  padding: 30px 0;
  font-size: 13px;
  color: #a9b3c5;
}
</style>
