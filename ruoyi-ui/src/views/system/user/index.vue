<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>管理员</h2>
        <p>后台账号与所属部门，账号停用后立即失去登录能力</p>
      </div>
      <div class="pn-ops">
        <el-button
          type="primary"
          icon="el-icon-plus"
          size="mini"
          @click="handleAdd"
          v-hasPermi="['system:user:add']"
        >新增管理员</el-button>
      </div>
    </div>

    <div class="pn-kpi-grid">
      <div class="pn-kpi">
        <div class="pn-kpi-label">管理员总数</div>
        <div class="pn-kpi-val">{{ stats.userTotal || 0 }}<small>人</small></div>
        <div class="pn-kpi-trend">不含已删除账号</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">正常</div>
        <div class="pn-kpi-val">{{ stats.normalCount || 0 }}<small>人</small></div>
        <div class="pn-kpi-trend">可正常登录后台</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">已停用</div>
        <div class="pn-kpi-val">{{ stats.disabledCount || 0 }}<small>人</small></div>
        <div class="pn-kpi-trend">登录会被拒绝</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">今日登录</div>
        <div class="pn-kpi-val">{{ stats.todayLogin || 0 }}<small>人</small></div>
        <div class="pn-kpi-trend">按最后登录时间统计</div>
      </div>
    </div>

    <div class="pn-card">
      <div class="pn-toolbar">
        <el-form :model="queryParams" ref="queryForm" size="small" :inline="true" v-show="showSearch" @submit.native.prevent>
          <el-form-item prop="userName">
            <el-input
              v-model="queryParams.userName"
              placeholder="用户账号"
              clearable
              style="width: 150px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="nickName">
            <el-input
              v-model="queryParams.nickName"
              placeholder="用户名称"
              clearable
              style="width: 150px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="phonenumber">
            <el-input
              v-model="queryParams.phonenumber"
              placeholder="手机号码"
              clearable
              style="width: 150px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="status">
            <el-select v-model="queryParams.status" placeholder="账号状态" clearable style="width: 130px">
              <el-option label="正常" value="0" />
              <el-option label="停用" value="1" />
            </el-select>
          </el-form-item>
          <el-form-item prop="deptId">
            <el-select v-model="queryParams.deptId" placeholder="所属部门" clearable style="width: 150px">
              <el-option v-for="dept in deptList" :key="dept.deptId" :label="dept.deptName" :value="dept.deptId" />
            </el-select>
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
          v-hasPermi="['system:user:export']"
        >导出</el-button>
        <right-toolbar :showSearch.sync="showSearch" @queryTable="getList" />
      </div>

      <el-table v-loading="loading" :data="userList">
        <el-table-column label="管理员" min-width="220">
          <template slot-scope="scope">
            <div class="pn-cell-strong">{{ scope.row.nickName || '未命名' }}</div>
            <div class="pn-cell-sub">{{ scope.row.userName }}</div>
          </template>
        </el-table-column>
        <el-table-column label="部门" width="160">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ (scope.row.dept && scope.row.dept.deptName) || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="联系方式" min-width="230">
          <template slot-scope="scope">
            <div class="pn-cell-strong">{{ scope.row.phonenumber || '—' }}</div>
            <div class="pn-cell-sub">{{ scope.row.email || '未填邮箱' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template slot-scope="scope">
            <el-switch
              :value="scope.row.status === '0'"
              :disabled="scope.row.userId === 1"
              @change="v => handleStatusChange(scope.row, v)"
            />
          </template>
        </el-table-column>
        <el-table-column label="最后登录" width="200">
          <template slot-scope="scope">
            <div class="pn-cell-strong">{{ scope.row.loginIp || '—' }}</div>
            <div class="pn-cell-sub">{{ parseTime(scope.row.loginDate) || '从未登录' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="220" align="right">
          <template slot-scope="scope">
            <div class="pn-ops" style="justify-content: flex-end">
              <span class="pn-op" @click="handleUpdate(scope.row)" v-hasPermi="['system:user:edit']">编辑</span>
              <span class="pn-op" @click="handleResetPwd(scope.row)" v-hasPermi="['system:user:resetPwd']">重置密码</span>
              <span class="pn-op" @click="handleRecord(scope.row)" v-hasPermi="['system:record:list']">登录记录</span>
              <span
                class="pn-op is-danger"
                v-if="scope.row.userId !== 1"
                @click="handleDelete(scope.row)"
                v-hasPermi="['system:user:remove']"
              >删除</span>
            </div>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">暂无管理员账号</div>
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

    <!-- 添加或修改管理员 -->
    <el-dialog :title="title" :visible.sync="open" width="520px" append-to-body>
      <el-form ref="form" :model="form" :rules="rules" label-width="88px">
        <el-form-item label="用户账号" prop="userName">
          <el-input v-model="form.userName" placeholder="请输入用户账号" :disabled="form.userId != null" />
        </el-form-item>
        <el-form-item label="用户名称" prop="nickName">
          <el-input v-model="form.nickName" placeholder="请输入用户名称" />
        </el-form-item>
        <el-form-item label="手机号码" prop="phonenumber">
          <el-input v-model="form.phonenumber" placeholder="请输入手机号码" />
        </el-form-item>
        <el-form-item label="用户邮箱" prop="email">
          <el-input v-model="form.email" placeholder="请输入用户邮箱" />
        </el-form-item>
        <el-form-item label="用户性别" prop="sex">
          <el-select v-model="form.sex" placeholder="请选择用户性别" style="width: 100%">
            <el-option label="男" value="0" />
            <el-option label="女" value="1" />
            <el-option label="未知" value="2" />
          </el-select>
        </el-form-item>
        <el-form-item label="所属部门" prop="deptId">
          <el-select v-model="form.deptId" placeholder="请选择部门" style="width: 100%">
            <el-option v-for="dept in deptList" :key="dept.deptId" :label="dept.deptName" :value="dept.deptId" />
          </el-select>
        </el-form-item>
        <el-form-item label="账号状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio label="0">正常</el-radio>
            <el-radio label="1">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="form.userId == null" label="初始密码" prop="password">
          <el-input v-model="form.password" type="password" placeholder="请输入初始密码" show-password />
        </el-form-item>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button @click="cancel">取 消</el-button>
        <el-button type="primary" @click="submitForm">确 定</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { listUser, getUser, delUser, addUser, updateUser, resetUserPwd, changeUserStatus, getUserStats } from "@/api/system/user"

export default {
  name: "User",
  data() {
    return {
      loading: true,
      showSearch: true,
      total: 0,
      userList: [],
      stats: {},
      title: "",
      open: false,
      deptList: [],
      queryParams: {
        pageNum: 1,
        pageSize: 30,
        userName: null,
        nickName: null,
        email: null,
        phonenumber: null,
        status: null,
        deptId: null,
        orderByColumn: "createTime",
        isAsc: "desc"
      },
      form: {},
      rules: {
        userName: [{ required: true, message: "用户账号不能为空", trigger: "blur" }],
        nickName: [{ required: true, message: "用户名称不能为空", trigger: "blur" }],
        password: [{ required: true, message: "初始密码不能为空", trigger: "blur" }],
        email: [
          { required: true, message: "邮箱不能为空", trigger: "blur" },
          { type: "email", message: "请输入正确的邮箱地址", trigger: ["blur", "change"] }
        ],
        phonenumber: [{ required: true, message: "手机号码不能为空", trigger: "blur" }]
      }
    }
  },
  created() {
    this.getList()
    this.getStats()
    this.getDeptList()
  },
  methods: {
    getList() {
      this.loading = true
      listUser(this.queryParams).then(response => {
        this.userList = response.rows
        this.total = response.total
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
    getDeptList() {
      import("@/api/system/dept").then(({ listDept }) => {
        listDept().then(response => {
          this.deptList = response.data || []
        })
      })
    },
    cancel() {
      this.open = false
      this.reset()
    },
    reset() {
      this.form = {
        userId: null,
        userName: null,
        nickName: null,
        email: null,
        phonenumber: null,
        sex: "0",
        status: "0",
        deptId: null,
        password: null
      }
      this.resetForm("form")
    },
    handleQuery() {
      this.queryParams.pageNum = 1
      this.getList()
    },
    resetQuery() {
      this.resetForm("queryForm")
      this.handleQuery()
    },
    handleAdd() {
      this.reset()
      this.open = true
      this.title = "新增管理员"
    },
    handleUpdate(row) {
      this.reset()
      getUser(row.userId).then(response => {
        this.form = response.data
        // 接口不返回密码，避免校验拦截
        delete this.form.password
        this.open = true
        this.title = "编辑管理员"
      })
    },
    submitForm() {
      this.$refs["form"].validate(valid => {
        if (!valid) return
        // 用 userId 判断新增/修改（原代码判断 uid，该字段不存在，导致编辑永远走新增）
        if (this.form.userId != null) {
          updateUser(this.form).then(() => {
            this.$modal.msgSuccess("修改成功")
            this.open = false
            this.getList()
            this.getStats()
          })
        } else {
          addUser(this.form).then(() => {
            this.$modal.msgSuccess("新增成功")
            this.open = false
            this.getList()
            this.getStats()
          })
        }
      })
    },
    handleStatusChange(row, enabled) {
      const text = enabled ? "启用" : "停用"
      this.$modal.confirm(`确认要${text}账号「${row.userName}」吗？`).then(() => {
        return changeUserStatus(row.userId, enabled ? "0" : "1")
      }).then(() => {
        row.status = enabled ? "0" : "1"
        this.$modal.msgSuccess(`${text}成功`)
        this.getStats()
      }).catch(() => {})
    },
    handleResetPwd(row) {
      this.$prompt(`请输入「${row.userName}」的新密码`, "重置密码", {
        inputType: "password",
        inputPattern: /^.{5,20}$/,
        inputErrorMessage: "密码长度需为 5 到 20 个字符"
      }).then(({ value }) => {
        return resetUserPwd(row.userId, value)
      }).then(() => {
        this.$modal.msgSuccess("密码重置成功")
      }).catch(() => {})
    },
    handleDelete(row) {
      this.$modal.confirm(`是否确认删除管理员「${row.userName}」？`).then(() => {
        return delUser(row.userId)
      }).then(() => {
        this.getList()
        this.getStats()
        this.$modal.msgSuccess("删除成功")
      }).catch(() => {})
    },
    handleExport() {
      this.download("system/user/export", { ...this.queryParams }, `user_${new Date().getTime()}.xlsx`)
    },
    handleRecord(row) {
      // 菜单重组后路由为 /user/record，旧路径 /system/record/index 已失效
      this.$router.push({ path: "/user/record", query: { userId: row.userId } })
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
