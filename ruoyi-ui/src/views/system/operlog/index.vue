<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>操作日志</h2>
        <p>后台操作审计</p>
      </div>
      <div class="pn-head-ops">
        <el-button size="small" icon="el-icon-download" @click="handleExport">导出日志</el-button>
      </div>
    </div>

    <div class="pn-card">
      <div class="pn-card-head">
        <div>
          <h3>后台操作日志</h3>
          <p>
            管理员全部操作留痕，审计溯源 · 共 {{ fmt(stats.total) }} 条 · 成功 {{ fmt(stats.successTotal) }} · 失败 {{ fmt(stats.failTotal) }}
            <span v-if="stats.lastTime" class="pn-updated">最近一次 {{ shortTime(stats.lastTime) }}</span>
          </p>
        </div>
      </div>

      <div class="pn-toolbar">
        <el-input
          v-model="queryParams.keyword"
          size="small"
          placeholder="搜索操作人 / 操作内容"
          clearable
          prefix-icon="el-icon-search"
          style="width: 260px"
          @keyup.enter.native="handleQuery"
          @clear="handleQuery"
        />
        <el-select v-model="queryParams.title" size="small" style="width: 160px" @change="handleQuery">
          <el-option label="全部模块" value="all" />
          <el-option v-for="item in modules" :key="item" :label="item" :value="item" />
        </el-select>
        <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
        <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
        <div class="pn-toolbar-spacer" />
        <span class="sort-note">按操作时间倒序</span>
      </div>

      <el-table v-loading="loading" :data="list">
        <el-table-column label="时间" width="170">
          <template slot-scope="scope">
            <span class="mono">{{ scope.row.operTime }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作人" width="130">
          <template slot-scope="scope">
            <span class="cell-text">{{ scope.row.operName }}</span>
          </template>
        </el-table-column>
        <el-table-column label="模块" width="150">
          <template slot-scope="scope">
            <span class="cell-text">{{ scope.row.title }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作类型" width="120">
          <template slot-scope="scope">
            <span class="pn-chip dot-chip" :class="typeClass(scope.row.businessType)">
              <i class="dot" />{{ typeLabel(scope.row.businessType) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作内容" min-width="360">
          <template slot-scope="scope">
            <span class="content-text">{{ readable(scope.row.operParam) }}</span>
            <span v-if="scope.row.status === 1" class="fail-tag">失败：{{ scope.row.errorMsg || '未知原因' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="80" align="center">
          <template slot-scope="scope">
            <el-button type="text" size="mini" icon="el-icon-view" @click="handleDetail(scope.row)">详情</el-button>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">暂无操作记录，管理员在后台的写操作会自动留痕</div>
        </template>
      </el-table>

      <div class="pn-pager">
        <span class="total-text">共 {{ fmt(total) }} 条</span>
        <el-pagination
          background
          layout="prev, pager, next"
          :total="total"
          :page-size="queryParams.pageSize"
          :current-page.sync="queryParams.pageNum"
          @current-change="getList"
        />
      </div>
    </div>

    <el-drawer title="操作详情" :visible.sync="detailOpen" direction="rtl" size="620px" append-to-body>
      <div v-loading="detailLoading" class="pn-detail">
        <div class="pn-detail-title">{{ detail.title || '未命名模块' }}</div>
        <div class="pn-detail-meta">
          <span>{{ detail.operName || '未知' }}</span>
          <span class="dot">·</span>
          <span>{{ detail.operTime || '—' }}</span>
          <span class="dot">·</span>
          <span>{{ detail.operIp || '—' }}</span>
          <span v-if="detail.operLocation" class="dot">·</span>
          <span v-if="detail.operLocation">{{ detail.operLocation }}</span>
        </div>

        <div class="pn-detail-chips">
          <span class="pn-chip dot-chip" :class="typeClass(detail.businessType)">
            <i class="dot" />{{ typeLabel(detail.businessType) }}
          </span>
          <span class="pn-chip" :class="Number(detail.status) === 1 ? 'is-red' : 'is-green'">
            {{ Number(detail.status) === 1 ? '失败' : '成功' }}
          </span>
          <span class="pn-chip is-gray">{{ detail.requestMethod || '—' }}</span>
          <span class="pn-chip is-gray">{{ detail.costTime || 0 }} ms</span>
        </div>

        <div class="pn-detail-block">
          <div class="pn-detail-label">请求地址</div>
          <div class="pn-detail-value mono">{{ detail.operUrl || '—' }}</div>
        </div>

        <div class="pn-detail-block">
          <div class="pn-detail-label">接口方法</div>
          <div class="pn-detail-value mono">{{ detail.method || '—' }}</div>
        </div>

        <div class="pn-detail-block">
          <div class="pn-detail-label">请求参数</div>
          <pre class="pn-json">{{ pretty(detail.operParam) }}</pre>
        </div>

        <div class="pn-detail-block">
          <div class="pn-detail-label">返回结果</div>
          <pre class="pn-json">{{ pretty(detail.jsonResult) }}</pre>
        </div>

        <div v-if="Number(detail.status) === 1" class="pn-detail-block is-fail">
          <div class="pn-detail-label">错误信息</div>
          <div class="pn-detail-value">{{ detail.errorMsg || '未知原因' }}</div>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<script>
import { listOperLogs, getOperLogStats, listModules, getOperLogDetail } from '@/api/xmbj/oplog'

// 入参字段 → 中文列名，让「操作内容」读起来像一句话
const LABELS = {
  noticeId: '通知',
  title: '标题',
  noticeTitle: '标题',
  roleName: '角色',
  roleKey: '权限字符',
  userName: '账号',
  nickName: '姓名',
  userId: '账号ID',
  roleId: '角色ID',
  deptId: '部门',
  status: '状态',
  keyword: '关键词',
  state: '发布状态',
  kind: '类型',
  position: '展示位置',
  target: '推送对象',
  ids: 'ID'
}

// 枚举字段 → 中文，避免日志里出现 kind system 这种半截英文
const VALUE_LABELS = {
  kind: { system: '系统公告', version: '版本更新', promo: '营销活动', maintain: '维护通知' },
  position: { popup_msg: '弹窗 + 消息中心', banner: '顶部横幅', msg: '消息中心列表', popup: '弹窗通知' },
  target: { all: '全部用户', member: '会员用户', non_member: '非会员用户' },
  state: { draft: '草稿', published: '已发布', offline: '已下线' },
  status: { 0: '正常', 1: '停用' }
}

export default {
  name: 'OperLogCenter',
  data() {
    return {
      loading: true,
      list: [],
      total: 0,
      stats: {},
      modules: [],
      // 详情抽屉
      detailOpen: false,
      detailLoading: false,
      detail: {},
      queryParams: { pageNum: 1, pageSize: 10, keyword: '', title: 'all' }
    }
  },
  created() {
    this.getList()
    this.getStats()
    this.loadModules()
  },
  methods: {
    fmt(n) {
      return n === undefined || n === null ? 0 : n
    },
    getList() {
      this.loading = true
      listOperLogs(this.queryParams).then(res => {
        this.list = res.rows || []
        this.total = res.total || 0
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    getStats() {
      getOperLogStats({ keyword: this.queryParams.keyword, title: this.queryParams.title }).then(res => {
        this.stats = res.data || {}
      }).catch(() => {})
    },
    /** 后端返回 ISO 时间，只取「时:分」够用 */
    shortTime(value) {
      if (!value) return '—'
      return String(value).replace('T', ' ').slice(5, 16)
    },
    resetQuery() {
      this.queryParams.keyword = ''
      this.queryParams.title = 'all'
      this.handleQuery()
    },
    loadModules() {
      listModules().then(res => {
        this.modules = res.data || []
      }).catch(() => {})
    },
    handleQuery() {
      this.queryParams.pageNum = 1
      this.getList()
      this.getStats()
    },
    typeLabel(value) {
      const map = { 1: '新增', 2: '修改', 3: '删除', 4: '授权', 5: '导出', 6: '导入', 7: '强退', 8: '生成代码', 9: '清空数据' }
      return map[value] || '其它'
    },
    typeClass(value) {
      if (value === 1) return 'is-green'
      if (value === 3 || value === 7) return 'is-orange'
      if (value === 9) return 'is-red'
      if (value === 2 || value === 4 || value === 5 || value === 6) return 'is-blue'
      return 'is-gray'
    },
    /** 入参 JSON 洗成可读文本：跳过长正文，只留有意义的业务字段 */
    readable(param) {
      const text = (param || '').trim()
      if (!text || text === '{}' || text === 'null' || text === '[]') {
        return '—'
      }
      if (/^\d+$/.test(text)) {
        return 'ID ' + text
      }
      // RuoYi 会把 @PathVariable 与请求体拼成 "2 {"menuIds":[...]}"，先拆出前缀再解析
      let body = text
      let prefix = ''
      const mixed = text.match(/^([\w-]+)\s+(\{[\s\S]*\}|\[[\s\S]*\])$/)
      if (mixed) {
        prefix = 'ID ' + mixed[1] + ' · '
        body = mixed[2]
      }
      let data
      try {
        data = JSON.parse(body)
      } catch (e) {
        return text.replace(/\s+/g, ' ').slice(0, 80)
      }
      if (Array.isArray(data)) {
        const items = data.slice(0, 5).map(item => this.flat(item)).join('，')
        return prefix + data.length + ' 条：' + items.slice(0, 80)
      }
      if (typeof data !== 'object' || !data) {
        return prefix + String(data).slice(0, 80)
      }
      const skip = ['content', 'summary', 'jsonResult', 'menuIds', 'roleIds', 'password', 'params']
      const parts = []
      Object.keys(data).forEach(key => {
        if (skip.indexOf(key) > -1) return
        const value = data[key]
        if (value === null || value === '' || typeof value === 'object') return
        const label = LABELS[key] || key
        let shown = String(value).replace(/\s+/g, ' ').slice(0, 48)
        if (VALUE_LABELS[key] && VALUE_LABELS[key][shown]) {
          shown = VALUE_LABELS[key][shown]
        }
        parts.push(key === 'title' || key === 'noticeTitle' ? '《' + shown + '》' : label + ' ' + shown)
      })
      return parts.length ? prefix + parts.slice(0, 4).join(' · ') : (prefix || '—')
    },
    flat(item) {
      if (item === null || item === undefined) return ''
      if (typeof item !== 'object') return String(item)
      return Object.keys(item).map(key => item[key]).filter(v => v !== null && typeof v !== 'object').join('/')
    },
    /** 详情：列表里的入参是清洗后的摘要，这里拉完整原始报文 */
    handleDetail(row) {
      this.detail = row
      this.detailOpen = true
      this.detailLoading = true
      getOperLogDetail(row.operId).then(res => {
        this.detail = res.data || row
        this.detailLoading = false
      }).catch(() => {
        this.detailLoading = false
      })
    },
    /** JSON 美化，非 JSON 原样返回 */
    pretty(value) {
      const text = (value || '').trim()
      if (!text || text === 'null') return '—'
      try {
        return JSON.stringify(JSON.parse(text), null, 2)
      } catch (e) {
        return text
      }
    },
    handleExport() {
      this.download('/xmbj/oplog/export', this.queryParams, '操作日志_' + this.parseTime(new Date(), '{y}{m}{d}') + '.csv')
    }
  }
}
</script>

<style lang="scss" scoped>
.pn-page {
  padding-top: 20px;
}

.sort-note {
  font-size: 12px;
  color: var(--muted-light);
}

.mono {
  font-family: Consolas, Monaco, 'Courier New', monospace;
  font-size: 12px;
  color: var(--text-sub);
}

.cell-text {
  font-size: 13px;
  color: var(--text-sub);
}

.content-text {
  font-size: 13px;
  color: var(--text-sub);
  word-break: break-all;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.fail-tag {
  margin-left: 8px;
  font-size: 12px;
  color: var(--red);
}

.dot-chip {
  gap: 5px;

  .dot {
    width: 5px;
    height: 5px;
    border-radius: 50%;
    background: currentColor;
    display: inline-block;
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
}

.pn-detail {
  padding: 0 20px 24px;

  .mono {
    font-family: Consolas, Monaco, 'Courier New', monospace;
    font-size: 12px;
  }
}

.pn-json {
  margin: 0;
  padding: 10px 12px;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 6px;
  color: var(--text);
  font-family: Consolas, Monaco, 'Courier New', monospace;
  font-size: 12px;
  line-height: 1.6;
  max-height: 260px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-all;
}

.pn-detail-block.is-fail {
  background: #fdf2f2;
}
</style>
