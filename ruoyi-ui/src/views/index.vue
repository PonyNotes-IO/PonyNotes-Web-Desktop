<template>
  <div class="app-container pn-page pn-plain db-page">
    <div class="pn-page-head">
      <div>
        <h2>数据看板</h2>
        <p>运营概览 · 今日实时</p>
      </div>
      <div class="pn-head-ops">
        <span class="pn-updated" v-if="updatedAt">更新于 {{ updatedAt }}</span>
        <el-button size="small" icon="el-icon-refresh" :loading="loading" @click="load">刷新</el-button>
      </div>
    </div>

    <!-- 口径说明：看板数据来自两个库，这里先说清楚，避免看数时对不上 -->
    <div class="db-hint">
      <i class="el-icon-info"></i>
      <div>
        <b>数据口径：</b>用户、会员、空间、发布内容取自业务库实时表（已排除删除记录）；活跃趋势为后台登录日志按天聚合，
        最近一根为当日累计。切换趋势区间只影响趋势图，不影响上方存量指标。
      </div>
    </div>

    <!-- 存量指标 -->
    <div class="pn-kpi-grid">
      <div class="pn-kpi" v-for="item in kpiCards" :key="item.label">
        <div class="pn-kpi-label">
          <span>{{ item.label }}</span>
          <span class="db-trend" :class="item.deltaType">{{ item.delta }}</span>
        </div>
        <div class="pn-kpi-val">{{ item.value }}<small>{{ item.unit }}</small></div>
        <div class="pn-kpi-trend">{{ item.sub }}</div>
      </div>
    </div>

    <div class="db-row">
      <!-- 活跃趋势 -->
      <section class="pn-card">
        <div class="pn-card-head">
          <div>
            <h3>{{ trendTitle }}</h3>
            <p>后台登录次数，反映运营侧使用强度</p>
          </div>
          <div class="pn-head-ops">
            <span class="pn-updated">合计 {{ fmt(trendSum) }} 次</span>
            <el-select v-model="days" size="mini" style="width: 104px" @change="load">
              <el-option label="近 7 天" :value="7" />
              <el-option label="近 14 天" :value="14" />
              <el-option label="近 30 天" :value="30" />
            </el-select>
          </div>
        </div>
        <div class="db-bars" :class="{ 'is-dense': days > 14 }">
          <div class="db-bar-item" v-for="(item, idx) in trend" :key="item.label">
            <span class="db-bar-val">{{ item.value > 0 ? item.value : '' }}</span>
            <div class="db-bar-track">
              <span
                class="db-bar"
                :class="{ 'is-last': idx === trend.length - 1 }"
                :style="{ height: barHeight(item.value) + '%' }"
              ></span>
            </div>
            <span class="db-bar-label">{{ showLabel(idx) ? item.label : '' }}</span>
          </div>
        </div>
      </section>

      <!-- 待办提醒 -->
      <section class="pn-card">
        <div class="pn-card-head">
          <div>
            <h3>待办提醒</h3>
            <p>按当前业务数据自动汇总</p>
          </div>
          <span class="pn-chip is-gray">{{ todos.length }} 项</span>
        </div>
        <ul class="db-todo">
          <li v-for="(t, i) in todos" :key="i">
            <i class="db-dot" :class="t.level"></i>
            <span class="db-todo-text">{{ t.text }}</span>
            <router-link v-if="t.link" :to="t.link" class="db-go">{{ t.action }} →</router-link>
          </li>
        </ul>
      </section>
    </div>

    <div class="db-row db-row-bottom">
      <!-- 最近注册 -->
      <section class="pn-card">
        <div class="pn-card-head">
          <div>
            <h3>最近注册用户</h3>
            <p>按注册时间倒序，最多 5 个</p>
          </div>
        </div>
        <ul class="db-users" v-if="recentUsers.length">
          <li v-for="(u, i) in recentUsers" :key="i">
            <span class="db-avatar">{{ initial(u.name) }}</span>
            <div class="db-user-main">
              <div class="db-user-name">
                {{ u.name }}
                <span v-if="u.member" class="pn-chip is-blue">会员</span>
              </div>
              <div class="db-user-mail">{{ u.email || u.phone || '未填写联系方式' }}</div>
            </div>
            <div class="db-user-meta">
              <span class="pn-chip is-gray">{{ u.wsCount }} 个空间</span>
              <span class="db-time">{{ u.createdAt }}</span>
            </div>
          </li>
        </ul>
        <div class="pn-empty" v-else>暂无注册用户</div>
      </section>

      <!-- 内容与会员构成 -->
      <section class="pn-card">
        <div class="pn-card-head">
          <div>
            <h3>内容与会员构成</h3>
            <p>按当前状态拆分占比</p>
          </div>
        </div>
        <div class="db-split">
          <div class="db-split-group" v-for="g in composition" :key="g.title">
            <div class="db-split-title">
              <span>{{ g.title }}</span>
              <span class="db-split-total">共 {{ fmt(g.total) }}</span>
            </div>
            <div class="db-split-row" v-for="row in g.rows" :key="row.label">
              <span class="db-split-label">{{ row.label }}</span>
              <div class="pn-bar">
                <div class="pn-bar-inner" :class="row.tone" :style="{ width: percent(row.value, g.total) }"></div>
              </div>
              <span class="db-split-num">{{ fmt(row.value) }}</span>
            </div>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<script>
