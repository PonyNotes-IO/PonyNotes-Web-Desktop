// Public reader and moderator preview must interpret the same published snapshot.
window.ponyProjectNote = function (Y, payload, pictures = [], publishedAssets = new Map(), review = false) {
  const assetKinds = ['image', 'audio', 'video', 'file', 'text_file', 'other']
  /* ---------- 1. 取出 Yjs doc_state ---------- */

  function extractDocState(bytes) {
    const dv = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength)
    if (bytes.byteLength < 16) return bytes
    const dsOff = 8 + Number(dv.getBigUint64(0, true))
    if (dsOff + 8 > bytes.byteLength) return bytes
    const dsLen = Number(dv.getBigUint64(dsOff, true))
    if (!dsLen || dsOff + 8 + dsLen > bytes.byteLength) return bytes
    return bytes.subarray(dsOff + 8, dsOff + 8 + dsLen)
  }

  function b64ToBytes(b64) {
    const clean = String(b64 || '').replace(/[\r\n\s]/g, '')
    const bin = atob(clean)
    const out = new Uint8Array(bin.length)
    for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i)
    return out
  }
  const isAssetId = value => typeof value === 'string' && /^[\da-f]{8}(?:-[\da-f]{4}){3}-[\da-f]{12}$/i.test(value)

  function fileName(raw, fallback) {
    if (typeof raw !== 'string' || /[\\/:?#]/.test(raw)) return fallback
    const name = raw.replace(/[\u0000-\u001f\u007f-\u009f\u202a-\u202e\u2066-\u2069<>"|*]/g, '').trim()
    return name && !/^\.+$/.test(name) ? name : fallback
  }

  const isRasterFormat = format => /^(png|jpe?g|webp|gif|avif|bmp)$/.test(format)

  const tableTints = ['#e8e0ff', '#ffe7fd', '#ffe7ee', '#ffefe3', '#fff2cd', '#f5ffdc', '#ddffd6', '#defff1', '#ffe8e1']

  function tableColor(value) {
    if (typeof value !== 'string') return ''
    const tint = /^appflowy_them_color_tint([1-9])$/.exec(value)
    if (tint) return tableTints[Number(tint[1]) - 1]
    if (/^#?[0-9a-f]{6}$/i.test(value)) return '#' + value.replace(/^#/, '')
    // Flutter stores alpha first; CSS expects it last.
    const argb = /^(?:0x|#)?([0-9a-f]{2})([0-9a-f]{6})$/i.exec(value)
    return argb && argb[1] !== '00' ? '#' + argb[2] + argb[1] : ''
  }


  const embed = snapshot => ({ type: 'published_embed', data: { snapshot } })
  const paragraph = insert => ({ type: 'paragraph', data: { delta: [{ insert }] } })

  function register(asset) {
    publishedAssets.set(asset.url, asset)
    if (asset.kind === 'image') pictures.push(asset)
    return asset
  }

  function descriptor(asset, cover = false, legacyBlock = null) {
    if (!isAssetId(asset?.id)) return null
    const legacy = legacyBlock && !Object.hasOwn(asset, 'kind')
    const base = legacy ? payload.assetBase : payload.publicAssetBase
    if (!base || (!legacy && !assetKinds.includes(asset.kind))) return null
    const format = typeof asset.format === 'string' ? asset.format.toLowerCase() : ''
    let kind = legacy ? (format === 'mp4' ? 'video' : 'audio') : asset.kind
    if ((kind === 'image' && !isRasterFormat(format)) ||
        (kind === 'video' && !/^(mp4|m4v|webm|mov|ogv)$/.test(format)) ||
        (kind === 'audio' && !/^(mp3|wav|m4a|aac|ogg|oga|opus|flac|webm)$/.test(format))) kind = 'file'
    if (cover && kind !== 'image') return null
    const name = fileName(legacy ? legacyBlock.name : asset.name, /^[a-z0-9]{1,16}$/.test(format) ? '附件.' + format : '附件')
    return register({ url: base + asset.id, kind, name })
  }

  function publicRow(row) {
    const media = {}
    for (const [column, assets] of Object.entries(row.media || {})) {
      if (!/^\d+$/.test(column) || !Array.isArray(assets)) continue
      media[column] = assets.map(asset => descriptor(asset)).filter(Boolean)
    }
    const { cells, typed, group, group_id, date, end_date, start_time, end_time, all_day, timezone } = row
    return { cells, typed, group, group_id, date, end_date, start_time, end_time, all_day, timezone,
      media, cover: descriptor(row.cover, true) }
  }

  function widths(values, length) {
    return Array.from({ length }, (_, i) => {
      const width = values?.[i]
      return Number.isFinite(width) && width > 0 ? Math.min(width, 4096) : null
    })
  }

  function database(snapshot) {
    const nodes = []
    for (const view of snapshot?.views || []) {
      if (!Array.isArray(view?.fields) || !Array.isArray(view.rows)) continue
      const { name, fields, column_types, wrap_cell_content, primary_index, gallery, groups, group_ids,
        group_colors, group_colors_by_id, checkbox_groups, date_index, first_day_of_week,
        show_week_numbers, show_weekends, timezone } = view
      nodes.push(embed({ name: name || '数据库视图', layout: view.layout || 1, fields, column_types,
        wrap_cell_content, primary_index, gallery, groups, group_ids, group_colors, group_colors_by_id,
        checkbox_groups, date_index, first_day_of_week, show_week_numbers, show_weekends, timezone,
        widths: widths(view.widths, fields.length), rows: view.rows.filter(row => Array.isArray(row?.cells)).map(publicRow) }))
    }
    return nodes.length ? nodes : [paragraph('此数据库暂无视图。')]
  }

  const unverifiedHosts = new Set(JSON.parse(payload.unverifiedHosts || '[]'))
  function safeUrl(raw) {
    if (typeof raw !== 'string') return
    const url = raw.trim()
    if (/[\s\\\u0000-\u001f]/.test(url)) return
    if (/^(mailto:|\/(?!\/)|#)/i.test(url)) return url
    if (!/^https?:\/\/[^/]/i.test(url) || !URL.canParse(url)) return
    const target = new URL(url)
    if (target.username || target.password) return
    if (review || target.origin === window.location.origin) return target.href
    // Fragments keep the target, including signed query parameters, out of access logs.
    const unverified = unverifiedHosts.has(target.hostname.replace(/\.$/, ''))
    return (unverified ? '/s/leave.html?unverified=1#' : '/s/leave.html#') + encodeURIComponent(target.href)
  }

  function operation(insert, raw = {}) {
    const attributes = {}
    for (const key of ['bold', 'italic', 'underline', 'strikethrough', 'code']) {
      if (raw[key] === true) attributes[key] = true
    }
    for (const key of ['font_color', 'bg_color']) {
      const color = tableColor(raw[key])
      if (color) attributes[key] = color.length === 9 ? '#' + color.slice(7) + color.slice(1, 7) : color
    }
    const href = safeUrl(raw.href)
    if (href) attributes.href = href
    return Object.keys(attributes).length ? { insert, attributes } : { insert }
  }

  // Older text_map entries contain inline Markdown rather than editor attributes.
  function inline(text) {
    const delta = []
    const tokens = /\x60([^\x60]+)\x60|(!?)\[([^\]]*)\]\(([^)\s]+)\)|\*\*([^*]+)\*\*|__([^_]+)__|\*([^*\n]+)\*|~~([^~]+)~~/g
    let offset = 0
    for (const match of text.matchAll(tokens)) {
      if (match.index > offset) delta.push({ insert: text.slice(offset, match.index) })
      const [token, code, image, label, url, bold, strong, italic, strike] = match
      if (image) delta.push({ insert: label || '图片' })
      else if (url) delta.push(operation(label, { href: url }))
      else delta.push(operation(code || bold || strong || italic || strike, {
        code: !!code, bold: !!(bold || strong), italic: !!italic, strikethrough: !!strike }))
      offset = match.index + token.length
    }
    if (offset < text.length) delta.push({ insert: text.slice(offset) })
    return delta
  }
  function projectDocument(Y, doc, images, assets, databases) {
    const documentMap = doc.getMap('data').get('document')
    if (!documentMap) throw new Error('文档结构缺少 document')
    const blocks = documentMap.get('blocks')
    const meta = documentMap.get('meta')
    const childrenMap = meta && meta.get('children_map')
    const textMap = meta && meta.get('text_map')
    const pageId = documentMap.get('page_id')
    if (!blocks || !childrenMap) throw new Error('文档结构缺少 blocks')

    const asArray = (v) => {
      if (!v) return []
      if (v instanceof Y.Array) return v.toArray()
      if (Array.isArray(v)) return v
      try { return Array.from(v) } catch (e) { return [] }
    }
    const blockData = (b) => {
      const raw = b && b.get ? b.get('data') : null
      if (!raw) return {}
      try { return typeof raw === 'string' ? JSON.parse(raw) || {} : raw instanceof Y.Map ? raw.toJSON() : raw } catch (e) { return {} }
    }
    const childrenOf = (id) => asArray(childrenMap.get(blocks.get(id)?.get('children') || id))
    const externalText = (id, block, data) => {
      const key = block.get('external_id') || (data.delta == null ? id : null)
      return key && textMap ? textMap.get(key) : null
    }
    function richText(id, block, data) {
      const external = externalText(id, block, data)
      let delta = external instanceof Y.Text ? external.toDelta() : external ?? data.delta ?? data.text
      const code = block.get('ty') === 'code'
      if (typeof delta === 'string') {
        if (delta.trimStart().startsWith('[')) {
          try {
            const parsed = JSON.parse(delta)
            if (Array.isArray(parsed) && parsed.every(op => typeof op?.insert === 'string')) delta = parsed
          } catch (_) { /* plain text */ }
        }
        if (typeof delta === 'string') return code ? [{ insert: delta }] : inline(delta)
      }
      if (!Array.isArray(delta)) return []
      const result = []
      for (const op of delta) {
        if (typeof op?.insert !== 'string') continue
        if (external instanceof Y.Text && !code && !op.attributes) result.push(...inline(op.insert))
        else result.push(operation(op.insert, op.attributes || {}))
      }
      return result
    }

    function table(id, data) {
      const rows = []
      let count = 0
      for (const rowId of childrenOf(id)) {
        if (blocks.get(rowId)?.get('ty') !== 'simple_table_row') continue
        const row = [], i = rows.length
        rows.push(row)
        for (const cellId of childrenOf(rowId)) {
          const cell = blocks.get(cellId)
          if (cell?.get('ty') !== 'simple_table_cell') continue
          const j = row.length, runs = [], assets = []
          function append(delta) {
            if (!delta?.length) return
            if (runs.length) runs.push({ text: '\n' })
            for (const { insert, attributes: a = {} } of delta) {
              runs.push({ text: insert, bold: a.bold, italic: a.italic, underline: a.underline,
                strike: a.strikethrough, code: a.code, href: a.href })
            }
          }
          append(richText(cellId, cell, blockData(cell)))
          function collect(nodes) {
            for (const node of nodes) {
              const snapshot = node.data.snapshot
              append(snapshot?.delta || node.data.delta)
              if (snapshot?.asset) assets.push(snapshot.asset)
              if (snapshot?.photos) assets.push(...snapshot.photos)
              if (node.children) collect(node.children)
            }
          }
          collect(children(cellId))
          const align = data.column_aligns?.[j] || data.row_aligns?.[i]
          row.push({ runs, assets, header: (i === 0 && data.enable_header_row === true) || (j === 0 && data.enable_header_column === true),
            background: tableColor(data.column_colors?.[j]) || tableColor(data.row_colors?.[i]),
            color: tableColor(data.column_text_colors?.[j]) || tableColor(data.row_text_colors?.[i]),
            align: ['center', 'right'].includes(align) ? align : 'left',
            bold: data.column_bold_attributes?.[j] === true || data.row_bold_attributes?.[i] === true })
        }
        count = Math.max(count, row.length)
      }
      return embed({ layout: 'simple_table', rows, widths: widths(data.column_widths, count) })
    }

    let imageCount = 0, fileCount = 0
    function photos(id, data, gallery) {
      const indexes = images?.blocks?.[id]
      const photos = []
      if (Array.isArray(indexes) && Array.isArray(images.pictures)) {
        for (const index of indexes) {
          if (imageCount >= 100) break
          if (!Number.isInteger(index) || index < 0 || index >= 100) continue
          const picture = images.pictures[index]
          const url = isAssetId(picture) && payload.publicAssetBase ? payload.publicAssetBase + picture
            : typeof picture === 'string' && /^data:image\/(png|jpeg|webp);base64,[a-z0-9+/=]+$/i.test(picture) ? picture : null
          if (!url) continue
          const name = gallery ? '笔记图片 ' + (index + 1) : fileName(data.name, '笔记图片')
          photos.push(register({ url, kind: 'image', name }))
          imageCount++
        }
      }
      if (!photos.length) {
        const empty = gallery && Array.isArray(data.images) && !data.images.length && !indexes?.length
        return [paragraph(empty ? '图片库暂无图片。' : '图片不可用，请联系作者重新发布。')]
      }
      return gallery ? [embed({ layout: 'photos', gallery_layout: data.layout === 1 ? 1 : 0, photos })]
        : photos.map(asset => embed({ layout: 'image', asset }))
    }

    const visited = new Set([pageId])
    function children(parent) {
      const result = []
      for (const id of childrenOf(parent)) {
        const block = blocks.get(id)
        if (!block || visited.has(id)) continue
        visited.add(id)
        const type = block.get('ty') || 'paragraph'
        const data = blockData(block)
        if (type === 'simple_table') {
          result.push(table(id, data))
          continue
        }
        if (['grid', 'board', 'calendar', 'gallery', 'page'].includes(type) && Object.hasOwn(databases, id)) {
          result.push(...database(databases[id]))
          continue
        }
        if (type === 'image' || type === 'multi_image') {
          result.push(...photos(id, data, type === 'multi_image'))
          continue
        }
        if (['video', 'audio', 'file'].includes(type)) {
          const raw = Object.hasOwn(assets, id) && assets[id]
          const image = raw?.kind === 'image'
          const asset = (image ? imageCount < 100 : fileCount < 50) && descriptor(raw, false, data)
          if (asset) {
            if (image) imageCount++
            else fileCount++
            result.push(embed({ layout: 'attachment', asset }))
          } else result.push(paragraph('文件不可用，请联系作者重新发布。'))
          result.push(...children(id))
          continue
        }
        if (['link_preview', 'link_embed', 'bookmark', 'embed', 'iframe'].includes(type)) {
          const url = data.url ?? data.src
          const href = safeUrl(url)
          if (href) result.push({ type: 'paragraph', data: { delta: [{ insert: url, attributes: { href } }] } })
          else result.push(paragraph('网页链接不可用'))
          result.push(...children(id))
          continue
        }
        const delta = richText(id, block, data)
        const reference = !delta.length || (delta.length === 1 && (!delta[0].insert || delta[0].insert === '$'))
        if (type === 'page' || (data.view_id && reference)) {
          result.push(!reference ? { type: 'paragraph', data: { delta } }
            : paragraph(fileName(data.name, '子页面（未包含在本次分享内）')))
          continue
        }
        if (type === 'callout' || type === 'code') {
          result.push(embed(type === 'callout' ? { layout: type, icon: fileName(data.icon, ''), delta }
            : { layout: type, language: typeof data.language === 'string' && /^[\w+#. -]+$/.test(data.language) ? data.language : '', delta }), ...children(id))
          continue
        }
        const known = ['paragraph', 'heading', 'toggle_list', 'bulleted_list', 'numbered_list', 'todo_list', 'quote', 'divider'].includes(type)
        const nested = children(id)
        if (!known && !delta.length) {
          result.push(...nested)
          continue
        }
        const node = { type: known ? type : 'paragraph', data: { delta } }
        if (type === 'heading') node.data.level = Math.min(6, Math.max(1, Math.trunc(data.level) || 1))
        if (type === 'toggle_list') {
          node.data.collapsed = data.collapsed === true
          if (Number.isInteger(data.level) && data.level >= 1 && data.level <= 6) node.data.level = data.level
        }
        if (type === 'todo_list') node.data.checked = data.checked === true
        if (['left', 'center', 'right', 'justify'].includes(data.align)) node.data.align = data.align
        if (nested.length) node.children = nested
        result.push(node)
      }
      return result
    }
    return children(pageId)
  }

  if (payload.database != null) return database(JSON.parse(payload.database))
  const doc = new Y.Doc()
  try {
    Y.applyUpdate(doc, extractDocState(b64ToBytes(payload.blobB64)))
    return projectDocument(Y, doc, JSON.parse(payload.auditedImages || 'null'),
      JSON.parse(payload.assetBlocks || 'null') || {}, JSON.parse(payload.auditedDatabases || 'null') || {})
  } finally {
    doc.destroy()
  }
}
