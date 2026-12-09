<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>登录详情</h2>
        <p>账号、登录时间、IP、设备与登录方式，用于风控与活跃度排查；App 端多数不上报 User-Agent，设备列会标注「未上报」</p>
      </div>
    </div>

    <div class="pn-card">
      <div class="pn-card-head">
        <div>
          <h3>登录详情</h3>
          <p>
            共 {{ total }} 次登录 · {{ fmt(stats.accountTotal) }} 个账号 · 独立 IP {{ fmt(stats.ipTotal) }} 个 · 近 7 天 {{ fmt(stats.weekTotal) }} 次
          </p>
        </div>
        <div class="pn-head-ops">
          <span class="pn-updated">数据来源：{{ stats.sourceLabel || 'auth.audit_log_entries' }}</span>
          <el-button size="mini" icon="el-icon-refresh" @click="refresh">刷新</el-button>
        </div>
      </div>

      <div v-if="queryParams.uid" class="pn-scope">
        <i class="el-icon-user" />
        <span>当前只显示指定用户 <b class="mono">{{ queryParams.uid }}</b> 的登录记录（已放开时间范围）</span>
        <el-button type="text" size="mini" @click="clearUid">查看全部登录</el-button>
      </div>

      <div class="pn-toolbar">
        <el-form :model="queryParams" ref="queryForm" size="small" :inline="true" v-show="showSearch" @submit.native.prevent>
          <el-form-item prop="keyword">
            <el-input
              v-model="queryParams.keyword"
              placeholder="搜索账号 / 昵称 / 手机号 / IP"
              clearable
              prefix-icon="el-icon-search"
              style="width: 230px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="provider">
            <el-select v-model="queryParams.provider" placeholder="全部方式" style="width: 130px" @change="handleQuery">
              <el-option label="全部方式" value="all" />
              <el-option label="邮箱登录" value="email" />
              <el-option label="手机号登录" value="phone" />
              <el-option label="其他 / 未记录" value="other" />
            </el-select>
          </el-form-item>
          <el-form-item prop="days">
            <el-select v-model="queryParams.days" placeholder="时间范围" style="width: 140px" @change="handleQuery">
              <el-option label="近 7 天" :value="7" />
              <el-option label="近 30 天" :value="30" />
              <el-option label="全部时间" :value="0" />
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

      <el-table v-loading="loading" :data="logList">
        <el-table-column label="登录账号" min-width="210" show-overflow-tooltip>
          <template slot-scope="scope">
            <div class="cell-user">
              <span class="avatar">{{ initial(displayName(scope.row)) }}</span>
              <div class="info">
                <span class="pn-cell-strong">
                  {{ displayName(scope.row) }}
                  <span v-if="!scope.row.uid" class="pn-chip is-gray is-tiny">已注销</span>
                </span>
                <span class="pn-cell-sub">{{ subLine(scope.row) }}</span>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="登录时间" width="160">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ scope.row.loginAt || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="IP" width="150">
          <template slot-scope="scope">
            <div v-if="scope.row.ip" class="ip-cell">
              <span class="mono">{{ scope.row.ip }}</span>
              <span v-if="isPrivate(scope.row.ip)" class="pn-chip is-gray is-tiny">内网</span>
            </div>
            <span v-else class="pn-cell-sub">—</span>
          </template>
        </el-table-column>
        <el-table-column label="设备" min-width="180">
          <template slot-scope="scope">
            <div class="device">
              <span class="pn-cell-strong">{{ deviceOf(scope.row).name }}</span>
              <span class="pn-cell-sub">{{ deviceOf(scope.row).detail }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="登录方式" width="120">
          <template slot-scope="scope">
            <span class="pn-chip" :class="providerOf(scope.row.provider).cls">{{ providerOf(scope.row.provider).label }}</span>
          </template>
        </el-table-column>
        <el-table-column label="最近活跃" width="140">
          <template slot-scope="scope">
            <span v-if="scope.row.lastActiveAt" class="pn-cell-sub">
              {{ scope.row.lastActiveAt }}
              <span class="pn-cell-hint">已续期</span>
            </span>
            <span v-else class="pn-cell-sub">—</span>
          </template>
        </el-table-column>
        <el-table-column label="会话" width="120">
          <template slot-scope="scope">
            <el-tooltip
              :content="scope.row.sessionState === 'linked' ? '本次登录的会话仍在 GoTrue 中，IP / 设备取自该会话' : '会话已过期或被清理，故本次登录无 IP / 设备记录'"
              placement="top"
            >
              <span class="pn-chip" :class="scope.row.sessionState === 'linked' ? 'is-green' : 'is-gray'">
                {{ scope.row.sessionState === 'linked' ? '已关联' : '已过期' }}
              </span>
            </el-tooltip>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="110" align="right">
          <template slot-scope="scope">
            <div class="pn-ops" style="justify-content: flex-end">
              <span class="pn-op" @click="openUsers(scope.row)">查看用户</span>
            </div>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">
            暂无登录记录
            <p>GoTrue 每次成功登录都会写入 auth.audit_log_entries，当前条件下没有匹配事件</p>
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
import { listSignIns, getSignInStats } from '@/api/xmbj/userMgmt'

export default {
  name: 'LoginDetail',
  data() {
    return {
      loading: true,
      showSearch: true,
      total: 0,
      logList: [],
      stats: {},
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        keyword: '',
        provider: 'all',
        sessionState: 'all',
        days: 30,
        // 只由「用户列表 → 登录详情」带入，按 uid 精确定位；改任一筛选即退出
        uid: ''
      }
    }
  },
  created() {
    const q = this.$route.query
    if (q.uid) {
      // uid 精确模式：一个用户的时间线，不受默认「近 30 天」截断
      this.queryParams.uid = String(q.uid)
      this.queryParams.days = 0
    }
    if (q.keyword) {
      this.queryParams.keyword = q.keyword
      this.queryParams.days = 0
    }
    if (q.provider) {
      this.queryParams.provider = q.provider
    }
    if (q.days !== undefined && q.days !== '') {
      this.queryParams.days = Number(q.days)
    }
    this.getList()
    this.getStats()
  },
  methods: {
    fmt(n) {
      return n === undefined || n === null ? '0' : n
    },
    getList() {
      this.loading = true
      listSignIns(this.queryParams).then(response => {
        this.logList = response.rows || []
        this.total = response.total || 0
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    getStats() {
      const p = this.queryParams
      getSignInStats({ keyword: p.keyword, provider: p.provider, sessionState: p.sessionState, days: p.days, uid: p.uid }).then(response => {
        this.stats = response.data || {}
      }).catch(() => {})
    },
    refresh() {
      this.getList()
      this.getStats()
    },
    handleQuery() {
      // 手动筛选一律退出 uid 单用户模式，否则会出现「怎么搜都只有这个人的记录」
      this.queryParams.uid = ''
      this.queryParams.pageNum = 1
      this.getList()
      this.getStats()
    },
    resetQuery() {
      this.queryParams.keyword = ''
      this.queryParams.provider = 'all'
      this.queryParams.sessionState = 'all'
      this.queryParams.days = 30
      this.queryParams.uid = ''
      this.handleQuery()
    },
    /** 退出单用户模式，回到全量登录记录 */
    clearUid() {
      this.queryParams.uid = ''
      this.queryParams.days = 30
      this.queryParams.pageNum = 1
      this.getList()
      this.getStats()
    },
    /** 展示名：优先 af_user 昵称，其次登录账号（邮箱/手机号），都没有则占位 */
    displayName(row) {
      return row.userName || row.account || '未命名账号'
    },
    /** 副行：手机号（脱敏）/ 注销标记 / 登录账号（不与主行重复） */
    subLine(row) {
      if (row.phone) return this.maskPhone(row.phone)
      if (!row.uid) return '账号已注销，仅保留审计记录'
      if (row.account && row.account !== this.displayName(row)) return row.account
      return '未绑定手机号'
    },
    initial(name) {
      const n = (name || '').trim()
      if (!n) return '?'
      const c = n.charCodeAt(0)
      return c > 255 ? n.charAt(0) : n.charAt(0).toUpperCase()
    },
    maskPhone(phone) {
      if (!phone) return '未绑定手机号'
      const p = String(phone)
      if (p.length < 7) return p
      return p.slice(0, 3) + '****' + p.slice(-4)
    },
    isPrivate(ip) {
      return /^(10\.|127\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/.test(ip || '')
    },
    /**
     * UA → 设备名 + 系统/客户端。
     * 无 UA 不等于异常：App 客户端普遍不上报 UA，这里按会话状态区分「App 登录」与「会话已清理」。
     */
    deviceOf(row) {
      const ua = row.userAgent
      if (!ua) {
        if (row.sessionState === 'expired') return { name: '会话已过期', detail: '历史登录，无设备记录' }
        return this.isPrivate(row.ip)
          ? { name: '服务端 / App', detail: '未上报 User-Agent' }
          : { name: 'App 客户端', detail: '未上报 User-Agent' }
      }
      const s = String(ua)
      if (/python-urllib|curl|wget|okhttp|java\//i.test(s) && !/Mozilla/i.test(s)) {
        const tool = /python/i.test(s) ? 'Python 脚本' : /curl/i.test(s) ? 'curl' : '服务端请求'
        return { name: tool, detail: s.slice(0, 40) }
      }
      let device = '电脑'
      if (/iPhone/i.test(s)) device = 'iPhone'
      else if (/iPad/i.test(s)) device = 'iPad'
      else if (/Android/i.test(s)) {
        const m = s.match(/Android\s+([\d.]+)/)
        device = 'Android' + (m ? ' · ' + m[1] : '')
      } else if (/Macintosh|Mac OS X/i.test(s)) device = 'Mac'
      else if (/Windows/i.test(s)) device = 'Windows'
      else if (/Linux/i.test(s)) device = 'Linux'

      let client = ''
      if (/MicroMessenger/i.test(s)) client = '微信'
      else if (/Edg\//i.test(s)) client = 'Edge'
      else if (/Chrome\//i.test(s)) client = 'Chrome'
      else if (/Safari\//i.test(s)) client = 'Safari'
      else if (/Firefox\//i.test(s)) client = 'Firefox'

      const m = s.match(/(?:Chrome|Firefox|Safari|Edg)\/([\d.]+)/)
      const ver = client && m ? ' ' + m[1].split('.')[0] : ''
      return { name: device, detail: client ? client + ver : '未知客户端' }
    },
    /** 登录方式：来自 audit_log_entries 的 traits.provider，是真实值而非推断 */
    providerOf(provider) {
      const map = {
        email: { label: '邮箱登录', cls: 'is-blue' },
        phone: { label: '手机号登录', cls: 'is-green' },
        session: { label: '会话登录', cls: 'is-gray' }
      }
      if (!provider) return { label: '未记录', cls: 'is-gray' }
      return map[provider] || { label: provider, cls: 'is-gray' }
    },
    openUsers(row) {
      // 有 uid 就走精确匹配；已注销账号没有 uid，退回按登录账号（邮箱/手机号）搜
      if (row.uid) {
        this.$router.push({ path: '/user/list', query: { uid: String(row.uid) } })
        return
      }
      this.$router.push({ path: '/user/list', query: { keyword: row.account || '' } })
    }
  }
}
</script>

<style lang="scss" scoped>
.pn-page {
  padding-top: 20px;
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

.mono {
  font-family: 'SFMono-Regular', Consolas, 'Liberation Mono', Menlo, monospace;
  font-size: 12px;
}

.pn-chip.is-tiny {
  height: 17px;
  padding: 0 6px;
  font-size: 11px;
  font-weight: 400;
  line-height: 17px;
}

.pn-cell-hint {
  margin-left: 4px;
  font-size: 11px;
  color: #2f6bff;
}

.ip-cell {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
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

  .pn-cell-strong {
    display: flex;
    align-items: center;
    gap: 6px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}

.device {
  display: flex;
  flex-direction: column;
  line-height: 1.45;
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
