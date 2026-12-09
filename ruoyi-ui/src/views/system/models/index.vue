<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>AI 模型管理</h2>
        <p>对接的模型服务与密钥。当前后台各功能尚未引用本表，录入后不会自动改变线上 AI 行为</p>
      </div>
      <div class="pn-ops">
        <el-button
          type="primary"
          icon="el-icon-plus"
          size="mini"
          @click="handleAdd"
          v-hasPermi="['system:models:add']"
        >新增模型</el-button>
        <el-button
          type="info"
          plain
          icon="el-icon-download"
          size="mini"
          @click="handleExport"
          v-hasPermi="['system:models:export']"
        >导出</el-button>
</div>
    </div>

    <div class="pn-card">
      <div class="pn-toolbar">
        <el-form :model="queryParams" ref="queryForm" size="small" :inline="true" v-show="showSearch" @submit.native.prevent>
          <el-form-item prop="name">
            <el-input v-model="queryParams.name" placeholder="模型名称" clearable style="width: 170px" @keyup.enter.native="handleQuery" />
          </el-form-item>
          <el-form-item prop="status">
            <el-select v-model="queryParams.status" placeholder="状态" clearable style="width: 130px">
              <el-option label="未发布" :value="0" />
              <el-option label="启用" :value="1" />
              <el-option label="停用" :value="2" />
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

      <el-table v-loading="loading" :data="modelsList">
        <el-table-column label="模型" min-width="200">
          <template slot-scope="scope">
            <div class="pn-cell-strong">{{ scope.row.name }}</div>
            <div class="pn-cell-sub">{{ scope.row.version || '未标注版本' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="API 地址" min-width="260" show-overflow-tooltip>
          <template slot-scope="scope">
            <span class="pn-cell-sub mono">{{ scope.row.apiUrl || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="API 密钥" width="150">
          <template slot-scope="scope">
            <span class="pn-cell-sub mono">{{ maskKey(scope.row.apiKey) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template slot-scope="scope">
            <span class="pn-chip" :class="statusChip(scope.row.status)">{{ statusText(scope.row.status) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作人" width="120">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ scope.row.operatorName || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="180">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ parseTime(scope.row.createdAt) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150" align="right">
          <template slot-scope="scope">
            <div class="pn-ops" style="justify-content: flex-end">
              <span class="pn-op" @click="handleUpdate(scope.row)" v-hasPermi="['system:models:edit']">编辑</span>
              <span class="pn-op is-danger" @click="handleDelete(scope.row)" v-hasPermi="['system:models:remove']">删除</span>
            </div>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">暂无模型配置</div>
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

    <!-- 添加或修改AI模型管理对话框 -->
    <el-dialog :title="title" :visible.sync="open" width="500px" append-to-body>
      <el-form ref="form" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="模型名称" prop="name">
          <el-input v-model="form.name" placeholder="请输入模型名称" />
        </el-form-item>
        <el-form-item label="版本" prop="version">
          <el-input v-model="form.version" placeholder="请输入版本" />
        </el-form-item>
        <el-form-item label="API密钥" prop="apiKey">
          <el-input v-model="form.apiKey" :placeholder="form.id ? '留空表示不修改现有密钥' : '请输入API密钥'" />
          <span class="pn-form-tip" v-if="form.id">出于安全考虑，密钥不回显明文；需要更换时直接输入新密钥</span>
        </el-form-item>
        <el-form-item label="API调用地址" prop="apiUrl">
          <el-input v-model="form.apiUrl" type="textarea" placeholder="请输入内容" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio :label="0">未发布</el-radio>
            <el-radio :label="1">启用</el-radio>
            <el-radio :label="2">停用</el-radio>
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
import { listModels, getModels, delModels, addModels, updateModels } from "@/api/system/models"

export default {
  name: "Models",
  dicts: ['sys_app_status'],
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
      // AI模型管理表格数据
      modelsList: [],
      // 弹出层标题
      title: "",
      // 是否显示弹出层
      open: false,
      // 查询参数
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        name: null,
        status: null,
        operator: null
      },
      // 表单参数
      form: {},
      // 表单校验
      rules: {
        name: [
          { required: true, message: "模型名称不能为空", trigger: "blur" },
          { max: 100, message: "模型名称不能超过 100 个字符", trigger: "blur" }
        ],
        version: [
          { required: true, message: "版本不能为空", trigger: "blur" },
          { max: 50, message: "版本不能超过 50 个字符", trigger: "blur" }
        ],
        apiUrl: [
          { required: true, message: "API调用地址不能为空", trigger: "blur" },
          { pattern: /^https?:\/\/.+/i, message: "必须以 http:// 或 https:// 开头", trigger: "blur" }
        ]
      }
    }
  },
  created() {
    this.getList()
  },
  methods: {
    /** 密钥脱敏：后端已返回脱敏值，这里只做兜底，避免出现 ····****···· 的双重脱敏 */
    maskKey(key) {
      if (!key) return '未配置'
      if (key.indexOf('****') >= 0) return key
      if (key.length <= 10) return '••••'
      return key.slice(0, 4) + '••••' + key.slice(-4)
    },
    /** 状态文案：0 未发布 / 1 启用 / 2 停用 */
    statusText(status) {
      if (status === 1) return '启用'
      if (status === 2) return '停用'
      return '未发布'
    },
    statusChip(status) {
      if (status === 1) return 'is-green'
      if (status === 2) return 'is-red'
      return 'is-gray'
    },
    /** 查询AI模型管理列表 */
    getList() {
      this.loading = true
      listModels(this.queryParams).then(response => {
        this.modelsList = response.rows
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
        name: null,
        version: null,
        apiKey: null,
        apiUrl: null,
        status: 0,
        createdAt: null,
        operator: null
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
      this.title = "添加AI模型管理"
    },
    /** 修改按钮操作 */
    handleUpdate(row) {
      this.reset()
      const id = row.id || this.ids
      getModels(id).then(response => {
        const data = response.data || {}
        // 密钥不回填：接口返回的是脱敏串，回填再提交会把 **** 写进库覆盖真实密钥
        this.form = { ...data, apiKey: null }
        this.open = true
        this.title = "修改AI模型管理"
      })
    },
    /** 提交按钮 */
    submitForm() {
      this.$refs["form"].validate(valid => {
        if (valid) {
          if (!this.form.id && !this.form.apiKey) {
            this.$modal.msgWarning("API 密钥不能为空")
            return
          }
          if (this.form.id != null) {
            updateModels(this.form).then(response => {
              this.$modal.msgSuccess("修改成功")
              this.open = false
              this.getList()
            })
          } else {
            addModels(this.form).then(response => {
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
      this.$modal.confirm('是否确认删除AI模型管理编号为"' + ids + '"的数据项？').then(function() {
        return delModels(ids)
      }).then(() => {
        this.getList()
        this.$modal.msgSuccess("删除成功")
      }).catch(() => {})
    },
    /** 导出按钮操作 */
    handleExport() {
      this.download('system/models/export', {
        ...this.queryParams
      }, `models_${new Date().getTime()}.xlsx`)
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

.pn-form-tip {
  display: block;
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.4;
  color: var(--pn-text-3, #8a94a6);
}
</style>
