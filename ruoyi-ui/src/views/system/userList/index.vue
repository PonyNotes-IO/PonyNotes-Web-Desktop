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
        <el-table-column label="用户 ID" width="164">
          <template slot-scope="scope">
            <span class="pn-cell-sub mono">{{ scope.row.uid }}</span>
          </template>
        </el-table-column>
        <el-table-column label="昵称" min-width="192" show-overflow-tooltip>
          <template slot-scope="scope">
            <div class="cell-user">
              <span class="avatar">{{ initial(scope.row.name) }}</span>
              <span class="pn-cell-strong cell-name">{{ scope.row.name || '未命名用户' }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="邮箱" min-width="176" show-overflow-tooltip>
          <template slot-scope="scope">
            <span v-if="scope.row.email" class="pn-cell-sub cell-email">{{ scope.row.email }}</span>
            <span v-else class="pn-cell-sub is-muted">未绑定</span>
          </template>
        </el-table-column>
        <el-table-column label="手机号" width="100">
          <template slot-scope="scope">
            <span :class="scope.row.phone ? 'pn-cell-sub' : 'pn-cell-sub is-muted'">
              {{ maskPhone(scope.row.phone) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column width="154">
          <template slot="header">
            <span class="hdr-plan">
              会员等级
              <el-tooltip placement="top" effect="dark">
                <div slot="content" class="plan-tip">
                  颜色按套餐档位由低到高排列：<br>
                  免费 · 灰 / 学生 · 青 / 标准 · 蓝 / 专业 · 紫<br>
                  团队 · 靛 / 高级 · 橙 / 企业 · 金<br>
                  带「已过期」标记的是到期未续费
                </div>
                <i class="el-icon-question" />
              </el-tooltip>
            </span>
          </template>
          <template slot-scope="scope">
            <div class="cell-plan">
              <span class="pn-chip" :class="planChipClass(scope.row)">
                {{ scope.row.planName || '免费用户' }}
              </span>
              <span v-if="scope.row.planStatus === 'expired'" class="tag-expired">已过期</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="到期时间" width="96">
          <template slot-scope="scope">
            <span :class="scope.row.planStatus === 'expired' ? 'pn-cell-sub is-expired' : 'pn-cell-sub'">
              {{ scope.row.planEndDate || '—' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="空间" width="56" align="center">
          <template slot-scope="scope">
            <span class="pn-cell-strong">{{ scope.row.wsCount || 0 }}</span>
          </template>
        </el-table-column>
        <el-table-column label="注册时间" width="128">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ scope.row.createdAt || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="90" align="right">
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
    // 会员等级按「套餐档位」配色，不按状态配色：状态另有「已过期」小标签和到期时间红字表达。
    // 主键是 plan_code（af_subscription_plans.plan_code，由后端随列表一起返回），
    // 因为中文名可以在后台被改，编码不会。注意库里的拼写就是 profersor（历史笔误），
    // 不能照 Professional 去猜成 professor。
    planChipClass(row) {
      const code = String(row.planCode || '').toLowerCase()
      const byCode = {
        free_local: 'is-gray',
        mfb: 'is-gray',
        student: 'is-teal',
        standard: 'is-blue',
        profersor: 'is-purple',
        team: 'is-indigo',
        hiclass: 'is-orange',
        enterprise: 'is-gold'
      }
      if (byCode[code]) return byCode[code]
      // 兜底：套餐被删/编码缺失时按显示名认，再认不出就统一灰，绝不显示成彩色误导
      const byName = {
        '免费版（本地）': 'is-gray',
        '免费版': 'is-gray',
        'Free Local': 'is-gray',
        Free: 'is-gray',
        学生版: 'is-teal',
        Student: 'is-teal',
        标准版: 'is-blue',
        Standard: 'is-blue',
        专业版: 'is-purple',
        Professional: 'is-purple',
        团队版: 'is-indigo',
        Team: 'is-indigo',
        高级版: 'is-orange',
        Advanced: 'is-orange',
        '企业/校园版': 'is-gold',
        'Enterprise/Campus': 'is-gold'
      }
      return byName[String(row.planName || '').trim()] || 'is-gray'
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
  /* 18 位雪花 ID 不允许折行，窄屏宁可截断也不要变成两行 */
  white-space: nowrap;
}

.cell-user {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;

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

  .cell-name {
    min-width: 0;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}

.cell-email {
  font-size: 12px;
  word-break: break-all;
}

.cell-plan {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: nowrap;
}

.tag-expired {
  flex: 0 0 auto;
  font-size: 11px;
  line-height: 1;
  padding: 2px 4px;
  border-radius: 4px;
  color: #b23b3b;
  background: #fdeaea;
}

.is-expired {
  color: #d33c3c;
}

.hdr-plan {
  display: inline-flex;
  align-items: center;
  gap: 4px;

  i {
    font-size: 12px;
    color: #a9b3c5;
    cursor: help;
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
