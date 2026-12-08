<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>{{ profileId ? '用户登录详情' : '用户登录记录' }}</h2>
        <p v-if="profileId">{{ profileTitle }}</p>
        <p v-else>业务用户登录流水，可按地点、IP、方式与时间范围筛选</p>
      </div>
      <div class="pn-ops">
        <el-button v-if="profileId" size="mini" icon="el-icon-back" @click="backToList">返回概况</el-button>
        <el-button
          size="mini"
          icon="el-icon-download"
          @click="handleExport"
          v-hasPermi="['system:record:export']"
        >导出</el-button>
      </div>
    </div>

    <!-- 单用户视角：先给整体画像，再看流水 -->
    <div class="pn-kpi-grid" v-if="profileId">
      <div class="pn-kpi">
        <div class="pn-kpi-label">登录总次数</div>
        <div class="pn-kpi-val">{{ profile.loginTotalCount || 0 }}<small>次</small></div>
        <div class="pn-kpi-trend">累计口径，含所有端</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">登录总时长</div>
        <div class="pn-kpi-val">{{ profile.loginTotalDuration || '—' }}</div>
        <div class="pn-kpi-trend">会话时长累计</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">第三方绑定</div>
        <div class="pn-kpi-val">{{ bindList.length }}<small>个</small></div>
        <div class="pn-kpi-trend">{{ bindPlatformText }}</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">当前筛选记录</div>
        <div class="pn-kpi-val">{{ total }}<small>条</small></div>
        <div class="pn-kpi-trend">按下方条件实时统计</div>
      </div>
    </div>

    <div class="pn-card" v-if="profileId">
      <div class="pn-card-head">
        <div>
          <h3>用户信息</h3>
          <p>登录概况 ID {{ profileId }}</p>
        </div>
      </div>
      <div class="pn-desc">
        <div>
          <div class="pn-desc-label">用户 ID</div>
          <div class="pn-desc-val">{{ profile.userUniqueId || '—' }}</div>
        </div>
        <div>
          <div class="pn-desc-label">关联账号</div>
          <div class="pn-desc-val">{{ profile.userId || '—' }}</div>
        </div>
        <div>
          <div class="pn-desc-label">用户来源</div>
          <div class="pn-desc-val">{{ profile.userSource || '—' }}</div>
        </div>
        <div>
          <div class="pn-desc-label">手机号</div>
          <div class="pn-desc-val">{{ profile.phone || '未绑定' }}</div>
        </div>
        <div>
          <div class="pn-desc-label">注册时间</div>
          <div class="pn-desc-val">{{ parseTime(profile.registerTime, '{y}-{m}-{d}') || '—' }}</div>
        </div>
        <div>
          <div class="pn-desc-label">概况创建时间</div>
          <div class="pn-desc-val">{{ parseTime(profile.createTime) || '—' }}</div>
        </div>
      </div>
    </div>

    <div class="pn-card" v-if="profileId">
      <div class="pn-card-head">
        <div>
          <h3>第三方登录绑定</h3>
          <p>该用户已绑定的外部身份</p>
        </div>
      </div>
      <el-table v-loading="bindLoading" :data="bindList">
        <el-table-column label="平台" width="150">
          <template slot-scope="scope">
            <span class="pn-chip is-blue">{{ scope.row.thirdPlatform || '未知' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="第三方标识" prop="thirdUserId" width="280" show-overflow-tooltip />
        <el-table-column label="昵称" prop="nickname" min-width="180" show-overflow-tooltip />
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
        <template slot="empty">
          <div class="pn-empty">该用户尚未绑定任何第三方平台</div>
        </template>
      </el-table>
    </div>

    <div class="pn-card">
      <div class="pn-card-head">
        <div>
          <h3>登录流水</h3>
          <p>按时间倒序，最新的登录在最前</p>
        </div>
      </div>

      <div class="pn-toolbar">
        <el-form :model="queryParams" ref="queryForm" size="small" :inline="true" v-show="showSearch" @submit.native.prevent>
          <el-form-item prop="loginLocation">
            <el-input
              v-model="queryParams.loginLocation"
              placeholder="登录地点"
              clearable
              style="width: 150px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="loginIp">
            <el-input
              v-model="queryParams.loginIp"
              placeholder="登录 IP"
              clearable
              style="width: 150px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="loginMethod">
            <el-input
              v-model="queryParams.loginMethod"
              placeholder="登录方式"
              clearable
              style="width: 130px"
              @keyup.enter.native="handleQuery"
            />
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

      <el-table v-loading="loading" :data="recordList">
        <el-table-column label="登录时间" width="180">
          <template slot-scope="scope">
            <span class="pn-cell-strong">{{ parseTime(scope.row.loginTime) || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="登录地点" min-width="180" show-overflow-tooltip>
          <template slot-scope="scope">
            <span>{{ scope.row.loginLocation || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="登录 IP" width="150">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ scope.row.loginIp || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="登录方式" width="130">
          <template slot-scope="scope">
            <span class="pn-chip" :class="methodChip(scope.row.loginMethod)">{{ scope.row.loginMethod || '未知' }}</span>
          </template>
        </el-table-column>
        <el-table-column v-if="!profileId" label="概况 ID" width="110">
          <template slot-scope="scope">
            <span class="pn-cell-sub">#{{ scope.row.profileId }}</span>
          </template>
        </el-table-column>
        <el-table-column v-if="!profileId" label="操作" width="110" align="right">
          <template slot-scope="scope">
            <div class="pn-ops" style="justify-content: flex-end">
              <span class="pn-op" @click="openProfile(scope.row.profileId)">查看用户</span>
            </div>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">{{ profileId ? '该用户暂无登录流水' : '暂无登录记录' }}</div>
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
import { listRecord } from "@/api/system/record"
import { getProfile, listProfile } from "@/api/system/profile"
import { listBind } from "@/api/system/bind"

export default {
  name: "Record",
  data() {
    return {
      loading: true,
      showSearch: true,
      total: 0,
      recordList: [],
      dateRange: [],
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        profileId: null,
        loginLocation: null,
        loginIp: null,
        loginMethod: null
      },
      profile: {},
      bindList: [],
      bindLoading: false,
      profileId: null
    }
  },
  computed: {
    profileTitle() {
      const p = this.profile || {}
      const parts = [p.userUniqueId || (p.userId ? `账号 ${p.userId}` : null), p.phone, p.userSource]
      return parts.filter(Boolean).join(' · ') || '正在加载用户信息'
    },
    bindPlatformText() {
      if (!this.bindList.length) return '暂未绑定第三方平台'
      return this.bindList.map(i => i.thirdPlatform || '未知').join(' / ')
    }
  },
  watch: {
    '$route.query': {
      deep: true,
      handler() {
        this.init()
      }
    }
  },
  created() {
    this.init()
  },
  methods: {
    init() {
      const userId = this.$route.query.userId ? parseInt(this.$route.query.userId) : null
      const profileId = this.$route.query.profileId ? parseInt(this.$route.query.profileId) : null

      this.profileId = null
      this.profile = {}
      this.bindList = []
      this.queryParams.profileId = null

      if (userId) {
        listProfile({ userId: userId, pageNum: 1, pageSize: 1 }).then(response => {
          const row = (response.rows || [])[0]
          if (row) {
            this.applyProfile(row.profileId)
          } else {
            this.getList()
          }
        }).catch(() => {
          this.getList()
        })
      } else if (profileId) {
        this.applyProfile(profileId)
      } else {
        this.getList()
      }
    },
    applyProfile(profileId) {
      this.profileId = profileId
      this.queryParams.profileId = profileId
      this.getProfileInfo()
      this.getBindList()
      this.getList()
    },
    getList() {
      this.loading = true
      listRecord(this.addDateRange(this.queryParams, this.dateRange)).then(response => {
        this.recordList = response.rows
        this.total = response.total
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    getProfileInfo() {
      getProfile(this.profileId).then(response => {
        this.profile = response.data || {}
      }).catch(() => {})
    },
    getBindList() {
      this.bindLoading = true
      listBind({ profileId: this.profileId }).then(response => {
        this.bindList = response.rows || []
        this.bindLoading = false
      }).catch(() => {
        this.bindLoading = false
      })
    },
    /** 从流水跳到某个用户的详情 */
    openProfile(profileId) {
      if (!profileId) return
      this.$router.replace({ path: this.$route.path, query: { profileId } })
    },
    backToList() {
      this.$router.replace({ path: this.$route.path })
    },
    methodChip(method) {
      const m = (method || '').toLowerCase()
      if (m.indexOf('wechat') > -1 || m.indexOf('weixin') > -1 || m.indexOf('微信') > -1) return 'is-green'
      if (m.indexOf('apple') > -1) return 'is-gray'
      if (m.indexOf('phone') > -1 || m.indexOf('sms') > -1 || m.indexOf('手机') > -1) return 'is-blue'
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
      this.download('system/record/export', {
        ...this.addDateRange(this.queryParams, this.dateRange)
      }, `login_record_${new Date().getTime()}.xlsx`)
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
