<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>调度日志</h2>
        <p>定时任务的每次执行记录，失败原因可直接在此查看</p>
      </div>
      <div class="pn-head-ops">
        <el-button size="small" icon="el-icon-back" @click="handleClose">返回任务列表</el-button>
      </div>
    </div>

    <div class="pn-card">
      <div class="pn-toolbar">
        <el-form :model="queryParams" ref="queryForm" size="small" :inline="true" v-show="showSearch" @submit.native.prevent>
          <el-form-item prop="jobName">
            <el-input v-model="queryParams.jobName" placeholder="任务名称" clearable style="width: 160px" @keyup.enter.native="handleQuery" />
          </el-form-item>
          <el-form-item prop="jobGroup">
            <el-select v-model="queryParams.jobGroup" placeholder="任务组名" clearable style="width: 140px">
              <el-option v-for="dict in dict.type.sys_job_group" :key="dict.value" :label="dict.label" :value="dict.value" />
            </el-select>
          </el-form-item>
          <el-form-item prop="status">
            <el-select v-model="queryParams.status" placeholder="执行状态" clearable style="width: 130px">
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
            />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
            <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="pn-toolbar-spacer" />
        <el-button
          size="mini"
          icon="el-icon-delete"
          :disabled="multiple"
          @click="handleDelete"
          v-hasPermi="['monitor:job:remove']"
        >删除</el-button>
        <el-button size="mini" icon="el-icon-download" @click="handleExport" v-hasPermi="['monitor:job:export']">导出</el-button>
        <el-button size="mini" icon="el-icon-delete-solid" @click="handleClean" v-hasPermi="['monitor:job:remove']">清空</el-button>
        <right-toolbar :showSearch.sync="showSearch" @queryTable="getList" />
      </div>

      <el-table v-loading="loading" :data="jobLogList" @selection-change="handleSelectionChange">
        <el-table-column type="selection" width="48" align="center" />
        <el-table-column label="任务" min-width="240">
          <template slot-scope="scope">
            <div class="pn-cell-strong">{{ scope.row.jobName }}</div>
            <div class="pn-cell-sub mono">{{ scope.row.invokeTarget }}</div>
          </template>
        </el-table-column>
        <el-table-column label="任务组" width="110">
          <template slot-scope="scope">
            <span class="pn-chip is-gray">{{ dictLabel('sys_job_group', scope.row.jobGroup) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="日志信息" min-width="260">
          <template slot-scope="scope">
            <span :class="{ 'log-error': scope.row.status === '1' }">{{ scope.row.jobMessage }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template slot-scope="scope">
            <span class="pn-chip" :class="scope.row.status === '0' ? 'is-green' : 'is-red'">
              {{ dictLabel('sys_common_status', scope.row.status) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="执行时间" width="170">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ parseTime(scope.row.createTime) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="90" align="right">
          <template slot-scope="scope">
            <span class="pn-op" @click="handleView(scope.row)" v-hasPermi="['monitor:job:query']">详细</span>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">暂无调度日志</div>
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

    <!-- 调度日志详细 -->
    <el-dialog title="调度日志详细" :visible.sync="open" width="720px" append-to-body>
      <div class="pn-detail-chips">
        <span class="pn-chip" :class="form.status === '0' ? 'is-green' : 'is-red'">
          {{ form.status === '0' ? '执行成功' : '执行失败' }}
        </span>
        <span class="pn-chip is-gray">{{ dictLabel('sys_job_group', form.jobGroup) }}</span>
      </div>
      <div class="pn-detail-block">
        <div class="pn-detail-label">任务名称</div>
        <div class="pn-detail-value">{{ form.jobName || '—' }}</div>
      </div>
      <div class="pn-detail-block">
        <div class="pn-detail-label">调用方法</div>
        <div class="pn-detail-value mono">{{ form.invokeTarget || '—' }}</div>
      </div>
      <div class="pn-detail-block">
        <div class="pn-detail-label">日志信息</div>
        <div class="pn-detail-value">{{ form.jobMessage || '—' }}</div>
      </div>
      <div class="pn-detail-block" v-if="form.status === '1' && form.exceptionInfo">
        <div class="pn-detail-label">异常信息</div>
        <pre class="err-pre">{{ form.exceptionInfo }}</pre>
      </div>
      <div class="pn-detail-block">
        <div class="pn-detail-label">执行时间</div>
        <div class="pn-detail-value">{{ parseTime(form.createTime) }}</div>
      </div>
      <div slot="footer" class="dialog-footer">
        <el-button @click="open = false">关 闭</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { getJob } from "@/api/monitor/job"
import { listJobLog, delJobLog, cleanJobLog } from "@/api/monitor/jobLog"

export default {
  name: "JobLog",
  dicts: ['sys_common_status', 'sys_job_group'],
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
      // 调度日志表格数据
      jobLogList: [],
      // 是否显示弹出层
      open: false,
      // 日期范围
      dateRange: [],
      // 表单参数
      form: {},
      // 查询参数
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        jobName: undefined,
        jobGroup: undefined,
        status: undefined
      }
    }
  },
  created() {
    const jobId = this.$route.params && this.$route.params.jobId
    if (jobId !== undefined && jobId != 0) {
      getJob(jobId).then(response => {
        this.queryParams.jobName = response.data.jobName
        this.queryParams.jobGroup = response.data.jobGroup
        this.getList()
      })
    } else {
      this.getList()
    }
  },
  methods: {
    /** 字典值转文案 */
    dictLabel(type, value) {
      const list = (this.dict && this.dict.type && this.dict.type[type]) || []
      const hit = list.find(d => String(d.value) === String(value))
      return hit ? hit.label : (value === null || value === undefined || value === '' ? '—' : value)
    },
    /** 查询调度日志列表 */
    getList() {
      this.loading = true
      listJobLog(this.addDateRange(this.queryParams, this.dateRange)).then(response => {
        this.jobLogList = response.rows || []
        this.total = response.total
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    // 返回按钮
    handleClose() {
      const obj = { path: "/sys/monitor/job" }
      this.$tab.closeOpenPage(obj)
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
      this.handleQuery()
    },
    // 多选框选中数据
    handleSelectionChange(selection) {
      this.ids = selection.map(item => item.jobLogId)
      this.multiple = !selection.length
    },
    /** 详细按钮操作 */
    handleView(row) {
      this.open = true
      this.form = row
    },
    /** 删除按钮操作 */
    handleDelete(row) {
      const jobLogIds = this.ids
      this.$modal.confirm('是否确认删除调度日志编号为"' + jobLogIds + '"的数据项？').then(function() {
        return delJobLog(jobLogIds)
      }).then(() => {
        this.getList()
        this.$modal.msgSuccess("删除成功")
      }).catch(() => {})
    },
    /** 清空按钮操作 */
    handleClean() {
      this.$modal.confirm('是否确认清空所有调度日志数据项？').then(function() {
        return cleanJobLog()
      }).then(() => {
        this.getList()
        this.$modal.msgSuccess("清空成功")
      }).catch(() => {})
    },
    /** 导出按钮操作 */
    handleExport() {
      this.download('/monitor/jobLog/export', {
        ...this.queryParams
      }, `log_${new Date().getTime()}.xlsx`)
    }
  }
}
</script>

<style lang="scss" scoped>
.pn-page {
  padding-top: 20px;
}

.mono {
  font-family: Consolas, Monaco, monospace;
  font-size: 12px;
}

.log-error {
  color: var(--red);
}

.err-pre {
  margin: 0;
  padding: 10px 12px;
  background: var(--red-bg);
  border-radius: 6px;
  font-family: Consolas, Monaco, monospace;
  font-size: 12px;
  line-height: 1.65;
  color: var(--red);
  white-space: pre-wrap;
  word-break: break-all;
  max-height: 240px;
  overflow: auto;
}

.pn-empty {
  padding: 30px 0;
  font-size: 13px;
  color: #a9b3c5;
}
</style>
