<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>用户登录概况</h2>
        <p>每个业务用户的登录累计视图，点开可查看其登录流水与第三方绑定</p>
      </div>
    </div>

    <div class="pn-kpi-grid">
      <div class="pn-kpi">
        <div class="pn-kpi-label">用户总数</div>
        <div class="pn-kpi-val">{{ stats.userTotal || 0 }}<small>人</small></div>
        <div class="pn-kpi-trend">已建立登录概况的用户</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">累计登录次数</div>
        <div class="pn-kpi-val">{{ stats.loginTotal || 0 }}<small>次</small></div>
        <div class="pn-kpi-trend">所有用户历史累计</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">已绑手机号</div>
        <div class="pn-kpi-val">{{ stats.phoneBound || 0 }}<small>人</small></div>
        <div class="pn-kpi-trend">可触达的用户比例 {{ phoneRate }}%</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">人均登录</div>
        <div class="pn-kpi-val">{{ stats.loginAvg || 0 }}<small>次</small></div>
        <div class="pn-kpi-trend">登录次数 / 用户数</div>
      </div>
    </div>

    <div class="pn-card">
      <div class="pn-toolbar">
        <el-form :model="queryParams" ref="queryForm" size="small" :inline="true" v-show="showSearch" @submit.native.prevent>
          <el-form-item prop="userUniqueId">
            <el-input
              v-model="queryParams.userUniqueId"
              placeholder="用户 ID"
              clearable
              style="width: 160px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="phone">
            <el-input
              v-model="queryParams.phone"
              placeholder="手机号"
              clearable
              style="width: 160px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="userSource">
            <el-input
              v-model="queryParams.userSource"
              placeholder="用户来源"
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
          v-hasPermi="['system:profile:export']"
        >导出</el-button>
        <right-toolbar :showSearch.sync="showSearch" @queryTable="getList" />
      </div>

      <el-table v-loading="loading" :data="profileList">
        <el-table-column label="用户" min-width="200">
          <template slot-scope="scope">
            <div class="pn-cell-strong">{{ scope.row.userUniqueId || '未分配 ID' }}</div>
            <div class="pn-cell-sub">概况 #{{ scope.row.profileId }}</div>
          </template>
        </el-table-column>
        <el-table-column label="来源" width="110">
          <template slot-scope="scope">
            <span class="pn-chip is-gray">{{ scope.row.userSource || '未知' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="手机号" width="150">
          <template slot-scope="scope">
            <span v-if="scope.row.phone" class="pn-cell-strong">{{ scope.row.phone }}</span>
            <span v-else class="pn-chip is-gray">未绑定</span>
          </template>
        </el-table-column>
        <el-table-column label="登录次数" width="120" align="right">
          <template slot-scope="scope">
            <span class="pn-cell-strong">{{ scope.row.loginTotalCount || 0 }}</span>
          </template>
        </el-table-column>
        <el-table-column label="累计时长" width="140">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ scope.row.loginTotalDuration || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="注册时间" width="180">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ parseTime(scope.row.registerTime, '{y}-{m}-{d}') || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="170" align="right">
          <template slot-scope="scope">
            <div class="pn-ops" style="justify-content: flex-end">
              <span class="pn-op" @click="openRecord(scope.row)">登录流水</span>
            </div>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">暂无用户登录概况数据</div>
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
import { listProfile, getProfileStats } from "@/api/system/profile"

export default {
  name: "Profile",
  data() {
    return {
      loading: true,
      showSearch: true,
      total: 0,
      profileList: [],
      stats: {},
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        userUniqueId: null,
        phone: null,
        userSource: null
      }
    }
  },
  computed: {
    phoneRate() {
      const total = Number(this.stats.userTotal) || 0
      const bound = Number(this.stats.phoneBound) || 0
      if (!total) return 0
      return Math.round((bound / total) * 100)
    }
  },
  created() {
    this.getList()
    this.getStats()
  },
  methods: {
    getList() {
      this.loading = true
      listProfile(this.queryParams).then(response => {
        this.profileList = response.rows
        this.total = response.total
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    getStats() {
      getProfileStats().then(response => {
        this.stats = response.data || {}
      }).catch(() => {})
    },
    openRecord(row) {
      this.$router.push({ path: '/user/record', query: { profileId: row.profileId } })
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
      this.download('system/profile/export', {
        ...this.queryParams
      }, `login_profile_${new Date().getTime()}.xlsx`)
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
