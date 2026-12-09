<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>缓存列表</h2>
        <p>Redis 中的键值明细，可直接查看与清理单个键</p>
      </div>
      <div class="pn-head-ops">
        <span class="pn-updated" v-if="nowCacheName">当前分组 {{ trimColon(nowCacheName) }}</span>
        <el-button size="small" icon="el-icon-refresh" @click="refreshAll">刷新</el-button>
        <el-button size="small" type="danger" plain icon="el-icon-delete" @click="handleClearCacheAll" v-hasPermi="['monitor:cache:all']">清理全部缓存</el-button>
      </div>
    </div>

    <div class="cache-layout">
      <!-- 缓存分组 -->
      <div class="pn-card cache-pane">
        <div class="pn-card-head">
          <div>
            <h3>缓存分组</h3>
            <p>{{ cacheNames.length }} 个命名空间</p>
          </div>
        </div>
        <div class="cache-body" v-loading="loading">
          <div
            class="list-item"
            :class="{ 'is-active': nowCacheName === item.cacheName }"
            v-for="item in cacheNames"
            :key="item.cacheName"
            @click="getCacheKeys(item)"
          >
            <div class="item-main">
              <div class="item-name">{{ trimColon(item.cacheName) }}</div>
              <div class="item-sub">{{ item.remark || '—' }}</div>
            </div>
            <span class="pn-op is-danger item-op" @click.stop="handleClearCacheName(item)" v-hasPermi="['monitor:cache:remove']">清理</span>
          </div>
          <div class="pn-empty" v-if="!cacheNames.length">暂无缓存分组</div>
        </div>
      </div>

      <!-- 键名 -->
      <div class="pn-card cache-pane">
        <div class="pn-card-head">
          <div>
            <h3>键名</h3>
            <p>{{ nowCacheName ? '点击查看键值内容' : '先选择左侧分组' }}</p>
          </div>
          <span class="pn-chip is-blue">{{ filteredKeys.length }} 个</span>
        </div>
        <div class="key-filter">
          <el-input v-model="keyKeyword" size="small" placeholder="过滤键名" prefix-icon="el-icon-search" clearable />
        </div>
        <div class="cache-body" v-loading="subLoading">
          <div
            class="list-item"
            :class="{ 'is-active': nowKey === item }"
            v-for="item in filteredKeys"
            :key="item"
            @click="handleCacheValue(item)"
          >
            <div class="item-main">
              <div class="item-name mono">{{ stripPrefix(item) }}</div>
            </div>
            <span class="pn-op is-danger item-op" @click.stop="handleClearCacheKey(item)" v-hasPermi="['monitor:cache:remove']">删除</span>
          </div>
          <div class="pn-empty" v-if="!filteredKeys.length">
            {{ nowCacheName ? (keyKeyword ? '没有匹配的键' : '该分组下没有键') : '先选择左侧缓存分组' }}
          </div>
        </div>
      </div>

      <!-- 键值 -->
      <div class="pn-card cache-pane">
        <div class="pn-card-head">
          <div>
            <h3>键值内容</h3>
            <p>{{ valueText ? 'JSON 已格式化，便于排查' : '点击中间键名查看' }}</p>
          </div>
          <span class="pn-op" v-if="valueText" @click="copyValue">复制</span>
        </div>
        <div class="value-meta" v-if="nowKey">
          <span class="pn-chip is-gray mono">{{ cacheForm.cacheName || trimColon(nowCacheName) }}</span>
          <span class="pn-chip is-blue mono">{{ cacheForm.cacheKey || stripPrefix(nowKey) }}</span>
        </div>
        <div class="cache-body">
          <pre class="value-pre" v-if="valueText">{{ valueText }}</pre>
          <div class="pn-empty" v-else>{{ nowKey ? '该键没有值（可能已过期）' : '尚未选择键' }}</div>
        </div>
      </div>
    </div>
  </div>
</template>

<script>
import { listCacheName, listCacheKey, getCacheValue, clearCacheName, clearCacheKey, clearCacheAll } from "@/api/monitor/cache"

