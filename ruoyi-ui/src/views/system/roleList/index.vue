<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>角色权限</h2>
        <p>菜单与操作权限分配</p>
      </div>
      <div class="pn-head-ops">
        <el-button type="primary" size="small" icon="el-icon-plus" @click="openCreate">新建角色</el-button>
      </div>
    </div>

    <div class="pn-card">
      <div class="pn-card-head">
        <div>
          <h3>角色权限</h3>
          <p>
            菜单权限 + 操作权限（含撤回、退款等敏感操作） · 共 {{ fmt(stats.total) }} 个角色 ·
            已分配成员 {{ fmt(stats.memberTotal) }} 个 · 无成员 {{ fmt(stats.emptyTotal) }} 个
          </p>
        </div>
        <div class="pn-head-ops">
          <el-input
            v-model="keyword"
            size="small"
            placeholder="搜索角色名称 / 权限字符"
            clearable
            prefix-icon="el-icon-search"
            style="width: 220px"
            @keyup.enter.native="getList"
            @clear="getList"
          />
        </div>
      </div>

      <el-table v-loading="loading" :data="list">
        <el-table-column label="角色名称" min-width="180">
          <template slot-scope="scope">
            <div class="role-name">
              <span class="pn-cell-strong">{{ scope.row.roleName }}</span>
              <span class="pn-chip is-gray role-key">{{ scope.row.roleKey }}</span>
              <span v-if="scope.row.status === '1'" class="pn-chip is-red">已停用</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="成员数" width="110">
          <template slot-scope="scope">
            <span class="pn-cell-strong">{{ fmt(scope.row.memberCount) }} 人</span>
          </template>
        </el-table-column>
        <el-table-column label="权限摘要" min-width="380">
          <template slot-scope="scope">
            <span class="summary">{{ scope.row.summary }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="170" align="right">
          <template slot-scope="scope">
            <div class="pn-ops" style="justify-content: flex-end">
              <span class="pn-op" @click="openPermission(scope.row)">编辑权限</span>
              <span class="pn-op" @click="openMembers(scope.row)">查看成员</span>
            </div>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">还没有角色</div>
        </template>
      </el-table>

      <div class="pn-pager">
        <span class="total-text">共 {{ fmt(list.length) }} 条</span>
      </div>
    </div>

    <!-- 编辑权限 -->
    <el-dialog
      :title="'编辑权限 · ' + current.roleName"
      :visible.sync="permOpen"
      width="620px"
      append-to-body
      @opened="expandTree('permTree')"
    >
      <div class="dialog-tip" :class="{ 'is-warn': builtin }">
        <template v-if="builtin">
          <b>超级管理员</b>是内置角色，默认拥有全部菜单与操作权限，权限不可缩减。如需受控账号，请另建角色后分配。
        </template>
        <template v-else>
          勾选该角色可访问的菜单与可执行的操作。保存后写入 <b>sys_role_menu</b>，属于该角色的账号下次登录生效。
        </template>
      </div>
      <div class="tree-wrap" :class="{ 'is-readonly': builtin }">
        <el-tree
          ref="permTree"
          :data="tree"
          show-checkbox
          node-key="id"
          :props="{ label: 'label', children: 'children' }"
          :default-checked-keys="checkedKeys"
          :default-expand-all="false"
        >
          <span slot-scope="{ data }" class="tree-node">
            <span>{{ data.label }}</span>
            <span v-if="data.type === 'F'" class="pn-chip is-gray node-tag">按钮</span>
            <span v-else-if="data.perms" class="node-perms">{{ data.perms }}</span>
          </span>
        </el-tree>
      </div>
      <span slot="footer">
        <el-button size="small" @click="permOpen = false">{{ builtin ? '关闭' : '取消' }}</el-button>
        <el-button v-if="!builtin" type="primary" size="small" :loading="saving" @click="submitPermission">保存</el-button>
      </span>
    </el-dialog>

    <!-- 查看成员 -->
    <el-dialog :title="'成员 · ' + current.roleName" :visible.sync="memberOpen" width="560px" append-to-body>
      <el-table :data="members" size="small" v-loading="memberLoading">
        <el-table-column label="账号" min-width="120">
          <template slot-scope="scope">
            <span class="mono">{{ scope.row.userName }}</span>
          </template>
        </el-table-column>
        <el-table-column label="姓名" min-width="100" prop="nickName" />
        <el-table-column label="状态" width="90">
          <template slot-scope="scope">
            <span class="pn-chip" :class="scope.row.status === '0' ? 'is-green' : 'is-red'">
              {{ scope.row.status === '0' ? '正常' : '已停用' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="最近登录" width="140">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ scope.row.lastLogin || '从未登录' }}</span>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">该角色下还没有账号</div>
        </template>
      </el-table>
    </el-dialog>

    <!-- 新建角色 -->
    <el-dialog title="新建角色" :visible.sync="createOpen" width="620px" append-to-body @opened="expandTree('createTree')">
      <el-form ref="createForm" :model="createForm" :rules="rules" label-width="90px" size="small">
        <el-form-item label="角色名称" prop="roleName">
          <el-input v-model="createForm.roleName" placeholder="例如：内容运营" />
        </el-form-item>
        <el-form-item label="权限字符" prop="roleKey">
          <el-input v-model="createForm.roleKey" placeholder="英文标识，例如：content_ops" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="createForm.remark" placeholder="选填，例如权限范围说明" />
        </el-form-item>
        <el-form-item label="初始权限">
          <div class="tree-wrap is-small">
            <el-tree
              ref="createTree"
              :data="tree"
              show-checkbox
              node-key="id"
              :props="{ label: 'label', children: 'children' }"
            />
          </div>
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
import { listRoles, getRoleStats, getRoleMenuTree, saveRoleMenus, getRoleMembers, createRole } from '@/api/xmbj/auth'

export default {
  name: 'RoleList',
  data() {
    return {
      loading: true,
      saving: false,
      keyword: '',
      list: [],
      stats: {},
      tree: [],
      checkedKeys: [],
      current: {},
      builtin: false,
      permOpen: false,
      memberOpen: false,
      memberLoading: false,
      members: [],
      createOpen: false,
      createForm: { roleName: '', roleKey: '', remark: '' },
      rules: {
        roleName: [{ required: true, message: '请输入角色名称', trigger: 'blur' }],
        roleKey: [
          { required: true, message: '请输入权限字符', trigger: 'blur' },
          { pattern: /^[a-zA-Z0-9_]+$/, message: '只能包含字母、数字和下划线', trigger: 'blur' }
        ]
      }
    }
  },
  created() {
    this.getList()
    this.getStats()
    this.loadTree()
  },
  methods: {
    fmt(n) {
      return n === undefined || n === null ? 0 : n
    },
    getList() {
      this.loading = true
      listRoles({ keyword: this.keyword }).then(res => {
        this.list = res.data || []
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    getStats() {
      getRoleStats().then(res => {
        this.stats = res.data || {}
      }).catch(() => {})
    },
    loadTree(roleId) {
      return getRoleMenuTree(roleId).then(res => {
        const data = res.data || {}
        this.tree = data.tree || []
        this.checkedKeys = data.checked || []
        return data
      }).catch(() => ({ tree: [], checked: [] }))
    },
    expandTree(refName) {
      this.$nextTick(() => {
        const t = this.$refs[refName]
        if (!t) return
        Object.keys(t.store.nodesMap || {}).forEach(k => {
          const node = t.store.nodesMap[k]
          if (node.level <= 2) node.expanded = true
        })
      })
    },
    openPermission(row) {
      this.current = row
      this.saving = false
      // 内置超管：RuoYi 里 admin 角色绕过权限校验，实际拥有全部权限，
      // 这里按「全选 + 只读」展示，避免出现「摘要说全部、树里却全空」的矛盾。
      this.builtin = row.roleKey === 'admin'
      this.loadTree(row.roleId).then(() => {
        if (this.builtin) {
          this.checkedKeys = this.flattenIds(this.tree)
        }
        this.permOpen = true
      })
    },
    flattenIds(nodes) {
      const out = []
      const walk = arr => {
        (arr || []).forEach(n => {
          out.push(n.id)
          if (n.children && n.children.length) walk(n.children)
        })
      }
      walk(nodes)
      return out
    },
    submitPermission() {
      if (this.builtin) {
        this.$modal.msgWarning('超级管理员为内置角色，权限不可调整')
        return
      }
      const t = this.$refs.permTree
      if (!t) return
      // 半选父节点也要落库，否则父菜单缺失会导致子菜单不显示
      const ids = t.getCheckedKeys().concat(t.getHalfCheckedKeys())
      this.saving = true
      saveRoleMenus(this.current.roleId, ids).then(res => {
        this.$modal.msgSuccess(res.msg || '已保存')
        this.permOpen = false
        this.saving = false
        this.getList()
        this.getStats()
      }).catch(() => {
        this.saving = false
      })
    },
    openMembers(row) {
      this.current = row
      this.members = []
      this.memberOpen = true
      this.memberLoading = true
      getRoleMembers(row.roleId).then(res => {
        this.members = res.data || []
        this.memberLoading = false
      }).catch(() => {
        this.memberLoading = false
      })
    },
    openCreate() {
      this.createForm = { roleName: '', roleKey: '', remark: '' }
      this.createOpen = true
      this.$nextTick(() => {
        this.$refs.createForm && this.$refs.createForm.clearValidate()
        if (this.$refs.createTree) this.$refs.createTree.setCheckedKeys([])
      })
    },
    submitCreate() {
      this.$refs.createForm.validate(valid => {
        if (!valid) return
        const t = this.$refs.createTree
        const menuIds = t ? t.getCheckedKeys().concat(t.getHalfCheckedKeys()) : []
        this.saving = true
        createRole({ ...this.createForm, menuIds }).then(res => {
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

.role-name {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.role-key {
  font-size: 11px;
}

.summary {
  color: var(--muted);
  font-size: 13px;
}

.tree-wrap {
  max-height: 380px;
  overflow: auto;
  border: 1px solid var(--border, #eceef3);
  border-radius: 8px;
  padding: 8px 12px;

  &.is-small {
    max-height: 220px;
  }

  &.is-readonly {
    pointer-events: none;
    opacity: 0.85;
    background: #f7f8fa;
  }
}

.dialog-tip.is-warn {
  background: rgba(230, 162, 60, 0.1);
  color: #8a6420;
}

.tree-node {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.node-tag {
  font-size: 10px;
  padding: 0 6px;
}

.node-perms {
  font-size: 11px;
  color: var(--muted);
  font-family: Consolas, Monaco, 'Courier New', monospace;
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
</style>
