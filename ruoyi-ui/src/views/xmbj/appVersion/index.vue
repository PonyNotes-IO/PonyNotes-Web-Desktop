<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>App 版本管理</h2>
        <p>App 的版本记录与更新包，控制客户端能否收到升级提示</p>
      </div>
      <div class="pn-ops">
        <el-button
          size="small"
          icon="el-icon-download"
          @click="handleExport"
          v-hasPermi="['xmbj:appVersion:export']"
        >导出</el-button>
        <el-button
          type="primary"
          icon="el-icon-plus"
          size="mini"
          @click="handleAdd"
          v-hasPermi="['xmbj:appVersion:add']"
        >新增版本</el-button>
</div>
    </div>

    <div class="pn-card">
      <div class="pn-toolbar">
        <el-form :model="queryParams" ref="queryForm" size="small" :inline="true" v-show="showSearch" @submit.native.prevent>
          <el-form-item prop="versionName">
            <el-input v-model="queryParams.versionName" placeholder="版本名称" clearable style="width: 160px" @keyup.enter.native="handleQuery" />
          </el-form-item>
          <el-form-item prop="versionCode">
            <el-input v-model="queryParams.versionCode" placeholder="版本号" clearable style="width: 130px" @keyup.enter.native="handleQuery" />
          </el-form-item>
          <el-form-item prop="versionType">
            <el-select v-model="queryParams.versionType" placeholder="版本类型" clearable style="width: 130px">
              <el-option v-for="dict in dict.type.sys_app_version" :key="dict.value" :label="dict.label" :value="dict.value" />
            </el-select>
          </el-form-item>
          <el-form-item prop="systemType">
            <el-select v-model="queryParams.systemType" placeholder="系统类型" clearable style="width: 130px">
              <el-option v-for="dict in dict.type.sys_app_type" :key="dict.value" :label="dict.label" :value="dict.value" />
            </el-select>
          </el-form-item>
          <el-form-item prop="status">
            <el-select v-model="queryParams.status" placeholder="状态" clearable style="width: 120px">
              <el-option v-for="dict in dict.type.sys_app_status" :key="dict.value" :label="dict.label" :value="dict.value" />
            </el-select>
          </el-form-item>
          <el-form-item prop="createdTime">
            <el-date-picker
              v-model="queryParams.createdTime"
              type="date"
              value-format="yyyy-MM-dd"
              placeholder="创建日期"
              style="width: 150px"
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

      <el-table v-loading="loading" :data="appVersionList">
        <el-table-column label="版本" min-width="200">
          <template slot-scope="scope">
            <div class="pn-cell-strong">{{ scope.row.versionName }}</div>
            <div class="pn-cell-sub">build {{ scope.row.versionCode }}</div>
          </template>
        </el-table-column>
        <el-table-column label="版本类型" width="120">
          <template slot-scope="scope">
            <span class="pn-chip" :class="String(scope.row.versionType) === '1' ? 'is-blue' : (String(scope.row.versionType) === '3' ? 'is-orange' : 'is-gray')">
              {{ dictLabel('sys_app_version', scope.row.versionType) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="系统" width="110">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ dictLabel('sys_app_type', scope.row.systemType) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template slot-scope="scope">
            <span class="pn-chip" :class="statusClass(scope.row.status)">
              {{ dictLabel('sys_app_status', scope.row.status) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="更新说明" min-width="240" show-overflow-tooltip>
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ scope.row.updateDesc || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="安装包" width="110" align="right">
          <template slot-scope="scope">
            <div class="pn-ops" style="justify-content: flex-end">
              <span v-if="scope.row.packageUrl" class="pn-op" @click="handleDownload(scope.row.packageUrl)">下载</span>
              <span v-else class="pn-cell-sub">无</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="170">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ parseTime(scope.row.createdTime, '{y}-{m}-{d}') }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150" align="right">
          <template slot-scope="scope">
            <div class="pn-ops" style="justify-content: flex-end">
              <span class="pn-op" @click="handleUpdate(scope.row)" v-hasPermi="['xmbj:appVersion:edit']">编辑</span>
              <span class="pn-op is-danger" @click="handleDelete(scope.row)" v-hasPermi="['xmbj:appVersion:remove']">删除</span>
            </div>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">暂无版本记录</div>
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

    <!-- 添加或修改App版本管理对话框 -->
    <el-dialog :title="title" :visible.sync="open" width="500px" append-to-body>
      <el-form ref="form" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="版本名称" prop="versionName">
          <el-input v-model="form.versionName" placeholder="请输入版本名称" />
        </el-form-item>
        <el-form-item label="版本类型" prop="versionType">
          <el-select v-model="form.versionType" placeholder="请选择版本类型">
            <el-option
              v-for="dict in dict.type.sys_app_version"
              :key="dict.value"
              :label="dict.label"
              :value="dict.value"
            ></el-option>
          </el-select>
        </el-form-item>
        <el-form-item label="版本号" prop="versionCode">
          <el-input v-model="form.versionCode" placeholder="整数，越大越新，如 10213 表示 1.2.13" />
        </el-form-item>
        <el-form-item label="更新描述" prop="updateDesc">
          <el-input v-model="form.updateDesc" type="textarea" placeholder="请输入内容" />
        </el-form-item>
        <el-form-item label="更新描述文件路径" prop="updateDescFile">
          <file-upload v-model="form.updateDescFile" :file-size="5" :file-type="['png', 'jpg', 'jpeg', 'gif', 'bmp', 'zip', 'rar', '7z', 'doc', 'docx', 'pdf', 'xls', 'xlsx']"/>
        </el-form-item>
        <el-form-item label="上传文件包" prop="packageUrl">
          <file-upload v-model="form.packageUrl" :file-size="200" :file-type="['ipa', 'apk', 'hap', 'dmg', 'exe', 'msi', 'zip']"/>
        </el-form-item>
        <el-form-item label="系统类型" prop="systemType">
          <el-select v-model="form.systemType" placeholder="请选择系统类型">
            <el-option
              v-for="dict in dict.type.sys_app_type"
              :key="dict.value"
              :label="dict.label"
              :value="dict.value"
            ></el-option>
          </el-select>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio :label="0">未发布</el-radio>
            <el-radio :label="1">已发布</el-radio>
            <el-radio :label="2">已停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button type="primary" @click="submitForm">确 定</el-button>
        <el-button @click="cancel">取 消</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { listAppVersion, getAppVersion, delAppVersion, addAppVersion, updateAppVersion } from "@/api/xmbj/appVersion"

export default {
  name: "AppVersion",
  dicts: ['sys_app_version', 'sys_app_type', 'sys_app_status'],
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
      // 显示搜索条件
      showSearch: true,
      // 总条数
      total: 0,
      // App版本管理表格数据
      appVersionList: [],
      // 弹出层标题
      title: "",
      // 是否显示弹出层
      open: false,
      // 查询参数
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        versionName: null,
        versionType: null,
        versionCode: null,
        updateDesc: null,
        updateDescFile: null,
        packageUrl: null,
        systemType: null,
        status: null,
        createdTime: null,
        operator: null,
      },
      // 表单参数
      form: {},
      // 表单校验
      rules: {
        versionName: [
          { required: true, message: "版本名称不能为空", trigger: "blur" }
        ],
        versionType: [
          { required: true, message: "版本类型不能为空", trigger: "change" }
        ],
        versionCode: [
          { required: true, message: "版本号不能为空", trigger: "blur" },
          { pattern: /^[1-9]\d*$/, message: "版本号必须是大于 0 的整数（如 10213 表示 1.2.13）", trigger: "blur" }
        ],
        packageUrl: [
          { required: true, message: "上传文件包不能为空", trigger: "blur" }
        ],
        systemType: [
          { required: true, message: "系统类型不能为空", trigger: "change" }
        ],
        status: [
          { required: true, message: "状态不能为空", trigger: "change" }
        ]
      }
    }
  },
  created() {
    this.getList()
  },
  methods: {
    /** 字典值转文案 */
    dictLabel(type, value) {
      const list = (this.dict && this.dict.type && this.dict.type[type]) || []
      const hit = list.find(d => String(d.value) === String(value))
      return hit ? hit.label : (value === null || value === undefined || value === '' ? '—' : value)
    },
    /** 状态配色：已发布=绿、未发布=灰、已停用=红（原来 0-未发布 也显示绿色，看着像正常在发） */
    statusClass(status) {
      const v = String(status)
      if (v === '1') return 'is-green'
      if (v === '2') return 'is-red'
      return 'is-gray'
    },
    /** 查询App版本管理列表 */
    getList() {
      this.loading = true
      listAppVersion(this.queryParams).then(response => {
        this.appVersionList = response.rows
        this.total = response.total
        this.loading = false
      })
    },
    // 取消按钮
    cancel() {
      this.open = false
      this.reset()
    },
    // 表单重置
    reset() {
      this.form = {
        id: null,
        versionName: null,
        versionType: null,
        versionCode: null,
        updateDesc: null,
        updateDescFile: null,
        packageUrl: null,
        systemType: null,
        status: 0,
        createdTime: null,
        operator: null,
        delFlag: null
      }
      this.resetForm("form")
    },
    /** 搜索按钮操作 */
    handleQuery() {
      this.queryParams.pageNum = 1
      this.getList()
    },
    /** 重置按钮操作 */
    resetQuery() {
      this.resetForm("queryForm")
      this.handleQuery()
    },
    // 多选框选中数据
    handleSelectionChange(selection) {
      this.ids = selection.map(item => item.id)
      this.single = selection.length!==1
      this.multiple = !selection.length
    },
    /** 新增按钮操作 */
    handleAdd() {
      this.reset()
      this.open = true
      this.title = "添加App版本管理"
    },
    /** 修改按钮操作 */
    handleUpdate(row) {
      this.reset()
      const id = row.id || this.ids
      getAppVersion(id).then(response => {
        this.form = response.data
        this.open = true
        this.title = "修改App版本管理"
      })
    },
    /** 提交按钮 */
    submitForm() {
      this.$refs["form"].validate(valid => {
        if (valid) {
          if (this.form.id != null) {
            updateAppVersion(this.form).then(response => {
              this.$modal.msgSuccess("修改成功")
              this.open = false
              this.getList()
            })
          } else {
            addAppVersion(this.form).then(response => {
              this.$modal.msgSuccess("新增成功")
              this.open = false
              this.getList()
            })
          }
        }
      })
    },
    /** 删除按钮操作 */
    handleDelete(row) {
      const ids = row.id || this.ids
      this.$modal.confirm('是否确认删除App版本管理编号为"' + ids + '"的数据项？').then(function() {
        return delAppVersion(ids)
      }).then(() => {
        this.getList()
        this.$modal.msgSuccess("删除成功")
      }).catch(() => {})
    },
    /** 导出按钮操作 */
    handleExport() {
      this.download('xmbj/appVersion/export', {
        ...this.queryParams
      }, `appVersion_${new Date().getTime()}.xlsx`)
    },
    /** 下载文件操作 */
    handleDownload(filePath) {
      if (!filePath) {
        this.$modal.msgWarning("文件路径为空，无法下载")
        return
      }
      // packageUrl 既可能是 /profile/upload/... 相对路径，也可能是 OSS 上的绝对地址
      const url = /^https?:\/\//i.test(filePath) ? filePath : process.env.VUE_APP_BASE_API + filePath
      window.open(url, '_blank')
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

.pn-empty {
  padding: 30px 0;
  font-size: 13px;
  color: #a9b3c5;
}
</style>