export default {
  name: "CacheList",
  data() {
    return {
      cacheNames: [],
      cacheKeys: [],
      cacheForm: {},
      loading: true,
      subLoading: false,
      nowCacheName: "",
      nowKey: "",
      keyKeyword: ""
    }
  },
  computed: {
    filteredKeys() {
      const kw = this.keyKeyword.trim().toLowerCase()
      if (!kw) return this.cacheKeys
      return this.cacheKeys.filter(k => String(k).toLowerCase().indexOf(kw) > -1)
    },
    valueText() {
      const val = this.cacheForm ? this.cacheForm.cacheValue : null
      if (val === null || val === undefined || val === "") return ""
      const raw = String(val)
      try {
        return JSON.stringify(JSON.parse(raw), null, 2)
      } catch (e) {
        // 若依用 fastjson 存对象，会带 @type / Set[...] / 103L 这类非标准写法，
        // 无法按 JSON 解析，这里做一次容错缩进，至少能看清结构
        return this.formatLoose(raw)
      }
    }
  },
  created() {
    this.getCacheNames()
  },
  methods: {
    /** 查询缓存名称列表 */
    getCacheNames() {
      this.loading = true
      listCacheName().then(response => {
        this.cacheNames = response.data || []
        this.loading = false
        // 首次进入自动选中第一个分组，避免三栏全空
        if (!this.nowCacheName && this.cacheNames.length) {
          this.getCacheKeys(this.cacheNames[0])
        }
      }).catch(() => {
        this.loading = false
      })
    },
    /** 刷新：分组与当前键名一起拉 */
    refreshAll() {
      this.getCacheNames()
      if (this.nowCacheName) {
        this.getCacheKeys()
      }
      this.$modal.msgSuccess("缓存列表已刷新")
    },
    /** 清理指定分组 */
    handleClearCacheName(row) {
      this.$modal.confirm('确认清理缓存分组「' + this.trimColon(row.cacheName) + '」下的全部键？').then(() => {
        return clearCacheName(row.cacheName)
      }).then(() => {
        this.$modal.msgSuccess("已清理分组 " + this.trimColon(row.cacheName))
        if (this.nowCacheName === row.cacheName) {
          this.cacheKeys = []
          this.nowKey = ""
          this.cacheForm = {}
        }
        this.getCacheNames()
      }).catch(() => {})
    },
    /** 查询缓存键名列表 */
    getCacheKeys(row) {
      const cacheName = row !== undefined ? row.cacheName : this.nowCacheName
      if (!cacheName) return
      this.subLoading = true
      this.nowCacheName = cacheName
      listCacheKey(cacheName).then(response => {
        this.cacheKeys = response.data || []
        this.subLoading = false
        if (this.nowKey && this.cacheKeys.indexOf(this.nowKey) === -1) {
          this.nowKey = ""
          this.cacheForm = {}
        }
        // 选中分组后默认展示第一个键的内容
        if (!this.nowKey && this.cacheKeys.length) {
          this.handleCacheValue(this.cacheKeys[0])
        }
      }).catch(() => {
        this.subLoading = false
      })
    },
    /** 清理指定键 */
    handleClearCacheKey(cacheKey) {
      this.$modal.confirm('确认删除缓存键「' + this.stripPrefix(cacheKey) + '」？').then(() => {
        return clearCacheKey(cacheKey)
      }).then(() => {
        this.$modal.msgSuccess("已删除该键")
        if (this.nowKey === cacheKey) {
          this.nowKey = ""
          this.cacheForm = {}
        }
        this.getCacheKeys()
      }).catch(() => {})
    },
    /** 查询缓存内容 */
    handleCacheValue(cacheKey) {
      this.nowKey = cacheKey
      getCacheValue(this.nowCacheName, cacheKey).then(response => {
        this.cacheForm = response.data || {}
      })
    },
    /** 清理全部缓存 */
    handleClearCacheAll() {
      this.$modal.confirm("确认清理全部缓存？该操作会清空 Redis 中的业务键，需要重新登录的会话可能受影响。").then(() => {
        return clearCacheAll()
      }).then(() => {
        this.$modal.msgSuccess("已清理全部缓存")
        this.cacheKeys = []
        this.nowKey = ""
        this.cacheForm = {}
        this.getCacheNames()
      }).catch(() => {})
    },
    /** 容错缩进：不依赖 JSON 合法性，只按括号与逗号换行 */
    formatLoose(raw) {
      const s = String(raw)
      if (s.length > 20000) return s
      const pad = n => "  ".repeat(n)
      let out = ""
      let indent = 0
      let inStr = false
      let esc = false
      for (let i = 0; i < s.length; i++) {
        const ch = s.charAt(i)
        if (inStr) {
          out += ch
          if (esc) esc = false
          else if (ch === "\\") esc = true
          else if (ch === '"') inStr = false
          continue
        }
        if (ch === '"') {
          inStr = true
          out += ch
        } else if (ch === " " || ch === "\n" || ch === "\r" || ch === "\t") {
          // 结构外空白直接丢掉，统一由缩进控制
        } else if (ch === "{" || ch === "[") {
          indent++
          out += ch + "\n" + pad(indent)
        } else if (ch === "}" || ch === "]") {
          indent = Math.max(indent - 1, 0)
          out += "\n" + pad(indent) + ch
        } else if (ch === ",") {
          out += ",\n" + pad(indent)
        } else if (ch === ":") {
          out += ": "
        } else {
          out += ch
        }
      }
      return out
    },
    copyValue() {      if (!this.valueText) return
      const input = document.createElement("textarea")
      input.value = this.valueText
      document.body.appendChild(input)
      input.select()
      try {
        document.execCommand("copy")
        this.$modal.msgSuccess("已复制到剪贴板")
      } catch (e) {
        this.$modal.msgError("复制失败，请手动选择文本")
      }
      document.body.removeChild(input)
    },
    /** 列表前缀去除 */
    trimColon(name) {
      return name ? String(name).replace(/:/g, "") : ""
    },
    /** 键名前缀去除 */
    stripPrefix(key) {
      if (!key) return ""
      return String(key).replace(this.nowCacheName, "")
    }
  }
}
</script>