import { getDashboardOverview } from '@/api/xmbj/dashboard'

export default {
  name: 'Dashboard',
  data() {
    return {
      days: 14,
      loading: false,
      updatedAt: '',
      kpis: {},
      trend: [],
      todos: [],
      recentUsers: []
    }
  },
  computed: {
    trendTitle() {
      if (this.days <= 7) return '近一周活跃趋势'
      if (this.days <= 14) return '近两周活跃趋势'
      return '近一月活跃趋势'
    },
    trendSum() {
      return (this.trend || []).reduce((s, i) => s + Number(i.value || 0), 0)
    },
    maxTrend() {
      return Math.max(1, ...(this.trend || []).map(i => Number(i.value || 0)))
    },
    kpiCards() {
      const k = this.kpis || {}
      const yesterday = this.trend.length > 1
        ? Number(this.trend[this.trend.length - 2].value || 0)
        : 0
      const today = Number(k.loginToday || 0)
      const diff = today - yesterday
      const new7d = Number(k.usersNew7d || 0)
      const expired = Number(k.membersExpired || 0)
      const total = Number(k.notesTotal || 0)
      const online = Number(k.notesOnline || 0)

      return [
        {
          label: '用户总数',
          value: this.fmt(k.usersTotal),
          unit: '人',
          delta: new7d > 0 ? `↑ 近 7 天 +${this.fmt(new7d)}` : '近 7 天无新增',
          deltaType: new7d > 0 ? 'up' : 'flat',
          sub: `已创建 ${this.fmt(k.workspaces)} 个空间`
        },
        {
          label: '有效会员',
          value: this.fmt(k.membersActive),
          unit: '个',
          delta: expired > 0 ? `已过期 ${this.fmt(expired)}` : '无过期',
          deltaType: expired > 0 ? 'warn' : 'flat',
          sub: `含试用与正式订阅`
        },
        {
          label: '发布内容',
          value: this.fmt(total),
          unit: '条',
          delta: `在线 ${this.fmt(online)}`,
          deltaType: 'flat',
          sub: `已下架 ${this.fmt(total - online)} 条`
        },
        {
          label: '今日后台登录',
          value: this.fmt(today),
          unit: '次',
          delta: diff === 0 ? '与昨日持平' : `${diff > 0 ? '↑' : '↓'} 较昨日 ${diff > 0 ? '+' : ''}${diff}`,
          deltaType: diff > 0 ? 'up' : (diff < 0 ? 'down' : 'flat'),
          sub: `近 ${this.days} 天合计 ${this.fmt(this.trendSum)} 次`
        }
      ]
    },
    composition() {
      const k = this.kpis || {}
      const total = Number(k.notesTotal || 0)
      const online = Number(k.notesOnline || 0)
      const active = Number(k.membersActive || 0)
      const expired = Number(k.membersExpired || 0)
      return [
        {
          title: '发布内容',
          total,
          rows: [
            { label: '在线', value: online, tone: 'is-ok' },
            { label: '待审核', value: Number(k.notesUnaudited || 0), tone: 'is-warn' },
            { label: '已下架', value: Math.max(total - online, 0), tone: 'is-gray' }
          ]
        },
        {
          title: '会员订阅',
          total: active + expired,
          rows: [
            { label: '有效', value: active, tone: 'is-ok' },
            { label: '7 天内到期', value: Number(k.subsExpiring7d || 0), tone: 'is-warn' },
            { label: '已过期', value: expired, tone: 'is-danger' }
          ]
        }
      ]
    }
  },
  mounted() {
    this.load()
  },
  methods: {
    fmt(v) {
      const n = Number(v || 0)
      return n.toLocaleString('zh-CN')
    },
    initial(name) {
      const s = String(name || '?').trim()
      return s ? s.slice(0, 1).toUpperCase() : '?'
    },
    percent(v, total) {
      const n = Number(v || 0)
      if (!total) return '0%'
      // 极小占比也给 2% 的可见宽度，否则进度条看起来像一条分割线
      return Math.min(Math.max((n / total) * 100, n > 0 ? 2 : 0), 100) + '%'
    },
    barHeight(v) {
      const n = Number(v || 0)
      if (!n) return 0
      return Math.min(Math.max((n / this.maxTrend) * 100, 2), 100)
    },
    // 30 天视图下标签会挤成一团，隔三个显示一个，最后一根始终显示
    showLabel(idx) {
      if (this.days <= 14) return true
      return idx % 3 === 0 || idx === this.trend.length - 1
    },
    load() {
      this.loading = true
      getDashboardOverview(this.days).then(res => {
        const d = res.data || {}
        this.kpis = d.kpis || {}
        this.trend = d.trend || []
        this.todos = d.todos || []
        this.recentUsers = (d.recentUsers || []).slice(0, 5)
        this.updatedAt = this.now()
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    now() {
      const d = new Date()
      const p = n => (n < 10 ? '0' + n : '' + n)
      return `${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
    }
  }
}
</script>

<style lang="scss" scoped>
.db-page {
  padding: 0;
}

/* 口径说明条：与原型一致的信息条样式 */
.db-hint {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 10px 16px;
  margin-bottom: 14px;
  border-radius: 10px;
  background: var(--brand-soft);
  color: #2a4d99;
  font-size: 12.5px;
  line-height: 1.6;

  i {
    font-size: 14px;
    line-height: 1.6;
    flex: none;
  }

  b {
    font-weight: 600;
  }
}

/* KPI 右上角趋势：原型是纯文字，不用胶囊 */
.db-trend {
  font-size: 12px;
  font-weight: 500;
  color: var(--muted-light);
  white-space: nowrap;

  &.up { color: var(--green); }
  &.down { color: var(--red); }
  &.warn { color: var(--orange); }
  &.flat { color: var(--muted-light); }
}

.db-row {
  display: grid;
  grid-template-columns: minmax(0, 1.6fr) minmax(300px, 1fr);
  gap: 16px;
  align-items: stretch;
  margin-top: 14px;
}

.db-row-bottom {
  grid-template-columns: minmax(0, 1.6fr) minmax(300px, 1fr);
}

/* 网格里第二张卡片不要继承 .pn-card + .pn-card 的上外边距，否则高度对不齐 */
.db-row > .pn-card + .pn-card {
  margin-top: 0;
}

/* 柱状图：原型用纯 CSS 柱子，比图表库更贴设计稿 */
.db-bars {
  display: flex;
  align-items: flex-end;
  gap: 12px;
  height: 164px;
  padding: 14px 20px 10px;

  &.is-dense {
    gap: 5px;

    .db-bar-label { font-size: 10px; }
  }
}

.db-bar-item {
  flex: 1;
  min-width: 0;
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
}

.db-bar-val {
  font-size: 11px;
  color: #5d6b83;
  line-height: 1.2;
  height: 14px;
  flex: none;
}

/* 柱子轨道：撑满剩余高度，柱子从底部往上长 */
.db-bar-track {
  flex: 1;
  width: 100%;
  max-width: 34px;
  display: flex;
  align-items: flex-end;
  background: #f5f7fb;
  border-radius: 6px 6px 2px 2px;
  overflow: hidden;
  min-height: 0;
}

.db-bar {
  width: 100%;
  border-radius: 6px 6px 2px 2px;
  background: linear-gradient(180deg, #6f97ff, #2f6bff);
  transition: height 0.3s;

  &.is-last {
    background: linear-gradient(180deg, #c3d3ff, #a9c1ff);
  }
}

.db-bar-label {
  font-size: 11px;
  color: var(--muted);
  white-space: nowrap;
  flex: none;
}

/* 待办 */
.db-todo {
  list-style: none;
  margin: 0;
  padding: 4px 0 8px;

  li {
    display: flex;
    align-items: center;
    gap: 10px;
    padding: 12px 18px;
    border-bottom: 1px solid var(--line-soft);
    font-size: 13px;

    &:last-child {
      border-bottom: 0;
    }
  }
}

.db-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  flex: none;
  background: var(--brand);

  &.ok { background: var(--green); }
  &.warn { background: var(--orange); }
  &.danger { background: var(--red); }
  &.info { background: var(--brand); }
  &.muted { background: var(--muted-light); }
}

.db-todo-text {
  flex: 1;
  min-width: 0;
  color: var(--text-sub);
  line-height: 1.5;
}

.db-go {
  flex: none;
  font-size: 12.5px;
  color: var(--brand);
  text-decoration: none;

  &:hover {
    color: var(--brand-hover);
  }
}

/* 最近注册 */
.db-users {
  list-style: none;
  margin: 0;
  padding: 6px 0 8px;

  li {
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 9px 18px;
    border-bottom: 1px solid var(--line-soft);

    &:last-child {
      border-bottom: 0;
    }
  }
}

.db-avatar {
  width: 32px;
  height: 32px;
  border-radius: 9px;
  flex: none;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--brand-soft);
  color: var(--brand);
  font-size: 13px;
  font-weight: 600;
}

.db-user-main {
  flex: 1;
  min-width: 0;
}

.db-user-name {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 600;
  color: var(--text);
  line-height: 1.4;
}

.db-user-mail {
  margin-top: 2px;
  font-size: 12px;
  color: var(--muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.db-user-meta {
  flex: none;
  display: flex;
  align-items: center;
  gap: 12px;
}

.db-time {
  font-size: 12px;
  color: var(--muted-light);
  white-space: nowrap;
  font-variant-numeric: tabular-nums;
}

/* 构成拆分 */
.db-split {
  padding: 6px 18px 16px;
}

.db-split-group {
  & + .db-split-group {
    margin-top: 18px;
    padding-top: 16px;
    border-top: 1px solid var(--line-soft);
  }
}

.db-split-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
  font-weight: 600;
  color: var(--text);
  margin-bottom: 12px;
}

.db-split-total {
  font-size: 12px;
  font-weight: 400;
  color: var(--muted);
}

.db-split-row {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 12.5px;
  color: var(--text-sub);

  & + .db-split-row {
    margin-top: 10px;
  }

  .pn-bar {
    flex: 1;
    min-width: 60px;
  }
}

.db-split-label {
  width: 76px;
  flex: none;
  color: var(--muted);
}

.db-split-num {
  width: 42px;
  flex: none;
  text-align: right;
  font-variant-numeric: tabular-nums;
  color: var(--text);
}

@media (max-width: 1200px) {
  .db-row,
  .db-row-bottom {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
