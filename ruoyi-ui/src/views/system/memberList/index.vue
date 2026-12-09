<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>会员列表</h2>
        <p>会员开通与有效期管理</p>
      </div>
    </div>

    <div class="pn-card">
      <div class="pn-card-head">
        <div>
          <h3>会员列表</h3>
          <p>
            会员开通、续费、有效期与状态管理 · 有效 {{ fmt(stats.activeTotal) }} · 已过期 {{ fmt(stats.expiredTotal) }} · 已关闭 {{ fmt(stats.canceledTotal) }}
          </p>
        </div>
        <div class="pn-head-ops">
          <el-button v-hasPermi="['xmbj:member:renew']" size="mini" :disabled="!selectedRows.length" @click="openRenew(null)">
            批量续费<span v-if="selectedRows.length">（{{ selectedRows.length }}）</span>
          </el-button>
          <el-button v-hasPermi="['xmbj:member:open']" size="mini" type="primary" icon="el-icon-plus" @click="openOpenDialog">手动开通</el-button>
        </div>
      </div>

      <div class="pn-toolbar">
        <el-form :model="queryParams" ref="queryForm" size="small" :inline="true" v-show="showSearch" @submit.native.prevent>
          <el-form-item prop="keyword">
            <el-input
              v-model="queryParams.keyword"
              placeholder="搜索会员 / 手机号 / 套餐"
              clearable
              prefix-icon="el-icon-search"
              style="width: 220px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="status">
            <el-select v-model="queryParams.status" placeholder="全部状态" style="width: 130px" @change="handleQuery">
              <el-option label="全部状态" value="all" />
              <el-option label="有效" value="active" />
              <el-option label="已过期" value="expired" />
              <el-option label="已关闭" value="canceled" />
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

      <el-table ref="memberTable" v-loading="loading" :data="memberList" @selection-change="onSelect">
        <el-table-column type="selection" width="44" />
        <el-table-column label="会员用户" min-width="200" show-overflow-tooltip>
          <template slot-scope="scope">
            <div class="cell-user">
              <span class="avatar">{{ initial(scope.row.userName) }}</span>
              <div class="info">
                <span class="pn-cell-strong">
                  {{ scope.row.userName }}
                  <span v-if="dupUids[scope.row.uid]" class="pn-chip is-red is-tiny">重复订阅</span>
                </span>
                <span class="pn-cell-sub">{{ maskPhone(scope.row.phone) }}</span>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="套餐" min-width="140" show-overflow-tooltip>
          <template slot-scope="scope">
            <span class="pn-cell-strong">{{ scope.row.planName }}</span>
          </template>
        </el-table-column>
        <el-table-column label="开通时间" width="120">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ scope.row.startDate || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="到期时间" width="160">
          <template slot-scope="scope">
            <div class="expire">
              <span class="pn-cell-sub">{{ scope.row.endDate || '—' }}</span>
              <span v-if="scope.row.status === 'active'" class="pn-cell-hint">剩余 {{ scope.row.daysLeft }} 天</span>
              <span v-else-if="scope.row.status === 'expired'" class="pn-cell-hint is-muted">已过期</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template slot-scope="scope">
            <span class="pn-chip" :class="statusOf(scope.row.status).cls">{{ statusOf(scope.row.status).label }}</span>
          </template>
        </el-table-column>
        <el-table-column label="计费方式" width="110">
          <template slot-scope="scope">
            <span class="pn-chip is-gray">{{ scope.row.billingType === 'yearly' ? '年付' : '月付' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150" align="right">
          <template slot-scope="scope">
            <div class="pn-ops" style="justify-content: flex-end">
              <span v-hasPermi="['xmbj:member:renew']" class="pn-op" @click="openRenew(scope.row)">续费</span>
              <span v-if="scope.row.status === 'canceled'" class="pn-op is-disabled">已关闭</span>
              <span v-else v-hasPermi="['xmbj:member:cancel']" class="pn-op is-danger" @click="handleCancel(scope.row)">关闭会员</span>
            </div>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">
            暂无会员记录
            <p>订阅数据来自 af_user_subscriptions，可点右上角「手动开通」为会员开通套餐</p>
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

    <!-- 续费 -->
    <el-dialog :title="renewForm.ids.length > 1 ? '批量续费（' + renewForm.ids.length + ' 个会员）' : '会员续费'" :visible.sync="renewOpen" width="420px" append-to-body>
      <el-form :model="renewForm" label-width="86px" size="small">
        <el-form-item v-if="renewForm.ids.length === 1" label="会员">
          <span class="pn-cell-strong">{{ renewForm.userName }}</span>
        </el-form-item>
        <el-form-item label="续费周期">
          <el-radio-group v-model="renewForm.billingType">
            <el-radio label="monthly">1 个月</el-radio>
            <el-radio label="yearly">1 年</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="说明">
          <div class="form-tip">未过期的从原到期日往后加，已过期的从今天起算；续费后状态恢复为「有效」。</div>
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button size="small" @click="renewOpen = false">取 消</el-button>
        <el-button size="small" type="primary" :loading="saving" @click="submitRenew">确 定</el-button>
      </div>
    </el-dialog>

    <!-- 手动开通 -->
    <el-dialog title="手动开通会员" :visible.sync="openOpen" width="460px" append-to-body>
      <el-form :model="openForm" label-width="86px" size="small">
        <el-form-item label="会员用户">
          <el-select v-model="openForm.uid" filterable placeholder="选择用户" style="width: 100%">
            <el-option
              v-for="u in userOptions"
              :key="u.uid"
              :label="u.name + (u.phone ? ' · ' + u.phone : '')"
              :value="String(u.uid)"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="套餐">
          <el-select v-model="openForm.planId" placeholder="选择套餐" style="width: 100%">
            <el-option
              v-for="p in planOptions"
              :key="p.id"
              :label="(p.planNameCn || p.planName) + (p.isActive === 1 ? '' : '（已下架）')"
              :value="p.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="计费周期">
          <el-radio-group v-model="openForm.billingType">
            <el-radio label="monthly">1 个月</el-radio>
            <el-radio label="yearly">1 年</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="说明">
          <div class="form-tip">将直接写入 af_user_subscriptions，开通后立即生效。</div>
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button size="small" @click="openOpen = false">取 消</el-button>
        <el-button size="small" type="primary" :loading="saving" @click="submitOpen">确 定</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { listMembers, getMemberStats, renewMember, cancelMember, openMember, listPlans } from '@/api/xmbj/member'
import { listUsers } from '@/api/xmbj/userMgmt'

export default {
  name: 'MemberList',
  data() {
    return {
      loading: true,
      showSearch: true,
      saving: false,
      total: 0,
      memberList: [],
      selectedRows: [],
      stats: {},
      userOptions: [],
      planOptions: [],
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        keyword: '',
        status: 'all'
      },
      renewOpen: false,
      renewForm: { ids: [], userName: '', billingType: 'monthly' },
      openOpen: false,
      openForm: { uid: '', planId: '', billingType: 'monthly' }
    }
  },
  computed: {
    /**
     * 同一 uid 有两条及以上「生效中」订阅时标出来。
     * 库里确有这种数据（一条订阅被重复写入），页面上原本就是两行一模一样，
     * 运营看不出异常，也没法判断该关哪一条。
     */
    dupUids() {
      const seen = {}
      const dup = {}
      this.memberList.forEach(r => {
        if (r.status !== 'active') return
        if (seen[r.uid]) dup[r.uid] = true
        seen[r.uid] = true
      })
      return dup
    }
  },
  created() {
    this.getList()
    this.getStats()
  },
  methods: {
    fmt(n) {
      return n === undefined || n === null ? 0 : n
    },
    getList() {
      this.loading = true
      listMembers(this.queryParams).then(res => {
        this.memberList = res.rows || []
        this.total = res.total || 0
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    getStats() {
      getMemberStats({ keyword: this.queryParams.keyword, status: this.queryParams.status }).then(res => {
        this.stats = res.data || {}
      }).catch(() => {})
    },
    onSelect(rows) {
      this.selectedRows = rows || []
    },
    handleQuery() {
      this.queryParams.pageNum = 1
      this.getList()
      this.getStats()
    },
    resetQuery() {
      this.queryParams.keyword = ''
      this.queryParams.status = 'all'
      this.handleQuery()
    },
    openRenew(row) {
      if (!row && !this.selectedRows.length) {
        this.$modal.msgWarning('请先勾选需要续费的会员')
        return
      }
      this.renewForm = {
        ids: row ? [row.id] : this.selectedRows.map(r => r.id),
        userName: row ? row.userName : '',
        billingType: row && row.billingType === 'yearly' ? 'yearly' : 'monthly'
      }
      this.renewOpen = true
    },
    submitRenew() {
      const { ids, billingType } = this.renewForm
      this.saving = true
      // 串行执行并统计成败：Promise.all 一旦某个失败就直接进 catch，
      // 既不刷新列表也不提示失败，用户会以为全都没成功（实际前面几条已经改了）
      const queue = ids.slice()
      let ok = 0
      let failed = 0
      const finish = () => {
        this.saving = false
        this.renewOpen = false
        this.getList()
        this.getStats()
        if (this.$refs.memberTable) this.$refs.memberTable.clearSelection()
        if (failed === 0) {
          this.$modal.msgSuccess(ok > 1 ? `已为 ${ok} 个会员续费` : '续费成功')
        } else {
          this.$modal.msgWarning(`续费成功 ${ok} 个，失败 ${failed} 个，请核对列表`)
        }
      }
      const next = () => {
        if (!queue.length) {
          finish()
          return
        }
        const id = queue.shift()
        renewMember(id, billingType).then(() => {
          ok++
        }).catch(() => {
          failed++
        }).then(next)
      }
      next()
    },
    handleCancel(row) {
      this.$modal.confirm(`确认关闭「${row.userName}」的会员？关闭后状态变为已关闭，可再次续费恢复。`).then(() => {
        return cancelMember(row.id)
      }).then(() => {
        this.$modal.msgSuccess('已关闭会员')
        this.getList()
        this.getStats()
      }).catch(() => {})
    },
    openOpenDialog() {
      this.openForm = { uid: '', planId: '', billingType: 'monthly' }
      this.openOpen = true
      if (!this.userOptions.length) {
        listUsers({ pageNum: 1, pageSize: 200 }).then(res => {
          this.userOptions = res.rows || []
        }).catch(() => {})
      }
      if (!this.planOptions.length) {
        listPlans({}).then(res => {
          this.planOptions = (res.data || []).filter(p => p.isActive === 1)
        }).catch(() => {})
      }
    },
    submitOpen() {
      if (!this.openForm.uid || !this.openForm.planId) {
        this.$modal.msgWarning('请选择会员用户和套餐')
        return
      }
      this.saving = true
      openMember(this.openForm).then(() => {
        this.saving = false
        this.openOpen = false
        this.$modal.msgSuccess('开通成功')
        this.getList()
        this.getStats()
      }).catch(() => {
        this.saving = false
      })
    },
    statusOf(status) {
      const map = {
        active: { label: '有效', cls: 'is-green' },
        expired: { label: '已过期', cls: 'is-gray' },
        canceled: { label: '已关闭', cls: 'is-red' }
      }
      return map[status] || { label: status || '—', cls: 'is-gray' }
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
    }
  }
}
</script>

<style lang="scss" scoped>
.pn-page {
  padding-top: 20px;
}

/* 「重复订阅」小标：比常规 chip 更矮，跟在昵称后面不撑行高 */
.pn-chip.is-tiny {
  height: 17px;
  padding: 0 6px;
  font-size: 11px;
  font-weight: 400;
  line-height: 17px;
}

.pn-cell-hint {
  font-size: 11px;
  color: #2f6bff;

  &.is-muted {
    color: #a9b3c5;
  }
}

.expire {
  display: flex;
  flex-direction: column;
  line-height: 1.45;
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

.pn-op.is-danger {
  color: #e5484d;
}

.form-tip {
  font-size: 12px;
  line-height: 1.7;
  color: #77839a;
}

.pn-op.is-disabled {
  color: #bcc5d4;
  cursor: default;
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
