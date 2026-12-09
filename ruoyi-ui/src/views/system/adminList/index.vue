<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>管理员</h2>
        <p>后台账号管理</p>
      </div>
      <div class="pn-head-ops">
        <el-button type="primary" size="small" icon="el-icon-plus" @click="openCreate">新增管理员</el-button>
      </div>
    </div>

    <div class="pn-card">
      <div class="pn-card-head">
        <div>
          <h3>管理员列表</h3>
          <p>
            后台账号与角色分配 · 共 {{ fmt(stats.total) }} 个账号 · 启用 {{ fmt(stats.normalTotal) }} · 停用 {{ fmt(stats.disabledTotal) }} · {{ fmt(stats.roleTotal) }} 个角色
          </p>
        </div>
      </div>

      <div class="pn-toolbar">
        <el-form :model="queryParams" size="small" :inline="true" @submit.native.prevent>
          <el-form-item>
            <el-input
              v-model="queryParams.keyword"
              placeholder="搜索账号 / 姓名 / 手机号"
              clearable
              prefix-icon="el-icon-search"
              style="width: 230px"
              @keyup.enter.native="handleQuery"
              @clear="handleQuery"
            />
          </el-form-item>
          <el-form-item>
            <el-select v-model="queryParams.status" placeholder="全部状态" style="width: 120px" @change="handleQuery">
              <el-option label="全部状态" value="all" />
              <el-option label="正常" value="normal" />
              <el-option label="已停用" value="disabled" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" size="mini" icon="el-icon-search" @click="handleQuery">搜索</el-button>
            <el-button size="mini" icon="el-icon-refresh" @click="resetQuery">重置</el-button>
          </el-form-item>
        </el-form>
      </div>

      <el-table v-loading="loading" :data="list">
        <el-table-column label="账号" min-width="140">
          <template slot-scope="scope">
            <span class="mono">{{ scope.row.userName }}</span>
          </template>
        </el-table-column>
        <el-table-column label="姓名" min-width="120">
          <template slot-scope="scope">
            <span class="pn-cell-strong">{{ scope.row.nickName }}</span>
            <span v-if="scope.row.remark" class="pn-cell-sub">{{ scope.row.remark }}</span>
          </template>
        </el-table-column>
        <el-table-column label="角色" min-width="200">
          <template slot-scope="scope">
            <div class="role-cell">
              <span
                v-for="(name, i) in roleListOf(scope.row)"
                :key="i"
                class="pn-chip is-blue"
              >{{ name }}</span>
              <span v-if="!roleListOf(scope.row).length" class="pn-chip is-gray">未分配角色</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template slot-scope="scope">
            <span class="pn-chip" :class="scope.row.status === '0' ? 'is-green' : 'is-red'">
              {{ scope.row.status === '0' ? '正常' : '已停用' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="120">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ scope.row.createdAt || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="最近登录" width="150">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ scope.row.lastLogin || '从未登录' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="180" align="right">
          <template slot-scope="scope">
            <div class="pn-ops" style="justify-content: flex-end">
              <span class="pn-op" @click="openAssign(scope.row)">分配角色</span>
              <span
                v-if="scope.row.userId !== currentUserId"
                class="pn-op"
                :class="scope.row.status === '0' ? 'is-danger' : 'is-ok'"
                @click="toggleStatus(scope.row)"
              >{{ scope.row.status === '0' ? '停用' : '启用' }}</span>
              <span v-else class="pn-op is-muted">当前账号</span>
            </div>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">没有符合条件的后台账号</div>
        </template>
      </el-table>

      <div class="pn-pager">
        <span class="total-text">共 {{ fmt(total) }} 条</span>
        <pagination
          v-show="total > 0"
          :total="total"
          :page.sync="queryParams.pageNum"
          :limit.sync="queryParams.pageSize"
          layout="sizes, prev, pager, next, jumper"
          @pagination="getList"
        />
      </div>
    </div>

    <!-- 分配角色 -->
    <el-dialog title="分配角色" :visible.sync="assignOpen" width="460px" append-to-body>
      <div class="dialog-tip">
        账号 <b>{{ assignRow.userName }}</b> · {{ assignRow.nickName }}，可多选；保存后该账号下次登录时生效。
      </div>
      <el-checkbox-group v-model="assignRoleIds" class="role-group">
        <el-checkbox v-for="r in roles" :key="r.roleId" :label="r.roleId" :disabled="r.status === '1'">
          {{ r.roleName }}
          <span class="role-key">{{ r.roleKey }}</span>
          <span v-if="r.status === '1'" class="pn-chip is-gray" style="margin-left: 6px">已停用</span>
        </el-checkbox>
      </el-checkbox-group>
      <span slot="footer">
        <el-button size="small" @click="assignOpen = false">取消</el-button>
        <el-button type="primary" size="small" :loading="saving" @click="submitAssign">保存</el-button>
      </span>
    </el-dialog>

    <!-- 新增管理员 -->
    <el-dialog title="新增管理员" :visible.sync="createOpen" width="520px" append-to-body>
      <el-form ref="createForm" :model="createForm" :rules="rules" label-width="90px" size="small">
        <el-form-item label="账号" prop="userName">
          <el-input v-model="createForm.userName" placeholder="登录账号，创建后不可修改" />
        </el-form-item>
        <el-form-item label="姓名" prop="nickName">
          <el-input v-model="createForm.nickName" placeholder="显示名称" />
        </el-form-item>
        <el-form-item label="初始密码" prop="password">
          <el-input v-model="createForm.password" type="password" show-password placeholder="至少 5 位" />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="createForm.phone" placeholder="选填" />
        </el-form-item>
        <el-form-item label="邮箱">
          <el-input v-model="createForm.email" placeholder="选填" />
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="createForm.roleIds" multiple placeholder="选择角色" style="width: 100%">
            <el-option v-for="r in roles" :key="r.roleId" :label="r.roleName" :value="r.roleId" :disabled="r.status === '1'" />
          </el-select>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="createForm.remark" placeholder="选填，例如所属团队" />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button size="small" @click="createOpen = false">取消</el-button>
        <el-button type="primary" size="small" :loading="saving" @click="submitCreate">创建</el-button>
      </span>
    </el-dialog>
  </div>
</template>

<script>
import { listAdmins, getAdminStats, assignRoles, updateAdminStatus, createAdmin } from '@/api/xmbj/auth'
import { listRoles } from '@/api/xmbj/auth'
import store from '@/store'

export default {
  name: 'AdminList',
  data() {
    return {
      loading: true,
      saving: false,
      total: 0,
      list: [],
      stats: {},
      roles: [],
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        keyword: '',
        status: 'all'
      },
      assignOpen: false,
      assignRow: {},
      assignRoleIds: [],
      createOpen: false,
      createForm: {
        userName: '',
        nickName: '',
        password: '',
        phone: '',
        email: '',
        roleIds: [],
        remark: ''
      },
      rules: {
        userName: [{ required: true, message: '请输入登录账号', trigger: 'blur' }],
        nickName: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
        password: [
          { required: true, message: '请设置初始密码', trigger: 'blur' },
          { min: 5, message: '密码至少 5 位', trigger: 'blur' }
        ]
      }
    }
  },
  computed: {
    currentUserId() {
      const u = store.getters.id
      return u === undefined || u === null ? null : Number(u)
    }
  },
  created() {
    this.getList()
    this.getStats()
    this.loadRoles()
  },
  methods: {
    fmt(n) {
      return n === undefined || n === null ? 0 : n
    },
    roleListOf(row) {
      const names = row.roleNames || ''
      if (!names || names === '未分配角色') return []
      return String(names).split(' / ').filter(Boolean)
    },
    roleIdListOf(row) {
      const ids = row.roleIds
      if (!ids) return []
      return String(ids).split(',').filter(Boolean).map(Number)
    },
    loadRoles() {
      listRoles({}).then(res => {
        this.roles = res.data || []
      }).catch(() => {})
    },
    getList() {
      this.loading = true
      listAdmins(this.queryParams).then(res => {
        this.list = res.rows || []
        this.total = res.total || 0
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    getStats() {
      getAdminStats({ keyword: this.queryParams.keyword, status: this.queryParams.status }).then(res => {
        this.stats = res.data || {}
      }).catch(() => {})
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
    openAssign(row) {
      this.assignRow = row
      this.assignRoleIds = this.roleIdListOf(row)
      this.assignOpen = true
    },
    submitAssign() {
      this.saving = true
      assignRoles({ userId: this.assignRow.userId, roleIds: this.assignRoleIds }).then(res => {
        this.$modal.msgSuccess(res.msg || '已保存')
        this.assignOpen = false
        this.saving = false
        this.getList()
        this.getStats()
      }).catch(() => {
        this.saving = false
      })
    },
    toggleStatus(row) {
      const next = row.status === '0' ? '1' : '0'
      const action = next === '1' ? '停用' : '启用'
      this.$modal.confirm(`确认${action}账号「${row.userName}」？`).then(() => {
        return updateAdminStatus(row.userId, next)
      }).then(res => {
        this.$modal.msgSuccess(res.msg || ('已' + action))
        this.getList()
        this.getStats()
      }).catch(() => {})
    },
    openCreate() {
      this.createForm = { userName: '', nickName: '', password: '', phone: '', email: '', roleIds: [], remark: '' }
      this.createOpen = true
      this.$nextTick(() => {
        this.$refs.createForm && this.$refs.createForm.clearValidate()
      })
    },
    submitCreate() {
      this.$refs.createForm.validate(valid => {
        if (!valid) return
        this.saving = true
        createAdmin(this.createForm).then(res => {
          this.$modal.msgSuccess(res.msg || '已创建')
          this.createOpen = false
          this.saving = false
          this.getList()
          this.getStats()
        }).catch(() => {
          this.saving = false
        })
      })
    }
  }
}
</script>

<style lang="scss" scoped>
.pn-page {
  padding-top: 20px;
}

.mono {
  font-family: Consolas, Monaco, 'Courier New', monospace;
  font-size: 12px;
  color: var(--text);
}

.role-cell {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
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

  ::v-deep .pagination-container {
    margin-top: 0;
  }
}

.dialog-tip {
  font-size: 12px;
  color: var(--muted);
  background: rgba(47, 107, 255, 0.06);
  border-radius: 8px;
  padding: 8px 12px;
  margin-bottom: 12px;

  b {
    color: var(--text);
  }
}

.role-group {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.role-key {
  font-size: 11px;
  color: var(--muted);
  margin-left: 6px;
}
</style>
