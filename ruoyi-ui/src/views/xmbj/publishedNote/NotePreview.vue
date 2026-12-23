<script>
// The public reader ships Yjs and the snapshot projector with the admin server.
const scripts = new Map()
function loadScript(name) {
  if (!scripts.has(name)) {
    scripts.set(name, new Promise((resolve, reject) => {
      const script = document.createElement('script')
      script.src = `${process.env.VUE_APP_BASE_API}/s/${name}.js`
      script.onload = resolve
      script.onerror = () => { scripts.delete(name); reject(new Error(name)) }
      document.head.appendChild(script)
    }))
  }
  return scripts.get(name)
}

const site = (process.env.VUE_APP_SHARE_BASE || window.location.origin.replace('//manager.', '//www.')).replace(/\/+$/, '')

export default {
  name: 'NotePreview',
  props: { note: { type: Object, required: true } },
  data() {
    return { nodes: null, failed: false, unavailable: {} }
  },
  async created() {
    try {
      await Promise.all([loadScript('yjs'), loadScript('project-note')])
      const note = this.note
      const path = `${note.workspaceId}/${note.viewId}/`
      this.review = JSON.parse(note.reviewAssets || '{}')
      this.legacy = JSON.parse(note.legacyFiles || '{}')
      this.unverified = new Set(JSON.parse(note.unverifiedHosts || '[]'))
      this.nodes = Object.freeze(window.ponyProjectNote(window.Y, {
        ...note,
        publicAssetBase: `${site}/api/publish-assets/public/${path}`,
        assetBase: `${site}/s/${path}asset/`
      }, [], new Map(), true))
    } catch (error) {
      this.failed = true
    }
  },
  render(h) {
    if (this.failed) return h('p', { attrs: { role: 'alert' } }, '无法读取发布快照，请重新打开详情或联系作者重新发布。')
    if (!this.nodes) return h('p', '正在加载发布快照…')
    const media = asset => {
      let url = asset.url
      if (this.note.unpublishedAt && !url.startsWith('data:')) {
        const id = url.split('/').pop()
        const file = this.legacy[id]
        if (file) {
          const mime = { mp4: 'video/mp4', mp3: 'audio/mpeg', wav: 'audio/wav' }[file.format] || 'application/octet-stream'
          url = `data:${mime};base64,${file.data}`
        } else if (this.review[id]) {
          url = `${site}/api/publish-assets/audit/${this.review[id]}`
        } else return h('p', `${asset.name}（资源不可用）`)
      }
      const attrs = { src: url, referrerpolicy: 'no-referrer' }
      const link = h('a', { attrs: { href: url, download: asset.name, target: '_blank', rel: 'noopener noreferrer' } }, asset.name)
      if (['image', 'video', 'audio'].includes(asset.kind)) {
        const image = asset.kind === 'image'
        const preview = this.unavailable[asset.url] ? h('small', '预览失败，请重新打开详情或下载查看。')
          : h(image ? 'img' : asset.kind, {
            attrs: image ? { ...attrs, loading: 'lazy', alt: asset.name } : { ...attrs, controls: true, preload: 'none' },
            on: { error: () => this.$set(this.unavailable, asset.url, true) }
          })
        return h('figure', [preview, link])
      }
      return h('p', ['附件：', link])
    }
    const run = op => {
      const a = op.attributes || op
      const text = op.insert || op.text || ''
      const href = a.href
      if (href && /^https?:\/\//i.test(href)) {
        const warn = this.unverified.has(new URL(href).hostname.replace(/\.$/, ''))
        const target = `${site}/s/leave.html${warn ? '?unverified=1' : ''}#${encodeURIComponent(href)}`
        return h('span', [text && text !== href ? `${text}：` : '',
          h('a', { attrs: { href: target, target: '_blank', rel: 'noopener noreferrer' } }, href),
          warn ? h('small', '（外链未核验）') : ''])
      }
      return h(a.code ? 'code' : 'span', { style: {
        fontWeight: a.bold ? 'bold' : '', fontStyle: a.italic ? 'italic' : '',
        textDecoration: [a.underline && 'underline', (a.strikethrough || a.strike) && 'line-through'].filter(Boolean).join(' ')
      } }, href && href !== text ? `${text}（${href}）` : text)
    }
    const table = s => h('div', { class: 'table-scroll' }, [s.name, h('table', [
      s.fields && h('thead', [h('tr', s.fields.map(field => h('th', String(field))))]),
      h('tbody', s.rows.map(row => h('tr', Array.isArray(row)
        ? row.map(cell => h(cell.header ? 'th' : 'td', [cell.runs.map(run), cell.assets.map(media)]))
        : row.cells.map((value, i) => h('td', [i === 0 && row.cover && media(row.cover),
          String(value == null ? '' : value), (row.media[i] || []).map(media)])))))
    ])])
    const blocks = nodes => {
      let number = 0
      return nodes.map(node => {
        number = node.type === 'numbered_list' ? number + 1 : 0
        return block(node, number)
      })
    }
    const block = (node, number) => {
      const s = node.data.snapshot || node.data
      if (s.rows) return table(s)
      if (s.photos) return h('div', s.photos.map(media))
      if (s.asset) return media(s.asset)
      if (node.type === 'divider') return h('hr')
      const type = s.layout || node.type
      const tag = { heading: `h${s.level}`, quote: 'blockquote', code: 'pre', callout: 'aside' }[type] || 'div'
      const prefix = { bulleted_list: '• ', numbered_list: `${number}. `, todo_list: s.checked ? '☑ ' : '☐ ', callout: s.icon }[type]
      return h('div', [h(tag, [prefix, (s.delta || []).map(run)]), node.children && h('section', blocks(node.children))])
    }
    return h('article', { class: 'review-note' }, this.nodes.length ? blocks(this.nodes) : '该发布快照没有内容。')
  }
}
</script>

<style scoped>
.review-note { color: #1b2437; line-height: 1.8; overflow-wrap: anywhere; white-space: pre-wrap; }
.review-note div { min-height: 1em; }
.review-note a { color: #245dcc; text-decoration: underline; }
.review-note small { color: #935000; }
.review-note figure { margin: 12px 0; }
.review-note img, .review-note video, .review-note audio { display: block; max-width: 100%; max-height: 55vh; }
.review-note section { padding-left: 18px; }
.review-note pre, .review-note aside, .review-note blockquote { margin: 8px 0; padding: 10px; background: #f5f7fb; white-space: pre-wrap; }
.table-scroll { overflow-x: auto; }
table { border-collapse: collapse; }
th, td { padding: 6px 10px; border: 1px solid #d9dfe9; min-width: 100px; }
</style>
