<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>操作日志</h2>
        <p>后台所有写操作的审计流水，含请求参数与返回结果</p>
      </div>
      <div class="pn-ops">
        <el-button
          size="mini"
          icon="el-icon-download"
          @click="handleExport"
          v-hasPermi="['monitor:operlog:export']"
        >导出</el-button>
        <el-button
          size="mini"
          type="danger"
          plain
          icon="el-icon-delete"
          @click="handleClean"
          v-hasPermi="['monitor:operlog:remove']"
        >清空</el-button>
</div>
    </div>


    <div class="pn-card">
      <div class="pn-toolbar">
        <el-form :model="queryParams" ref="queryForm" size="small" :inline="true" v-show="showSearch" @submit.native.prevent>
          <el-form-item prop="operIp">
            <el-input v-model="queryParams.operIp" placeholder="操作地址" clearable style="width: 150px" @keyup.enter.native="handleQuery" />
          </el-form-item>
          <el-form-item prop="title">
            <el-input v-model="queryParams.title" placeholder="系统模块" clearable style="width: 150px" @keyup.enter.native="handleQuery" />
          </el-form-item>
          <el-form-item prop="operName">
            <el-input v-model="queryParams.operName" placeholder="操作人员" clearable style="width: 130px" @keyup.enter.native="handleQuery" />
          </el-form-item>
          <el-form-item prop="businessType">
            <el-select v-model="queryParams.businessType" placeholder="操作类型" clearable style="width: 130px">
              <el-option v-for="dict in dict.type.sys_oper_type" :key="dict.value" :label="dict.label" :value="dict.value" />
            </el-select>
          </el-form-item>
          <el-form-item prop="status">
            <el-select v-model="queryParams.status" placeholder="操作状态" clearable style="width: 130px">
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

      <el-table ref="tables" v-loading="loading" :data="list" :default-sort="defaultSort" @sort-change="handleSortChange">
        <el-table-column label="模块 / 人员" min-width="230">
          <template slot-scope="scope">
            <div class="pn-cell-strong">{{ scope.row.title }}</div>
            <div class="pn-cell-sub">{{ scope.row.operName }} · {{ scope.row.operIp }}</div>
          </template>
        </el-table-column>
        <el-table-column label="操作类型" width="120">
          <template slot-scope="scope">
            <span class="pn-chip is-blue">{{ operTypeText(scope.row.businessType) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作地点" min-width="160">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ scope.row.operLocation || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template slot-scope="scope">
            <span class="pn-chip" :class="scope.row.status === 0 ? 'is-green' : 'is-red'">
              {{ scope.row.status === 0 ? '成功' : '失败' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="耗时" width="100" align="right">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ scope.row.costTime }} ms</span>
          </template>
        </el-table-column>
        <el-table-column label="操作时间" width="180" prop="operTime" sortable="custom" :sort-orders="['descending', 'ascending']">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ parseTime(scope.row.operTime) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100" align="right">
          <template slot-scope="scope">
            <div class="pn-ops" style="justify-content: flex-end">
              <span class="pn-op" @click="handleView(scope.row, scope.$index)" v-hasPermi="['monitor:operlog:query']">详细</span>
            </div>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">暂无操作日志</div>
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
    <el-dialog title="操作日志详细" :visible.sync="open" width="800px" append-to-body>
      <el-form ref="form" :model="form" label-width="100px" size="mini">
        <el-row>
          <el-col :span="12">
            <el-form-item label="操作模块：">{{ form.title }} / {{ typeFormat(form) }}</el-form-item>
            <el-form-item
              label="登录信息："
            >{{ form.operName }} / {{ form.operIp }} / {{ form.operLocation }}</el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="请求地址：">{{ form.operUrl }}</el-form-item>
            <el-form-item label="请求方式：">{{ form.requestMethod }}</el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="操作方法：">{{ form.method }}</el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="请求参数：">{{ form.operParam }}</el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="返回参数：">{{ form.jsonResult }}</el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="操作状态：">
              <div v-if="form.status === 0">正常</div>
              <div v-else-if="form.status === 1">失败</div>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="消耗时间：">{{ form.costTime }}毫秒</el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="操作时间：">{{ parseTime(form.operTime) }}</el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="异常信息：" v-if="form.status === 1">{{ form.errorMsg }}</el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button @click="open = false">关 闭</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { list, delOperlog, cleanOperlog } from "@/api/monitor/operlog"

export default {
  name: "Operlog",
  dicts: ['sys_oper_type', 'sys_common_status'],
  data() {
    return {
      // 遮罩层
      loading: true,
      // 选中数组
      ids: [],
      // 非多个禁用
      multiple: true,
      // 显示搜索条件
      showSearch: true,
      // 总条数
      total: 0,
      // 表格数据
      list: [],
      // 是否显示弹出层
      open: false,
      // 日期范围
      dateRange: [],
      // 默认排序
      defaultSort: { prop: "operTime", order: "descending" },
      // 表单参数
      form: {},
      // 查询参数
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        operIp: undefined,
        title: undefined,
        operName: undefined,
        businessType: undefined,
        status: undefined
      }
    }
  },
  created() {
    this.getList()
  },
  methods: {
    /** 操作类型文案（沿用字典 sys_oper_type） */
    operTypeText(value) {
      const map = { 0: '其他', 1: '新增', 2: '修改', 3: '删除', 4: '授权', 5: '导出', 6: '导入', 7: '强退', 8: '生成代码', 9: '清空数据' }
      return map[value] || '其他'
    },
    /** 查询登录日志 */
    getList() {
      this.loading = true
      list(this.addDateRange(this.queryParams, this.dateRange)).then( response => {
          this.list = response.rows
          this.total = response.total
          this.loading = false
        }
      )
    },
    // 操作日志类型字典翻译
    typeFormat(row, column) {
      return this.selectDictLabel(this.dict.type.sys_oper_type, row.businessType)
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
      this.ids = selection.map(item => item.operId)
      this.multiple = !selection.length
    },
    /** 排序触发事件 */
    handleSortChange(column, prop, order) {
      this.queryParams.orderByColumn = column.prop
      this.queryParams.isAsc = column.order
      this.getList()
    },
    /** 详细按钮操作 */
    handleView(row) {
      this.open = true
      this.form = row
    },
    /** 删除按钮操作 */
    handleDelete(row) {
      const operIds = row.operId || this.ids
      this.$modal.confirm('是否确认删除日志编号为"' + operIds + '"的数据项？').then(function() {
        return delOperlog(operIds)
      }).then(() => {
        this.getList()
        this.$modal.msgSuccess("删除成功")
      }).catch(() => {})
    },
    /** 清空按钮操作 */
    handleClean() {
      this.$modal.confirm('是否确认清空所有操作日志数据项？').then(function() {
        return cleanOperlog()
      }).then(() => {
        this.getList()
        this.$modal.msgSuccess("清空成功")
      }).catch(() => {})
    },
    /** 导出按钮操作 */
    handleExport() {
      this.download('monitor/operlog/export', {
        ...this.queryParams
      }, `operlog_${new Date().getTime()}.xlsx`)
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
