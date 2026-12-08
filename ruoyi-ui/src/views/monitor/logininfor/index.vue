<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>登录日志</h2>
        <p>后台账号的登录尝试记录，失败条目可用于排查撞库与暴力破解</p>
      </div>
      <div class="pn-ops">
        <el-button
          size="mini"
          icon="el-icon-download"
          @click="handleExport"
          v-hasPermi="['monitor:logininfor:export']"
        >导出</el-button>
        <el-button
          size="mini"
          type="danger"
          plain
          icon="el-icon-delete"
          @click="handleClean"
          v-hasPermi="['monitor:logininfor:remove']"
        >清空</el-button>
      </div>
    </div>

    <div class="pn-card">
      <div class="pn-toolbar">
        <el-form :model="queryParams" ref="queryForm" size="small" :inline="true" v-show="showSearch" @submit.native.prevent>
          <el-form-item prop="ipaddr">
            <el-input v-model="queryParams.ipaddr" placeholder="登录地址" clearable style="width: 150px" @keyup.enter.native="handleQuery" />
          </el-form-item>
          <el-form-item prop="userName">
            <el-input v-model="queryParams.userName" placeholder="用户名称" clearable style="width: 150px" @keyup.enter.native="handleQuery" />
          </el-form-item>
          <el-form-item prop="status">
            <el-select v-model="queryParams.status" placeholder="登录状态" clearable style="width: 130px">
              <el-option v-for="dict in dict.type.sys_common_status" :key="dict.value" :label="dict.label" :value="dict.value" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-date-picker
              v-model="dateRange"
              style="width: 240px"
              value-format="yyyy-MM-dd"
              type="daterange"
              range-separator="-"
              start-placeholder="开始日期"
              end-placeholder="结束日期"
            ></el-date-picker>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
            <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="pn-toolbar-spacer" />
        <right-toolbar :showSearch.sync="showSearch" @queryTable="getList" />
      </div>

      <el-table v-loading="loading" :data="list" :default-sort="defaultSort" @sort-change="handleSortChange">
        <el-table-column label="用户" min-width="180">
          <template slot-scope="scope">
            <div class="pn-cell-strong">{{ scope.row.userName || '未知账号' }}</div>
            <div class="pn-cell-sub">{{ scope.row.ipaddr }}</div>
          </template>
        </el-table-column>
        <el-table-column label="登录地点" min-width="160">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ scope.row.loginLocation || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="环境" min-width="200">
          <template slot-scope="scope">
            <div class="pn-cell-strong">{{ scope.row.browser || '—' }}</div>
            <div class="pn-cell-sub">{{ scope.row.os || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template slot-scope="scope">
            <span class="pn-chip" :class="scope.row.status === '0' ? 'is-green' : 'is-red'">
              {{ scope.row.status === '0' ? '成功' : '失败' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作信息" min-width="180" show-overflow-tooltip>
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ scope.row.msg || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="登录时间" width="180" prop="loginTime" sortable="custom" :sort-orders="['descending', 'ascending']">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ parseTime(scope.row.loginTime) }}</span>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">暂无登录日志</div>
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
import { list, delLogininfor, cleanLogininfor, unlockLogininfor } from "@/api/monitor/logininfor"

export default {
  name: "Logininfor",
  dicts: ['sys_common_status'],
  data() {
    return {
      // 遮罩层
      loading: true,
      // 选中数组
      ids: [],
      // 非单个禁用
      single: true,
      // 非多个禁用
      multiple: true,
      // 选择用户名
      selectName: "",
      // 显示搜索条件
      showSearch: true,
      // 总条数
      total: 0,
      // 表格数据
      list: [],
      // 日期范围
      dateRange: [],
      // 默认排序
      defaultSort: { prop: "loginTime", order: "descending" },
      // 查询参数
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        ipaddr: undefined,
        userName: undefined,
        status: undefined
      }
    }
  },
  created() {
    // 接收从用户管理页面传递的userName参数
    const userName = this.$route.query.userName
    if (userName) {
      this.queryParams.userName = userName
    }
    this.getList()
  },
  methods: {
    /** 查询登录日志列表 */
    getList() {
      this.loading = true
      list(this.addDateRange(this.queryParams, this.dateRange)).then(response => {
          this.list = response.rows
          this.total = response.total
          this.loading = false
        }
      )
    },
    /** 搜索按钮操作 */
    handleQuery() {
      this.queryParams.pageNum = 1
      this.getList()
    },
    /** 重置按钮操作 */
    resetQuery() {
      this.dateRange = []
      this.resetForm("queryForm")
      this.queryParams.pageNum = 1
      this.$refs.tables.sort(this.defaultSort.prop, this.defaultSort.order)
    },
    /** 多选框选中数据 */
    handleSelectionChange(selection) {
      this.ids = selection.map(item => item.infoId)
      this.single = selection.length!=1
      this.multiple = !selection.length
      this.selectName = selection.map(item => item.userName)
    },
    /** 排序触发事件 */
    handleSortChange(column, prop, order) {
      this.queryParams.orderByColumn = column.prop
      this.queryParams.isAsc = column.order
      this.getList()
    },
    /** 删除按钮操作 */
    handleDelete(row) {
      const infoIds = row.infoId || this.ids
      this.$modal.confirm('是否确认删除访问编号为"' + infoIds + '"的数据项？').then(function() {
        return delLogininfor(infoIds)
      }).then(() => {
        this.getList()
        this.$modal.msgSuccess("删除成功")
      }).catch(() => {})
    },
    /** 清空按钮操作 */
    handleClean() {
      this.$modal.confirm('是否确认清空所有登录日志数据项？').then(function() {
        return cleanLogininfor()
      }).then(() => {
        this.getList()
        this.$modal.msgSuccess("清空成功")
      }).catch(() => {})
    },
    /** 解锁按钮操作 */
    handleUnlock() {
      const username = this.selectName
      this.$modal.confirm('是否确认解锁用户"' + username + '"数据项?').then(function() {
        return unlockLogininfor(username)
      }).then(() => {
        this.$modal.msgSuccess("用户" + username + "解锁成功")
      }).catch(() => {})
    },
    /** 导出按钮操作 */
    handleExport() {
      this.download('monitor/logininfor/export', {
        ...this.queryParams
      }, `logininfor_${new Date().getTime()}.xlsx`)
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
