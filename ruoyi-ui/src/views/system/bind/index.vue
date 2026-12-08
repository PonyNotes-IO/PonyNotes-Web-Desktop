<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>第三方登录绑定</h2>
        <p>微信、Apple 等外部身份与业务用户的绑定关系</p>
      </div>
    </div>

    <div class="pn-kpi-grid">
      <div class="pn-kpi">
        <div class="pn-kpi-label">绑定总数</div>
        <div class="pn-kpi-val">{{ stats.bindTotal || 0 }}<small>条</small></div>
        <div class="pn-kpi-trend">一个用户可绑定多个平台</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">覆盖平台</div>
        <div class="pn-kpi-val">{{ stats.platformCount || 0 }}<small>个</small></div>
        <div class="pn-kpi-trend">已产生绑定的第三方渠道</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">近 7 天活跃</div>
        <div class="pn-kpi-val">{{ stats.activeWeek || 0 }}<small>条</small></div>
        <div class="pn-kpi-trend">最近 7 天有登录的绑定</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">覆盖用户</div>
        <div class="pn-kpi-val">{{ stats.userCount || 0 }}<small>人</small></div>
        <div class="pn-kpi-trend">人均绑定 {{ bindAvg }} 个平台</div>
      </div>
    </div>

    <div class="pn-card">
      <div class="pn-toolbar">
        <el-form :model="queryParams" ref="queryForm" size="small" :inline="true" v-show="showSearch" @submit.native.prevent>
          <el-form-item prop="thirdPlatform">
            <el-input
              v-model="queryParams.thirdPlatform"
              placeholder="平台名称"
              clearable
              style="width: 140px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="thirdUserId">
            <el-input
              v-model="queryParams.thirdUserId"
              placeholder="第三方标识"
              clearable
              style="width: 180px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="nickname">
            <el-input
              v-model="queryParams.nickname"
              placeholder="昵称"
              clearable
              style="width: 140px"
              @keyup.enter.native="handleQuery"
            />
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
          v-hasPermi="['system:bind:export']"
        >导出</el-button>
        <right-toolbar :showSearch.sync="showSearch" @queryTable="getList" />
      </div>

      <el-table v-loading="loading" :data="bindList">
        <el-table-column label="平台" width="140">
          <template slot-scope="scope">
            <span class="pn-chip is-blue">{{ scope.row.thirdPlatform || '未知' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="第三方标识" width="320" show-overflow-tooltip>
          <template slot-scope="scope">
            <span class="pn-cell-strong">{{ scope.row.thirdUserId || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="昵称" width="170" show-overflow-tooltip>
          <template slot-scope="scope">
            <span>{{ scope.row.nickname || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="性别" width="90">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ scope.row.gender || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="最后登录" width="180">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ parseTime(scope.row.lastLoginTime) || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="用户概况" min-width="110">
          <template slot-scope="scope">
            <span class="pn-cell-sub">#{{ scope.row.profileId }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="110" align="right">
          <template slot-scope="scope">
            <div class="pn-ops" style="justify-content: flex-end">
              <span class="pn-op" @click="openProfile(scope.row.profileId)">查看用户</span>
            </div>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">暂无第三方绑定记录</div>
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
  </div>
</template>

<script>
import { listBind, getBindStats } from "@/api/system/bind"

export default {
  name: "Bind",
  data() {
    return {
      loading: true,
      showSearch: true,
      total: 0,
      bindList: [],
      stats: {},
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        thirdPlatform: null,
        thirdUserId: null,
        nickname: null
      }
    }
  },
  computed: {
    bindAvg() {
      const users = Number(this.stats.userCount) || 0
      const total = Number(this.stats.bindTotal) || 0
      if (!users) return '0.0'
      return (total / users).toFixed(1)
    }
  },
  created() {
    this.getList()
    this.getStats()
  },
  methods: {
    getList() {
      this.loading = true
      listBind(this.queryParams).then(response => {
        this.bindList = response.rows
        this.total = response.total
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    getStats() {
      getBindStats().then(response => {
        this.stats = response.data || {}
      }).catch(() => {})
    },
    openProfile(profileId) {
      if (!profileId) return
      this.$router.push({ path: '/user/record', query: { profileId } })
    },
    handleQuery() {
      this.queryParams.pageNum = 1
      this.getList()
    },
    resetQuery() {
      this.resetForm("queryForm")
      this.handleQuery()
    },
    handleExport() {
      this.download('system/bind/export', {
        ...this.queryParams
      }, `third_bind_${new Date().getTime()}.xlsx`)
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
