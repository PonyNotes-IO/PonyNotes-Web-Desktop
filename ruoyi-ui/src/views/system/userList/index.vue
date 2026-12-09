<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>用户列表</h2>
        <p>全部注册用户 · 支持按昵称、邮箱、手机号搜索，按会员状态筛选</p>
      </div>
    </div>

    <div class="pn-card">
      <div class="pn-card-head">
        <div>
          <h3>用户列表</h3>
          <p>共 {{ stats.userTotal || 0 }} 位注册用户 · 近 7 天新增 {{ stats.newWeek || 0 }}</p>
        </div>
        <div class="pn-head-ops">
          <span class="pn-updated">数据来源：业务库 af_user</span>
          <el-button size="mini" icon="el-icon-refresh" @click="refresh">刷新</el-button>
        </div>
      </div>

      <div v-if="queryParams.uid" class="pn-scope">
        <i class="el-icon-user" />
        <span>当前只显示指定用户 <b class="mono">{{ queryParams.uid }}</b>（从登录详情跳转而来）</span>
        <el-button type="text" size="mini" @click="clearUid">查看全部用户</el-button>
      </div>

      <div class="pn-toolbar">
        <el-form :model="queryParams" ref="queryForm" size="small" :inline="true" v-show="showSearch" @submit.native.prevent>
          <el-form-item prop="keyword">
            <el-input
              v-model="queryParams.keyword"
              placeholder="搜索昵称 / 邮箱 / 手机号"
              clearable
              prefix-icon="el-icon-search"
              style="width: 230px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="planStatus">
            <el-select v-model="queryParams.planStatus" placeholder="会员状态" clearable style="width: 140px" @change="handleQuery">
              <el-option label="全部状态" value="all" />
              <el-option label="会员中" value="active" />
              <el-option label="已过期" value="expired" />
              <el-option label="未订阅" value="none" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
            <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="pn-toolbar-spacer" />
        <right-toolbar :showSearch.sync="showSearch" @queryTable="getList" />
      </div>

      <el-table v-loading="loading" :data="userList">
        <el-table-column label="用户 ID" width="180">
          <template slot-scope="scope">
            <span class="pn-cell-sub mono">{{ scope.row.uid }}</span>
          </template>
        </el-table-column>
        <el-table-column label="昵称" min-width="200" show-overflow-tooltip>
          <template slot-scope="scope">
            <div class="cell-user">
              <span class="avatar">{{ initial(scope.row.name) }}</span>
              <div class="info">
                <span class="pn-cell-strong">{{ scope.row.name || '未命名用户' }}</span>
                <span class="pn-cell-sub">{{ scope.row.email || '未绑定邮箱' }}</span>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="手机号" width="130">
          <template slot-scope="scope">
            <span :class="scope.row.phone ? 'pn-cell-sub' : 'pn-cell-sub is-muted'">
              {{ maskPhone(scope.row.phone) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="会员等级" width="150">
          <template slot-scope="scope">
            <span class="pn-chip" :class="planChipClass(scope.row.planStatus)">
              {{ scope.row.planName || '免费用户' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="到期时间" width="120">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ scope.row.planEndDate || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="空间" width="80" align="center">
          <template slot-scope="scope">
            <span class="pn-cell-strong">{{ scope.row.wsCount || 0 }}</span>
          </template>
        </el-table-column>
        <el-table-column label="注册时间" width="150">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ scope.row.createdAt || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="120" align="right">
          <template slot-scope="scope">
            <div class="pn-ops" style="justify-content: flex-end">
              <span class="pn-op" @click="openLogins(scope.row)">登录详情</span>
            </div>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">
            没有匹配的用户
            <p>换个关键词试试，或清空筛选条件</p>
          </div>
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
import { listUsers, getUserStats } from '@/api/xmbj/userMgmt'

export default {
  name: 'UserList',
  data() {
    return {
      loading: true,
      showSearch: true,
      total: 0,
      userList: [],
      stats: {},
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        keyword: '',
        planStatus: 'all',
        // 只由「登录详情 → 查看用户」带入，用于精确定位某个 uid；
        // 用户一动搜索条件就清掉，否则会出现「搜不到任何人」的困惑。
        uid: ''
      }
    }
  },
  created() {
    // 从登录详情「查看用户」跳过来会带 uid（优先，精确）或 keyword（账号兜底）
    const q = this.$route.query || {}
    if (q.uid) {
      this.queryParams.uid = String(q.uid)
      this.queryParams.pageNum = 1
    } else if (q.keyword) {
      this.queryParams.keyword = q.keyword
      this.queryParams.pageNum = 1
    }
    this.getList()
    this.getStats()
  },
  methods: {
    getList() {
      this.loading = true
      listUsers(this.queryParams).then(response => {
        this.userList = response.rows || []
        this.total = response.total || 0
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    getStats() {
      getUserStats().then(response => {
        this.stats = response.data || {}
      }).catch(() => {})
    },
    refresh() {
      this.getList()
      this.getStats()
    },
    handleQuery() {
      // 手动搜索 / 翻页筛选一律退出 uid 单用户模式
      this.queryParams.uid = ''
      this.queryParams.pageNum = 1
      this.getList()
    },
    resetQuery() {
      this.queryParams.keyword = ''
      this.queryParams.planStatus = 'all'
      this.queryParams.uid = ''
      this.handleQuery()
    },
    /** 退出单用户模式，回到全量列表 */
    clearUid() {
      this.queryParams.uid = ''
      this.queryParams.pageNum = 1
      this.getList()
    },
    initial(name) {
      const n = (name || '').trim()
      if (!n) return '?'
      const c = n.charCodeAt(0)
      // 中文取首字，英文取首字母大写
      return c > 255 ? n.charAt(0) : n.charAt(0).toUpperCase()
    },
    maskPhone(phone) {
      if (!phone) return '未绑定'
      const p = String(phone)
      if (p.length < 7) return p
      return p.slice(0, 3) + '****' + p.slice(-4)
    },
    planChipClass(status) {
      if (status === 'active') return 'is-green'
      if (status === 'expired') return 'is-orange'
      return 'is-gray'
    },
    openLogins(row) {
      // 用 uid 精确过滤：昵称可能为空（coalesce 成「未命名用户」）或重名，
      // 早先按昵称跳过去，未命名用户会查出一张空表。
      this.$router.push({ path: '/user/logins', query: { uid: String(row.uid) } })
    }
  }
}
</script>

<style lang="scss" scoped>
.pn-page {
  padding-top: 20px;
}

.mono {
  font-family: 'SFMono-Regular', Consolas, 'Liberation Mono', Menlo, monospace;
  font-size: 12px;
}

.cell-user {
  display: flex;
  align-items: center;
  gap: 10px;

  .avatar {
    flex: 0 0 30px;
    width: 30px;
    height: 30px;
    border-radius: 50%;
    background: #eaf0ff;
    color: #2f6bff;
    font-size: 13px;
    font-weight: 600;
    display: flex;
    align-items: center;
    justify-content: center;
  }

  .info {
    display: flex;
    flex-direction: column;
    line-height: 1.45;
    min-width: 0;
  }
}

.is-muted {
  color: #b3bccd;
}

.pn-scope {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0 0 12px;
  padding: 8px 12px;
  border-radius: 6px;
  background: #f2f6ff;
  color: #4b5b76;
  font-size: 13px;

  i {
    color: #2f6bff;
  }
}

.pn-empty {
  padding: 30px 0;
  font-size: 13px;
  color: #a9b3c5;

  p {
    margin: 6px 0 0;
    font-size: 12px;
    color: #bcc5d4;
  }
}
</style>