<style lang="scss" scoped>
.pn-page {
  padding-top: 20px;
}

.cache-layout {
  display: grid;
  grid-template-columns: 260px 300px minmax(0, 1fr);
  gap: 16px;
  height: calc(100vh - 210px);
  min-height: 460px;

  @media (max-width: 1280px) {
    grid-template-columns: 230px 260px minmax(0, 1fr);
  }

  @media (max-width: 1024px) {
    grid-template-columns: minmax(0, 1fr);
    height: auto;
  }
}

/* 网格内相邻卡片不叠加间距 */
.cache-layout > .pn-card + .pn-card { margin-top: 0; }

.cache-pane {
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
}

.cache-body {
  flex: 1;
  min-height: 0;
  overflow: auto;
  padding: 6px 8px 10px;
}

.key-filter {
  padding: 10px 12px 4px;
}

.list-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 9px 10px;
  border-radius: 8px;
  cursor: pointer;

  &:hover { background: #f7f9fd; }

  &.is-active {
    background: var(--brand-soft);

    .item-name { color: var(--brand); font-weight: 600; }
  }

  .item-main { flex: 1; min-width: 0; }

  .item-name {
    font-size: 13px;
    color: var(--text);
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .item-sub {
    margin-top: 2px;
    font-size: 12px;
    color: var(--muted);
  }

  .item-op { opacity: 0; }

  &:hover .item-op { opacity: 1; }
}

.value-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  padding: 12px 16px 0;
}

.value-pre {
  margin: 0;
  padding: 14px 16px;
  background: #f7f9fd;
  border-radius: 8px;
  font-family: Consolas, Monaco, monospace;
  font-size: 12px;
  line-height: 1.7;
  color: var(--text-sub);
  white-space: pre-wrap;
  word-break: break-all;
}

.mono {
  font-family: Consolas, Monaco, monospace;
}

.pn-empty {
  padding: 40px 0;
  text-align: center;
  font-size: 13px;
  color: #a9b3c5;
}
</style>
